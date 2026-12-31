/**
 * EXACT mapping to the confirmed Neon PostgreSQL schema (11 tables, 11 FKs)
 * PLUS the two owner-approved columns on `delivery_orders` for admin dispatch audit:
 *   - assigned_by_admin_profile_id BIGINT REFERENCES public.app_profiles(id)
 *   - assigned_by_admin_name TEXT
 *
 * Authentication is handled exclusively by Neon Auth (no `password_hash` column).
 * `app_settings.setting_key` already has a UNIQUE constraint.
 * `shop_commissions` records commissions for tracking only (no `auto_deducted` column).
 */

const SAFE_IDENT = /^[a-z_][a-z0-9_]*$/;

export function ident(name: string): string {
  if (!SAFE_IDENT.test(name)) {
    throw new Error(`Unsafe SQL identifier blocked: ${name}`);
  }
  return `"${name}"`;
}

export const SCHEMA = {
  appProfiles: {
    table: "app_profiles",
    cols: {
      id: "id",                 // bigint NOT NULL
      userId: "user_id",        // text NOT NULL (matches Neon Auth JWT `sub`)
      fullName: "full_name",    // text NOT NULL
      phone: "phone",           // text NOT NULL
      role: "role",             // text NOT NULL DEFAULT 'customer'
      isActive: "is_active",    // boolean DEFAULT true
      createdAt: "created_at",  // timestamptz DEFAULT now()
    },
  },
  appSettings: {
    table: "app_settings",
    cols: {
      id: "id",                       // bigint NOT NULL
      settingKey: "setting_key",      // text NOT NULL UNIQUE
      settingValue: "setting_value",  // jsonb NOT NULL
      updatedAt: "updated_at",        // timestamptz DEFAULT now()
    },
  },
  serviceCategories: {
    table: "service_categories",
    cols: {
      id: "id",               // bigint NOT NULL
      name: "name",           // text NOT NULL
      isActive: "is_active",  // boolean DEFAULT true
    },
  },
  shops: {
    table: "shops",
    cols: {
      id: "id",                               // bigint NOT NULL
      ownerProfileId: "owner_profile_id",     // bigint FK -> app_profiles.id
      shopName: "shop_name",                  // text NOT NULL
      phone: "phone",                         // text NOT NULL
      address: "address",                     // text NOT NULL
      description: "description",             // text
      imageUrl: "image_url",                  // text
      isActive: "is_active",                  // boolean DEFAULT true
      isApproved: "is_approved",              // boolean DEFAULT false
      commissionPercent: "commission_percent",// numeric DEFAULT 0
      createdAt: "created_at",                // timestamptz DEFAULT now()
    },
  },
  shopUsers: {
    table: "shop_users",
    cols: {
      id: "id",                   // bigint NOT NULL
      shopId: "shop_id",          // bigint NOT NULL FK -> shops.id
      profileId: "profile_id",    // bigint NOT NULL FK -> app_profiles.id
      role: "role",               // text DEFAULT 'owner'
      isActive: "is_active",      // boolean DEFAULT true
      createdAt: "created_at",    // timestamptz DEFAULT now()
    },
  },
  shopProducts: {
    table: "shop_products",
    cols: {
      id: "id",                     // bigint NOT NULL
      shopId: "shop_id",            // bigint NOT NULL FK -> shops.id
      productName: "product_name",  // text NOT NULL
      description: "description",   // text
      price: "price",               // numeric NOT NULL
      imageUrl: "image_url",        // text
      isAvailable: "is_available",  // boolean DEFAULT true
      createdAt: "created_at",      // timestamptz DEFAULT now()
    },
  },
  driverProfiles: {
    table: "driver_profiles",
    cols: {
      id: "id",                       // bigint NOT NULL
      profileId: "profile_id",        // bigint NOT NULL FK -> app_profiles.id
      vehicleType: "vehicle_type",    // text
      vehicleNumber: "vehicle_number",// text
      isAvailable: "is_available",    // boolean DEFAULT true
      rating: "rating",               // numeric DEFAULT 5.00
      createdAt: "created_at",        // timestamptz DEFAULT now()
    },
  },
  deliveryOrders: {
    table: "delivery_orders",
    cols: {
      id: "id",                                         // bigint NOT NULL
      customerName: "customer_name",                    // text
      customerPhone: "customer_phone",                  // text NOT NULL
      pickupAddress: "pickup_address",                  // text NOT NULL
      deliveryAddress: "delivery_address",              // text NOT NULL
      serviceType: "service_type",                      // text NOT NULL
      orderDetails: "order_details",                    // text
      deliveryFee: "delivery_fee",                      // numeric DEFAULT 0
      driverName: "driver_name",                        // text
      driverPhone: "driver_phone",                      // text
      status: "status",                                 // text DEFAULT 'pending'
      createdAt: "created_at",                          // timestamptz DEFAULT now()
      customerUserId: "customer_user_id",               // text
      driverUserId: "driver_user_id",                   // text (= app_profiles.user_id)
      assignedAt: "assigned_at",                        // timestamptz
      assignedByUserId: "assigned_by_user_id",          // uuid (legacy column preserved intact)
      assignedByAdminProfileId: "assigned_by_admin_profile_id", // bigint FK -> app_profiles.id (approved)
      assignedByAdminName: "assigned_by_admin_name",    // text (approved)
      shopId: "shop_id",                                // bigint FK -> shops.id
    },
  },
  orderItems: {
    table: "order_items",
    cols: {
      id: "id",                     // bigint NOT NULL
      orderId: "order_id",          // bigint NOT NULL FK -> delivery_orders.id
      productId: "product_id",      // bigint FK -> shop_products.id
      productName: "product_name",  // text NOT NULL
      quantity: "quantity",         // integer NOT NULL
      unitPrice: "unit_price",      // numeric NOT NULL
      totalPrice: "total_price",    // numeric NOT NULL
      createdAt: "created_at",      // timestamptz DEFAULT now()
    },
  },
  orderStatusHistory: {
    table: "order_status_history",
    cols: {
      id: "id",                 // bigint NOT NULL
      orderId: "order_id",      // bigint FK -> delivery_orders.id
      status: "status",         // text NOT NULL
      createdAt: "created_at",  // timestamptz DEFAULT now()
    },
  },
  shopCommissions: {
    table: "shop_commissions",
    cols: {
      id: "id",                               // bigint NOT NULL
      shopId: "shop_id",                      // bigint NOT NULL FK -> shops.id
      orderId: "order_id",                    // bigint NOT NULL FK -> delivery_orders.id
      orderTotal: "order_total",              // numeric NOT NULL
      commissionPercent: "commission_percent",// numeric NOT NULL
      commissionAmount: "commission_amount",  // numeric NOT NULL
      createdAt: "created_at",                // timestamptz DEFAULT now()
    },
  },
} as const;

export const COMPANY_SETTINGS_KEY = "company_info";

export interface SchemaCompatibilityReport {
  ok: boolean;
  missingTables: string[];
  missingColumns: Array<{ table: string; column: string }>;
}

/**
 * Pure comparator verifying live `information_schema.columns` rows against
 * confirmed Neon SCHEMA + the 2 approved audit columns on `delivery_orders`.
 */
export function evaluateSchemaCompatibility(
  liveColumns: Array<{ table_name: string; column_name: string }>
): SchemaCompatibilityReport {
  const byTable = new Map<string, Set<string>>();
  for (const row of liveColumns) {
    if (!byTable.has(row.table_name)) byTable.set(row.table_name, new Set());
    byTable.get(row.table_name)!.add(row.column_name);
  }

  const missingTables: string[] = [];
  const missingColumns: Array<{ table: string; column: string }> = [];

  for (const entry of Object.values(SCHEMA)) {
    const liveCols = byTable.get(entry.table);
    if (!liveCols) {
      missingTables.push(entry.table);
      continue;
    }
    for (const colName of Object.values(entry.cols)) {
      if (!liveCols.has(colName)) {
        missingColumns.push({ table: entry.table, column: colName });
      }
    }
  }

  return {
    ok: missingTables.length === 0 && missingColumns.length === 0,
    missingTables,
    missingColumns,
  };
}
