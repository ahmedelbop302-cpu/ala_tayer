import { Router } from "express";
import { getPool } from "../db/pool.js";
import { COMPANY_SETTINGS_KEY, SCHEMA, ident } from "../db/schemaMap.js";
import { requireAuth, requireRole } from "../auth/middleware.js";
import {
  AdminCreateDriverSchema,
  AdminCreateStoreSchema,
  AdminUpdateDriverSchema,
  AssignDriverSchema,
  CompanySettingsSchema,
  StoreApprovalSchema,
  StoreCommissionSchema,
} from "../validation/schemas.js";

export const adminRouter = Router();

adminRouter.use(requireAuth, requireRole("ADMIN"));

adminRouter.get("/orders", async (_req, res, next) => {
  try {
    const o = SCHEMA.deliveryOrders;
    const s = SCHEMA.shops;
    const oi = SCHEMA.orderItems;
    const sc = SCHEMA.shopCommissions;
    const result = await getPool().query(
      `SELECT o.${ident(o.cols.id)}::text AS id,
              ('AT-' || o.${ident(o.cols.id)}::text) AS "trackingCode",
              o.${ident(o.cols.shopId)}::text AS "storeId",
              COALESCE(s.${ident(s.cols.shopName)}, '') AS "storeName",
              o.${ident(o.cols.customerName)} AS "customerName",
              o.${ident(o.cols.customerPhone)} AS "customerPhone",
              o.${ident(o.cols.pickupAddress)} AS "pickupAddress",
              o.${ident(o.cols.deliveryAddress)} AS "deliveryAddress",
              COALESCE((
                SELECT SUM(oi.${ident(oi.cols.totalPrice)})
                FROM ${ident(oi.table)} oi
                WHERE oi.${ident(oi.cols.orderId)} = o.${ident(o.cols.id)}
              ), 0)::float8 AS subtotal,
              COALESCE(o.${ident(o.cols.deliveryFee)}, 0)::float8 AS "deliveryFee",
              o.${ident(o.cols.status)} AS status,
              o.${ident(o.cols.driverUserId)} AS "assignedDriverUserId",
              o.${ident(o.cols.driverName)} AS "assignedDriverName",
              o.${ident(o.cols.driverPhone)} AS "assignedDriverPhone",
              o.${ident(o.cols.assignedAt)} AS "assignedAt",
              o.${ident(o.cols.assignedByAdminProfileId)}::text AS "assignedByAdminProfileId",
              o.${ident(o.cols.assignedByAdminName)} AS "assignedByAdminName",
              COALESCE(sc.${ident(sc.cols.commissionPercent)}, s.${ident(s.cols.commissionPercent)}, 0)::float8 AS "storeCommissionPercent",
              COALESCE(sc.${ident(sc.cols.commissionAmount)}, 0)::float8 AS "calculatedCommission",
              false AS "isCommissionAutoDeducted",
              o.${ident(o.cols.createdAt)} AS "createdAt"
       FROM ${ident(o.table)} o
       LEFT JOIN ${ident(s.table)} s ON s.${ident(s.cols.id)} = o.${ident(o.cols.shopId)}
       LEFT JOIN ${ident(sc.table)} sc ON sc.${ident(sc.cols.orderId)} = o.${ident(o.cols.id)}
       ORDER BY o.${ident(o.cols.createdAt)} DESC`
    );
    res.json(result.rows);
  } catch (err) {
    next(err);
  }
});

// EXCLUSIVELY Admin assigns a driver — records driver_user_id/name/phone and assigned_at inside a transaction
adminRouter.post("/orders/:orderId/assign", async (req, res, next) => {
  const parsed = AssignDriverSchema.safeParse(req.body);
  if (!parsed.success) {
    res.status(400).json({ error: "VALIDATION_ERROR", details: parsed.error.flatten() });
    return;
  }
  const orderId = req.params.orderId;
  if (!/^\d+$/.test(orderId)) {
    res.status(400).json({ error: "INVALID_ORDER_ID" });
    return;
  }
  const admin = req.auth!;
  const client = await getPool().connect();
  try {
    await client.query("BEGIN");
    const d = SCHEMA.driverProfiles;
    const p = SCHEMA.appProfiles;
    const drvRes = await client.query(
      `SELECT d.${ident(d.cols.id)}::text AS id,
              p.${ident(p.cols.userId)} AS user_id,
              p.${ident(p.cols.fullName)} AS full_name,
              p.${ident(p.cols.phone)} AS phone,
              COALESCE(p.${ident(p.cols.isActive)}, true) AS is_active
       FROM ${ident(d.table)} d
       INNER JOIN ${ident(p.table)} p ON p.${ident(p.cols.id)} = d.${ident(d.cols.profileId)}
       WHERE d.${ident(d.cols.id)} = $1::bigint
       LIMIT 1`,
      [parsed.data.driverId]
    );
    const driver = drvRes.rows[0] as
      | { id: string; user_id: string; full_name: string; phone: string; is_active: boolean }
      | undefined;

    if (!driver || !driver.is_active) {
      await client.query("ROLLBACK");
      res.status(400).json({ error: "DRIVER_UNAVAILABLE", message: "السائق غير موجود أو موقوف." });
      return;
    }

    const o = SCHEMA.deliveryOrders;
    const updRes = await client.query(
      `UPDATE ${ident(o.table)}
       SET ${ident(o.cols.driverUserId)} = $1,
           ${ident(o.cols.driverName)} = $2,
           ${ident(o.cols.driverPhone)} = $3,
           ${ident(o.cols.assignedAt)} = NOW(),
           ${ident(o.cols.assignedByAdminProfileId)} = $4::bigint,
           ${ident(o.cols.assignedByAdminName)} = $5
       WHERE ${ident(o.cols.id)} = $6::bigint
       RETURNING ${ident(o.cols.id)}::text AS id,
                 ${ident(o.cols.driverUserId)} AS "assignedDriverUserId",
                 ${ident(o.cols.driverName)} AS "assignedDriverName",
                 ${ident(o.cols.assignedAt)} AS "assignedAt",
                 ${ident(o.cols.assignedByAdminProfileId)}::text AS "assignedByAdminProfileId",
                 ${ident(o.cols.assignedByAdminName)} AS "assignedByAdminName"`,
      [driver.user_id, driver.full_name, driver.phone, admin.sub, admin.displayName, orderId]
    );
    if (updRes.rowCount === 0) {
      await client.query("ROLLBACK");
      res.status(404).json({ error: "ORDER_NOT_FOUND", message: "الطلب غير موجود." });
      return;
    }

    const h = SCHEMA.orderStatusHistory;
    await client.query(
      `INSERT INTO ${ident(h.table)} (${ident(h.cols.orderId)}, ${ident(h.cols.status)})
       VALUES ($1::bigint, 'driver_assigned')`,
      [orderId]
    );

    await client.query("COMMIT");
    res.json(updRes.rows[0]);
  } catch (err) {
    await client.query("ROLLBACK");
    next(err);
  } finally {
    client.release();
  }
});

adminRouter.get("/stores", async (_req, res, next) => {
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
              COALESCE(${ident(s.cols.isActive)}, true) AS "isOpen",
              COALESCE(${ident(s.cols.commissionPercent)}, 0)::float8 AS "commissionPercent"
       FROM ${ident(s.table)}
       ORDER BY ${ident(s.cols.createdAt)} DESC`
    );
    res.json(result.rows);
  } catch (err) {
    next(err);
  }
});

adminRouter.post("/stores", async (req, res, next) => {
  try {
    const parsed = AdminCreateStoreSchema.safeParse(req.body);
    if (!parsed.success) {
      res.status(400).json({ error: "VALIDATION_ERROR", details: parsed.error.flatten() });
      return;
    }
    const d = parsed.data;
    const s = SCHEMA.shops;
    const result = await getPool().query(
      `INSERT INTO ${ident(s.table)} (
        ${ident(s.cols.shopName)}, ${ident(s.cols.address)}, ${ident(s.cols.phone)},
        ${ident(s.cols.description)}, ${ident(s.cols.imageUrl)}, ${ident(s.cols.commissionPercent)},
        ${ident(s.cols.isApproved)}, ${ident(s.cols.ownerProfileId)}
      ) VALUES ($1,$2,$3,$4,$5,$6,$7,$8::bigint)
      RETURNING ${ident(s.cols.id)}::text AS id,
                ${ident(s.cols.shopName)} AS name,
                ${ident(s.cols.isApproved)} AS "isApproved",
                ${ident(s.cols.commissionPercent)}::float8 AS "commissionPercent"`,
      [
        d.name,
        d.address,
        d.phone,
        d.description || null,
        d.imageUrl ?? null,
        d.commissionPercent,
        d.isApproved,
        d.ownerProfileId ?? null,
      ]
    );
    res.status(201).json(result.rows[0]);
  } catch (err) {
    next(err);
  }
});

adminRouter.patch("/stores/:storeId/approval", async (req, res, next) => {
  try {
    const parsed = StoreApprovalSchema.safeParse(req.body);
    if (!parsed.success || !/^\d+$/.test(req.params.storeId)) {
      res.status(400).json({ error: "VALIDATION_ERROR" });
      return;
    }
    const s = SCHEMA.shops;
    const result = await getPool().query(
      `UPDATE ${ident(s.table)}
       SET ${ident(s.cols.isApproved)} = $1
       WHERE ${ident(s.cols.id)} = $2::bigint
       RETURNING ${ident(s.cols.id)}::text AS id, ${ident(s.cols.isApproved)} AS "isApproved"`,
      [parsed.data.isApproved, req.params.storeId]
    );
    if (result.rowCount === 0) {
      res.status(404).json({ error: "SHOP_NOT_FOUND" });
      return;
    }
    res.json(result.rows[0]);
  } catch (err) {
    next(err);
  }
});

adminRouter.patch("/stores/:storeId/commission", async (req, res, next) => {
  try {
    const parsed = StoreCommissionSchema.safeParse(req.body);
    if (!parsed.success || !/^\d+$/.test(req.params.storeId)) {
      res.status(400).json({ error: "VALIDATION_ERROR" });
      return;
    }
    const s = SCHEMA.shops;
    const result = await getPool().query(
      `UPDATE ${ident(s.table)}
       SET ${ident(s.cols.commissionPercent)} = $1
       WHERE ${ident(s.cols.id)} = $2::bigint
       RETURNING ${ident(s.cols.id)}::text AS id, ${ident(s.cols.commissionPercent)}::float8 AS "commissionPercent"`,
      [parsed.data.commissionPercent, req.params.storeId]
    );
    if (result.rowCount === 0) {
      res.status(404).json({ error: "SHOP_NOT_FOUND" });
      return;
    }
    res.json({ ...result.rows[0], autoDeducted: false });
  } catch (err) {
    next(err);
  }
});

adminRouter.get("/drivers", async (_req, res, next) => {
  try {
    const d = SCHEMA.driverProfiles;
    const p = SCHEMA.appProfiles;
    const result = await getPool().query(
      `SELECT d.${ident(d.cols.id)}::text AS id,
              p.${ident(p.cols.userId)} AS "userId",
              p.${ident(p.cols.fullName)} AS "fullName",
              p.${ident(p.cols.phone)} AS phone,
              COALESCE(d.${ident(d.cols.vehicleType)}, '') AS "vehicleType",
              COALESCE(d.${ident(d.cols.vehicleNumber)}, '') AS "vehicleNumber",
              COALESCE(d.${ident(d.cols.rating)}, 5)::float8 AS rating,
              COALESCE(p.${ident(p.cols.isActive)}, true) AS "isActive",
              COALESCE(d.${ident(d.cols.isAvailable)}, true) AS "isAvailable"
       FROM ${ident(d.table)} d
       INNER JOIN ${ident(p.table)} p ON p.${ident(p.cols.id)} = d.${ident(d.cols.profileId)}`
    );
    res.json(result.rows);
  } catch (err) {
    next(err);
  }
});

adminRouter.post("/drivers", async (req, res, next) => {
  const parsed = AdminCreateDriverSchema.safeParse(req.body);
  if (!parsed.success) {
    res.status(400).json({ error: "VALIDATION_ERROR", details: parsed.error.flatten() });
    return;
  }
  const d = parsed.data;
  const client = await getPool().connect();
  try {
    await client.query("BEGIN");
    const p = SCHEMA.appProfiles;
    const profRes = await client.query(
      `INSERT INTO ${ident(p.table)} (
        ${ident(p.cols.userId)}, ${ident(p.cols.fullName)}, ${ident(p.cols.phone)},
        ${ident(p.cols.role)}, ${ident(p.cols.isActive)}
      ) VALUES ($1,$2,$3,'driver',$4)
      RETURNING ${ident(p.cols.id)}::text AS id`,
      [d.userId, d.fullName, d.phone, d.isActive]
    );
    const profileId = String(profRes.rows[0].id);

    const drv = SCHEMA.driverProfiles;
    const drvRes = await client.query(
      `INSERT INTO ${ident(drv.table)} (
        ${ident(drv.cols.profileId)}, ${ident(drv.cols.vehicleType)},
        ${ident(drv.cols.vehicleNumber)}, ${ident(drv.cols.isAvailable)}
      ) VALUES ($1::bigint,$2,$3,$4)
      RETURNING ${ident(drv.cols.id)}::text AS id`,
      [profileId, d.vehicleType, d.vehicleNumber || null, d.isActive]
    );
    await client.query("COMMIT");
    res.status(201).json({
      id: drvRes.rows[0].id,
      userId: d.userId,
      fullName: d.fullName,
      phone: d.phone,
      vehicleType: d.vehicleType,
      vehicleNumber: d.vehicleNumber,
      isActive: d.isActive,
    });
  } catch (err) {
    await client.query("ROLLBACK");
    next(err);
  } finally {
    client.release();
  }
});

adminRouter.patch("/drivers/:driverId", async (req, res, next) => {
  const parsed = AdminUpdateDriverSchema.safeParse(req.body);
  if (!parsed.success || !/^\d+$/.test(req.params.driverId)) {
    res.status(400).json({ error: "VALIDATION_ERROR", details: parsed.success ? undefined : parsed.error.flatten() });
    return;
  }
  const driverId = req.params.driverId;
  const d = parsed.data;
  const client = await getPool().connect();
  try {
    await client.query("BEGIN");
    const drv = SCHEMA.driverProfiles;
    const p = SCHEMA.appProfiles;

    const existingRes = await client.query(
      `SELECT d.${ident(drv.cols.id)}::text AS id,
              d.${ident(drv.cols.profileId)}::text AS profile_id
       FROM ${ident(drv.table)} d
       WHERE d.${ident(drv.cols.id)} = $1::bigint
       LIMIT 1`,
      [driverId]
    );
    const existing = existingRes.rows[0] as { id: string; profile_id: string } | undefined;
    if (!existing) {
      await client.query("ROLLBACK");
      res.status(404).json({ error: "DRIVER_NOT_FOUND", message: "السائق غير موجود." });
      return;
    }

    await client.query(
      `UPDATE ${ident(p.table)}
       SET ${ident(p.cols.fullName)} = COALESCE($1, ${ident(p.cols.fullName)}),
           ${ident(p.cols.phone)} = COALESCE($2, ${ident(p.cols.phone)}),
           ${ident(p.cols.isActive)} = COALESCE($3, ${ident(p.cols.isActive)})
       WHERE ${ident(p.cols.id)} = $4::bigint`,
      [d.fullName ?? null, d.phone ?? null, d.isActive ?? null, existing.profile_id]
    );

    await client.query(
      `UPDATE ${ident(drv.table)}
       SET ${ident(drv.cols.vehicleType)} = COALESCE($1, ${ident(drv.cols.vehicleType)}),
           ${ident(drv.cols.vehicleNumber)} = COALESCE($2, ${ident(drv.cols.vehicleNumber)}),
           ${ident(drv.cols.isAvailable)} = COALESCE($3, ${ident(drv.cols.isAvailable)})
       WHERE ${ident(drv.cols.id)} = $4::bigint`,
      [d.vehicleType ?? null, d.vehicleNumber ?? null, d.isActive ?? null, driverId]
    );

    const updatedRes = await client.query(
      `SELECT d.${ident(drv.cols.id)}::text AS id,
              p.${ident(p.cols.userId)} AS "userId",
              p.${ident(p.cols.fullName)} AS "fullName",
              p.${ident(p.cols.phone)} AS phone,
              COALESCE(d.${ident(drv.cols.vehicleType)}, '') AS "vehicleType",
              COALESCE(d.${ident(drv.cols.vehicleNumber)}, '') AS "vehicleNumber",
              COALESCE(d.${ident(drv.cols.rating)}, 5)::float8 AS rating,
              COALESCE(p.${ident(p.cols.isActive)}, true) AS "isActive",
              COALESCE(d.${ident(drv.cols.isAvailable)}, true) AS "isAvailable"
       FROM ${ident(drv.table)} d
       INNER JOIN ${ident(p.table)} p ON p.${ident(p.cols.id)} = d.${ident(drv.cols.profileId)}
       WHERE d.${ident(drv.cols.id)} = $1::bigint
       LIMIT 1`,
      [driverId]
    );

    await client.query("COMMIT");
    res.json(updatedRes.rows[0]);
  } catch (err) {
    await client.query("ROLLBACK");
    next(err);
  } finally {
    client.release();
  }
});

adminRouter.get("/customers", async (_req, res, next) => {
  try {
    const o = SCHEMA.deliveryOrders;
    const oi = SCHEMA.orderItems;
    const result = await getPool().query(
      `SELECT o.${ident(o.cols.customerPhone)} AS phone,
              COALESCE(MAX(NULLIF(o.${ident(o.cols.customerName)}, '')), 'عميل') AS name,
              MAX(o.${ident(o.cols.deliveryAddress)}) AS "lastAddress",
              COUNT(DISTINCT o.${ident(o.cols.id)})::int AS "ordersCount",
              (COALESCE(SUM(items_sum.subtotal), 0) + COALESCE(SUM(o.${ident(o.cols.deliveryFee)}), 0))::float8 AS "totalSpent"
       FROM ${ident(o.table)} o
       LEFT JOIN (
         SELECT ${ident(oi.cols.orderId)} AS order_id, SUM(${ident(oi.cols.totalPrice)}) AS subtotal
         FROM ${ident(oi.table)}
         GROUP BY ${ident(oi.cols.orderId)}
       ) items_sum ON items_sum.order_id = o.${ident(o.cols.id)}
       GROUP BY o.${ident(o.cols.customerPhone)}
       ORDER BY "ordersCount" DESC`
    );
    res.json(result.rows);
  } catch (err) {
    next(err);
  }
});

adminRouter.get("/config", async (_req, res, next) => {
  try {
    const c = SCHEMA.appSettings;
    const result = await getPool().query<{ setting_value: Record<string, unknown> }>(
      `SELECT ${ident(c.cols.settingValue)} AS setting_value
       FROM ${ident(c.table)}
       WHERE ${ident(c.cols.settingKey)} = $1
       LIMIT 1`,
      [COMPANY_SETTINGS_KEY]
    );
    const defaultSettings = {
      companyName: "ع الطاير",
      address: "دراو – أسوان",
      phonePrimary: "01006380884",
      phoneSecondary: "01151180150",
      defaultDeliveryFee: 15,
    };
    res.json({ ...defaultSettings, ...(result.rows[0]?.setting_value ?? {}) });
  } catch (err) {
    next(err);
  }
});

adminRouter.patch("/config", async (req, res, next) => {
  try {
    const parsed = CompanySettingsSchema.safeParse(req.body);
    if (!parsed.success) {
      res.status(400).json({ error: "VALIDATION_ERROR", details: parsed.error.flatten() });
      return;
    }
    const c = SCHEMA.appSettings;
    const payload = JSON.stringify(parsed.data);
    // `setting_key` already has a UNIQUE constraint in Neon — single atomic upsert
    await getPool().query(
      `INSERT INTO ${ident(c.table)} (
        ${ident(c.cols.settingKey)}, ${ident(c.cols.settingValue)}, ${ident(c.cols.updatedAt)}
      ) VALUES ($1, $2::jsonb, NOW())
      ON CONFLICT (${ident(c.cols.settingKey)})
      DO UPDATE SET
        ${ident(c.cols.settingValue)} = EXCLUDED.${ident(c.cols.settingValue)},
        ${ident(c.cols.updatedAt)} = NOW()`,
      [COMPANY_SETTINGS_KEY, payload]
    );
    res.json(parsed.data);
  } catch (err) {
    next(err);
  }
});
