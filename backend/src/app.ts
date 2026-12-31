import express, { type Request, type Response, type NextFunction } from "express";
import cors from "cors";
import helmet from "helmet";
import rateLimit from "express-rate-limit";
import { authRouter } from "./routes/auth.routes.js";
import { customerRouter } from "./routes/customer.routes.js";
import { shopRouter } from "./routes/shop.routes.js";
import { driverRouter } from "./routes/driver.routes.js";
import { adminRouter } from "./routes/admin.routes.js";
import { checkDatabaseConnection } from "./db/pool.js";

export interface AppOptions {
  allowedOrigins?: string[];
  trustProxy?: boolean;
}

export function createApp(options: AppOptions = {}) {
  const app = express();

  if (options.trustProxy) {
    app.set("trust proxy", 1);
  }

  app.use(helmet());
  app.use(
    cors({
      origin: (origin, callback) => {
        if (!origin) return callback(null, true); // Native Android apps have no Origin header
        const allowList = options.allowedOrigins ?? [];
        if (allowList.includes(origin)) return callback(null, true);
        return callback(
          Object.assign(new Error("CORS origin blocked"), { statusCode: 403, code: "CORS_ORIGIN_BLOCKED" })
        );
      },
      credentials: false,
    })
  );
  app.use(express.json({ limit: "256kb" }));

  const loginLimiter = rateLimit({
    windowMs: 15 * 60 * 1000,
    max: 20,
    standardHeaders: true,
    legacyHeaders: false,
    message: { error: "TOO_MANY_REQUESTS", message: "تم تجاوز عدد محاولات الدخول. حاول بعد 15 دقيقة." },
  });

  const orderCreateLimiter = rateLimit({
    windowMs: 10 * 60 * 1000,
    max: 30,
    standardHeaders: true,
    legacyHeaders: false,
    message: { error: "TOO_MANY_REQUESTS", message: "طلبات كثيرة خلال فترة قصيرة. حاول لاحقًا." },
  });

  app.get("/health", async (_req, res) => {
    try {
      const db = await checkDatabaseConnection();
      res.json({ status: "ok", database: "connected", serverTime: db.serverTime, tablesCount: db.tablesFound.length });
    } catch {
      res.status(503).json({ status: "error", database: "disconnected" });
    }
  });

  app.use("/api/auth", loginLimiter, authRouter);
  app.use("/api/orders", (req, res, next) => {
    if (req.method === "POST") return orderCreateLimiter(req, res, next);
    next();
  });
  app.use("/api", customerRouter);
  app.use("/api/store", shopRouter);
  app.use("/api/driver", driverRouter);
  app.use("/api/admin", adminRouter);

  app.use((_req, res) => {
    res.status(404).json({ error: "NOT_FOUND" });
  });

  // Never leak stack traces, SQL queries, or connection strings to clients
  app.use((err: unknown, _req: Request, res: Response, _next: NextFunction) => {
    if (
      typeof err === "object" &&
      err !== null &&
      "statusCode" in err &&
      (err as { statusCode?: unknown }).statusCode === 403 &&
      "code" in err &&
      (err as { code?: unknown }).code === "CORS_ORIGIN_BLOCKED"
    ) {
      res.status(403).json({ error: "CORS_ORIGIN_BLOCKED" });
      return;
    }
    console.error("[API Error]", err instanceof Error ? err.message : "Unknown error");
    res.status(500).json({
      error: "INTERNAL_ERROR",
      message: "حدث خطأ غير متوقع في الخادم.",
    });
  });

  return app;
}
