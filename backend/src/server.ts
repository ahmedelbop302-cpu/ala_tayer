import { getEnv } from "./config/env.js";
import { createApp } from "./app.js";
import { closePool } from "./db/pool.js";

const env = getEnv();
const allowedOrigins = env.ALLOWED_ORIGINS
  .split(",")
  .map((o) => o.trim())
  .filter(Boolean);

const app = createApp({
  allowedOrigins,
  trustProxy: env.TRUST_PROXY,
});

const server = app.listen(env.PORT, "0.0.0.0", () => {
  console.log(`AlTayer API listening on 0.0.0.0:${env.PORT} (${env.NODE_ENV})`);
});

let isShuttingDown = false;

async function shutdown(signal: string) {
  if (isShuttingDown) return;
  isShuttingDown = true;
  console.log(`Received ${signal}, shutting down gracefully...`);

  const forceTimer = setTimeout(() => {
    console.error("Graceful shutdown timed out; forcing exit.");
    process.exit(1);
  }, 10_000);
  forceTimer.unref();

  await new Promise<void>((resolve) => {
    server.close(() => resolve());
  });
  await closePool();
  clearTimeout(forceTimer);
  process.exit(0);
}

process.on("SIGTERM", () => void shutdown("SIGTERM"));
process.on("SIGINT", () => void shutdown("SIGINT"));

