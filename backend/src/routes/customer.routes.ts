import { Router } from "express";
import { getPool } from "../db/pool.js";
import { COMPANY_SETTINGS_KEY, SCHEMA, ident } from "../db/schemaMap.js";
import { CreateOrderBodySchema } from "../validation/schemas.js";

export const customerRouter = Router();

const DEFAULT_COMPANY_SETTINGS = {
  companyName: "ع الطاير",
  address: "دراو – أسوان",
  phonePrimary: "01006380884",
  phoneSecondary: "01151180150",
  defaultDeliveryFee: 15,
};

customerRouter.get("/config", async (_req, res, next) => {
  try {
    const c = SCHEMA.appSettings;
    const result = await getPool().query<{ setting_value: Record<string, unknown> }>(
      `SELECT ${ident(c.cols.settingValue)} AS setting_value
       FROM ${ident(c.table)}
       WHERE ${ident(c.cols.settingKey)} = $1
       LIMIT 1`,
      [COMPANY_SETTINGS_KEY]
    );
    const val = result.rows[0]?.setting_value;
    res.json({ ...DEFAULT_COMPANY_SETTINGS, ...(val ?? {}) });
  } catch (err) {
    next(err);
  }
});

customerRouter.get("/categories", async (_req, res, next) => {
  try {
    const cat = SCHEMA.serviceCategories;
    const result = await getPool().query(
      `SELECT ${ident(cat.cols.id)}::text AS id,
              ${ident(cat.cols.name)} AS name
       FROM ${ident(cat.table)}
       WHERE COALESCE(${ident(cat.cols.isActive)}, true) = true
       ORDER BY ${ident(cat.cols.name)} ASC`
    );
    res.json(result.rows);
  } catch (err) {
    next(err);
  }
});

// Customers see ONLY approved AND active shops
customerRouter.get("/stores", async (_req, res, next) => {
  try {
    const s = SCHEMA.shops;
    const result = await getPool().query(
      `SELECT ${ident(s.cols.id)}::text AS id,
              ${ident(s.cols.shopName)} AS name,
              ${ident(s.cols.address)} AS address,
              ${ident(s.cols.phone)} AS phone,
              ${ident(s.cols.description)} AS description,
              ${ident(s.cols.imageUrl)} AS "imageUrl",
              COALESCE(${ident(s.cols.isApproved)}, false) AS "isApproved",
              COALESCE(${ident(s.cols.isActive)}, true) AS "isOpen"
       FROM ${ident(s.table)}
       WHERE COALESCE(${ident(s.cols.isApproved)}, false) = true
         AND COALESCE(${ident(s.cols.isActive)}, true) = true
       ORDER BY ${ident(s.cols.createdAt)} DESC`
    );
    res.json(result.rows);
  } catch (err) {
    next(err);
  }
});

// Only returns products/services belonging to an approved shop
customerRouter.get("/stores/:shopId/products", async (req, res, next) => {
  try {
    const shopId = req.params.shopId;
    if (!/^\d+$/.test(shopId)) {
      res.status(400).json({ error: "INVALID_SHOP_ID" });
      return;
    }
    const s = SCHEMA.shops;
    const p = SCHEMA.shopProducts;
    const result = await getPool().query(
      `SELECT p.${ident(p.cols.id)}::text AS id,
              p.${ident(p.cols.shopId)}::text AS "storeId",
              p.${ident(p.cols.productName)} AS name,
              p.${ident(p.cols.description)} AS description,
              p.${ident(p.cols.price)}::float8 AS price,
              p.${ident(p.cols.imageUrl)} AS "imageUrl",
              COALESCE(p.${ident(p.cols.isAvailable)}, true) AS "isAvailable"
       FROM ${ident(p.table)} p
       INNER JOIN ${ident(s.table)} s ON s.${ident(s.cols.id)} = p.${ident(p.cols.shopId)}
       WHERE p.${ident(p.cols.shopId)} = $1::bigint
         AND COALESCE(s.${ident(s.cols.isApproved)}, false) = true
       ORDER BY p.${ident(p.cols.createdAt)} DESC`,
      [shopId]
    );
    res.json(result.rows);
  } catch (err) {
    next(err);
  }
});

// Guest order creation (NO account required; name optional; phone mandatory; totals computed server-side)
customerRouter.post("/orders", async (req, res, next) => {
  const parsed = CreateOrderBodySchema.safeParse(req.body);
  if (!parsed.success) {
    res.status(400).json({ error: "VALIDATION_ERROR", details: parsed.error.flatten() });
    return;
  }
  const data = parsed.data;
  const client = await getPool().connect();
  try {
    await client.query("BEGIN");

    const s = SCHEMA.shops;
    const shopRes = await client.query(
      `SELECT ${ident(s.cols.id)}::text AS id,
              ${ident(s.cols.shopName)} AS shop_name,
              ${ident(s.cols.address)} AS address,
              COALESCE(${ident(s.cols.commissionPercent)}, 0)::float8 AS commission_percent
       FROM ${ident(s.table)}
       WHERE ${ident(s.cols.id)} = $1::bigint
         AND COALESCE(${ident(s.cols.isApproved)}, false) = true
         AND COALESCE(${ident(s.cols.isActive)}, true) = true`,
      [data.storeId]
    );
    const shop = shopRes.rows[0] as
      | { id: string; shop_name: string; address: string; commission_percent: number }
      | undefined;

    if (!shop) {
      await client.query("ROLLBACK");
      res.status(404).json({ error: "SHOP_NOT_AVAILABLE", message: "المحل غير متاح أو لم تتم الموافقة عليه بعد." });
      return;
    }

    const p = SCHEMA.shopProducts;
    const productIds = data.items.map((i) => i.productId);
    const prodRes = await client.query(
      `SELECT ${ident(p.cols.id)}::text AS id,
              ${ident(p.cols.productName)} AS product_name,
              ${ident(p.cols.price)}::float8 AS price,
              COALESCE(${ident(p.cols.isAvailable)}, true) AS is_available
       FROM ${ident(p.table)}
       WHERE ${ident(p.cols.shopId)} = $1::bigint
         AND ${ident(p.cols.id)} = ANY($2::bigint[])`,
      [shop.id, productIds]
    );

    const productMap = new Map<string, { id: string; product_name: string; price: number; is_available: boolean }>();
    for (const row of prodRes.rows) {
      productMap.set(String(row.id), row);
    }

    let subtotal = 0;
    const resolvedItems: Array<{ productId: string; name: string; unitPrice: number; quantity: number; totalPrice: number }> = [];
    for (const item of data.items) {
      const prod = productMap.get(item.productId);
      if (!prod || !prod.is_available) {
        await client.query("ROLLBACK");
        res.status(400).json({ error: "PRODUCT_UNAVAILABLE", message: "أحد المنتجات المطلوبة غير متوفر." });
        return;
      }
      const lineTotal = prod.price * item.quantity;
      subtotal += lineTotal;
      resolvedItems.push({
        productId: prod.id,
        name: prod.product_name,
        unitPrice: prod.price,
        quantity: item.quantity,
        totalPrice: lineTotal,
      });
    }

    const cfg = SCHEMA.appSettings;
    const feeRes = await client.query<{ setting_value: { defaultDeliveryFee?: number } }>(
      `SELECT ${ident(cfg.cols.settingValue)} AS setting_value
       FROM ${ident(cfg.table)}
       WHERE ${ident(cfg.cols.settingKey)} = $1
       LIMIT 1`,
      [COMPANY_SETTINGS_KEY]
    );
    const deliveryFee = Number(feeRes.rows[0]?.setting_value?.defaultDeliveryFee ?? 15);

    const o = SCHEMA.deliveryOrders;
    const orderRes = await client.query(
      `INSERT INTO ${ident(o.table)} (
        ${ident(o.cols.shopId)}, ${ident(o.cols.customerName)},
        ${ident(o.cols.customerPhone)}, ${ident(o.cols.pickupAddress)},
        ${ident(o.cols.deliveryAddress)}, ${ident(o.cols.serviceType)},
        ${ident(o.cols.orderDetails)}, ${ident(o.cols.deliveryFee)},
        ${ident(o.cols.status)}
      ) VALUES ($1::bigint,$2,$3,$4,$5,$6,$7,$8,'pending')
      RETURNING ${ident(o.cols.id)}::text AS id, ${ident(o.cols.createdAt)} AS created_at`,
      [
        shop.id,
        data.customerName?.trim() || null,
        data.customerPhone,
        data.pickupAddress,
        data.deliveryAddress,
        data.serviceType,
        data.notes || null,
        deliveryFee,
      ]
    );
    const orderId = String(orderRes.rows[0].id);

    const oi = SCHEMA.orderItems;
    for (const line of resolvedItems) {
      await client.query(
        `INSERT INTO ${ident(oi.table)} (
          ${ident(oi.cols.orderId)}, ${ident(oi.cols.productId)},
          ${ident(oi.cols.productName)}, ${ident(oi.cols.quantity)},
          ${ident(oi.cols.unitPrice)}, ${ident(oi.cols.totalPrice)}
        ) VALUES ($1::bigint,$2::bigint,$3,$4,$5,$6)`,
        [orderId, line.productId, line.name, line.quantity, line.unitPrice, line.totalPrice]
      );
    }

    const h = SCHEMA.orderStatusHistory;
    await client.query(
      `INSERT INTO ${ident(h.table)} (${ident(h.cols.orderId)}, ${ident(h.cols.status)})
       VALUES ($1::bigint, 'pending')`,
      [orderId]
    );

    // Record commission for manual accounting ONLY — NEVER auto-deducted!
    const sc = SCHEMA.shopCommissions;
    const commissionAmount = subtotal * (shop.commission_percent / 100);
    await client.query(
      `INSERT INTO ${ident(sc.table)} (
        ${ident(sc.cols.shopId)}, ${ident(sc.cols.orderId)},
        ${ident(sc.cols.orderTotal)}, ${ident(sc.cols.commissionPercent)},
        ${ident(sc.cols.commissionAmount)}
      ) VALUES ($1::bigint,$2::bigint,$3,$4,$5)`,
      [shop.id, orderId, subtotal, shop.commission_percent, commissionAmount]
    );

    await client.query("COMMIT");

    res.status(201).json({
      id: orderId,
      trackingCode: `AT-${orderId}`,
      storeId: shop.id,
      storeName: shop.shop_name,
      storeAddress: shop.address,
      items: resolvedItems,
      pickupAddress: data.pickupAddress,
      deliveryAddress: data.deliveryAddress,
      customerName: data.customerName?.trim() || null,
      customerPhone: data.customerPhone,
      notes: data.notes,
      subtotal,
      deliveryFee,
      status: "pending",
      createdAt: String(orderRes.rows[0].created_at),
      storeCommissionPercent: shop.commission_percent,
      isCommissionAutoDeducted: false,
    });
  } catch (err) {
    await client.query("ROLLBACK");
    next(err);
  } finally {
    client.release();
  }
});

customerRouter.get("/orders/track", async (req, res, next) => {
  try {
    const raw = String(req.query.q ?? "").trim();
    if (raw.length < 1) {
      res.status(400).json({ error: "QUERY_REQUIRED", message: "أدخل كود الطلب أو رقم الهاتف." });
      return;
    }
    const numericId = raw.toUpperCase().startsWith("AT-") ? raw.slice(3) : raw;
    const isNumeric = /^\d+$/.test(numericId);

    const o = SCHEMA.deliveryOrders;
    const s = SCHEMA.shops;
    const oi = SCHEMA.orderItems;
    const result = await getPool().query(
      `SELECT o.${ident(o.cols.id)}::text AS id,
              ('AT-' || o.${ident(o.cols.id)}::text) AS "trackingCode",
              o.${ident(o.cols.shopId)}::text AS "storeId",
              COALESCE(s.${ident(s.cols.shopName)}, '') AS "storeName",
              o.${ident(o.cols.deliveryAddress)} AS "deliveryAddress",
              COALESCE((
                SELECT SUM(oi.${ident(oi.cols.totalPrice)})
                FROM ${ident(oi.table)} oi
                WHERE oi.${ident(oi.cols.orderId)} = o.${ident(o.cols.id)}
              ), 0)::float8 AS subtotal,
              COALESCE(o.${ident(o.cols.deliveryFee)}, 0)::float8 AS "deliveryFee",
              o.${ident(o.cols.status)} AS status,
              o.${ident(o.cols.driverName)} AS "assignedDriverName",
              o.${ident(o.cols.createdAt)} AS "createdAt"
       FROM ${ident(o.table)} o
       LEFT JOIN ${ident(s.table)} s ON s.${ident(s.cols.id)} = o.${ident(o.cols.shopId)}
       WHERE ($1::boolean AND o.${ident(o.cols.id)} = $2::bigint)
          OR o.${ident(o.cols.customerPhone)} = $3
       ORDER BY o.${ident(o.cols.createdAt)} DESC
       LIMIT 20`,
      [isNumeric, isNumeric ? numericId : "0", raw]
    );
    res.json(result.rows);
  } catch (err) {
    next(err);
  }
});
