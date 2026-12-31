import { getPool, closePool } from "./pool.js";
import { evaluateSchemaCompatibility } from "./schemaMap.js";

/**
 * Strictly READ-ONLY schema inspector.
 * Verifies all 11 Neon tables and required columns (including the 2 approved
 * audit columns on delivery_orders: assigned_by_admin_profile_id, assigned_by_admin_name).
 */
async function main() {
  const pool = getPool();
  const res = await pool.query<{
    table_name: string;
    column_name: string;
    data_type: string;
    is_nullable: string;
    column_default: string | null;
  }>(
    `SELECT table_name, column_name, data_type, is_nullable, column_default
     FROM information_schema.columns
     WHERE table_schema = 'public'
     ORDER BY table_name, ordinal_position`
  );

  const report = evaluateSchemaCompatibility(res.rows);
  console.log("=== NEON SCHEMA CHECK ===");
  if (report.ok) {
    console.log("OK: All 11 tables and required columns match exactly.");
  } else {
    console.error("Missing tables:", report.missingTables);
    console.error("Missing columns:", report.missingColumns);
    console.error(
      "If assigned_by_admin_profile_id / assigned_by_admin_name are missing, run backend/sql/PROPOSED_CHANGES.md in Neon SQL Editor."
    );
    process.exitCode = 1;
  }

  await closePool();
}

main().catch(async (err) => {
  console.error("Schema inspection failed:", err instanceof Error ? err.message : err);
  await closePool();
  process.exit(1);
});
