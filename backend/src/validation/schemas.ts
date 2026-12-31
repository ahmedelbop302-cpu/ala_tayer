import { z } from "zod";

export const LoginBodySchema = z.object({
  email: z.string().trim().email("البريد الإلكتروني غير صحيح").max(200),
  password: z.string().min(1, "كلمة المرور مطلوبة").max(200),
  appRole: z.enum(["ADMIN", "SHOP", "DRIVER"]),
});

export const CreateOrderBodySchema = z.object({
  storeId: z.coerce.string().regex(/^\d+$/, "معرّف المحل غير صحيح"),
  pickupAddress: z.string().trim().min(2).max(300),
  deliveryAddress: z.string().trim().min(4).max(300),
  serviceType: z.string().trim().min(1).max(80).optional().default("delivery"),
  customerName: z.string().trim().max(120).nullable().optional(),
  customerPhone: z.string().trim().regex(/^[0-9+]{10,15}$/, "رقم الهاتف غير صحيح"),
  notes: z.string().trim().max(500).optional().default(""),
  items: z
    .array(
      z.object({
        productId: z.coerce.string().regex(/^\d+$/, "معرّف المنتج غير صحيح"),
        quantity: z.number().int().min(1).max(100),
      })
    )
    .min(1, "يجب أن يحتوي الطلب على منتج أو خدمة واحدة على الأقل")
    .max(50),
});

export const ProductBodySchema = z.object({
  name: z.string().trim().min(2).max(140),
  description: z.string().trim().max(500).optional().default(""),
  price: z.number().positive().max(100_000),
  imageUrl: z.string().url().nullable().optional(),
  isAvailable: z.boolean().optional().default(true),
});

export const ShopOrderStatusSchema = z.object({
  status: z.enum(["preparing", "ready_for_pickup", "rejected", "PREPARING", "READY_FOR_PICKUP", "REJECTED"]),
});

export const DriverOrderStatusSchema = z.object({
  status: z.enum(["out_for_delivery", "delivered", "OUT_FOR_DELIVERY", "DELIVERED"]),
});

export const AssignDriverSchema = z.object({
  driverId: z.coerce.string().regex(/^\d+$/, "معرّف السائق غير صحيح"),
});

export const StoreApprovalSchema = z.object({
  isApproved: z.boolean(),
});

export const StoreCommissionSchema = z.object({
  commissionPercent: z.number().min(0).max(50),
});

export const CompanySettingsSchema = z.object({
  companyName: z.string().trim().min(2).max(100),
  address: z.string().trim().min(2).max(200),
  phonePrimary: z.string().trim().min(7).max(20),
  phoneSecondary: z.string().trim().max(20).optional().default(""),
  defaultDeliveryFee: z.number().min(0).max(1000),
});

export const AdminCreateDriverSchema = z.object({
  userId: z.string().trim().min(1, "معرّف مستخدم Neon Auth مطلوب").max(200),
  fullName: z.string().trim().min(2).max(120),
  phone: z.string().trim().regex(/^[0-9+]{10,15}$/),
  vehicleType: z.string().trim().min(2).max(80).optional().default("دراجة نارية"),
  vehicleNumber: z.string().trim().max(50).optional().default(""),
  isActive: z.boolean().optional().default(true),
});

export const AdminUpdateDriverSchema = z.object({
  fullName: z.string().trim().min(2).max(120).optional(),
  phone: z.string().trim().regex(/^[0-9+]{10,15}$/).optional(),
  vehicleType: z.string().trim().min(1).max(80).optional(),
  vehicleNumber: z.string().trim().max(50).optional(),
  isActive: z.boolean().optional(),
});

export const AdminCreateStoreSchema = z.object({
  name: z.string().trim().min(2).max(140),
  address: z.string().trim().min(3).max(250),
  phone: z.string().trim().regex(/^[0-9+]{10,15}$/),
  description: z.string().trim().max(500).optional().default(""),
  imageUrl: z.string().url().nullable().optional(),
  commissionPercent: z.number().min(0).max(50).optional().default(0),
  isApproved: z.boolean().optional().default(false),
  ownerProfileId: z.coerce.string().regex(/^\d+$/).optional(),
});
