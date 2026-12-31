# التعديل الوحيد المعتمد لقاعدة Neon

تم اعتماد **Neon Auth** لإدارة المصادقة وكلمات المرور، لذلك لا حاجة لأي تعديل على `app_profiles` أو `shop_products` أو `app_settings` أو `shop_commissions`.

## الاستعلام الوحيد المعتمد (يُنفَّذ يدويًا في Neon SQL Editor)

> **ملاحظة:** لا يتوفر `DATABASE_URL` داخل بيئة التطوير الحالية، لذا لم يتم تنفيذ هذا الاستعلام من هنا تلقائيًا. نفّذه في Neon SQL Editor قبل تشغيل الخادم الحي:

```sql
ALTER TABLE public.delivery_orders
  ADD COLUMN IF NOT EXISTS assigned_by_admin_profile_id BIGINT REFERENCES public.app_profiles(id),
  ADD COLUMN IF NOT EXISTS assigned_by_admin_name TEXT;
```

يحافظ هذا الاستعلام على العمود الحالي `assigned_by_user_id` (`uuid`) دون حذف أو تعديل.

## ما تم استبعاده نهائيًا
- `app_profiles.password_hash` — غير مطلوب مع Neon Auth.
- `shop_products.item_type` — غير ضروري حاليًا (الجداول الحالية تدعم المنتجات والخدمات).
- فهرس إضافي لـ `app_settings.setting_key` — عليه قيد `UNIQUE` بالفعل.
- `shop_commissions.auto_deducted` — العمولات تُسجل فقط ولا تُخصم تلقائيًا.

## خطوات التحقق والتشغيل على الخادم

```bash
cd backend
npm install
npm run build
npm run inspect:schema   # يتحقق من الجداول الـ11 والعمودين المعتمدين
npm run test:live        # يختبر الاتصال الحي بـ Neon
npm start                # تشغيل الخادم
```
