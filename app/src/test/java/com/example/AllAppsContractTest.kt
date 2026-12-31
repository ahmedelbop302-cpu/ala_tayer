package com.example

import com.altayer.core.data.model.CompanySettings
import com.altayer.core.data.model.CustomerSummary
import com.altayer.core.data.model.DeliveryOrder
import com.altayer.core.data.model.Driver
import com.altayer.core.data.model.LoginRequest
import com.altayer.core.data.model.LoginResponse
import com.altayer.core.data.model.OrderAssignmentResponse
import com.altayer.core.data.model.OrderLineItem
import com.altayer.core.data.model.OrderStatus
import com.altayer.core.data.model.OrderStatusUpdateResponse
import com.altayer.core.data.model.Store
import com.altayer.core.data.remote.OrderLineItemJsonAdapter
import com.altayer.core.data.remote.OrderStatusJsonAdapter
import com.altayer.core.data.remote.StoreCategoryJsonAdapter
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AllAppsContractTest {

    private val moshi: Moshi = Moshi.Builder()
        .add(OrderStatusJsonAdapter())
        .add(StoreCategoryJsonAdapter())
        .add(OrderLineItem::class.java, OrderLineItemJsonAdapter())
        .addLast(KotlinJsonAdapterFactory())
        .build()

    @Test
    fun `login request serializes email and appRole matching backend schema`() {
        val req = LoginRequest(email = "shop@altayer.local", password = "secret", appRole = "SHOP")
        val json = moshi.adapter(LoginRequest::class.java).toJson(req)
        assertTrue(json.contains("\"email\":\"shop@altayer.local\""))
        assertTrue(json.contains("\"appRole\":\"SHOP\""))
        assertFalse(json.contains("identifier"))
    }

    @Test
    fun `login response handles both shopId and storeId`() {
        val json = """
            {
              "accessToken": "jwt-token-xyz",
              "userId": "user-1",
              "profileId": "10",
              "email": "shop@altayer.local",
              "role": "SHOP",
              "displayName": "مشويات النيل",
              "shopId": "5",
              "storeId": "5",
              "driverId": null
            }
        """.trimIndent()
        val res = moshi.adapter(LoginResponse::class.java).fromJson(json)!!
        assertEquals("5", res.storeId)
        assertEquals("5", res.shopId)
        assertEquals("SHOP", res.role)
    }

    @Test
    fun `order status update response deserializes snake_case status`() {
        val shopResp = moshi.adapter(OrderStatusUpdateResponse::class.java)
            .fromJson("""{"id":"45","status":"ready_for_pickup"}""")!!
        assertEquals(OrderStatus.READY_FOR_PICKUP, shopResp.status)

        val driverResp = moshi.adapter(OrderStatusUpdateResponse::class.java)
            .fromJson("""{"id":"45","status":"out_for_delivery"}""")!!
        assertEquals(OrderStatus.OUT_FOR_DELIVERY, driverResp.status)

        val deliveredResp = moshi.adapter(OrderStatusUpdateResponse::class.java)
            .fromJson("""{"id":"45","status":"delivered"}""")!!
        assertEquals(OrderStatus.DELIVERED, deliveredResp.status)
    }

    @Test
    fun `driver deserializes live admin response without vehicleLabel`() {
        val json = """
            {
              "id": "3",
              "userId": "neon-drv-3",
              "fullName": "محمود حسن",
              "phone": "01099887766",
              "vehicleType": "دراجة نارية",
              "vehicleNumber": "أسوان 4521",
              "rating": 4.9,
              "isActive": true,
              "isAvailable": true
            }
        """.trimIndent()
        val driver = moshi.adapter(Driver::class.java).fromJson(json)!!
        assertEquals("neon-drv-3", driver.userId)
        assertEquals("دراجة نارية – أسوان 4521", driver.displayVehicleLabel)
    }

    @Test
    fun `admin assign response deserializes audit fields`() {
        val json = """
            {
              "id": "45",
              "assignedDriverUserId": "neon-drv-3",
              "assignedDriverName": "محمود حسن",
              "assignedAt": "2026-12-30T20:15:00.000Z",
              "assignedByAdminProfileId": "1",
              "assignedByAdminName": "إدارة ع الطاير"
            }
        """.trimIndent()
        val res = moshi.adapter(OrderAssignmentResponse::class.java).fromJson(json)!!
        assertEquals("محمود حسن", res.assignedDriverName)
        assertEquals("إدارة ع الطاير", res.assignedByAdminName)
    }

    @Test
    fun `admin orders response computes commission and detects assignment`() {
        val json = """
            {
              "id": "45",
              "trackingCode": "AT-45",
              "storeId": "12",
              "storeName": "مشويات النيل",
              "customerName": "أحمد",
              "customerPhone": "01011223344",
              "pickupAddress": "شارع المحطة",
              "deliveryAddress": "حي شرق",
              "subtotal": 200.0,
              "deliveryFee": 15.0,
              "status": "preparing",
              "assignedDriverUserId": "neon-drv-3",
              "assignedDriverName": "محمود حسن",
              "storeCommissionPercent": 10.0,
              "calculatedCommission": 20.0,
              "isCommissionAutoDeducted": false,
              "createdAt": "2026-12-30T20:00:00.000Z"
            }
        """.trimIndent()
        val order = moshi.adapter(DeliveryOrder::class.java).fromJson(json)!!
        assertTrue(order.isDriverAssigned)
        assertFalse(order.isCommissionAutoDeducted)
        assertEquals(20.0, order.resolvedCommissionAmount, 0.001)
    }

    @Test
    fun `admin store customer and company settings deserialize cleanly`() {
        val store = moshi.adapter(Store::class.java).fromJson(
            """{"id":"1","name":"ماركت البركة","address":"ميدان السوق","phone":"01012345678","description":"بقالة","isApproved":false,"isOpen":true,"commissionPercent":7.5}"""
        )!!
        assertFalse(store.isApproved)
        assertEquals(7.5, store.commissionPercent, 0.001)

        val customer = moshi.adapter(CustomerSummary::class.java).fromJson(
            """{"phone":"01011223344","name":"أحمد","lastAddress":"دراو","ordersCount":3,"totalSpent":450.0}"""
        )!!
        assertEquals(3, customer.ordersCount)

        val settings = moshi.adapter(CompanySettings::class.java).fromJson(
            """{"companyName":"ع الطاير","address":"دراو – أسوان","phonePrimary":"01006380884","phoneSecondary":"01151180150","defaultDeliveryFee":15}"""
        )!!
        assertEquals(15.0, settings.defaultDeliveryFee, 0.001)
    }
}
