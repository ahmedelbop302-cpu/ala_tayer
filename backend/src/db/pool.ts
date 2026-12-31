import pg from "pg";
import { getDbEnv } from "../config/env.js";

const { Pool } = pg;

let pool: pg.Pool | null = null;

/**
 * Singleton PostgreSQL connection pool targeting the EXISTING Neon database.
 * Enforces TLS verification (rejectUnauthorized: true) in production.
 */
export function getPool(): pg.Pool {
  if (pool) return pool;
  const env = getDbEnv();
  pool = new Pool({
    connectionString: env.DATABASE_URL,
    ssl: {
      rejectUnauthorized: env.NODE_ENV === "production",
    },
    max: 10,
    idleTimeoutMillis: 30_000,
    connectionTimeoutMillis: 15_000,
  });
  return pool;
}

export async function closePool(): Promise<void> {
  if (pool) {
    await pool.end();
    pool = null;
  }
}

export async function checkDatabaseConnection(): Promise<{
  connected: boolean;
  serverTime: string;
  tablesFound: string[];
}> {
  const client = await getPool().connect();
  try {
    const timeRes = await client.query<{ now: string }>("SELECT NOW()::text AS now");
    const tablesRes = await client.query<{ table_name: string }>(
      `SELECT table_name
       FROM information_schema.tables
       WHERE table_schema = 'public'
       ORDER BY table_name`
    );
    return {
      connected: true,
      serverTime: timeRes.rows[0]?.now ?? "",
      tablesFound: tablesRes.rows.map((r) => r.table_name),
    };
  } finally {
    client.release();
  }
}
