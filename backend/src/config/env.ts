import path from "node:path";
import { fileURLToPath } from "node:url";
import dotenv from "dotenv";
import { z } from "zod";

// Always load backend/.env specifically (never the Android project root .env),
// even when commands are invoked from the repository root via `npm --prefix backend`.
const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
dotenv.config({ path: path.resolve(__dirname, "../../.env") });

const DbEnvSchema = z.object({
  NODE_ENV: z.enum(["development", "test", "production"]).default("development"),
  DATABASE_URL: z.string().min(1, "DATABASE_URL is required (Neon PostgreSQL connection string)"),
});

const EnvSchema = DbEnvSchema.extend({
  PORT: z.coerce.number().int().min(1).max(65535).default(4000),
  NEON_AUTH_BASE_URL: z.string().url("NEON_AUTH_BASE_URL must be a valid URL"),
  NEON_AUTH_JWKS_URL: z.string().url("NEON_AUTH_JWKS_URL must be a valid URL"),
  NEON_AUTH_ISSUER: z.string().optional().default(""),
  NEON_AUTH_ORIGIN: z.string().optional().default(""),
  ALLOWED_ORIGINS: z.string().default(""),
  TRUST_PROXY: z
    .string()
    .optional()
    .transform((val) => val === "true"),
}).superRefine((data, ctx) => {
  if (data.NODE_ENV === "production") {
    if (!data.NEON_AUTH_BASE_URL.startsWith("https://")) {
      ctx.addIssue({
        code: z.ZodIssueCode.custom,
        path: ["NEON_AUTH_BASE_URL"],
        message: "NEON_AUTH_BASE_URL must use https:// in production",
      });
    }
    if (!data.NEON_AUTH_JWKS_URL.startsWith("https://")) {
      ctx.addIssue({
        code: z.ZodIssueCode.custom,
        path: ["NEON_AUTH_JWKS_URL"],
        message: "NEON_AUTH_JWKS_URL must use https:// in production",
      });
    }
  }
});

export type DbEnv = z.infer<typeof DbEnvSchema>;

export type AppEnv = z.infer<typeof EnvSchema> & {
  resolvedNeonAuthIssuer: string;
  resolvedNeonAuthOrigin: string;
};

let cachedDbEnv: DbEnv | null = null;
let cachedEnv: AppEnv | null = null;

export function resetEnvCache(): void {
  cachedDbEnv = null;
  cachedEnv = null;
}

/**
 * Minimal env validation for DB-only scripts (inspect:schema, test:live).
 */
export function getDbEnv(): DbEnv {
  if (cachedDbEnv) return cachedDbEnv;
  const parsed = DbEnvSchema.safeParse(process.env);
  if (!parsed.success) {
    const details = parsed.error.issues
      .map((i) => `${i.path.join(".")}: ${i.message}`)
      .join("\n");
    throw new Error(`Invalid database environment configuration:\n${details}`);
  }
  cachedDbEnv = parsed.data;
  return cachedDbEnv;
}

export function getEnv(): AppEnv {
  if (cachedEnv) return cachedEnv;
  const parsed = EnvSchema.safeParse(process.env);
  if (!parsed.success) {
    const details = parsed.error.issues
      .map((i) => `${i.path.join(".")}: ${i.message}`)
      .join("\n");
    throw new Error(`Invalid backend environment configuration:\n${details}`);
  }
  const baseOrigin = new URL(parsed.data.NEON_AUTH_BASE_URL).origin;
  cachedEnv = {
    ...parsed.data,
    NEON_AUTH_BASE_URL: parsed.data.NEON_AUTH_BASE_URL.replace(/\/+$/, ""),
    resolvedNeonAuthIssuer: parsed.data.NEON_AUTH_ISSUER.trim() || baseOrigin,
    resolvedNeonAuthOrigin: parsed.data.NEON_AUTH_ORIGIN.trim() || baseOrigin,
  };
  return cachedEnv;
}
