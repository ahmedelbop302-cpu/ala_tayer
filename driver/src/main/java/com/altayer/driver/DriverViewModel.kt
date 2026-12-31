package com.altayer.driver

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.altayer.core.data.model.AuthSession
import com.altayer.core.data.model.DeliveryOrder
import com.altayer.core.data.model.Driver
import com.altayer.core.data.model.LoginRequest
import com.altayer.core.data.model.OrderStatus
import com.altayer.core.data.model.UiMessage
import com.altayer.core.data.model.UpdateOrderStatusRequest
import com.altayer.core.data.remote.ApiClient
import com.altayer.core.data.repository.PreviewDataSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.HttpException

class DriverViewModel : ViewModel() {

    val isPreviewMode: Boolean = !ApiClient.isBackendConfigured
    private val driverApi: DriverApi? = ApiClient.createService(DriverApi::class.java)

    private val _session = MutableStateFlow<AuthSession?>(null)
    val session: StateFlow<AuthSession?> = _session.asStateFlow()

    private val _drivers = MutableStateFlow(
        if (isPreviewMode) PreviewDataSource.previewDrivers() else emptyList()
    )
    val drivers: StateFlow<List<Driver>> = _drivers.asStateFlow()

    private val _orders = MutableStateFlow(
        if (isPreviewMode) PreviewDataSource.previewOrders() else emptyList()
    )
    val orders: StateFlow<List<DeliveryOrder>> = _orders.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _updatingOrderId = MutableStateFlow<String?>(null)
    val updatingOrderId: StateFlow<String?> = _updatingOrderId.asStateFlow()

    private val _isSuspended = MutableStateFlow(false)
    val isSuspended: StateFlow<Boolean> = _isSuspended.asStateFlow()

    private val _uiMessage = MutableStateFlow<UiMessage?>(null)
    val uiMessage: StateFlow<UiMessage?> = _uiMessage.asStateFlow()

    fun clearMessage() { _uiMessage.value = null }

    fun loginWithServer(email: String, password: String) {
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank() || !cleanEmail.contains("@") || password.isBlank()) {
            _uiMessage.value = UiMessage.Error("أدخل بريدًا إلكترونيًا صحيحًا وكلمة المرور.")
            return
        }
        val api = driverApi
        if (api == null) {
            _uiMessage.value = UiMessage.Info("لم يُربط API_BASE_URL بخادم Neon بعد. استخدم أزرار المعاينة أدناه.")
            return
        }
        viewModelScope.launch {
            _isLoading.value = true
            _isSuspended.value = false
            runCatching {
                val res = api.login(LoginRequest(email = cleanEmail, password = password, appRole = "DRIVER"))
                require(!res.driverId.isNullOrBlank()) { "الحساب ليس حساب سائق." }
                ApiClient.setSessionToken(res.accessToken)
                _session.value = AuthSession(
                    userId = res.userId,
                    displayName = res.displayName,
                    email = res.email ?: cleanEmail,
                    driverId = res.driverId,
                    accessToken = res.accessToken
                )
                fetchAssignedOrders(api)
            }.onFailure { throwable ->
                ApiClient.setSessionToken(null)
                _session.value = null
                _uiMessage.value = UiMessage.Error(
                    ApiClient.extractErrorMessage(
                        throwable,
                        "فشل تسجيل الدخول أو أن الحساب لا يملك صلاحية سائق."
                    )
                )
            }
            _isLoading.value = false
        }
    }

    fun refreshOrders() {
        val api = driverApi ?: return
        if (_session.value == null || _session.value?.isPreviewSession == true) return
        viewModelScope.launch {
            _isRefreshing.value = true
            runCatching {
                fetchAssignedOrders(api)
            }.onFailure { throwable ->
                handleDriverError(throwable, "تعذر تحديث الطلبات المسندة الآن.")
            }
            _isRefreshing.value = false
        }
    }

    private suspend fun fetchAssignedOrders(api: DriverApi) {
        runCatching {
            api.getMyAssignedOrders()
        }.onSuccess { list ->
            _isSuspended.value = false
            _orders.value = list
        }.onFailure { throwable ->
            if (throwable is HttpException && throwable.code() == 403) {
                _isSuspended.value = true
                _orders.value = emptyList()
            } else {
                throw throwable
            }
        }
    }

    fun enterPreview(driverId: String) {
        if (!isPreviewMode) return
        val driver = _drivers.value.find { it.id == driverId } ?: return
        _isSuspended.value = !driver.isActive
        _session.value = AuthSession("preview-${driver.id}", driver.fullName, driverId = driver.id, isPreviewSession = true)
    }

    fun signOut() {
        ApiClient.setSessionToken(null)
        _session.value = null
        _isSuspended.value = false
        if (!isPreviewMode) {
            _orders.value = emptyList()
        }
    }

    fun updateOrderStatus(orderId: String, newStatus: OrderStatus) {
        val currentSession = _session.value ?: return
        val allowed = setOf(OrderStatus.OUT_FOR_DELIVERY, OrderStatus.DELIVERED)
        if (newStatus !in allowed) return

        val api = driverApi
        if (api != null && !currentSession.isPreviewSession) {
            if (_updatingOrderId.value != null) return
            viewModelScope.launch {
                _updatingOrderId.value = orderId
                runCatching {
                    api.updateOrderStatus(orderId, UpdateOrderStatusRequest(newStatus))
                }.onSuccess { updated ->
                    _orders.update { list ->
                        list.map { if (it.id == updated.id) it.copy(status = updated.status) else it }
                    }
                    _uiMessage.value = UiMessage.Success("تم تحديث حالة التوصيل: ${updated.status.labelAr}")
                }.onFailure { throwable ->
                    handleDriverError(throwable, "تعذر تحديث حالة الطلب على الخادم.")
                }
                _updatingOrderId.value = null
            }
            return
        }

        // Preview-only mode
        val driverId = currentSession.driverId ?: return
        val driver = _drivers.value.find { it.id == driverId } ?: return
        if (!driver.isActive) return
        _orders.update { list ->
            list.map { if (it.id == orderId && it.assignedDriverId == driverId) it.copy(status = newStatus) else it }
        }
        _uiMessage.value = UiMessage.Success("تم تحديث حالة التوصيل: ${newStatus.labelAr}")
    }

    private fun handleDriverError(throwable: Throwable, fallback: String) {
        if (throwable is HttpException && throwable.code() == 403) {
            _isSuspended.value = true
        }
        _uiMessage.value = UiMessage.Error(ApiClient.extractErrorMessage(throwable, fallback))
    }
}
