package com.altayer.core.data.remote

import com.altayer.core.BuildConfig
import com.altayer.core.data.model.OrderLineItem
import com.altayer.core.data.model.OrderStatus
import com.altayer.core.data.model.StoreCategory
import com.squareup.moshi.FromJson
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter
import com.squareup.moshi.Moshi
import com.squareup.moshi.ToJson
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import org.json.JSONObject
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Custom Moshi adapter bridging the lowercase snake_case status strings returned by
 * the Neon PostgreSQL Express API (e.g. "pending", "ready_for_pickup") and [OrderStatus].
 */
class OrderStatusJsonAdapter {
    @FromJson
    fun fromJson(raw: String?): OrderStatus {
        val normalized = raw?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return when (normalized) {
            "pending", "pending_store", "new" -> OrderStatus.PENDING_STORE
            "preparing", "accepted", "in_progress" -> OrderStatus.PREPARING
            "ready", "ready_for_pickup" -> OrderStatus.READY_FOR_PICKUP
            "out_for_delivery", "picked_up", "on_the_way", "assigned" -> OrderStatus.OUT_FOR_DELIVERY
            "delivered", "completed" -> OrderStatus.DELIVERED
            "rejected" -> OrderStatus.REJECTED
            "cancelled", "canceled" -> OrderStatus.CANCELLED
            else -> OrderStatus.PENDING_STORE
        }
    }

    @ToJson
    fun toJson(status: OrderStatus): String {
        return when (status) {
            OrderStatus.PENDING_STORE -> "pending"
            OrderStatus.PREPARING -> "preparing"
            OrderStatus.READY_FOR_PICKUP -> "ready_for_pickup"
            OrderStatus.OUT_FOR_DELIVERY -> "out_for_delivery"
            OrderStatus.DELIVERED -> "delivered"
            OrderStatus.REJECTED -> "rejected"
            OrderStatus.CANCELLED -> "cancelled"
        }
    }
}

/**
 * Custom Moshi adapter allowing flexible store category values from the backend
 * without crashing when an Arabic label or unknown value is returned.
 */
class StoreCategoryJsonAdapter {
    @FromJson
    fun fromJson(raw: String?): StoreCategory {
        val normalized = raw?.trim()?.uppercase(Locale.ROOT).orEmpty()
        return when (normalized) {
            "RESTAURANT", "RESTAURANTS", "FOOD", "مطاعم", "مطعم" -> StoreCategory.RESTAURANT
            "GROCERY", "SUPERMARKET", "MARKET", "بقالة", "سوبرماركت", "بقالة وسوبرماركت" -> StoreCategory.GROCERY
            "PHARMACY", "MEDICAL", "صيدلية", "صيدليات" -> StoreCategory.PHARMACY
            "BAKERY", "SWEETS", "مخابز", "حلويات", "مخابز وحلويات" -> StoreCategory.BAKERY
            "ERRANDS", "SPECIAL", "مشاوير خاصة", "مشاوير" -> StoreCategory.ERRANDS
            else -> StoreCategory.ALL
        }
    }

    @ToJson
    fun toJson(category: StoreCategory): String = category.name
}

/**
 * Reads order line items from either the backend (`name` field) or local/legacy (`productName` field).
 */
class OrderLineItemJsonAdapter : JsonAdapter<OrderLineItem>() {
    @FromJson
    override fun fromJson(reader: JsonReader): OrderLineItem {
        var productId = ""
        var productName = ""
        var fallbackName = ""
        var unitPrice = 0.0
        var quantity = 1

        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "productId" -> productId = reader.readStringOrEmpty()
                "productName" -> productName = reader.readStringOrEmpty()
                "name" -> fallbackName = reader.readStringOrEmpty()
                "unitPrice" -> unitPrice = reader.readDoubleOrZero()
                "quantity" -> quantity = reader.readIntOrOne()
                else -> reader.skipValue()
            }
        }
        reader.endObject()

        return OrderLineItem(
            productId = productId,
            productName = productName.ifBlank { fallbackName },
            unitPrice = unitPrice,
            quantity = quantity
        )
    }

    @ToJson
    override fun toJson(writer: JsonWriter, value: OrderLineItem?) {
        if (value == null) {
            writer.nullValue()
            return
        }
        writer.beginObject()
        writer.name("productId").value(value.productId)
        writer.name("productName").value(value.productName)
        writer.name("unitPrice").value(value.unitPrice)
        writer.name("quantity").value(value.quantity)
        writer.name("totalPrice").value(value.total)
        writer.endObject()
    }

    private fun JsonReader.readStringOrEmpty(): String =
        if (peek() == JsonReader.Token.NULL) {
            nextNull<Unit>()
            ""
        } else {
            nextString()
        }

    private fun JsonReader.readDoubleOrZero(): Double =
        if (peek() == JsonReader.Token.NULL) {
            nextNull<Unit>()
            0.0
        } else {
            nextDouble()
        }

    private fun JsonReader.readIntOrOne(): Int =
        if (peek() == JsonReader.Token.NULL) {
            nextNull<Unit>()
            1
        } else {
            nextInt()
        }
}

/**
 * Shared HTTP client for all 4 standalone AlTayer apps.
 * Only holds the public Backend API base URL via BuildConfig.API_BASE_URL —
 * NEVER any Neon database connection string, password, or private key.
 * Each standalone app instantiates ONLY its own role-scoped Retrofit API interface.
 */
object ApiClient {

    @Volatile
    private var currentBearerToken: String? = null

    @Volatile
    private var overrideBaseUrl: String? = null

    val effectiveBaseUrl: String
        get() = overrideBaseUrl?.takeIf { it.isNotBlank() } ?: BuildConfig.API_BASE_URL

    val isBackendConfigured: Boolean
        get() = effectiveBaseUrl.isNotBlank() &&
            (effectiveBaseUrl.startsWith("https://") ||
                effectiveBaseUrl.startsWith("http://"))

    fun configureBaseUrl(baseUrl: String?) {
        val trimmed = baseUrl?.trim().orEmpty()
        overrideBaseUrl = trimmed.takeIf { it.startsWith("https://") || it.startsWith("http://") }
    }

    fun setSessionToken(token: String?) {
        currentBearerToken = token
    }

    private val authInterceptor = Interceptor { chain ->
        val token = currentBearerToken
        val request = if (!token.isNullOrBlank()) {
            chain.request().newBuilder()
                .addHeader("Authorization", "Bearer $token")
                .addHeader("Accept", "application/json")
                .build()
        } else {
            chain.request().newBuilder()
                .addHeader("Accept", "application/json")
                .build()
        }
        chain.proceed(request)
    }

    internal val moshi: Moshi by lazy {
        Moshi.Builder()
            .add(OrderStatusJsonAdapter())
            .add(StoreCategoryJsonAdapter())
            .add(OrderLineItem::class.java, OrderLineItemJsonAdapter())
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val okHttpClient: OkHttpClient by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) {
                HttpLoggingInterceptor.Level.BASIC
            } else {
                HttpLoggingInterceptor.Level.NONE
            }
        }
        OkHttpClient.Builder()
            .addInterceptor(authInterceptor)
            .addInterceptor(logging)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .build()
    }

    fun <T> createService(serviceClass: Class<T>): T? {
        if (!isBackendConfigured) return null
        val rawBase = effectiveBaseUrl
        val normalizedBase = if (rawBase.endsWith("/")) rawBase else "$rawBase/"
        return Retrofit.Builder()
            .baseUrl(normalizedBase)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(serviceClass)
    }

    fun extractErrorMessage(throwable: Throwable, fallback: String): String {
        return when (throwable) {
            is HttpException -> {
                val rawBody = runCatching { throwable.response()?.errorBody()?.string() }.getOrNull()
                val parsedMessage = rawBody?.let { body ->
                    runCatching { JSONObject(body).optString("message").takeIf { it.isNotBlank() } }.getOrNull()
                }
                parsedMessage ?: when (throwable.code()) {
                    400 -> "يرجى مراجعة البيانات المدخلة والمحاولة مرة أخرى."
                    404 -> "المحل أو البيانات المطلوبة غير متاحة حاليًا."
                    429 -> "تم إرسال طلبات كثيرة خلال وقت قصير. يرجى الانتظار قليلًا."
                    in 500..599 -> "خادم ع الطاير غير متاح مؤقتًا. حاول بعد قليل."
                    else -> fallback
                }
            }
            is UnknownHostException -> "تعذر الوصول إلى الخادم. تحقق من اتصال الإنترنت."
            is SocketTimeoutException -> "انتهت مهلة الاتصال بالخادم. حاول مرة أخرى."
            is IOException -> "انقطع الاتصال بالإنترنت أثناء التواصل مع الخادم."
            else -> fallback
        }
    }
}
