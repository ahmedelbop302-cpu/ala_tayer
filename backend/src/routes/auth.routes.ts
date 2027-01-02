import { Router } from "express";
import { signInWithNeonAuth } from "../auth/neonAuth.js";
import { loadAndValidateProfile, requireAuth } from "../auth/middleware.js";
import { LoginBodySchema } from "../validation/schemas.js";

export const authRouter = Router();

/**
 * Email/password login backed by Neon Auth (Managed Better Auth).
 * Does NOT read password_hash or mint internal JWTs.
 * After Neon Auth verifies identity and issues a short-lived EdDSA JWT
 * (retrieved via Set-Auth-Jwt header or /token endpoint), we load the user's
 * role, active status, and shop/driver scope strictly from Neon PostgreSQL.
 */
authRouter.post("/login", async (req, res, next) => {
  try {
    const parsed = LoginBodySchema.safeParse(req.body);
    if (!parsed.success) {
      res.status(400).json({ error: "VALIDATION_ERROR", details: parsed.error.flatten() });
      return;
    }

    const { email, password, appRole } = parsed.data;

    let signInResult;
    try {
      signInResult = await signInWithNeonAuth(email, password);
    } catch (err: unknown) {
      const statusCode = (err as { statusCode?: number })?.statusCode;
      if (statusCode === 401) {
        res.status(401).json({ error: "INVALID_CREDENTIALS", message: "بيانات الدخول غير صحيحة." });
        return;
      }
      if (statusCode === 502) {
        res.status(502).json({
          error: "AUTH_PROVIDER_ERROR",
          message: "تعذر إتمام المصادقة مع Neon Auth حاليًا.",
        });
        return;
      }
      throw err;
    }

    const loaded = await loadAndValidateProfile(
      signInResult.identity.sub,
      signInResult.identity.email ?? email
    );
    if (!loaded.ok) {
      res.status(loaded.status).json({ error: loaded.error, message: loaded.message });
      return;
    }

    // Strict cross-app isolation: prevent role crossover (e.g., driver logging into admin app)
    if (loaded.context.role !== appRole) {
      res.status(403).json({
        error: "ROLE_MISMATCH",
        message: "هذا الحساب لا يملك صلاحية الدخول لهذا التطبيق.",
      });
      return;
    }

    res.json({
      accessToken: signInResult.accessToken,
      userId: loaded.context.userId,
      profileId: loaded.context.sub,
      email: loaded.context.email ?? email,
      role: loaded.context.role,
      displayName: loaded.context.displayName,
      shopId: loaded.context.shopId ?? null,
      storeId: loaded.context.shopId ?? null,
      driverId: loaded.context.driverId ?? null,
    });
  } catch (err) {
    next(err);
  }
});

/**
 * Returns the authenticated user's DB-verified profile and scope.
 */
authRouter.post("/request-password-reset", async (req, res, next) => {
  try {
    const email = req.body?.email;

    if (
      typeof email !== "string" ||
      !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)
    ) {
      return res.status(400).json({
        message: "يرجى إدخال بريد إلكتروني صحيح",
      });
    }

    await requestPasswordResetWithNeonAuth(
      email.trim(),
      "https://ahmedelbop302-cpu.github.io/altayer-password-reset/"
    );

    return res.json({
      message: "إذا كان البريد مسجلاً، سيتم إرسال رابط الاستعادة",
    });
  } catch (error) {
    next(error);
  }
});
authRouter.get("/me", requireAuth, (req, res) => {
  const auth = req.auth!;
  res.json({
    userId: auth.userId,
    profileId: auth.sub,
    email: auth.email ?? null,
    role: auth.role,
    displayName: auth.displayName,
    shopId: auth.shopId ?? null,
    storeId: auth.shopId ?? null,
    driverId: auth.driverId ?? null,
  });
});
import { requestPasswordResetWithNeonAuth } from "../auth/neonAuth.js";
