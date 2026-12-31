import { Router } from "express";
import { getPool } from "../db/pool.js";
import { SCHEMA, ident } from "../db/schemaMap.js";
import { requireAuth, requireDriverScope, requireRole } from "../auth/middleware.js";
import { DriverOrderStatusSchema } from "../validation/schemas.js";

export const driverRouter = Router();

driverRouter.use(requireAuth, requireRole("DRIVER"), requireDriverScope);

async function ensureDriverActive(profileId: string): Promise<boolean> {
  const p = SCHEMA.appProfiles;
  const res = await getPool().query(
    `SELECT COALESCE(${ident(p.cols.isActive)}, true) AS is_active
     FROM ${ident(p.table)}
     WHERE ${ident(p.cols.id)} = $1::bigint
     LIMIT 1`,
    [profileId]
  );
  return Boolean(res.rows[0]?.is_active);
}

driverRouter.get("/orders", async (req, res, next) => {
  try {
    const auth = req.auth!;
    if (!auth.userId) {
      res.status(403).json({ error: "MISSING_DRIVER_USER_ID" });
      return;
    }
    if (!(await ensureDriverActive(auth.sub))) {
      res.status(403).json({ error: "DRIVER_SUSPENDED", message: "حساب السائق موقوف مؤقتًا من الإدارة." });
      return;
    }
    const o = SCHEMA.deliveryOrders;
    const s = SCHEMA.shops;
    const oi = SCHEMA.orderItems;
    // Matches real Neon column delivery_orders.driver_user_id (= app_profiles.user_id)
    const result = await getPool().query(
      `SELECT o.${ident(o.cols.id)}::text AS id,
              ('AT-' || o.${ident(o.cols.id)}::text) AS "trackingCode",
              o.${ident(o.cols.shopId)}::text AS "storeId",
              COALESCE(s.${ident(s.cols.shopName)}, '') AS "storeName",
              o.${ident(o.cols.pickupAddress)} AS "pickupAddress",
              o.${ident(o.cols.deliveryAddress)} AS "deliveryAddress",
              o.${ident(o.cols.customerName)} AS "customerName",
              o.${ident(o.cols.customerPhone)} AS "customerPhone",
              o.${ident(o.cols.orderDetails)} AS notes,
              COALESCE((
                SELECT SUM(oi.${ident(oi.cols.totalPrice)})
                FROM ${ident(oi.table)} oi
                WHERE oi.${ident(oi.cols.orderId)} = o.${ident(o.cols.id)}
              ), 0)::float8 AS subtotal,
              COALESCE(o.${ident(o.cols.deliveryFee)}, 0)::float8 AS "deliveryFee",
              o.${ident(o.cols.status)} AS status,
              o.${ident(o.cols.assignedAt)} AS "assignedAt",
              o.${ident(o.cols.createdAt)} AS "createdAt"
       FROM ${ident(o.table)} o
       LEFT JOIN ${ident(s.table)} s ON s.${ident(s.cols.id)} = o.${ident(o.cols.shopId)}
       WHERE o.${ident(o.cols.driverUserId)} = $1
       ORDER BY o.${ident(o.cols.assignedAt)} DESC NULLS LAST`,
      [auth.userId]
    );
    res.json(result.rows);
  } catch (err) {
    next(err);
  }
});

driverRouter.patch("/orders/:orderId/status", async (req, res, next) => {
  const parsed = DriverOrderStatusSchema.safeParse(req.body);
  if (!parsed.success) {
    res.status(400).json({ error: "VALIDATION_ERROR", details: parsed.error.flatten() });
    return;
  }
  const orderId = req.params.orderId;
  if (!/^\d+$/.test(orderId)) {
    res.status(400).json({ error: "INVALID_ORDER_ID" });
    return;
  }
  const auth = req.auth!;
  if (!auth.userId) {
    res.status(403).json({ error: "MISSING_DRIVER_USER_ID" });
    return;
  }
  if (!(await ensureDriverActive(auth.sub))) {
    res.status(403).json({ error: "DRIVER_SUSPENDED", message: "حساب السائق موقوف مؤقتًا من الإدارة." });
    return;
  }
  const normalizedStatus = parsed.data.status.toLowerCase();
  const client = await getPool().connect();
  try {
    await client.query("BEGIN");
    const o = SCHEMA.deliveryOrders;
    const updated = await client.query(
      `UPDATE ${ident(o.table)}
       SET ${ident(o.cols.status)} = $1
       WHERE ${ident(o.cols.id)} = $2::bigint AND ${ident(o.cols.driverUserId)} = $3
       RETURNING ${ident(o.cols.id)}::text AS id, ${ident(o.cols.status)} AS status`,
      [normalizedStatus, orderId, auth.userId]
    );
    if (updated.rowCount === 0) {
      await client.query("ROLLBACK");
      res.status(404).json({ error: "ORDER_NOT_ASSIGNED", message: "هذا الطلب غير مسند إليك." });
      return;
    }
    const h = SCHEMA.orderStatusHistory;
    await client.query(
      `INSERT INTO ${ident(h.table)} (${ident(h.cols.orderId)}, ${ident(h.cols.status)})
       VALUES ($1::bigint, $2)`,
      [orderId, normalizedStatus]
    );
    await client.query("COMMIT");
    res.json(updated.rows[0]);
  } catch (err) {
    await client.query("ROLLBACK");
    next(err);
  } finally {
    client.release();
  }
});
