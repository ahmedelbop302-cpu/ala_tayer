package com.altayer.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.altayer.core.R as CoreR
import com.altayer.core.data.model.AuthSession
import com.altayer.core.data.model.CompanySettings
import com.altayer.core.data.model.CustomerSummary
import com.altayer.core.data.model.DeliveryOrder
import com.altayer.core.data.model.Driver
import com.altayer.core.data.model.LoginRequest
import com.altayer.core.data.model.Store
import com.altayer.core.data.model.StoreCategory
import com.altayer.core.data.model.UiMessage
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

class AdminViewModel : ViewModel() {

    val isPreviewMode: Boolean = !ApiClient.isBackendConfigured
    private val adminApi: AdminApi? = ApiClient.createService(AdminApi::class.java)

    private val _session = MutableStateFlow<AuthSession?>(null)
    val session: StateFlow<AuthSession?> = _session.asStateFlow()

    private val _companySettings = MutableStateFlow(PreviewDataSource.defaultCompanySettings())
    val companySettings: StateFlow<CompanySettings> = _companySettings.asStateFlow()

    private val _stores = MutableStateFlow(
        if (isPreviewMode) PreviewDataSource.previewStores() else emptyList()
    )
    val stores: StateFlow<List<Store>> = _stores.asStateFlow()

    private val _drivers = MutableStateFlow(
        if (isPreviewMode) PreviewDataSource.previewDrivers() else emptyList()
    )
    val drivers: StateFlow<List<Driver>> = _drivers.asStateFlow()

    private val _orders = MutableStateFlow(
        if (isPreviewMode) PreviewDataSource.previewOrders() else emptyList()
    )
    val orders: StateFlow<List<DeliveryOrder>> = _orders.asStateFlow()

    private val _customers = MutableStateFlow(
        if (isPreviewMode) deriveCustomers(PreviewDataSource.previewOrders()) else emptyList()
    )
    val customers: StateFlow<List<CustomerSummary>> = _customers.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _busyOrderId = MutableStateFlow<String?>(null)
    val busyOrderId: StateFlow<String?> = _busyOrderId.asStateFlow()

    private val _uiMessage = MutableStateFlow<UiMessage?>(null)
    val uiMessage: StateFlow<UiMessage?> = _uiMessage.asStateFlow()

    fun clearMessage() { _uiMessage.value = null }
fun requestPasswordReset(email: String) {
    val cleanEmail = email.trim()

    if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
        _uiMessage.value = UiMessage.Error(
            "أدخل بريدًا إلكترونيًا صحيحًا أولاً."
        )
        return
    }

    val api = adminApi
    if (api == null) {
        _uiMessage.value = UiMessage.Error(
            "الخادم غير متصل. لا يمكن طلب استعادة كلمة المرور."
        )
        return
    }

    viewModelScope.launch {
        _isLoading.value = true

        try {
            val response = api.requestPasswordReset(
                PasswordResetRequest(email = cleanEmail)
            )

            if (response.isSuccessful) {
                _uiMessage.value = UiMessage.Success(
                    "إذا كان البريد مسجلاً، ستصلك رسالة لاستعادة كلمة المرور."
                )
            } else {
                _uiMessage.value = UiMessage.Error(
                    "تعذر إرسال طلب استعادة كلمة المرور."
                )
            }
        } catch (throwable: Exception) {
            _uiMessage.value = UiMessage.Error(
                ApiClient.extractErrorMessage(
                    throwable,
                    "تعذر إرسال طلب استعادة كلمة المرور."
                )
            )
        } finally {
            _isLoading.value = false
        }
    }
}

    val api = adminApi
    if (api == null) {
        _uiMessage.value = UiMessage.Error(
            "الخادم غير متصل. لا يمكن طلب استعادة كلمة المرور."
        )
        return
    }

    viewModelScope.launch {
        _isLoading.value = true
try {
    val response = api.requestPasswordReset(
        PasswordResetRequest(email = cleanEmail)
    )

    if (response.isSuccessful) {
        _uiMessage.value = UiMessage.Success(
            "إذا كان البريد مسجلاً، ستصلك رسالة لاستعادة كلمة المرور."
        )
    } else {
        _uiMessage.value = UiMessage.Error(
            "تعذر إرسال طلب استعادة كلمة المرور."
        )
    }
} catch (throwable: Exception) {
    _uiMessage.value = UiMessage.Error(
        ApiClient.extractErrorMessage(
            throwable,
            "تعذر إرسال طلب استعادة كلمة المرور."
        )
    )
}
            _uiMessage.value = UiMessage.Error(
                ApiClient.extractErrorMessage(
                    throwable,
                    "تعذر إرسال طلب استعادة كلمة المرور."
                )
            )
        }

        _isLoading.value = false
    }
}
    fun loginWithServer(email: String, password: String) {
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank() || !cleanEmail.contains("@") || password.isBlank()) {
            _uiMessage.value = UiMessage.Error("أدخل بريدًا إلكترونيًا صحيحًا وكلمة المرور.")
            return
        }
        val api = adminApi
        if (api == null) {
            _uiMessage.value = UiMessage.Info("لم يُربط API_BASE_URL بخادم Neon بعد. استخدم زر المعاينة أدناه.")
            return
        }
        viewModelScope.launch {
            _isLoading.value = true
            runCatching {
                val res = api.login(LoginRequest(email = cleanEmail, password = password, appRole = "ADMIN"))
                require(res.role.equals("ADMIN", ignoreCase = true)) { "الحساب لا يملك صلاحية المدير." }
                ApiClient.setSessionToken(res.accessToken)
                _session.value = AuthSession(
                    userId = res.userId,
                    displayName = res.displayName,
                    email = res.email ?: cleanEmail,
                    accessToken = res.accessToken
                )
                fetchAllAdminData(api)
            }.onFailure { throwable ->
                ApiClient.setSessionToken(null)
                _session.value = null
                _uiMessage.value = UiMessage.Error(
                    ApiClient.extractErrorMessage(
                        throwable,
                        "فشل تسجيل الدخول أو أن الحساب لا يملك صلاحية مدير."
                    )
                )
            }
            _isLoading.value = false
        }
    }

    fun refreshAll() {
        val api = adminApi ?: return
        if (_session.value == null || _session.value?.isPreviewSession == true) return
        viewModelScope.launch {
            _isRefreshing.value = true
            runCatching {
                fetchAllAdminData(api)
            }.onFailure { throwable ->
                _uiMessage.value = UiMessage.Error(
                    ApiClient.extractErrorMessage(throwable, "تعذر تحديث بيانات الإدارة الآن.")
                )
            }
            _isRefreshing.value = false
        }
    }

    private suspend fun fetchAllAdminData(api: AdminApi) = coroutineScope {
        val configDef = async { runCatching { api.getCompanySettings() }.getOrNull() }
        val storesDef = async { api.getAllStores() }
        val driversDef = async { api.getAllDrivers() }
        val ordersDef = async { api.getAllOrders() }
        val customersDef = async { runCatching { api.getAllCustomers() }.getOrNull() }

        configDef.await()?.let { _companySettings.value = it }
        _stores.value = storesDef.await()
        _drivers.value = driversDef.await()
        val fetchedOrders = ordersDef.await()
        _orders.value = fetchedOrders
        _customers.value = customersDef.await() ?: deriveCustomers(fetchedOrders)
    }

    fun enterPreview() {
        if (!isPreviewMode) return
        _session.value = AuthSession("preview-admin", "إدارة ع الطاير", isPreviewSession = true)
    }

    fun signOut() {
        ApiClient.setSessionToken(null)
        _session.value = null
        if (!isPreviewMode) {
            _stores.value = emptyList()
            _drivers.value = emptyList()
            _orders.value = emptyList()
            _customers.value = emptyList()
        }
    }

    fun assignOrderToDriver(orderId: String, driverId: String) {
        val currentSession = _session.value ?: return
        val driver = _drivers.value.find { it.id == driverId && it.isActive } ?: run {
            _uiMessage.value = UiMessage.Error("السائق غير نشط أو غير موجود.")
            return
        }

        val api = adminApi
        if (api != null && !currentSession.isPreviewSession) {
            if (_busyOrderId.value != null) return
            viewModelScope.launch {
                _busyOrderId.value = orderId
                runCatching {
                    api.assignOrderToDriver(orderId, AssignDriverRequest(driverId))
                }.onSuccess { res ->
                    _orders.update { list ->
                        list.map {
                            if (it.id == res.id) {
                                it.copy(
                                    assignedDriverId = driver.id,
                                    assignedDriverUserId = res.assignedDriverUserId ?: driver.userId,
                                    assignedDriverName = res.assignedDriverName ?: driver.fullName,
                                    assignedByAdminProfileId = res.assignedByAdminProfileId,
                                    assignedByAdminName = res.assignedByAdminName ?: currentSession.displayName,
                                    assignedAt = res.assignedAt ?: PreviewDataSource.nowFormatted()
                                )
                            } else it
                        }
                    }
                    _uiMessage.value = UiMessage.Success("تم إسناد الطلب للسائق ${driver.fullName} وحفظه في Neon.")
                }.onFailure { throwable ->
                    _uiMessage.value = UiMessage.Error(
                        ApiClient.extractErrorMessage(throwable, "تعذر إسناد الطلب للسائق.")
                    )
                }
                _busyOrderId.value = null
            }
            return
        }

        val now = PreviewDataSource.nowFormatted()
        _orders.update { list ->
            list.map {
                if (it.id == orderId) {
                    it.copy(
                        assignedDriverId = driver.id,
                        assignedDriverName = driver.fullName,
                        assignedByAdminName = currentSession.displayName,
                        assignedAt = now
                    )
                } else it
            }
        }
        _uiMessage.value = UiMessage.Success("تم إسناد الطلب للسائق وتسجيل اسم المدير ووقت الإسناد (معاينة).")
    }

    fun setStoreApproval(storeId: String, approved: Boolean) {
        val api = adminApi
        if (api != null && _session.value?.isPreviewSession != true) {
            viewModelScope.launch {
                runCatching {
                    api.setStoreApproval(storeId, StoreApprovalRequest(approved))
                }.onSuccess { res ->
                    _stores.update { list ->
                        list.map { if (it.id == res.id) it.copy(isApproved = res.isApproved) else it }
                    }
                    _uiMessage.value = UiMessage.Success(
                        if (res.isApproved) "تمت الموافقة على المحل وأصبح ظاهرًا للعملاء."
                        else "تم إخفاء المحل عن العملاء."
                    )
                }.onFailure { throwable ->
                    _uiMessage.value = UiMessage.Error(
                        ApiClient.extractErrorMessage(throwable, "تعذر تحديث حالة اعتماد المحل.")
                    )
                }
            }
            return
        }

        _stores.update { list -> list.map { if (it.id == storeId) it.copy(isApproved = approved) else it } }
        _uiMessage.value = UiMessage.Success(
            if (approved) "تمت الموافقة على المحل وأصبح ظاهرًا للعملاء."
            else "تم إخفاء المحل عن العملاء."
        )
    }

    fun setStoreCommission(storeId: String, commissionText: String, onSaved: () -> Unit) {
        val value = normalizeDecimal(commissionText).toDoubleOrNull()
        if (value == null || value < 0.0 || value > 50.0) {
            _uiMessage.value = UiMessage.Error("أدخل نسبة بين 0 و 50%.")
            return
        }

        val api = adminApi
        if (api != null && _session.value?.isPreviewSession != true) {
            viewModelScope.launch {
                _isSaving.value = true
                runCatching {
                    api.setStoreCommission(storeId, StoreCommissionRequest(value))
                }.onSuccess { res ->
                    _stores.update { list ->
                        list.map { if (it.id == res.id) it.copy(commissionPercent = res.commissionPercent) else it }
                    }
                    _uiMessage.value = UiMessage.Success("تم حفظ العمولة (${res.commissionPercent}%) — لا تُخصم تلقائيًا.")
                    onSaved()
                }.onFailure { throwable ->
                    _uiMessage.value = UiMessage.Error(
                        ApiClient.extractErrorMessage(throwable, "تعذر حفظ نسبة العمولة.")
                    )
                }
                _isSaving.value = false
            }
            return
        }

        _stores.update { list -> list.map { if (it.id == storeId) it.copy(commissionPercent = value) else it } }
        _uiMessage.value = UiMessage.Success("تم حفظ العمولة (لا تُخصم تلقائيًا).")
        onSaved()
    }

    fun addStore(
        name: String,
        category: StoreCategory,
        address: String,
        phone: String,
        description: String,
        commissionText: String,
        autoApprove: Boolean,
        onSaved: () -> Unit
    ) {
        val cleanName = name.trim()
        val cleanAddress = address.trim()
        val cleanPhone = sanitizePhone(phone)
        if (cleanName.length < 2 || cleanAddress.length < 3 || !PHONE_REGEX.matches(cleanPhone)) {
            _uiMessage.value = UiMessage.Error("استكمل اسم المحل والعنوان ورقم هاتف صحيح (10-15 رقمًا).")
            return
        }
        val commission = (normalizeDecimal(commissionText).toDoubleOrNull() ?: 10.0).coerceIn(0.0, 50.0)
        val bannerRes = when (category) {
            StoreCategory.GROCERY -> CoreR.drawable.img_store_grocery_1798692516300
            StoreCategory.PHARMACY -> CoreR.drawable.img_store_pharmacy_1798692516048
            else -> CoreR.drawable.img_store_restaurant_1798692515173
        }

        val api = adminApi
        if (api != null && _session.value?.isPreviewSession != true) {
            viewModelScope.launch {
                _isSaving.value = true
                runCatching {
                    api.addStore(
                        AdminCreateStoreRequest(
                            name = cleanName,
                            address = cleanAddress,
                            phone = cleanPhone,
                            description = description.trim(),
                            commissionPercent = commission,
                            isApproved = autoApprove
                        )
                    )
                }.onSuccess { created ->
                    val store = Store(
                        id = created.id,
                        name = created.name,
                        category = category,
                        address = cleanAddress,
                        phone = cleanPhone,
                        description = description.trim(),
                        isApproved = created.isApproved,
                        isOpen = true,
                        commissionPercent = created.commissionPercent,
                        localBannerRes = bannerRes
                    )
                    _stores.update { listOf(store) + it }
                    _uiMessage.value = UiMessage.Success("تمت إضافة المحل وحفظه في Neon.")
                    onSaved()
                }.onFailure { throwable ->
                    _uiMessage.value = UiMessage.Error(
                        ApiClient.extractErrorMessage(throwable, "تعذر إضافة المحل على الخادم.")
                    )
                }
                _isSaving.value = false
            }
            return
        }

        val store = Store(
            id = "str-${UUID.randomUUID().toString().take(8)}",
            name = cleanName,
            category = category,
            address = cleanAddress,
            phone = cleanPhone,
            description = description.trim(),
            isApproved = autoApprove,
            isOpen = true,
            commissionPercent = commission,
            localBannerRes = bannerRes
        )
        _stores.update { listOf(store) + it }
        _uiMessage.value = UiMessage.Success("تمت إضافة المحل (معاينة محلية).")
        onSaved()
    }

    fun saveDriver(
        existingId: String?,
        userId: String,
        fullName: String,
        phone: String,
        vehicleType: String,
        vehicleNumber: String,
        onSaved: () -> Unit
    ) {
        val cleanName = fullName.trim()
        val cleanPhone = sanitizePhone(phone)
        val cleanVehicleType = vehicleType.trim().ifBlank { "دراجة نارية" }
        val cleanVehicleNumber = vehicleNumber.trim()
        if (cleanName.length < 2 || !PHONE_REGEX.matches(cleanPhone)) {
            _uiMessage.value = UiMessage.Error("أدخل اسم السائق ورقم هاتف صحيح (10-15 رقمًا).")
            return
        }

        val api = adminApi
        if (api != null && _session.value?.isPreviewSession != true) {
            val cleanUserId = userId.trim()
            if (existingId == null && cleanUserId.isBlank()) {
                _uiMessage.value = UiMessage.Error("أدخل معرّف مستخدم Neon Auth (userId) للسائق الجديد.")
                return
            }
            viewModelScope.launch {
                _isSaving.value = true
                runCatching {
                    if (existingId == null) {
                        api.addDriver(
                            AdminCreateDriverRequest(
                                userId = cleanUserId,
                                fullName = cleanName,
                                phone = cleanPhone,
                                vehicleType = cleanVehicleType,
                                vehicleNumber = cleanVehicleNumber,
                                isActive = true
                            )
                        )
                    } else {
                        api.updateDriver(
                            existingId,
                            AdminUpdateDriverRequest(
                                fullName = cleanName,
                                phone = cleanPhone,
                                vehicleType = cleanVehicleType,
                                vehicleNumber = cleanVehicleNumber
                            )
                        )
                    }
                }.onSuccess { saved ->
                    _drivers.update { list ->
                        if (existingId == null) listOf(saved) + list
                        else list.map { if (it.id == existingId) saved else it }
                    }
                    _uiMessage.value = UiMessage.Success(
                        if (existingId == null) "تمت إضافة السائق وحفظه في Neon."
                        else "تم تحديث بيانات السائق."
                    )
                    onSaved()
                }.onFailure { throwable ->
                    _uiMessage.value = UiMessage.Error(
                        ApiClient.extractErrorMessage(throwable, "تعذر حفظ بيانات السائق على الخادم.")
                    )
                }
                _isSaving.value = false
            }
            return
        }

        val vehicleLabel = if (cleanVehicleNumber.isNotBlank()) "$cleanVehicleType – $cleanVehicleNumber" else cleanVehicleType
        if (existingId == null) {
            _drivers.update {
                listOf(
                    Driver(
                        id = "drv-${UUID.randomUUID().toString().take(8)}",
                        fullName = cleanName,
                        phone = cleanPhone,
                        vehicleLabel = vehicleLabel,
                        isActive = true,
                        vehicleType = cleanVehicleType,
                        vehicleNumber = cleanVehicleNumber
                    )
                ) + it
            }
            _uiMessage.value = UiMessage.Success("تمت إضافة السائق (معاينة محلية).")
        } else {
            _drivers.update { list ->
                list.map {
                    if (it.id == existingId) {
                        it.copy(
                            fullName = cleanName,
                            phone = cleanPhone,
                            vehicleLabel = vehicleLabel,
                            vehicleType = cleanVehicleType,
                            vehicleNumber = cleanVehicleNumber
                        )
                    } else it
                }
            }
            _uiMessage.value = UiMessage.Success("تم تحديث بيانات السائق (معاينة محلية).")
        }
        onSaved()
    }

    fun toggleDriverActive(driverId: String, active: Boolean) {
        val api = adminApi
        if (api != null && _session.value?.isPreviewSession != true) {
            viewModelScope.launch {
                runCatching {
                    api.updateDriver(driverId, AdminUpdateDriverRequest(isActive = active))
                }.onSuccess { updated ->
                    _drivers.update { list -> list.map { if (it.id == driverId) updated else it } }
                    _uiMessage.value = UiMessage.Info(
                        if (updated.isActive) "تم تفعيل حساب السائق." else "تم إيقاف حساب السائق مؤقتًا."
                    )
                }.onFailure { throwable ->
                    _uiMessage.value = UiMessage.Error(
                        ApiClient.extractErrorMessage(throwable, "تعذر تحديث حالة السائق.")
                    )
                }
            }
            return
        }

        _drivers.update { list -> list.map { if (it.id == driverId) it.copy(isActive = active) else it } }
        _uiMessage.value = UiMessage.Info("تم تحديث حالة السائق (معاينة محلية).")
    }

    fun saveCompanySettings(name: String, address: String, phone1: String, phone2: String, feeText: String) {
        val cleanName = name.trim().ifBlank { "ع الطاير" }
        val cleanAddress = address.trim().ifBlank { "دراو – أسوان" }
        val fee = (normalizeDecimal(feeText).toDoubleOrNull() ?: _companySettings.value.defaultDeliveryFee).coerceAtLeast(0.0)
        val payload = CompanySettings(
            companyName = cleanName,
            address = cleanAddress,
            phonePrimary = sanitizePhone(phone1).ifBlank { phone1.trim() },
            phoneSecondary = sanitizePhone(phone2).ifBlank { phone2.trim() },
            defaultDeliveryFee = fee
        )

        val api = adminApi
        if (api != null && _session.value?.isPreviewSession != true) {
            viewModelScope.launch {
                _isSaving.value = true
                runCatching {
                    api.updateCompanySettings(payload)
                }.onSuccess { saved ->
                    _companySettings.value = saved
                    _uiMessage.value = UiMessage.Success("تم حفظ إعدادات الشركة على خادم Neon.")
                }.onFailure { throwable ->
                    _uiMessage.value = UiMessage.Error(
                        ApiClient.extractErrorMessage(throwable, "تعذر حفظ إعدادات الشركة.")
                    )
                }
                _isSaving.value = false
            }
            return
        }

        _companySettings.value = payload
        _uiMessage.value = UiMessage.Success("تم حفظ إعدادات الشركة (معاينة محلية).")
    }

    private fun deriveCustomers(orders: List<DeliveryOrder>): List<CustomerSummary> {
        return orders.groupBy { it.customerPhone }.map { (phone, list) ->
            CustomerSummary(
                phone = phone,
                name = list.firstNotNullOfOrNull { it.customerName?.takeIf(String::isNotBlank) } ?: "عميل",
                lastAddress = list.first().deliveryAddress,
                ordersCount = list.size,
                totalSpent = list.sumOf { it.grandTotal }
            )
        }
    }

    companion object {
        private val PHONE_REGEX = Regex("^[0-9+]{10,15}$")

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

        private fun sanitizePhone(raw: String): String {
            return normalizeDecimal(raw)
                .replace(" ", "")
                .replace("-", "")
                .replace("(", "")
                .replace(")", "")
                .trim()
        }
    }
}
