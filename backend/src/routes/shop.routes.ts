import { Router } from "express";
import { getPool } from "../db/pool.js";
import { SCHEMA, ident } from "../db/schemaMap.js";
import { requireAuth, requireRole, requireShopScope } from "../auth/middleware.js";
import { ProductBodySchema, ShopOrderStatusSchema } from "../validation/schemas.js";

export const shopRouter = Router();

shopRouter.use(requireAuth, requireRole("SHOP"), requireShopScope);

shopRouter.get("/orders", async (req, res, next) => {
  try {
    const shopId = req.auth!.shopId!;
    const o = SCHEMA.deliveryOrders;
    const oi = SCHEMA.orderItems;
    const result = await getPool().query(
      `SELECT o.${ident(o.cols.id)}::text AS id,
              ('AT-' || o.${ident(o.cols.id)}::text) AS "trackingCode",
              o.${ident(o.cols.shopId)}::text AS "storeId",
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
              o.${ident(o.cols.createdAt)} AS "createdAt"
       FROM ${ident(o.table)} o
       WHERE o.${ident(o.cols.shopId)} = $1::bigint
       ORDER BY o.${ident(o.cols.createdAt)} DESC`,
      [shopId]
    );
    res.json(result.rows);
  } catch (err) {
    next(err);
  }
});

shopRouter.patch("/orders/:orderId/status", async (req, res, next) => {
  const parsed = ShopOrderStatusSchema.safeParse(req.body);
  if (!parsed.success) {
    res.status(400).json({ error: "VALIDATION_ERROR", details: parsed.error.flatten() });
    return;
  }
  const shopId = req.auth!.shopId!;
  const orderId = req.params.orderId;
  if (!/^\d+$/.test(orderId)) {
    res.status(400).json({ error: "INVALID_ORDER_ID" });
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
       WHERE ${ident(o.cols.id)} = $2::bigint AND ${ident(o.cols.shopId)} = $3::bigint
       RETURNING ${ident(o.cols.id)}::text AS id, ${ident(o.cols.status)} AS status`,
      [normalizedStatus, orderId, shopId]
    );
    if (updated.rowCount === 0) {
      await client.query("ROLLBACK");
      res.status(404).json({ error: "ORDER_NOT_FOUND", message: "الطلب غير موجود أو لا يتبع هذا المحل." });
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

shopRouter.get("/products", async (req, res, next) => {
  try {
    const shopId = req.auth!.shopId!;
    const p = SCHEMA.shopProducts;
    const result = await getPool().query(
      `SELECT ${ident(p.cols.id)}::text AS id,
              ${ident(p.cols.shopId)}::text AS "storeId",
              ${ident(p.cols.productName)} AS name,
              ${ident(p.cols.description)} AS description,
              ${ident(p.cols.price)}::float8 AS price,
              ${ident(p.cols.imageUrl)} AS "imageUrl",
              COALESCE(${ident(p.cols.isAvailable)}, true) AS "isAvailable"
       FROM ${ident(p.table)}
       WHERE ${ident(p.cols.shopId)} = $1::bigint
       ORDER BY ${ident(p.cols.createdAt)} DESC`,
      [shopId]
    );
    res.json(result.rows);
  } catch (err) {
    next(err);
  }
});

shopRouter.post("/products", async (req, res, next) => {
  try {
    const parsed = ProductBodySchema.safeParse(req.body);
    if (!parsed.success) {
      res.status(400).json({ error: "VALIDATION_ERROR", details: parsed.error.flatten() });
      return;
    }
    const shopId = req.auth!.shopId!;
    const d = parsed.data;
    const p = SCHEMA.shopProducts;
    const result = await getPool().query(
      `INSERT INTO ${ident(p.table)} (
        ${ident(p.cols.shopId)}, ${ident(p.cols.productName)}, ${ident(p.cols.description)},
        ${ident(p.cols.price)}, ${ident(p.cols.imageUrl)}, ${ident(p.cols.isAvailable)}
      ) VALUES ($1::bigint,$2,$3,$4,$5,$6)
      RETURNING ${ident(p.cols.id)}::text AS id,
                ${ident(p.cols.shopId)}::text AS "storeId",
                ${ident(p.cols.productName)} AS name,
                ${ident(p.cols.price)}::float8 AS price,
                ${ident(p.cols.isAvailable)} AS "isAvailable"`,
      [shopId, d.name, d.description || null, d.price, d.imageUrl ?? null, d.isAvailable]
    );
    res.status(201).json(result.rows[0]);
  } catch (err) {
    next(err);
  }
});

shopRouter.patch("/products/:productId", async (req, res, next) => {
  try {
    const parsed = ProductBodySchema.partial().safeParse(req.body);
    if (!parsed.success) {
      res.status(400).json({ error: "VALIDATION_ERROR", details: parsed.error.flatten() });
      return;
    }
    const productId = req.params.productId;
    if (!/^\d+$/.test(productId)) {
      res.status(400).json({ error: "INVALID_PRODUCT_ID" });
      return;
    }
    const shopId = req.auth!.shopId!;
    const p = SCHEMA.shopProducts;
    const d = parsed.data;

    const result = await getPool().query(
      `UPDATE ${ident(p.table)}
       SET ${ident(p.cols.productName)} = COALESCE($1, ${ident(p.cols.productName)}),
           ${ident(p.cols.description)} = COALESCE($2, ${ident(p.cols.description)}),
           ${ident(p.cols.price)} = COALESCE($3, ${ident(p.cols.price)}),
           ${ident(p.cols.imageUrl)} = COALESCE($4, ${ident(p.cols.imageUrl)}),
           ${ident(p.cols.isAvailable)} = COALESCE($5, ${ident(p.cols.isAvailable)})
       WHERE ${ident(p.cols.id)} = $6::bigint AND ${ident(p.cols.shopId)} = $7::bigint
       RETURNING ${ident(p.cols.id)}::text AS id,
                 ${ident(p.cols.shopId)}::text AS "storeId",
                 ${ident(p.cols.productName)} AS name,
                 ${ident(p.cols.price)}::float8 AS price,
                 ${ident(p.cols.isAvailable)} AS "isAvailable"`,
      [
        d.name ?? null,
        d.description ?? null,
        d.price ?? null,
        d.imageUrl ?? null,
        d.isAvailable ?? null,
        productId,
        shopId,
      ]
    );
    if (result.rowCount === 0) {
      res.status(404).json({ error: "PRODUCT_NOT_FOUND", message: "المنتج غير موجود أو لا يتبع هذا المحل." });
      return;
    }
    res.json(result.rows[0]);
  } catch (err) {
    next(err);
  }
});

shopRouter.delete("/products/:productId", async (req, res, next) => {
  try {
    const productId = req.params.productId;
    if (!/^\d+$/.test(productId)) {
      res.status(400).json({ error: "INVALID_PRODUCT_ID" });
      return;
    }
    const shopId = req.auth!.shopId!;
    const p = SCHEMA.shopProducts;
    const result = await getPool().query(
      `DELETE FROM ${ident(p.table)}
       WHERE ${ident(p.cols.id)} = $1::bigint AND ${ident(p.cols.shopId)} = $2::bigint`,
      [productId, shopId]
    );
    if (result.rowCount === 0) {
      res.status(404).json({ error: "PRODUCT_NOT_FOUND", message: "المنتج غير موجود أو لا يتبع هذا المحل." });
      return;
    }
    res.status(204).send();
  } catch (err) {
    next(err);
  }
});
