package com.example.customer

import com.altayer.core.data.model.CompanySettings
import com.altayer.core.data.model.DeliveryOrder
import com.altayer.core.data.model.Product
import com.altayer.core.data.model.Store
import com.squareup.moshi.JsonClass
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

@JsonClass(generateAdapter = true)
data class ServiceCategoryDto(
    val id: String,
    val name: String
)

@JsonClass(generateAdapter = true)
data class CreateOrderRequest(
    val storeId: String,
    val pickupAddress: String,
    val deliveryAddress: String,
    val serviceType: String = "delivery",
    val customerName: String?,
    val customerPhone: String,
    val notes: String,
    val items: List<CreateOrderLine>
)

@JsonClass(generateAdapter = true)
data class CreateOrderLine(
    val productId: String,
    val quantity: Int
)

/**
 * Customer-only Retrofit API contract.
 * This APK contains ZERO Shop, Driver, or Admin endpoints.
 * The server returns ONLY approved and active stores from Neon PostgreSQL.
 */
interface CustomerApi {

    @GET("api/config")
    suspend fun getCompanySettings(): CompanySettings

    @GET("api/categories")
    suspend fun getCategories(): List<ServiceCategoryDto>

    @GET("api/stores")
    suspend fun getApprovedStores(): List<Store>

    @GET("api/stores/{storeId}/products")
    suspend fun getStoreProducts(@Path("storeId") storeId: String): List<Product>

    @POST("api/orders")
    suspend fun createOrder(@Body request: CreateOrderRequest): DeliveryOrder

    @GET("api/orders/track")
    suspend fun trackOrder(@Query("q") trackingCodeOrPhone: String): List<DeliveryOrder>
}
