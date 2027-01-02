import { describe, it, before, after, afterEach } from "node:test";
import assert from "node:assert/strict";
import http from "node:http";
import type { AddressInfo } from "node:net";
import { exportJWK, generateKeyPair, SignJWT, type CryptoKey, type JWK } from "jose";
import { resetEnvCache } from "../config/env.js";
import {
  resetJwksCache,
  signInWithNeonAuth,
  verifyNeonAuthJwt,
} from "../auth/neonAuth.js";
import {
  resetProfileLoader,
  setProfileLoader,
  type LoadedUserProfile,
} from "../auth/middleware.js";
import { evaluateSchemaCompatibility, SCHEMA } from "../db/schemaMap.js";
import { createApp } from "../app.js";

let privateKey: CryptoKey;
let roguePrivateKey: CryptoKey;
let publicJwk: JWK;
let mockAuthServer: http.Server;
let mockAuthOrigin: string;
let mockAuthBaseUrl: string;
let mockSignInMode: "get_session_header" | "token_json" = "get_session_header";
let passwordResetRequest: {
  origin: string | undefined;
  body: { email?: string; redirectTo?: string };
} | null = null;

const MOCK_ISSUER = "https://auth-test.altayer.local";

async function mintJwt(
  sub: string,
  options: {
    issuer?: string;
    expiresIn?: string | number;
    key?: CryptoKey;
    email?: string;
  } = {}
): Promise<string> {
  return new SignJWT({ email: options.email ?? `${sub}@altayer.local` })
    .setProtectedHeader({ alg: "EdDSA", kid: "test-ed25519-1" })
    .setSubject(sub)
    .setIssuer(options.issuer ?? MOCK_ISSUER)
    .setIssuedAt()
    .setExpirationTime(options.expiresIn ?? "15m")
    .sign(options.key ?? privateKey);
}

const PROFILES: Record<string, LoadedUserProfile> = {
  "neon-admin-1": {
    profileId: "1",
    userId: "neon-admin-1",
    fullName: "مدير ع الطاير",
    role: "ADMIN",
    isActive: true,
  },
  "neon-shop-1": {
    profileId: "2",
    userId: "neon-shop-1",
    fullName: "مشويات النيل",
    role: "SHOP",
    isActive: true,
    shopId: "10",
  },
  "neon-shop-unlinked": {
    profileId: "3",
    userId: "neon-shop-unlinked",
    fullName: "محل بدون ربط",
    role: "SHOP",
    isActive: true,
  },
  "neon-driver-1": {
    profileId: "4",
    userId: "neon-driver-1",
    fullName: "أحمد السائق",
    role: "DRIVER",
    isActive: true,
    driverId: "20",
  },
  "neon-disabled-1": {
    profileId: "5",
    userId: "neon-disabled-1",
    fullName: "حساب موقوف",
    role: "DRIVER",
    isActive: false,
    driverId: "21",
  },
};

before(async () => {
  const pair = await generateKeyPair("EdDSA");
  privateKey = pair.privateKey;
  publicJwk = { ...(await exportJWK(pair.publicKey)), kid: "test-ed25519-1", alg: "EdDSA", use: "sig" };

  const roguePair = await generateKeyPair("EdDSA");
  roguePrivateKey = roguePair.privateKey;

  mockAuthServer = http.createServer(async (req, res) => {
    const url = req.url ?? "";

    if (req.method === "GET" && url === "/auth/.well-known/jwks.json") {
      res.writeHead(200, { "Content-Type": "application/json" });
      res.end(JSON.stringify({ keys: [publicJwk] }));
      return;
    }

    if (req.method === "POST" && url === "/auth/sign-in/email") {
      // Verify Origin header is sent by backend (Neon Auth requirement)
      if (!req.headers.origin) {
        res.writeHead(403, { "Content-Type": "application/json" });
        res.end(JSON.stringify({ error: "Missing Origin" }));
        return;
      }

      const chunks: Buffer[] = [];
      for await (const chunk of req) chunks.push(chunk as Buffer);
      const body = JSON.parse(Buffer.concat(chunks).toString("utf8")) as {
        email?: string;
        password?: string;
      };

      const subByEmail: Record<string, string> = {
        "admin@altayer.local": "neon-admin-1",
        "shop@altayer.local": "neon-shop-1",
        "driver@altayer.local": "neon-driver-1",
        "disabled@altayer.local": "neon-disabled-1",
      };
      const matchedSub = body.email ? subByEmail[body.email] : undefined;
      if (!matchedSub || body.password !== "ValidPass#2026") {
        res.writeHead(401, { "Content-Type": "application/json" });
        res.end(JSON.stringify({ error: "Invalid credentials" }));
        return;
      }

      // Deliberately return session cookie ONLY (NO JWT in body!) matching real Neon Auth behavior
      res.writeHead(200, {
        "Content-Type": "application/json",
        "Set-Cookie": `__Secure-neon-auth.session_token=${matchedSub}; Path=/; HttpOnly; Secure`,
      });
      res.end(JSON.stringify({ user: { id: matchedSub, email: body.email } }));
      return;
    }

    if (req.method === "POST" && url === "/auth/request-password-reset") {
      const chunks: Buffer[] = [];
      for await (const chunk of req) chunks.push(chunk as Buffer);
      passwordResetRequest = {
        origin: req.headers.origin,
        body: JSON.parse(Buffer.concat(chunks).toString("utf8")) as {
          email?: string;
          redirectTo?: string;
        },
      };
      res.writeHead(200, { "Content-Type": "application/json" });
      res.end(JSON.stringify({ status: true }));
      return;
    }

    if (req.method === "GET" && url === "/auth/get-session") {
      const cookie = req.headers.cookie ?? "";
      const sub = cookie.match(/__Secure-neon-auth\.session_token=([^;]+)/)?.[1];
      if (!sub) {
        res.writeHead(401);
        res.end();
        return;
      }
      if (mockSignInMode === "get_session_header") {
        const jwt = await mintJwt(sub);
        res.writeHead(200, {
          "Content-Type": "application/json",
          "set-auth-jwt": jwt,
        });
        res.end(JSON.stringify({ session: { userId: sub } }));
        return;
      }
      // Simulate get-session without set-auth-jwt header so backend falls back to /token
      res.writeHead(200, { "Content-Type": "application/json" });
      res.end(JSON.stringify({ session: { userId: sub } }));
      return;
    }

    if (req.method === "GET" && url === "/auth/token") {
      const cookie = req.headers.cookie ?? "";
      const sub = cookie.match(/__Secure-neon-auth\.session_token=([^;]+)/)?.[1];
      if (!sub) {
        res.writeHead(401);
        res.end();
        return;
      }
      const jwt = await mintJwt(sub);
      res.writeHead(200, { "Content-Type": "application/json" });
      res.end(JSON.stringify({ token: jwt }));
      return;
    }

    res.writeHead(404);
    res.end();
  });

  await new Promise<void>((resolve) => mockAuthServer.listen(0, "127.0.0.1", resolve));
  const addr = mockAuthServer.address() as AddressInfo;
  mockAuthOrigin = `http://127.0.0.1:${addr.port}`;
  mockAuthBaseUrl = `${mockAuthOrigin}/auth`;

  process.env.DATABASE_URL = "postgresql://test:test@localhost:5432/test";
  process.env.NEON_AUTH_BASE_URL = mockAuthBaseUrl;
  process.env.NEON_AUTH_JWKS_URL = `${mockAuthBaseUrl}/.well-known/jwks.json`;
  process.env.NEON_AUTH_ISSUER = MOCK_ISSUER;
  process.env.NEON_AUTH_ORIGIN = mockAuthOrigin;
  process.env.NODE_ENV = "test";
  resetEnvCache();
  resetJwksCache();
  setProfileLoader(async (userId) => PROFILES[userId] ?? null);
});

afterEach(() => {
  mockSignInMode = "get_session_header";
  passwordResetRequest = null;
});

after(() => {
  resetProfileLoader();
  resetJwksCache();
  resetEnvCache();
  mockAuthServer.close();
});

describe("Neon Auth JWKS verification", () => {
  it("accepts a valid EdDSA JWT signed by JWKS key", async () => {
    const token = await mintJwt("neon-admin-1", { email: "admin@altayer.local" });
    const identity = await verifyNeonAuthJwt(token);
    assert.equal(identity.sub, "neon-admin-1");
    assert.equal(identity.email, "admin@altayer.local");
  });

  it("rejects expired, wrong-issuer, and untrusted-signature JWTs", async () => {
    const expired = await mintJwt("neon-admin-1", {
      expiresIn: Math.floor(Date.now() / 1000) - 60,
    });
    await assert.rejects(() => verifyNeonAuthJwt(expired));

    const wrongIssuer = await mintJwt("neon-admin-1", { issuer: "https://evil.example.com" });
    await assert.rejects(() => verifyNeonAuthJwt(wrongIssuer));

    const forged = await mintJwt("neon-admin-1", { key: roguePrivateKey });
    await assert.rejects(() => verifyNeonAuthJwt(forged));
  });
});

describe("Neon Auth session-to-JWT sign-in flow", () => {
  it("extracts Set-Auth-Jwt via /get-session when /sign-in/email returns cookie only", async () => {
    mockSignInMode = "get_session_header";
    const result = await signInWithNeonAuth("shop@altayer.local", "ValidPass#2026");
    assert.equal(result.identity.sub, "neon-shop-1");
    assert.ok(result.accessToken.split(".").length === 3);
  });

  it("falls back to /token endpoint when /get-session omits Set-Auth-Jwt", async () => {
    mockSignInMode = "token_json";
    const result = await signInWithNeonAuth("driver@altayer.local", "ValidPass#2026");
    assert.equal(result.identity.sub, "neon-driver-1");
    assert.ok(result.accessToken.split(".").length === 3);
  });
});

describe("Password reset HTTP route", () => {
  async function withServer(run: (baseUrl: string) => Promise<void>) {
    const app = createApp();
    const server = app.listen(0);
    try {
      const addr = server.address() as AddressInfo;
      await run(`http://127.0.0.1:${addr.port}`);
    } finally {
      server.close();
    }
  }

  it("serves the Admin app route and forwards the email to Neon Auth", async () => {
    await withServer(async (base) => {
      const response = await fetch(`${base}/api/auth/request-password-reset`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ email: "admin@altayer.local" }),
      });

      assert.equal(response.status, 200);
      assert.deepEqual(await response.json(), {
        message: "إذا كان البريد مسجلاً، سيتم إرسال رابط الاستعادة",
      });
      assert.deepEqual(passwordResetRequest, {
        origin: mockAuthOrigin,
        body: {
          email: "admin@altayer.local",
          redirectTo: "https://ahmedelbop302-cpu.github.io/altayer-password-reset/",
        },
      });
    });
  });

  it("rejects malformed email without calling Neon Auth", async () => {
    await withServer(async (base) => {
      const response = await fetch(`${base}/api/auth/request-password-reset`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ email: "not-an-email" }),
      });

      assert.equal(response.status, 400);
      assert.deepEqual(await response.json(), {
        message: "يرجى إدخال بريد إلكتروني صحيح",
      });
      assert.equal(passwordResetRequest, null);
    });
  });
});

describe("Schema compatibility guard", () => {
  it("validates all 11 Neon tables plus the 2 approved delivery_orders audit columns", () => {
    const allRows: Array<{ table_name: string; column_name: string }> = [];
    for (const entry of Object.values(SCHEMA)) {
      for (const col of Object.values(entry.cols)) {
        allRows.push({ table_name: entry.table, column_name: col });
      }
    }
    const okReport = evaluateSchemaCompatibility(allRows);
    assert.equal(okReport.ok, true);
    assert.deepEqual(okReport.missingColumns, []);

    const missingAudit = allRows.filter(
      (r) => !(r.table_name === "delivery_orders" && r.column_name === "assigned_by_admin_name")
    );
    const failReport = evaluateSchemaCompatibility(missingAudit);
    assert.equal(failReport.ok, false);
    assert.deepEqual(failReport.missingColumns, [
      { table: "delivery_orders", column: "assigned_by_admin_name" },
    ]);
  });
});

describe("RBAC HTTP boundary enforcement with Neon Auth + DB profile loading", () => {
  async function withServer(run: (baseUrl: string) => Promise<void>) {
    const app = createApp();
    const server = app.listen(0);
    try {
      const addr = server.address() as AddressInfo;
      await run(`http://127.0.0.1:${addr.port}`);
    } finally {
      server.close();
    }
  }

  it("logs in via email/password and rejects role crossover and disabled accounts", async () => {
    await withServer(async (base) => {
      const okLogin = await fetch(`${base}/api/auth/login`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          email: "shop@altayer.local",
          password: "ValidPass#2026",
          appRole: "SHOP",
        }),
      });
      assert.equal(okLogin.status, 200);
      const okBody = (await okLogin.json()) as {
        role: string;
        shopId: string;
        accessToken: string;
      };
      assert.equal(okBody.role, "SHOP");
      assert.equal(okBody.shopId, "10");
      assert.ok(okBody.accessToken.length > 20);

      // Driver trying to log into Admin app -> 403
      const mismatch = await fetch(`${base}/api/auth/login`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          email: "driver@altayer.local",
          password: "ValidPass#2026",
          appRole: "ADMIN",
        }),
      });
      assert.equal(mismatch.status, 403);

      // Disabled user -> 403
      const disabled = await fetch(`${base}/api/auth/login`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          email: "disabled@altayer.local",
          password: "ValidPass#2026",
          appRole: "DRIVER",
        }),
      });
      assert.equal(disabled.status, 403);
    });
  });

  it("blocks unauthenticated and invalid-token access (401)", async () => {
    await withServer(async (base) => {
      for (const path of [
        "/api/auth/me",
        "/api/store/orders",
        "/api/store/products",
        "/api/driver/orders",
        "/api/admin/orders",
        "/api/admin/drivers",
      ]) {
        const res = await fetch(`${base}${path}`);
        assert.equal(res.status, 401, `Expected 401 on ${path}`);
      }

      const forgedToken = await mintJwt("neon-admin-1", { key: roguePrivateKey });
      const res = await fetch(`${base}/api/admin/orders`, {
        headers: { Authorization: `Bearer ${forgedToken}` },
      });
      assert.equal(res.status, 401);
    });
  });

  it("returns a server error when the profile database lookup fails", async () => {
    setProfileLoader(async () => {
      throw new Error("database unavailable");
    });

    try {
      await withServer(async (base) => {
        const token = await mintJwt("neon-admin-1");
        const res = await fetch(`${base}/api/admin/orders`, {
          headers: { Authorization: `Bearer ${token}` },
        });

        assert.equal(res.status, 500);
        assert.deepEqual(await res.json(), {
          error: "INTERNAL_ERROR",
          message: "حدث خطأ غير متوقع في الخادم.",
        });
      });
    } finally {
      setProfileLoader(async (userId) => PROFILES[userId] ?? null);
    }
  });

  it("enforces DB-backed roles, shop scope, disabled accounts, and /api/auth/me", async () => {
    await withServer(async (base) => {
      const adminToken = await mintJwt("neon-admin-1");
      const shopToken = await mintJwt("neon-shop-1");
      const unlinkedShopToken = await mintJwt("neon-shop-unlinked");
      const driverToken = await mintJwt("neon-driver-1");
      const disabledToken = await mintJwt("neon-disabled-1");

      // /api/auth/me returns DB-loaded admin identity
      const meRes = await fetch(`${base}/api/auth/me`, {
        headers: { Authorization: `Bearer ${adminToken}` },
      });
      assert.equal(meRes.status, 200);
      const me = (await meRes.json()) as { role: string; displayName: string };
      assert.equal(me.role, "ADMIN");
      assert.equal(me.displayName, "مدير ع الطاير");

      // SHOP & DRIVER cannot assign drivers via ADMIN endpoint
      const shopAssign = await fetch(`${base}/api/admin/orders/1/assign`, {
        method: "POST",
        headers: {
          Authorization: `Bearer ${shopToken}`,
          "Content-Type": "application/json",
        },
        body: JSON.stringify({ driverId: "20" }),
      });
      assert.equal(shopAssign.status, 403);

      const drvAssign = await fetch(`${base}/api/admin/orders/1/assign`, {
        method: "POST",
        headers: {
          Authorization: `Bearer ${driverToken}`,
          "Content-Type": "application/json",
        },
        body: JSON.stringify({ driverId: "20" }),
      });
      assert.equal(drvAssign.status, 403);

      // Cross-role isolation
      const shopToDriver = await fetch(`${base}/api/driver/orders`, {
        headers: { Authorization: `Bearer ${shopToken}` },
      });
      assert.equal(shopToDriver.status, 403);

      const drvToShop = await fetch(`${base}/api/store/products`, {
        headers: { Authorization: `Bearer ${driverToken}` },
      });
      assert.equal(drvToShop.status, 403);

      // SHOP without linked shop -> 403
      const unlinkedRes = await fetch(`${base}/api/store/products`, {
        headers: { Authorization: `Bearer ${unlinkedShopToken}` },
      });
      assert.equal(unlinkedRes.status, 403);

      // Valid JWT for disabled DB profile -> 403 immediately
      const disabledRes = await fetch(`${base}/api/driver/orders`, {
        headers: { Authorization: `Bearer ${disabledToken}` },
      });
      assert.equal(disabledRes.status, 403);
    });
  });
});
