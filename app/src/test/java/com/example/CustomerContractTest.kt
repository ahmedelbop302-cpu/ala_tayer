package com.example

import com.altayer.core.data.model.DeliveryOrder
import com.altayer.core.data.model.OrderLineItem
import com.altayer.core.data.model.OrderStatus
import com.altayer.core.data.model.Store
import com.altayer.core.data.model.StoreCategory
import com.altayer.core.data.remote.OrderLineItemJsonAdapter
import com.altayer.core.data.remote.OrderStatusJsonAdapter
import com.altayer.core.data.remote.StoreCategoryJsonAdapter
import com.example.customer.CustomerViewModel
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomerContractTest {

    private val moshi: Moshi = Moshi.Builder()
        .add(OrderStatusJsonAdapter())
        .add(StoreCategoryJsonAdapter())
        .add(OrderLineItem::class.java, OrderLineItemJsonAdapter())
        .addLast(KotlinJsonAdapterFactory())
        .build()

    @Test
    fun `store deserializes when backend omits category`() {
        val json = """
            {
              "id": "12",
              "name": "صيدلية الأمل",
              "address": "ميدان السوق – دراو",
              "phone": "01012345678",
              "description": "توصيل أدوية سريع",
              "imageUrl": null,
              "isApproved": true,
              "isOpen": true
            }
        """.trimIndent()
        val store = moshi.adapter(Store::class.java).fromJson(json)!!
        assertEquals("12", store.id)
        assertEquals(StoreCategory.PHARMACY, store.resolvedCategory())
        assertTrue(store.isApproved)
    }

    @Test
    fun `create order response deserializes lowercase status and name field`() {
        val json = """
            {
              "id": "45",
              "trackingCode": "AT-45",
              "storeId": "12",
              "storeName": "مشويات النيل",
              "storeAddress": "شارع المحطة",
              "items": [
                {
                  "productId": "7",
                  "name": "وجبة كفتة",
                  "unitPrice": 120.0,
                  "quantity": 2,
                  "totalPrice": 240.0
                }
              ],
              "pickupAddress": "شارع المحطة",
              "deliveryAddress": "حي شرق دراو",
              "customerName": null,
              "customerPhone": "01055443322",
              "notes": "بدون شطة",
              "subtotal": 240.0,
              "deliveryFee": 15.0,
              "status": "pending",
              "createdAt": "2026-12-30T20:00:00.000Z"
            }
        """.trimIndent()
        val order = moshi.adapter(DeliveryOrder::class.java).fromJson(json)!!
        assertEquals(OrderStatus.PENDING_STORE, order.status)
        assertEquals("وجبة كفتة", order.items.first().productName)
        assertEquals(255.0, order.grandTotal, 0.001)
    }

    @Test
    fun `track order partial response deserializes safely`() {
        val json = """
            {
              "id": "45",
              "trackingCode": "AT-45",
              "storeId": "12",
              "storeName": "مشويات النيل",
              "deliveryAddress": "حي شرق دراو",
              "subtotal": 240.0,
              "deliveryFee": 15.0,
              "status": "ready_for_pickup",
              "assignedDriverName": "محمود حسن",
              "createdAt": "2026-12-30T20:00:00.000Z"
            }
        """.trimIndent()
        val order = moshi.adapter(DeliveryOrder::class.java).fromJson(json)!!
        assertEquals(OrderStatus.READY_FOR_PICKUP, order.status)
        assertEquals("محمود حسن", order.assignedDriverName)
        assertEquals(255.0, order.grandTotal, 0.001)
    }

    @Test
    fun `phone sanitizer normalizes eastern arabic digits and formatting`() {
        val cleaned = CustomerViewModel.sanitizePhone("٠١٠-٠٦٣٨ ٠٨٨٤")
        assertEquals("01006380884", cleaned)
        assertTrue(CustomerViewModel.isValidEgyptianOrIntlPhone(cleaned))
        assertFalse(CustomerViewModel.isValidEgyptianOrIntlPhone("12345"))
    }
}
