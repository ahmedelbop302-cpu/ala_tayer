import { createRemoteJWKSet, jwtVerify } from "jose";
import { getEnv } from "../config/env.js";

export type Role = "ADMIN" | "SHOP" | "DRIVER";

export interface VerifiedNeonIdentity {
  sub: string;       // Neon Auth user ID (matches app_profiles.user_id)
  email?: string;
}

export interface AuthContext {
  sub: string;       // app_profiles.id (bigint serialized as string)
  userId: string;    // app_profiles.user_id (text == Neon Auth sub)
  role: Role;
  displayName: string;
  email?: string;
  shopId?: string;   // Required when role === "SHOP" (shops.id bigint as string)
  driverId?: string; // Required when role === "DRIVER" (driver_profiles.id bigint as string)
}

export interface NeonAuthSignInResult {
  accessToken: string;
  identity: VerifiedNeonIdentity;
}

let cachedJwksUrl: string | null = null;
let cachedJwks: ReturnType<typeof createRemoteJWKSet> | null = null;

export function resetJwksCache(): void {
  cachedJwksUrl = null;
  cachedJwks = null;
}

function getJwks(jwksUrl: string) {
  if (!cachedJwks || cachedJwksUrl !== jwksUrl) {
    cachedJwks = createRemoteJWKSet(new URL(jwksUrl));
    cachedJwksUrl = jwksUrl;
  }
  return cachedJwks;
}

/**
 * Cryptographically verifies a Neon Auth JWT against the branch JWKS endpoint,
 * enforcing signature validity, expected `issuer`, and expiration (`exp`).
 */
export async function verifyNeonAuthJwt(token: string): Promise<VerifiedNeonIdentity> {
  const env = getEnv();
  const jwks = getJwks(env.NEON_AUTH_JWKS_URL);
  const { payload } = await jwtVerify(token, jwks, {
    issuer: env.resolvedNeonAuthIssuer,
    requiredClaims: ["sub", "exp"],
  });

  if (typeof payload.sub !== "string" || payload.sub.trim().length === 0) {
    throw new Error("Neon Auth JWT is missing a valid sub claim");
  }

  return {
    sub: payload.sub,
    email: typeof payload.email === "string" ? payload.email : undefined,
  };
}

/**
 * Converts `Set-Cookie` response headers into a single outbound `Cookie` header value.
 */
function extractCookieHeader(headers: Headers): string {
  const setCookies =
    typeof headers.getSetCookie === "function"
      ? headers.getSetCookie()
      : (() => {
          const single = headers.get("set-cookie");
          return single ? [single] : [];
        })();

  return setCookies
    .map((cookie) => cookie.split(";")[0]?.trim())
    .filter((pair): pair is string => Boolean(pair && pair.includes("=")))
    .join("; ");
}

/**
 * Authenticates via Neon Auth (Managed Better Auth) email/password endpoint.
 *
 * IMPORTANT: Does NOT assume `POST /sign-in/email` returns a JWT in its JSON body.
 * Order of extraction after creating the session:
 *   1. `Set-Auth-Jwt` header on `POST /sign-in/email` (if provided directly).
 *   2. `Set-Auth-Jwt` header on `GET /get-session` using the session cookies.
 *   3. JSON `token` field or `Set-Auth-Jwt` header on `GET /token` using the session cookies.
 *
 * The extracted JWT is then verified via JWKS (`verifyNeonAuthJwt`) before returning.
 */
export async function signInWithNeonAuth(
  email: string,
  password: string
): Promise<NeonAuthSignInResult> {
  const env = getEnv();
  const baseUrl = env.NEON_AUTH_BASE_URL;
  const origin = env.resolvedNeonAuthOrigin;

  const signInRes = await fetch(`${baseUrl}/sign-in/email`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      Origin: origin,
    },
    body: JSON.stringify({ email, password }),
  });

  if (signInRes.status === 401 || signInRes.status === 400 || signInRes.status === 403) {
    throw Object.assign(new Error("INVALID_CREDENTIALS"), { statusCode: 401 });
  }
  if (!signInRes.ok) {
    throw Object.assign(new Error(`Neon Auth sign-in failed (${signInRes.status})`), {
      statusCode: 502,
    });
  }

  let jwtToken = signInRes.headers.get("set-auth-jwt")?.trim() || null;
  const cookieHeader = extractCookieHeader(signInRes.headers);

  // Step 2: Check /get-session for Set-Auth-Jwt header using the created session cookie
  if (!jwtToken && cookieHeader) {
    const sessionRes = await fetch(`${baseUrl}/get-session`, {
      method: "GET",
      headers: {
        Origin: origin,
        Cookie: cookieHeader,
      },
    });
    if (sessionRes.ok) {
      jwtToken = sessionRes.headers.get("set-auth-jwt")?.trim() || null;
    }
  }

  // Step 3: Fall back to Better Auth JWT plugin /token endpoint using the session cookie
  if (!jwtToken && cookieHeader) {
    const tokenRes = await fetch(`${baseUrl}/token`, {
      method: "GET",
      headers: {
        Origin: origin,
        Cookie: cookieHeader,
      },
    });
    if (tokenRes.ok) {
      jwtToken = tokenRes.headers.get("set-auth-jwt")?.trim() || null;
      if (!jwtToken) {
        const body = (await tokenRes.json().catch(() => null)) as { token?: unknown } | null;
        if (body && typeof body.token === "string" && body.token.trim().length > 0) {
          jwtToken = body.token.trim();
        }
      }
    }
  }

  if (!jwtToken) {
    throw Object.assign(
      new Error("Neon Auth session was created, but no JWT could be retrieved from Set-Auth-Jwt or /token."),
      { statusCode: 502 }
    );
  }

  const identity = await verifyNeonAuthJwt(jwtToken);
  return { accessToken: jwtToken, identity };
}
export async function requestPasswordResetWithNeonAuth(
  email: string,
  redirectTo: string
): Promise<void> {
  const env = getEnv();

  const response = await fetch(
    `${env.NEON_AUTH_BASE_URL}/request-password-reset`,
    {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        Origin: env.resolvedNeonAuthOrigin,
      },
      body: JSON.stringify({
        email,
        redirectTo,
      }),
    }
  );

  if (!response.ok) {
    throw new Error(
      `Password reset request failed: ${response.status}`
    );
  }
}
