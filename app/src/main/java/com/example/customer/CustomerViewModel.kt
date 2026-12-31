package com.example.customer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.altayer.core.data.model.CartItem
import com.altayer.core.data.model.CompanySettings
import com.altayer.core.data.model.DeliveryOrder
import com.altayer.core.data.model.OrderLineItem
import com.altayer.core.data.model.OrderStatus
import com.altayer.core.data.model.Product
import com.altayer.core.data.model.Store
import com.altayer.core.data.model.StoreCategory
import com.altayer.core.data.model.UiMessage
import com.altayer.core.data.remote.ApiClient
import com.altayer.core.data.repository.PreviewDataSource
import com.example.BuildConfig
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

sealed class CustomerEvent {
    data class OrderPlaced(val order: DeliveryOrder) : CustomerEvent()
}

data class PendingCartSwitch(
    val newProduct: Product,
    val currentStoreName: String,
    val newStoreName: String
)

class CustomerViewModel : ViewModel() {

    init {
        if (BuildConfig.API_BASE_URL.isNotBlank()) {
            ApiClient.configureBaseUrl(BuildConfig.API_BASE_URL)
        }
    }

    val isPreviewMode: Boolean = !ApiClient.isBackendConfigured
    private val customerApi: CustomerApi? = ApiClient.createService(CustomerApi::class.java)

    private val _companySettings = MutableStateFlow(PreviewDataSource.defaultCompanySettings())
    val companySettings: StateFlow<CompanySettings> = _companySettings.asStateFlow()

    private val _stores = MutableStateFlow(
        if (isPreviewMode) PreviewDataSource.previewStores() else emptyList()
    )
    private val _products = MutableStateFlow(
        if (isPreviewMode) PreviewDataSource.previewProducts() else emptyList()
    )
    val allProducts: StateFlow<List<Product>> = _products.asStateFlow()

    private val _orders = MutableStateFlow(
        if (isPreviewMode) PreviewDataSource.previewOrders() else emptyList()
    )

    private val _isLoadingCatalog = MutableStateFlow(!isPreviewMode)
    val isLoadingCatalog: StateFlow<Boolean> = _isLoadingCatalog.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _catalogError = MutableStateFlow<String?>(null)
    val catalogError: StateFlow<String?> = _catalogError.asStateFlow()

    private val _loadingStoreProductsId = MutableStateFlow<String?>(null)
    val loadingStoreProductsId: StateFlow<String?> = _loadingStoreProductsId.asStateFlow()

    private val _isSubmittingOrder = MutableStateFlow(false)
    val isSubmittingOrder: StateFlow<Boolean> = _isSubmittingOrder.asStateFlow()

    private val _isTrackingLoading = MutableStateFlow(false)
    val isTrackingLoading: StateFlow<Boolean> = _isTrackingLoading.asStateFlow()

    private val _trackingError = MutableStateFlow<String?>(null)
    val trackingError: StateFlow<String?> = _trackingError.asStateFlow()

    private val _selectedCategory = MutableStateFlow(StoreCategory.ALL)
    val selectedCategory: StateFlow<StoreCategory> = _selectedCategory.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedStoreId = MutableStateFlow<String?>(null)

    private val _cartItems = MutableStateFlow<List<CartItem>>(emptyList())
    val cartItems: StateFlow<List<CartItem>> = _cartItems.asStateFlow()

    private val _pendingCartSwitch = MutableStateFlow<PendingCartSwitch?>(null)
    val pendingCartSwitch: StateFlow<PendingCartSwitch?> = _pendingCartSwitch.asStateFlow()

    private val _trackingQuery = MutableStateFlow("")
    val trackingQuery: StateFlow<String> = _trackingQuery.asStateFlow()

    private val _lastPlacedTrackingCode = MutableStateFlow<String?>(null)
    val lastPlacedTrackingCode: StateFlow<String?> = _lastPlacedTrackingCode.asStateFlow()

    private val _recentTrackingCodes = MutableStateFlow<List<String>>(emptyList())
    val recentTrackingCodes: StateFlow<List<String>> = _recentTrackingCodes.asStateFlow()

    private val _uiMessage = MutableStateFlow<UiMessage?>(null)
    val uiMessage: StateFlow<UiMessage?> = _uiMessage.asStateFlow()

    private val _events = MutableSharedFlow<CustomerEvent>()
    val events: SharedFlow<CustomerEvent> = _events.asSharedFlow()

    /** Customers ONLY see approved stores (isApproved == true). */
    val visibleStores: StateFlow<List<Store>> = combine(
        _stores,
        _products,
        _selectedCategory,
        _searchQuery
    ) { stores, products, category, query ->
        val q = query.trim()
        stores.filter { store ->
            if (!store.isApproved) return@filter false
            val resolvedCategory = store.resolvedCategory()
            val matchesCategory = category == StoreCategory.ALL || resolvedCategory == category
            if (!matchesCategory) return@filter false
            if (q.isEmpty()) return@filter true
            val storeMatches = store.name.contains(q, ignoreCase = true) ||
                store.description.contains(q, ignoreCase = true) ||
                store.address.contains(q, ignoreCase = true) ||
                resolvedCategory.labelAr.contains(q, ignoreCase = true)
            val hasMatchingProduct = products.any { product ->
                product.storeId == store.id &&
                    (product.name.contains(q, ignoreCase = true) ||
                        product.description.contains(q, ignoreCase = true))
            }
            storeMatches || hasMatchingProduct
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Products from approved stores filtered by active category and search query. */
    val visibleProducts: StateFlow<List<Product>> = combine(
        _stores,
        _products,
        _selectedCategory,
        _searchQuery
    ) { stores, products, category, query ->
        val approvedStoresById = stores.filter { it.isApproved }.associateBy { it.id }
        val q = query.trim()
        products.filter { product ->
            val store = approvedStoresById[product.storeId] ?: return@filter false
            val matchesCategory = category == StoreCategory.ALL || store.resolvedCategory() == category
            if (!matchesCategory) return@filter false
            if (q.isEmpty()) return@filter product.isAvailable
            product.name.contains(q, ignoreCase = true) ||
                product.description.contains(q, ignoreCase = true) ||
                store.name.contains(q, ignoreCase = true)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val selectedStore: StateFlow<Store?> = combine(_stores, _selectedStoreId) { stores, id ->
        stores.find { it.id == id && it.isApproved }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val cartStore: StateFlow<Store?> = combine(_stores, _cartItems) { stores, items ->
        val storeId = items.firstOrNull()?.product?.storeId ?: return@combine null
        stores.find { it.id == storeId }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val cartSubtotal: StateFlow<Double> = _cartItems
        .map { items -> items.sumOf { it.lineTotal } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    val cartCount: StateFlow<Int> = _cartItems
        .map { items -> items.sumOf { it.quantity } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val trackedOrders: StateFlow<List<DeliveryOrder>> = combine(_orders, _trackingQuery) { orders, query ->
        val q = normalizeDigits(query.trim())
        if (q.isEmpty()) {
            emptyList()
        } else {
            val normalizedCode = if (q.uppercase().startsWith("AT-")) q.uppercase() else "AT-$q"
            orders.filter {
                it.trackingCode.equals(q, ignoreCase = true) ||
                    it.trackingCode.equals(normalizedCode, ignoreCase = true) ||
                    it.id == q ||
                    normalizeDigits(it.customerPhone).contains(q)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        if (!isPreviewMode) {
            refreshFromServer(isManualRefresh = false)
        }
    }

    fun refreshFromServer(isManualRefresh: Boolean = true) {
        val api = customerApi ?: return
        viewModelScope.launch {
            if (isManualRefresh) _isRefreshing.value = true else _isLoadingCatalog.value = true
            _catalogError.value = null
            runCatching {
                val config = runCatching { api.getCompanySettings() }.getOrNull()
                if (config != null) _companySettings.value = config

                val remoteStores = api.getApprovedStores().filter { it.isApproved }
                _stores.value = remoteStores

                // Load products for approved stores in parallel so the main Daraw screen shows products immediately.
                val fetchedProducts = coroutineScope {
                    remoteStores.take(12).map { store ->
                        async {
                            runCatching {
                                api.getStoreProducts(store.id).map { product ->
                                    product.copy(localDrawableRes = store.resolvedBannerRes())
                                }
                            }.getOrDefault(emptyList())
                        }
                    }.awaitAll().flatten()
                }
                _products.value = fetchedProducts
            }.onFailure { throwable ->
                val message = ApiClient.extractErrorMessage(
                    throwable,
                    "تعذر الاتصال بخادم ع الطاير. تحقق من الإنترنت وحاول مرة أخرى."
                )
                _catalogError.value = message
                if (isManualRefresh) {
                    _uiMessage.value = UiMessage.Error(message)
                }
            }
            _isLoadingCatalog.value = false
            _isRefreshing.value = false
        }
    }

    fun selectCategory(category: StoreCategory) {
        _selectedCategory.value = category
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun openStore(storeId: String) {
        _selectedStoreId.value = storeId
        val api = customerApi ?: return
        viewModelScope.launch {
            _loadingStoreProductsId.value = storeId
            runCatching {
                val storeBanner = _stores.value.find { it.id == storeId }?.resolvedBannerRes()
                    ?: com.altayer.core.R.drawable.img_store_restaurant_1798692515173
                val remoteProducts = api.getStoreProducts(storeId).map {
                    it.copy(localDrawableRes = storeBanner)
                }
                _products.update { existing ->
                    existing.filterNot { it.storeId == storeId } + remoteProducts
                }
            }.onFailure { throwable ->
                _uiMessage.value = UiMessage.Error(
                    ApiClient.extractErrorMessage(throwable, "تعذر تحميل منتجات هذا المحل حاليًا.")
                )
            }
            if (_loadingStoreProductsId.value == storeId) {
                _loadingStoreProductsId.value = null
            }
        }
    }

    fun closeStore() {
        _selectedStoreId.value = null
    }

    fun updateTrackingQuery(query: String) {
        _trackingQuery.value = query
        _trackingError.value = null
        val cleaned = normalizeDigits(query.trim())
        val api = customerApi ?: return
        val looksSearchable = cleaned.length >= 4 || cleaned.uppercase().startsWith("AT-")
        if (looksSearchable) {
            fetchTrackedOrdersFromServer(cleaned)
        }
    }

    fun refreshTracking() {
        val cleaned = normalizeDigits(_trackingQuery.value.trim())
        if (cleaned.isBlank()) return
        if (customerApi != null) {
            fetchTrackedOrdersFromServer(cleaned)
        }
    }

    private fun fetchTrackedOrdersFromServer(query: String) {
        val api = customerApi ?: return
        viewModelScope.launch {
            _isTrackingLoading.value = true
            _trackingError.value = null
            runCatching {
                val remoteOrders = api.trackOrder(query)
                _orders.update { existing ->
                    val existingIds = remoteOrders.map { it.id }.toSet()
                    remoteOrders + existing.filterNot { it.id in existingIds }
                }
            }.onFailure { throwable ->
                _trackingError.value = ApiClient.extractErrorMessage(
                    throwable,
                    "تعذر البحث عن الطلب الآن. حاول مرة أخرى."
                )
            }
            _isTrackingLoading.value = false
        }
    }

    fun clearMessage() {
        _uiMessage.value = null
    }

    fun addToCart(product: Product) {
        if (!product.isAvailable) {
            _uiMessage.value = UiMessage.Error("هذا المنتج غير متوفر حاليًا.")
            return
        }
        val current = _cartItems.value
        val existingStoreId = current.firstOrNull()?.product?.storeId
        if (existingStoreId != null && existingStoreId != product.storeId) {
            val currentStoreName = _stores.value.find { it.id == existingStoreId }?.name ?: "المحل الحالي"
            val newStoreName = _stores.value.find { it.id == product.storeId }?.name ?: "المحل الجديد"
            _pendingCartSwitch.value = PendingCartSwitch(
                newProduct = product,
                currentStoreName = currentStoreName,
                newStoreName = newStoreName
            )
            return
        }
        val idx = current.indexOfFirst { it.product.id == product.id }
        _cartItems.value = if (idx >= 0) {
            current.toMutableList().apply { this[idx] = this[idx].copy(quantity = this[idx].quantity + 1) }
        } else {
            current + CartItem(product, 1)
        }
    }

    fun confirmCartSwitch() {
        val pending = _pendingCartSwitch.value ?: return
        _cartItems.value = listOf(CartItem(pending.newProduct, 1))
        _pendingCartSwitch.value = null
        _uiMessage.value = UiMessage.Info("تم تحديث السلة للطلب من ${pending.newStoreName}.")
    }

    fun dismissCartSwitch() {
        _pendingCartSwitch.value = null
    }

    fun decrementCartItem(productId: String) {
        _cartItems.update { list ->
            list.mapNotNull { item ->
                if (item.product.id == productId) {
                    if (item.quantity <= 1) null else item.copy(quantity = item.quantity - 1)
                } else item
            }
        }
    }

    fun clearCart() {
        _cartItems.value = emptyList()
    }

    fun submitOrder(
        pickupAddress: String,
        deliveryAddress: String,
        customerName: String,
        customerPhone: String,
        notes: String
    ) {
        if (_isSubmittingOrder.value) return
        val items = _cartItems.value
        if (items.isEmpty()) {
            _uiMessage.value = UiMessage.Error("السلة فارغة. أضف منتجات أولًا.")
            return
        }
        val cleanPhone = sanitizePhone(customerPhone)
        if (!isValidEgyptianOrIntlPhone(cleanPhone)) {
            _uiMessage.value = UiMessage.Error("أدخل رقم هاتف صحيحًا (من 10 إلى 15 رقمًا).")
            return
        }
        val cleanDelivery = deliveryAddress.trim()
        if (cleanDelivery.length < 4) {
            _uiMessage.value = UiMessage.Error("يرجى إدخال عنوان التوصيل في دراو بوضوح.")
            return
        }
        val storeId = items.first().product.storeId
        val store = _stores.value.find { it.id == storeId && it.isApproved } ?: run {
            _uiMessage.value = UiMessage.Error("المحل غير متاح حاليًا.")
            return
        }
        val cleanPickup = pickupAddress.trim().ifBlank { store.address.ifBlank { "دراو – أسوان" } }

        val api = customerApi
        if (api != null) {
            viewModelScope.launch {
                _isSubmittingOrder.value = true
                runCatching {
                    api.createOrder(
                        CreateOrderRequest(
                            storeId = store.id,
                            pickupAddress = cleanPickup,
                            deliveryAddress = cleanDelivery,
                            serviceType = "delivery",
                            customerName = customerName.trim().takeIf { it.isNotBlank() },
                            customerPhone = cleanPhone,
                            notes = notes.trim(),
                            items = items.map { CreateOrderLine(it.product.id, it.quantity) }
                        )
                    )
                }.onSuccess { created ->
                    handleOrderCreated(created, isPreview = false)
                }.onFailure { throwable ->
                    _uiMessage.value = UiMessage.Error(
                        ApiClient.extractErrorMessage(
                            throwable,
                            "تعذر إرسال الطلب إلى خادم ع الطاير. حاول مرة أخرى."
                        )
                    )
                }
                _isSubmittingOrder.value = false
            }
            return
        }

        // Local preview-only order placement (NOT persisted to Neon PostgreSQL)
        val suffix = (1000..9999).random()
        val order = DeliveryOrder(
            id = "ord-${UUID.randomUUID().toString().take(8)}",
            trackingCode = "AT-$suffix",
            storeId = store.id,
            storeName = store.name,
            storeAddress = store.address,
            items = items.map { OrderLineItem(it.product.id, it.product.name, it.product.price, it.quantity) },
            pickupAddress = cleanPickup,
            deliveryAddress = cleanDelivery,
            customerName = customerName.trim().takeIf { it.isNotBlank() },
            customerPhone = cleanPhone,
            notes = notes.trim(),
            subtotal = items.sumOf { it.lineTotal },
            deliveryFee = _companySettings.value.defaultDeliveryFee,
            status = OrderStatus.PENDING_STORE,
            createdAt = PreviewDataSource.nowFormatted(),
            storeCommissionPercent = store.commissionPercent,
            isCommissionAutoDeducted = false
        )
        viewModelScope.launch {
            handleOrderCreated(order, isPreview = true)
        }
    }

    private suspend fun handleOrderCreated(order: DeliveryOrder, isPreview: Boolean) {
        _orders.update { existing -> listOf(order) + existing.filterNot { it.id == order.id } }
        _cartItems.value = emptyList()
        _lastPlacedTrackingCode.value = order.trackingCode
        _recentTrackingCodes.update { codes ->
            (listOf(order.trackingCode) + codes.filterNot { it == order.trackingCode }).take(5)
        }
        _trackingQuery.value = order.trackingCode
        _selectedStoreId.value = null
        _uiMessage.value = if (isPreview) {
            UiMessage.Success("طلب معاينة مؤقت — كود المتابعة: ${order.trackingCode}")
        } else {
            UiMessage.Success("تم إرسال طلبك بنجاح! كود المتابعة: ${order.trackingCode}")
        }
        _events.emit(CustomerEvent.OrderPlaced(order))
    }

    companion object {
        private val PHONE_REGEX = Regex("^[0-9+]{10,15}$")

        fun normalizeDigits(input: String): String {
            val sb = StringBuilder(input.length)
            for (ch in input) {
                when (ch) {
                    in '٠'..'٩' -> sb.append(('0' + (ch - '٠')))
                    in '۰'..'۹' -> sb.append(('0' + (ch - '۰')))
                    else -> sb.append(ch)
                }
            }
            return sb.toString()
        }

        fun sanitizePhone(raw: String): String {
            return normalizeDigits(raw)
                .replace(" ", "")
                .replace("-", "")
                .replace("(", "")
                .replace(")", "")
                .trim()
        }

        fun isValidEgyptianOrIntlPhone(sanitized: String): Boolean = PHONE_REGEX.matches(sanitized)
    }
}
