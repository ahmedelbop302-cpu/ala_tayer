package com.altayer.shop

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.altayer.core.R as CoreR
import com.altayer.core.data.model.AuthSession
import com.altayer.core.data.model.DeliveryOrder
import com.altayer.core.data.model.LoginRequest
import com.altayer.core.data.model.OrderStatus
import com.altayer.core.data.model.Product
import com.altayer.core.data.model.Store
import com.altayer.core.data.model.UiMessage
import com.altayer.core.data.model.UpdateOrderStatusRequest
import com.altayer.core.data.remote.ApiClient
import com.altayer.core.data.repository.PreviewDataSource
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

class ShopViewModel : ViewModel() {

    val isPreviewMode: Boolean = !ApiClient.isBackendConfigured
    private val shopApi: ShopApi? = ApiClient.createService(ShopApi::class.java)

    private val _session = MutableStateFlow<AuthSession?>(null)
    val session: StateFlow<AuthSession?> = _session.asStateFlow()

    private val _stores = MutableStateFlow(
        if (isPreviewMode) PreviewDataSource.previewStores() else emptyList()
    )
    val stores: StateFlow<List<Store>> = _stores.asStateFlow()

    private val _products = MutableStateFlow(
        if (isPreviewMode) PreviewDataSource.previewProducts() else emptyList()
    )
    val products: StateFlow<List<Product>> = _products.asStateFlow()

    private val _orders = MutableStateFlow(
        if (isPreviewMode) PreviewDataSource.previewOrders() else emptyList()
    )
    val orders: StateFlow<List<DeliveryOrder>> = _orders.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _isSavingProduct = MutableStateFlow(false)
    val isSavingProduct: StateFlow<Boolean> = _isSavingProduct.asStateFlow()

    private val _updatingOrderId = MutableStateFlow<String?>(null)
    val updatingOrderId: StateFlow<String?> = _updatingOrderId.asStateFlow()

    private val _deletingProductId = MutableStateFlow<String?>(null)
    val deletingProductId: StateFlow<String?> = _deletingProductId.asStateFlow()

    private val _uiMessage = MutableStateFlow<UiMessage?>(null)
    val uiMessage: StateFlow<UiMessage?> = _uiMessage.asStateFlow()

    fun clearMessage() { _uiMessage.value = null }

    fun loginWithServer(email: String, password: String) {
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank() || !cleanEmail.contains("@") || password.isBlank()) {
            _uiMessage.value = UiMessage.Error("أدخل بريدًا إلكترونيًا صحيحًا وكلمة المرور.")
            return
        }
        val api = shopApi
        if (api == null) {
            _uiMessage.value = UiMessage.Info("لم يُربط API_BASE_URL بخادم Neon بعد. استخدم أزرار المعاينة أدناه.")
            return
        }
        viewModelScope.launch {
            _isLoading.value = true
            runCatching {
                val res = api.login(LoginRequest(email = cleanEmail, password = password, appRole = "SHOP"))
                val storeId = res.storeId ?: res.shopId
                require(!storeId.isNullOrBlank()) { "الحساب ليس حساب محل معتمد." }
                ApiClient.setSessionToken(res.accessToken)
                _session.value = AuthSession(
                    userId = res.userId,
                    displayName = res.displayName,
                    email = res.email ?: cleanEmail,
                    storeId = storeId,
                    accessToken = res.accessToken
                )
                fetchShopData(api)
            }.onFailure { throwable ->
                ApiClient.setSessionToken(null)
                _session.value = null
                _uiMessage.value = UiMessage.Error(
                    ApiClient.extractErrorMessage(
                        throwable,
                        "فشل تسجيل الدخول أو أن الحساب لا يملك صلاحية محل."
                    )
                )
            }
            _isLoading.value = false
        }
    }

    fun refreshData() {
        val api = shopApi ?: return
        if (_session.value == null || _session.value?.isPreviewSession == true) return
        viewModelScope.launch {
            _isRefreshing.value = true
            runCatching {
                fetchShopData(api)
            }.onFailure { throwable ->
                _uiMessage.value = UiMessage.Error(
                    ApiClient.extractErrorMessage(throwable, "تعذر تحديث بيانات المحل الآن.")
                )
            }
            _isRefreshing.value = false
        }
    }

    private suspend fun fetchShopData(api: ShopApi) = coroutineScope {
        val prodDeferred = async { api.getMyProducts() }
        val ordDeferred = async { api.getMyOrders() }
        _products.value = prodDeferred.await()
        _orders.value = ordDeferred.await()
    }

    fun enterPreview(storeId: String) {
        if (!isPreviewMode) return
        val store = _stores.value.find { it.id == storeId } ?: return
        _session.value = AuthSession("preview-${store.id}", store.name, storeId = store.id, isPreviewSession = true)
    }

    fun signOut() {
        ApiClient.setSessionToken(null)
        _session.value = null
        if (!isPreviewMode) {
            _products.value = emptyList()
            _orders.value = emptyList()
        }
    }

    fun toggleStoreOpen() {
        val storeId = _session.value?.storeId ?: return
        _stores.update { list -> list.map { if (it.id == storeId) it.copy(isOpen = !it.isOpen) else it } }
    }

    fun saveProduct(
        existingId: String?,
        name: String,
        description: String,
        priceText: String,
        isAvailable: Boolean,
        imageUrlInput: String?,
        localImageUri: String?,
        onSaved: () -> Unit
    ) {
        val storeId = _session.value?.storeId ?: return
        val cleanName = name.trim()
        val cleanPrice = normalizeDecimal(priceText).toDoubleOrNull()
        if (cleanName.length < 2) {
            _uiMessage.value = UiMessage.Error("أدخل اسم منتج لا يقل عن حرفين.")
            return
        }
        if (cleanPrice == null || cleanPrice <= 0.0 || cleanPrice > 100_000.0) {
            _uiMessage.value = UiMessage.Error("يرجى إدخال سعر صحيح أكبر من صفر.")
            return
        }
        val cleanImageUrl = imageUrlInput?.trim()?.takeIf { it.isNotBlank() }
        if (cleanImageUrl != null && !cleanImageUrl.startsWith("https://") && !cleanImageUrl.startsWith("http://")) {
            _uiMessage.value = UiMessage.Error("رابط الصورة يجب أن يبدأ بـ https:// أو http://.")
            return
        }

        val api = shopApi
        if (api != null && _session.value?.isPreviewSession != true) {
            viewModelScope.launch {
                _isSavingProduct.value = true
                val request = ProductUpsertRequest(
                    name = cleanName,
                    description = description.trim(),
                    price = cleanPrice,
                    imageUrl = cleanImageUrl,
                    isAvailable = isAvailable
                )
                runCatching {
                    if (existingId == null) {
                        api.createProduct(request)
                    } else {
                        api.updateProduct(existingId, request)
                    }
                }.onSuccess { saved ->
                    val merged = saved.copy(
                        description = saved.description.ifBlank { description.trim() },
                        imageUrl = saved.imageUrl ?: cleanImageUrl
                    )
                    _products.update { list ->
                        if (existingId == null) {
                            listOf(merged) + list
                        } else {
                            list.map { if (it.id == existingId) merged else it }
                        }
                    }
                    _uiMessage.value = UiMessage.Success(
                        if (existingId == null) "تمت إضافة المنتج وحفظه في Neon." else "تم تحديث المنتج بنجاح."
                    )
                    onSaved()
                }.onFailure { throwable ->
                    _uiMessage.value = UiMessage.Error(
                        ApiClient.extractErrorMessage(throwable, "تعذر حفظ المنتج على الخادم.")
                    )
                }
                _isSavingProduct.value = false
            }
            return
        }

        // Preview-only local state mutation
        val fallbackRes = _stores.value.find { it.id == storeId }?.resolvedBannerRes()
            ?: CoreR.drawable.img_store_restaurant_1798692515173
        if (existingId == null) {
            val product = Product(
                id = "prd-${UUID.randomUUID().toString().take(8)}",
                storeId = storeId,
                name = cleanName,
                description = description.trim(),
                price = cleanPrice,
                isAvailable = isAvailable,
                imageUrl = cleanImageUrl,
                localImageUri = localImageUri,
                localDrawableRes = fallbackRes
            )
            _products.update { listOf(product) + it }
            _uiMessage.value = UiMessage.Success("تمت إضافة المنتج (معاينة محلية).")
        } else {
            _products.update { list ->
                list.map {
                    if (it.id == existingId && it.storeId == storeId) {
                        it.copy(
                            name = cleanName,
                            description = description.trim(),
                            price = cleanPrice,
                            isAvailable = isAvailable,
                            imageUrl = cleanImageUrl ?: it.imageUrl,
                            localImageUri = localImageUri ?: it.localImageUri
                        )
                    } else it
                }
            }
            _uiMessage.value = UiMessage.Success("تم تحديث المنتج (معاينة محلية).")
        }
        onSaved()
    }

    fun deleteProduct(productId: String) {
        val storeId = _session.value?.storeId ?: return
        val api = shopApi
        if (api != null && _session.value?.isPreviewSession != true) {
            viewModelScope.launch {
                _deletingProductId.value = productId
                runCatching {
                    val response = api.deleteProduct(productId)
                    if (!response.isSuccessful && response.code() != 204) {
                        error("HTTP ${response.code()}")
                    }
                }.onSuccess {
                    _products.update { list -> list.filterNot { it.id == productId } }
                    _uiMessage.value = UiMessage.Info("تم حذف المنتج من الخادم.")
                }.onFailure { throwable ->
                    _uiMessage.value = UiMessage.Error(
                        ApiClient.extractErrorMessage(throwable, "تعذر حذف المنتج من الخادم.")
                    )
                }
                _deletingProductId.value = null
            }
            return
        }
        _products.update { list -> list.filterNot { it.id == productId && it.storeId == storeId } }
        _uiMessage.value = UiMessage.Info("تم حذف المنتج (معاينة محلية).")
    }

    fun updateOrderStatus(orderId: String, newStatus: OrderStatus) {
        val storeId = _session.value?.storeId ?: return
        val allowed = setOf(OrderStatus.PREPARING, OrderStatus.READY_FOR_PICKUP, OrderStatus.REJECTED)
        if (newStatus !in allowed) return

        val api = shopApi
        if (api != null && _session.value?.isPreviewSession != true) {
            if (_updatingOrderId.value != null) return
            viewModelScope.launch {
                _updatingOrderId.value = orderId
                runCatching {
                    api.updateOrderStatus(orderId, UpdateOrderStatusRequest(newStatus))
                }.onSuccess { updated ->
                    _orders.update { list ->
                        list.map { if (it.id == updated.id) it.copy(status = updated.status) else it }
                    }
                    _uiMessage.value = UiMessage.Success("تم تحديث حالة الطلب: ${updated.status.labelAr}")
                }.onFailure { throwable ->
                    _uiMessage.value = UiMessage.Error(
                        ApiClient.extractErrorMessage(throwable, "تعذر تحديث حالة الطلب على الخادم.")
                    )
                }
                _updatingOrderId.value = null
            }
            return
        }

        _orders.update { list ->
            list.map { if (it.id == orderId && it.storeId == storeId) it.copy(status = newStatus) else it }
        }
        _uiMessage.value = UiMessage.Success("تم تحديث حالة الطلب: ${newStatus.labelAr}")
    }

    private fun normalizeDecimal(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw.trim()) {
            when (ch) {
                in '٠'..'٩' -> sb.append(('0' + (ch - '٠')))
                in '۰'..'۹' -> sb.append(('0' + (ch - '۰')))
                '٫', ',' -> sb.append('.')
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }
}
