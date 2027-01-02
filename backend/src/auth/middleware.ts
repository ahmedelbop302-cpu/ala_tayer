import type { Request, Response, NextFunction } from "express";
import { getPool } from "../db/pool.js";
import { SCHEMA, ident } from "../db/schemaMap.js";
import {
  verifyNeonAuthJwt,
  type AuthContext,
  type Role,
  type VerifiedNeonIdentity,
} from "./neonAuth.js";

declare global {
  namespace Express {
    interface Request {
      auth?: AuthContext;
    }
  }
}

export interface LoadedUserProfile {
  profileId: string;
  userId: string;
  fullName: string;
  role: string;
  isActive: boolean;
  shopId?: string;
  driverId?: string;
}

export type ProfileLoader = (neonUserId: string) => Promise<LoadedUserProfile | null>;

/**
 * Default loader: reads role, active status, shopId, and driverId strictly from Neon PostgreSQL.
 * NEVER trusts role/shopId/driverId supplied by the client app.
 */
export const defaultProfileLoader: ProfileLoader = async (neonUserId: string) => {
  const pool = getPool();
  const p = SCHEMA.appProfiles;
  const profileRes = await pool.query<{
    id: string;
    user_id: string;
    full_name: string;
    role: string;
    is_active: boolean;
  }>(
    `SELECT ${ident(p.cols.id)}::text AS id,
            ${ident(p.cols.userId)} AS user_id,
            ${ident(p.cols.fullName)} AS full_name,
            ${ident(p.cols.role)} AS role,
            COALESCE(${ident(p.cols.isActive)}, true) AS is_active
     FROM ${ident(p.table)}
     WHERE ${ident(p.cols.userId)} = $1
     LIMIT 1`,
    [neonUserId]
  );

  const row = profileRes.rows[0];
  if (!row) return null;

  const normalizedRole = String(row.role).toUpperCase();
  let shopId: string | undefined;
  let driverId: string | undefined;

  if (normalizedRole === "SHOP") {
    const su = SCHEMA.shopUsers;
    const s = SCHEMA.shops;
    const shopRes = await pool.query<{ shop_id: string }>(
      `SELECT ${ident(su.cols.shopId)}::text AS shop_id
       FROM ${ident(su.table)}
       WHERE ${ident(su.cols.profileId)} = $1::bigint
         AND COALESCE(${ident(su.cols.isActive)}, true) = true
       LIMIT 1`,
      [row.id]
    );
    shopId = shopRes.rows[0]?.shop_id;

    if (!shopId) {
      const ownerRes = await pool.query<{ shop_id: string }>(
        `SELECT ${ident(s.cols.id)}::text AS shop_id
         FROM ${ident(s.table)}
         WHERE ${ident(s.cols.ownerProfileId)} = $1::bigint
         LIMIT 1`,
        [row.id]
      );
      shopId = ownerRes.rows[0]?.shop_id;
    }
  }

  if (normalizedRole === "DRIVER") {
    const d = SCHEMA.driverProfiles;
    const driverRes = await pool.query<{ driver_id: string }>(
      `SELECT ${ident(d.cols.id)}::text AS driver_id
       FROM ${ident(d.table)}
       WHERE ${ident(d.cols.profileId)} = $1::bigint
       LIMIT 1`,
      [row.id]
    );
    driverId = driverRes.rows[0]?.driver_id;
  }

  return {
    profileId: row.id,
    userId: row.user_id,
    fullName: row.full_name,
    role: normalizedRole,
    isActive: row.is_active,
    shopId,
    driverId,
  };
};

let activeProfileLoader: ProfileLoader = defaultProfileLoader;

export function setProfileLoader(loader: ProfileLoader): void {
  activeProfileLoader = loader;
}

export function resetProfileLoader(): void {
  activeProfileLoader = defaultProfileLoader;
}

export async function loadAndValidateProfile(neonUserId: string, email?: string) {
  const profile = await activeProfileLoader(neonUserId);
  if (!profile) {
    return {
      ok: false as const,
      status: 403,
      error: "PROFILE_NOT_FOUND",
      message: "لا يوجد ملف مستخدم مرتبط بهذا الحساب في قاعدة البيانات.",
    };
  }
  if (!profile.isActive) {
    return {
      ok: false as const,
      status: 403,
      error: "ACCOUNT_DISABLED",
      message: "هذا الحساب موقوف من الإدارة.",
    };
  }
  if (profile.role !== "ADMIN" && profile.role !== "SHOP" && profile.role !== "DRIVER") {
    return {
      ok: false as const,
      status: 403,
      error: "ROLE_NOT_ALLOWED",
      message: "هذا الحساب لا يملك صلاحية الدخول لهذا التطبيق.",
    };
  }
  if (profile.role === "SHOP" && !profile.shopId) {
    return {
      ok: false as const,
      status: 403,
      error: "NO_SHOP_LINKED",
      message: "هذا الحساب غير مرتبط بأي محل.",
    };
  }
  if (profile.role === "DRIVER" && !profile.driverId) {
    return {
      ok: false as const,
      status: 403,
      error: "NO_DRIVER_PROFILE",
      message: "لا يوجد ملف سائق مرتبط بهذا الحساب.",
    };
  }

  const context: AuthContext = {
    sub: profile.profileId,
    userId: profile.userId,
    role: profile.role,
    displayName: profile.fullName,
    email,
    shopId: profile.shopId,
    driverId: profile.driverId,
  };
  return { ok: true as const, context };
}

export async function requireAuth(req: Request, res: Response, next: NextFunction): Promise<void> {
  const header = req.headers.authorization;
  if (!header || !header.startsWith("Bearer ")) {
    res.status(401).json({ error: "UNAUTHORIZED", message: "مطلوب تسجيل الدخول أولًا." });
    return;
  }
  const token = header.slice("Bearer ".length).trim();
  if (!token) {
    res.status(401).json({ error: "UNAUTHORIZED", message: "رمز الدخول غير صالح." });
    return;
  }

  let identity: VerifiedNeonIdentity;
  try {
    identity = await verifyNeonAuthJwt(token);
  } catch {
    res.status(401).json({ error: "INVALID_TOKEN", message: "انتهت الجلسة أو رمز الدخول غير صحيح." });
    return;
  }

  try {
    const loaded = await loadAndValidateProfile(identity.sub, identity.email);
    if (!loaded.ok) {
      res.status(loaded.status).json({ error: loaded.error, message: loaded.message });
      return;
    }
    req.auth = loaded.context;
    next();
  } catch (err) {
    next(err);
  }
}

export function requireRole(...allowedRoles: Role[]) {
  return (req: Request, res: Response, next: NextFunction): void => {
    const auth = req.auth;
    if (!auth) {
      res.status(401).json({ error: "UNAUTHORIZED", message: "مطلوب تسجيل الدخول." });
      return;
    }
    if (!allowedRoles.includes(auth.role)) {
      res.status(403).json({
        error: "FORBIDDEN",
        message: "ليس لديك صلاحية للوصول إلى هذا المورد.",
      });
      return;
    }
    next();
  };
}

/**
 * Ensures Shop requests carry a DB-verified `shopId`.
 * NEVER trusts shopId sent from client body/params.
 */
export function requireShopScope(req: Request, res: Response, next: NextFunction): void {
  const auth = req.auth;
  if (!auth || auth.role !== "SHOP" || !auth.shopId) {
    res.status(403).json({
      error: "FORBIDDEN_SHOP_SCOPE",
      message: "هذا المسار مخصص لحسابات المحلات المعتمدة فقط.",
    });
    return;
  }
  next();
}

/**
 * Ensures Driver requests carry a DB-verified `driverId`.
 */
export function requireDriverScope(req: Request, res: Response, next: NextFunction): void {
  const auth = req.auth;
  if (!auth || auth.role !== "DRIVER" || !auth.driverId) {
    res.status(403).json({
      error: "FORBIDDEN_DRIVER_SCOPE",
      message: "هذا المسار مخصص لحسابات السائقين فقط.",
    });
    return;
  }
  next();
}
