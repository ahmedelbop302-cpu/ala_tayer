package com.altayer.core.data.repository

import com.altayer.core.R
import com.altayer.core.data.model.CompanySettings
import com.altayer.core.data.model.DeliveryOrder
import com.altayer.core.data.model.Driver
import com.altayer.core.data.model.OrderLineItem
import com.altayer.core.data.model.OrderStatus
import com.altayer.core.data.model.Product
import com.altayer.core.data.model.Store
import com.altayer.core.data.model.StoreCategory
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Local in-memory PREVIEW fixtures ONLY.
 * Used exclusively while BuildConfig.API_BASE_URL is unset so each standalone APK
 * can be visually inspected without creating any local database or modifying Neon.
 * NEVER treat these records as real production data.
 */
object PreviewDataSource {

    private val timeFormatter = SimpleDateFormat("hh:mm a - dd/MM", Locale("ar", "EG"))

    fun nowFormatted(): String = timeFormatter.format(Date())

    fun defaultCompanySettings(): CompanySettings = CompanySettings(
        companyName = "ع الطاير",
        address = "دراو – أسوان",
        phonePrimary = "01006380884",
        phoneSecondary = "01151180150",
        defaultDeliveryFee = 15.0
    )

    fun previewStores(): List<Store> = listOf(
        Store(
            id = "store-grill",
            name = "مشويات النيل",
            category = StoreCategory.RESTAURANT,
            address = "شارع المحطة – دراو",
            phone = "01012345671",
            description = "كفتة وطرب وفراخ مشوية على الفحم مع طحينة وعيش سخن.",
            deliveryTimeMinutes = "20-30 د",
            rating = 4.9,
            isApproved = true,
            isOpen = true,
            commissionPercent = 10.0,
            localBannerRes = R.drawable.img_store_restaurant_1798692515173
        ),
        Store(
            id = "store-market",
            name = "ماركت البركة",
            category = StoreCategory.GROCERY,
            address = "ميدان السوق – دراو",
            phone = "01122334455",
            description = "خضار وفواكه طازجة يوميًا ومنتجات بقالة وألبان.",
            deliveryTimeMinutes = "15-25 د",
            rating = 4.8,
            isApproved = true,
            isOpen = true,
            commissionPercent = 7.0,
            localBannerRes = R.drawable.img_store_grocery_1798692516300
        ),
        Store(
            id = "store-pharma",
            name = "صيدلية الشفاء",
            category = StoreCategory.PHARMACY,
            address = "طريق أسوان الزراعي – دراو",
            phone = "01233445566",
            description = "توصيل سريع للأدوية ومستلزمات العناية والفيتامينات.",
            deliveryTimeMinutes = "15-20 د",
            rating = 4.9,
            isApproved = true,
            isOpen = true,
            commissionPercent = 5.0,
            localBannerRes = R.drawable.img_store_pharmacy_1798692516048
        ),
        Store(
            id = "store-pending",
            name = "مخبز الصعيدي (بانتظار الموافقة)",
            category = StoreCategory.BAKERY,
            address = "حي غرب – دراو",
            phone = "01544556677",
            description = "فطير مشلتت ومخبوزات بلدي طازجة — مخفي عن العملاء حتى موافقة المدير.",
            deliveryTimeMinutes = "25-35 د",
            rating = 4.6,
            isApproved = false,
            isOpen = true,
            commissionPercent = 8.0,
            localBannerRes = R.drawable.img_store_restaurant_1798692515173
        )
    )

    fun previewProducts(): List<Product> = listOf(
        Product("p-1", "store-grill", "وجبة كفتة مشوية", "ربع كيلو كفتة بلدي + أرز بسمتي + طحينة + عيش.", 120.0, localDrawableRes = R.drawable.img_store_restaurant_1798692515173),
        Product("p-2", "store-grill", "نصف فرخة على الفحم", "تتبيلة خاصة مشوية على الفحم مع ثومية وسلطة.", 145.0, localDrawableRes = R.drawable.img_store_restaurant_1798692515173),
        Product("p-3", "store-grill", "ساندوتش كفتة طحينة", "عيش بلدي طازج مع بصل وبقدونس وطحينة.", 45.0, localDrawableRes = R.drawable.img_store_restaurant_1798692515173),
        Product("p-4", "store-market", "سلة خضار طازجة", "طماطم وخيار وفلفل وليمون طازج.", 95.0, localDrawableRes = R.drawable.img_store_grocery_1798692516300),
        Product("p-5", "store-market", "عبوة زيت زيتون بكر", "زجاجة 500 مل عصر أول ممتاز.", 160.0, localDrawableRes = R.drawable.img_store_grocery_1798692516300),
        Product("p-6", "store-market", "خبز بلدي طازج (5 أرغفة)", "مخبوز صباحًا ومغلف صحيًا.", 25.0, localDrawableRes = R.drawable.img_store_grocery_1798692516300),
        Product("p-7", "store-pharma", "فيتامين سي فوار", "لدعم المناعة اليومية — 20 قرص.", 65.0, localDrawableRes = R.drawable.img_store_pharmacy_1798692516048),
        Product("p-8", "store-pharma", "ترمومتر رقمي طبي", "قياس سريع ودقيق للحرارة.", 85.0, localDrawableRes = R.drawable.img_store_pharmacy_1798692516048),
        Product("p-9", "store-pending", "فطير مشلتت بلدي", "سمن بلدي طبيعي حجم وسط.", 110.0, localDrawableRes = R.drawable.img_store_restaurant_1798692515173)
    )

    fun previewDrivers(): List<Driver> = listOf(
        Driver("drv-1", "محمود حسن", "01099887766", "دراجة نارية – حمراء", isActive = true),
        Driver("drv-2", "إسلام عبده", "01188776655", "دراجة نارية – سوداء", isActive = true),
        Driver("drv-3", "كريم سيد", "01277665544", "توك توك سريع", isActive = false)
    )

    fun previewOrders(): List<DeliveryOrder> = listOf(
        DeliveryOrder(
            id = "ord-1001",
            trackingCode = "AT-4821",
            storeId = "store-grill",
            storeName = "مشويات النيل",
            storeAddress = "شارع المحطة – دراو",
            items = listOf(
                OrderLineItem("p-1", "وجبة كفتة مشوية", 120.0, 2),
                OrderLineItem("p-3", "ساندوتش كفتة طحينة", 45.0, 1)
            ),
            pickupAddress = "شارع المحطة – دراو",
            deliveryAddress = "بجوار مسجد النور – حي شرق – دراو",
            customerName = "مصطفى علي",
            customerPhone = "01055443322",
            notes = "بدون شطة من فضلك",
            subtotal = 285.0,
            deliveryFee = 15.0,
            status = OrderStatus.READY_FOR_PICKUP,
            createdAt = "06:15 م - 30/12",
            assignedDriverId = "drv-1",
            assignedDriverName = "محمود حسن",
            assignedByAdminName = "إدارة ع الطاير",
            assignedAt = "06:22 م - 30/12",
            storeCommissionPercent = 10.0,
            isCommissionAutoDeducted = false
        ),
        DeliveryOrder(
            id = "ord-1002",
            trackingCode = "AT-4825",
            storeId = "store-market",
            storeName = "ماركت البركة",
            storeAddress = "ميدان السوق – دراو",
            items = listOf(
                OrderLineItem("p-4", "سلة خضار طازجة", 95.0, 1),
                OrderLineItem("p-6", "خبز بلدي طازج (5 أرغفة)", 25.0, 2)
            ),
            pickupAddress = "ميدان السوق – دراو",
            deliveryAddress = "شارع المستشفى – بجوار صيدلية الأمل",
            customerName = null,
            customerPhone = "01144332211",
            notes = "",
            subtotal = 145.0,
            deliveryFee = 15.0,
            status = OrderStatus.PENDING_STORE,
            createdAt = "06:35 م - 30/12",
            storeCommissionPercent = 7.0,
            isCommissionAutoDeducted = false
        )
    )
}
