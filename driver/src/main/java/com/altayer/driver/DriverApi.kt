package com.altayer.driver

import com.altayer.core.data.model.DeliveryOrder
import com.altayer.core.data.model.LoginRequest
import com.altayer.core.data.model.LoginResponse
import com.altayer.core.data.model.OrderStatusUpdateResponse
import com.altayer.core.data.model.UpdateOrderStatusRequest
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path

/**
 * Driver-only Retrofit API contract.
 * This APK contains ZERO Customer, Shop, or Admin endpoints.
 * Server returns ONLY orders where driver_user_id matches JWT user_id.
 */
interface DriverApi {
    @POST("api/auth/login")
    suspend fun login(@Body request: LoginRequest): LoginResponse

    @GET("api/driver/orders")
    suspend fun getMyAssignedOrders(): List<DeliveryOrder>

    @PATCH("api/driver/orders/{orderId}/status")
    suspend fun updateOrderStatus(
        @Path("orderId") orderId: String,
        @Body request: UpdateOrderStatusRequest
    ): OrderStatusUpdateResponse
}
