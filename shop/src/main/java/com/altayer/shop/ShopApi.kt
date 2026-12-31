package com.altayer.shop

import com.altayer.core.data.model.DeliveryOrder
import com.altayer.core.data.model.LoginRequest
import com.altayer.core.data.model.LoginResponse
import com.altayer.core.data.model.OrderStatusUpdateResponse
import com.altayer.core.data.model.Product
import com.altayer.core.data.model.UpdateOrderStatusRequest
import com.squareup.moshi.JsonClass
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path

@JsonClass(generateAdapter = true)
data class ProductUpsertRequest(
    val name: String,
    val description: String = "",
    val price: Double,
    val imageUrl: String? = null,
    val isAvailable: Boolean = true
)

/**
 * Shop-only Retrofit API contract.
 * This APK contains ZERO Customer, Driver, or Admin endpoints.
 * Server enforces strict store_id scoping derived from JWT claims.
 */
interface ShopApi {
    @POST("api/auth/login")
    suspend fun login(@Body request: LoginRequest): LoginResponse

    @GET("api/store/orders")
    suspend fun getMyOrders(): List<DeliveryOrder>

    @PATCH("api/store/orders/{orderId}/status")
    suspend fun updateOrderStatus(
        @Path("orderId") orderId: String,
        @Body request: UpdateOrderStatusRequest
    ): OrderStatusUpdateResponse

    @GET("api/store/products")
    suspend fun getMyProducts(): List<Product>

    @POST("api/store/products")
    suspend fun createProduct(@Body request: ProductUpsertRequest): Product

    @PATCH("api/store/products/{productId}")
    suspend fun updateProduct(
        @Path("productId") productId: String,
        @Body request: ProductUpsertRequest
    ): Product

    @DELETE("api/store/products/{productId}")
    suspend fun deleteProduct(@Path("productId") productId: String): Response<Unit>
}
