import { checkDatabaseConnection, closePool } from "../db/pool.js";

async function main() {
  const result = await checkDatabaseConnection();
  console.log("LIVE NEON CONNECTION: OK");
  console.log("Server time:", result.serverTime);
  console.log(`Public tables (${result.tablesFound.length}):`, result.tablesFound.join(", "));
  await closePool();
}

main().catch(async (err) => {
  console.error("LIVE NEON CONNECTION: FAILED:", err instanceof Error ? err.message : err);
  await closePool();
  process.exit(1);
});
