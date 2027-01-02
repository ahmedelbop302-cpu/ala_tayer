package com.altayer.admin

import com.altayer.core.data.model.CompanySettings
import com.altayer.core.data.model.CustomerSummary
import com.altayer.core.data.model.DeliveryOrder
import com.altayer.core.data.model.Driver
import com.altayer.core.data.model.LoginRequest
import com.altayer.core.data.model.LoginResponse
import com.altayer.core.data.model.OrderAssignmentResponse
import com.altayer.core.data.model.Store
import com.squareup.moshi.JsonClass
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path

@JsonClass(generateAdapter = true)
data class PasswordResetRequest(val email: String)

@JsonClass(generateAdapter = true)
data class PasswordResetResponse(val message: String)

@JsonClass(generateAdapter = true)
data class AssignDriverRequest(val driverId: String)

@JsonClass(generateAdapter = true)
data class StoreApprovalRequest(val isApproved: Boolean)

@JsonClass(generateAdapter = true)
data class StoreApprovalResponse(
    val id: String,
    val isApproved: Boolean
)

@JsonClass(generateAdapter = true)
data class StoreCommissionRequest(val commissionPercent: Double)

@JsonClass(generateAdapter = true)
data class StoreCommissionResponse(
    val id: String,
    val commissionPercent: Double,
    val autoDeducted: Boolean = false
)

@JsonClass(generateAdapter = true)
data class AdminCreateStoreRequest(
    val name: String,
    val address: String,
    val phone: String,
    val description: String = "",
    val imageUrl: String? = null,
    val commissionPercent: Double = 0.0,
    val isApproved: Boolean = false
)

@JsonClass(generateAdapter = true)
data class AdminCreateStoreResponse(
    val id: String,
    val name: String,
    val isApproved: Boolean,
    val commissionPercent: Double
)

@JsonClass(generateAdapter = true)
data class AdminCreateDriverRequest(
    val userId: String,
    val fullName: String,
    val phone: String,
    val vehicleType: String = "دراجة نارية",
    val vehicleNumber: String = "",
    val isActive: Boolean = true
)

@JsonClass(generateAdapter = true)
data class AdminUpdateDriverRequest(
    val fullName: String? = null,
    val phone: String? = null,
    val vehicleType: String? = null,
    val vehicleNumber: String? = null,
    val isActive: Boolean? = null
)

/**
 * Admin-only Retrofit API contract.
 * Server enforces role = ADMIN on EVERY endpoint via JWT verification.
 */
interface AdminApi {
    @POST("api/auth/login")
    suspend fun login(@Body request: LoginRequest): LoginResponse

    @POST("api/auth/request-password-reset")
    suspend fun requestPasswordReset(
        @Body request: PasswordResetRequest
    ): PasswordResetResponse

    @GET("api/admin/orders")
    suspend fun getAllOrders(): List<DeliveryOrder>

    @POST("api/admin/orders/{orderId}/assign")
    suspend fun assignOrderToDriver(
        @Path("orderId") orderId: String,
        @Body request: AssignDriverRequest
    ): OrderAssignmentResponse

    @GET("api/admin/stores")
    suspend fun getAllStores(): List<Store>

    @POST("api/admin/stores")
    suspend fun addStore(@Body request: AdminCreateStoreRequest): AdminCreateStoreResponse

    @PATCH("api/admin/stores/{storeId}/approval")
    suspend fun setStoreApproval(
        @Path("storeId") storeId: String,
        @Body request: StoreApprovalRequest
    ): StoreApprovalResponse

    @PATCH("api/admin/stores/{storeId}/commission")
    suspend fun setStoreCommission(
        @Path("storeId") storeId: String,
        @Body request: StoreCommissionRequest
    ): StoreCommissionResponse

    @GET("api/admin/drivers")
    suspend fun getAllDrivers(): List<Driver>

    @POST("api/admin/drivers")
    suspend fun addDriver(@Body request: AdminCreateDriverRequest): Driver

    @PATCH("api/admin/drivers/{driverId}")
    suspend fun updateDriver(
        @Path("driverId") driverId: String,
        @Body request: AdminUpdateDriverRequest
    ): Driver

    @GET("api/admin/customers")
    suspend fun getAllCustomers(): List<CustomerSummary>

    @GET("api/admin/config")
    suspend fun getCompanySettings(): CompanySettings

    @PATCH("api/admin/config")
    suspend fun updateCompanySettings(@Body settings: CompanySettings): CompanySettings
}
