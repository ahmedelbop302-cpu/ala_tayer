package com.altayer.core.data.model

import androidx.annotation.DrawableRes
import com.altayer.core.R
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class CompanySettings(
    val companyName: String = "ع الطاير",
    val address: String = "دراو – أسوان",
    val phonePrimary: String = "01006380884",
    val phoneSecondary: String = "01151180150",
    val defaultDeliveryFee: Double = 15.0
)

enum class StoreCategory(val labelAr: String) {
    ALL("الكل"),
    RESTAURANT("مطاعم"),
    GROCERY("بقالة وسوبرماركت"),
    PHARMACY("صيدلية"),
    BAKERY("مخابز وحلويات"),
    ERRANDS("مشاوير خاصة")
}

enum class OrderStatus(val labelAr: String, val stepIndex: Int) {
    PENDING_STORE("بانتظار قبول المحل", 0),
    PREPARING("قيد التجهيز", 1),
    READY_FOR_PICKUP("جاهز للاستلام", 2),
    OUT_FOR_DELIVERY("في الطريق إليك", 3),
    DELIVERED("تم التوصيل", 4),
    REJECTED("مرفوض من المحل", -1),
    CANCELLED("ملغي", -1)
}

@JsonClass(generateAdapter = true)
data class Store(
    val id: String,
    val name: String,
    val category: StoreCategory = StoreCategory.ALL,
    val address: String = "دراو – أسوان",
    val phone: String = "",
    val description: String = "",
    val deliveryTimeMinutes: String = "20-35 د",
    val rating: Double = 4.7,
    val isApproved: Boolean = false,
    val isOpen: Boolean = true,
    /** Set exclusively by Admin. Never auto-deducted from store payouts. */
    val commissionPercent: Double = 10.0,
    val imageUrl: String? = null,
    @Transient @DrawableRes val localBannerRes: Int = R.drawable.img_store_restaurant_1798692515173
) {
    /** Infers display category when the backend store table has no category column. */
    fun resolvedCategory(): StoreCategory {
        if (category != StoreCategory.ALL) return category
        val combined = "$name $description"
        return when {
            combined.contains("صيدلي") || combined.contains("دواء") || combined.contains("علاج") -> StoreCategory.PHARMACY
            combined.contains("ماركت") || combined.contains("بقالة") || combined.contains("سوبر") || combined.contains("خضار") -> StoreCategory.GROCERY
            combined.contains("مخبز") || combined.contains("فرن") || combined.contains("فطير") || combined.contains("حلو") -> StoreCategory.BAKERY
            combined.contains("مشوار") || combined.contains("خاصة") -> StoreCategory.ERRANDS
            else -> StoreCategory.RESTAURANT
        }
    }

    /** Chooses the best bundled fallback banner matching the store's category. */
    @DrawableRes
    fun resolvedBannerRes(): Int {
        if (localBannerRes != R.drawable.img_store_restaurant_1798692515173) return localBannerRes
        return when (resolvedCategory()) {
            StoreCategory.GROCERY -> R.drawable.img_store_grocery_1798692516300
            StoreCategory.PHARMACY -> R.drawable.img_store_pharmacy_1798692516048
            else -> localBannerRes
        }
    }
}

@JsonClass(generateAdapter = true)
data class Product(
    val id: String,
    val storeId: String,
    val name: String,
    val description: String = "",
    val price: Double,
    val isAvailable: Boolean = true,
    val imageUrl: String? = null,
    val localImageUri: String? = null,
    @Transient @DrawableRes val localDrawableRes: Int = R.drawable.img_store_restaurant_1798692515173
)

@JsonClass(generateAdapter = true)
data class CartItem(
    val product: Product,
    val quantity: Int
) {
    val lineTotal: Double get() = product.price * quantity
}

@JsonClass(generateAdapter = true)
data class Driver(
    val id: String,
    val fullName: String,
    val phone: String,
    val vehicleLabel: String = "",
    val isActive: Boolean = true,
    val activeOrdersCount: Int = 0,
    val userId: String? = null,
    val vehicleType: String = "",
    val vehicleNumber: String = "",
    val rating: Double = 5.0,
    val isAvailable: Boolean = true
) {
    val displayVehicleLabel: String
        get() = when {
            vehicleLabel.isNotBlank() -> vehicleLabel
            vehicleType.isNotBlank() && vehicleNumber.isNotBlank() -> "$vehicleType – $vehicleNumber"
            vehicleType.isNotBlank() -> vehicleType
            else -> "دراجة نارية"
        }
}

@JsonClass(generateAdapter = true)
data class CustomerSummary(
    val phone: String,
    val name: String,
    val lastAddress: String,
    val ordersCount: Int,
    val totalSpent: Double
)

@JsonClass(generateAdapter = true)
data class OrderLineItem(
    val productId: String,
    val productName: String,
    val unitPrice: Double,
    val quantity: Int
) {
    val total: Double get() = unitPrice * quantity
}

@JsonClass(generateAdapter = true)
data class DeliveryOrder(
    val id: String,
    val trackingCode: String,
    val storeId: String,
    val storeName: String = "",
    val storeAddress: String = "",
    val items: List<OrderLineItem> = emptyList(),
    val pickupAddress: String = "",
    val deliveryAddress: String = "",
    val customerName: String? = null,
    val customerPhone: String = "",
    val notes: String = "",
    val subtotal: Double = 0.0,
    val deliveryFee: Double = 0.0,
    val status: OrderStatus = OrderStatus.PENDING_STORE,
    val createdAt: String = "",
    val assignedDriverId: String? = null,
    val assignedDriverUserId: String? = null,
    val assignedDriverName: String? = null,
    val assignedDriverPhone: String? = null,
    /** Audit trail: exclusively set when Admin manually assigns a driver. */
    val assignedByAdminProfileId: String? = null,
    val assignedByAdminName: String? = null,
    val assignedAt: String? = null,
    /** Commission is tracked for manual settlement only — NEVER auto-deducted. */
    val storeCommissionPercent: Double = 0.0,
    val calculatedCommission: Double? = null,
    val isCommissionAutoDeducted: Boolean = false
) {
    val grandTotal: Double get() = subtotal + deliveryFee
    val resolvedCommissionAmount: Double
        get() = calculatedCommission ?: (subtotal * (storeCommissionPercent / 100.0))
    val isDriverAssigned: Boolean
        get() = !assignedDriverName.isNullOrBlank() ||
            !assignedDriverId.isNullOrBlank() ||
            !assignedDriverUserId.isNullOrBlank()
    val displayCustomerName: String
        get() = customerName?.takeIf { it.isNotBlank() } ?: "عميل"
}

@JsonClass(generateAdapter = true)
data class LoginRequest(
    val email: String,
    val password: String,
    val appRole: String
)

@JsonClass(generateAdapter = true)
data class LoginResponse(
    val accessToken: String,
    val userId: String,
    val profileId: String? = null,
    val email: String? = null,
    val role: String,
    val displayName: String,
    val shopId: String? = null,
    val storeId: String? = null,
    val driverId: String? = null
)

@JsonClass(generateAdapter = true)
data class UpdateOrderStatusRequest(
    val status: OrderStatus
)

@JsonClass(generateAdapter = true)
data class OrderStatusUpdateResponse(
    val id: String,
    val status: OrderStatus
)

@JsonClass(generateAdapter = true)
data class OrderAssignmentResponse(
    val id: String,
    val assignedDriverUserId: String? = null,
    val assignedDriverName: String? = null,
    val assignedAt: String? = null,
    val assignedByAdminProfileId: String? = null,
    val assignedByAdminName: String? = null
)

@JsonClass(generateAdapter = true)
data class AuthSession(
    val userId: String,
    val displayName: String,
    val email: String? = null,
    val storeId: String? = null,
    val driverId: String? = null,
    val accessToken: String? = null,
    val isPreviewSession: Boolean = false
)

sealed class UiMessage {
    data class Success(val text: String) : UiMessage()
    data class Error(val text: String) : UiMessage()
    data class Info(val text: String) : UiMessage()
}
