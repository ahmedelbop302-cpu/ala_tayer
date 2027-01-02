package com.altayer.admin

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AssignmentInd
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Percent
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.altayer.core.data.model.DeliveryOrder
import com.altayer.core.data.model.Driver
import com.altayer.core.data.model.Store
import com.altayer.core.data.model.StoreCategory
import com.altayer.core.data.model.UiMessage
import com.altayer.core.ui.components.EmptyStatePanel
import com.altayer.core.ui.components.OrderStatusBadge
import com.altayer.core.ui.components.PreviewModeNoticeBanner
import com.altayer.core.ui.components.SecureLoginCard
import com.altayer.core.ui.components.StandaloneAppHeader
import com.altayer.core.ui.components.dialPhone
import com.altayer.core.ui.components.formatEgp
import com.altayer.core.ui.theme.AlTayerTheme
import com.altayer.core.ui.theme.AppAccent
import com.altayer.core.ui.theme.StatusError
import com.altayer.core.ui.theme.StatusSuccess
import com.altayer.core.ui.theme.StatusSuccessContainer

class AdminMainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AlTayerTheme(accent = AppAccent.ADMIN) {
                AlTayerAdminApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlTayerAdminApp(viewModel: AdminViewModel = viewModel()) {
    val session by viewModel.session.collectAsStateWithLifecycle()
    val companySettings by viewModel.companySettings.collectAsStateWithLifecycle()
    val stores by viewModel.stores.collectAsStateWithLifecycle()
    val drivers by viewModel.drivers.collectAsStateWithLifecycle()
    val orders by viewModel.orders.collectAsStateWithLifecycle()
    val customers by viewModel.customers.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val busyOrderId by viewModel.busyOrderId.collectAsStateWithLifecycle()
    val uiMessage by viewModel.uiMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    LaunchedEffect(uiMessage) {
        val msg = uiMessage ?: return@LaunchedEffect
        val text = when (msg) {
            is UiMessage.Success -> msg.text
            is UiMessage.Error -> msg.text
            is UiMessage.Info -> msg.text
        }
        snackbarHostState.showSnackbar(text)
        viewModel.clearMessage()
    }

    var activeTab by remember { mutableIntStateOf(0) }
    var orderToAssign by remember { mutableStateOf<DeliveryOrder?>(null) }
    var commissionStore by remember { mutableStateOf<Store?>(null) }
    var showAddStoreDialog by remember { mutableStateOf(false) }
    var editingDriver by remember { mutableStateOf<Driver?>(null) }
    var showDriverDialog by remember { mutableStateOf(false) }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = {
            SnackbarHost(snackbarHostState) { data ->
                val color = when (uiMessage) {
                    is UiMessage.Error -> StatusError
                    is UiMessage.Success -> StatusSuccess
                    else -> MaterialTheme.colorScheme.inverseSurface
                }
                Snackbar(data, containerColor = color, contentColor = MaterialTheme.colorScheme.surface)
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 880.dp)
            ) {
                StandaloneAppHeader(
                    appTitle = "ع الطاير - الإدارة",
                    subtitle = "تحكم كامل في المحلات والسائقين والعملاء والطلبات",
                    badgeLabel = "المدير فقط",
                    icon = Icons.Rounded.AdminPanelSettings,
                    trailingAction = if (session != null) {
                        {
                            Row {
                                if (!viewModel.isPreviewMode) {
                                    IconButton(
                                        onClick = viewModel::refreshAll,
                                        enabled = !isRefreshing,
                                        modifier = Modifier.testTag("admin_refresh_button")
                                    ) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = "تحديث البيانات")
                                    }
                                }
                                IconButton(
                                    onClick = viewModel::signOut,
                                    modifier = Modifier.testTag("admin_logout_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = "خروج")
                                }
                            }
                        }
                    } else null
                )
                if (viewModel.isPreviewMode) {
                    PreviewModeNoticeBanner(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                }

                if (session == null) {
                    SecureLoginCard(
                        title = "دخول المدير الآمن",
                        subtitle = "تُتحقق صلاحية المدير على الخادم فقط — المدير وحده يوزّع الطلبات.",
                        isLoading = isLoading,
                        onServerLogin = viewModel::loginWithServer,
                        onForgotPassword = viewModel::requestPasswordReset,
                        previewContent = if (viewModel.isPreviewMode) {
                            {
                                Text(
                                    "معاينة لوحة المدير بدون خادم:",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Button(
                                    onClick = viewModel::enterPreview,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                ) { Text("دخول المعاينة") }
                            }
                        } else null
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AdminStat("الطلبات", orders.size.toString())
                        AdminStat("بانتظار التوزيع", orders.count { !it.isDriverAssigned }.toString())
                        AdminStat("محلات معلّقة", stores.count { !it.isApproved }.toString())
                        AdminStat("سائقون نشطون", drivers.count { it.isActive }.toString())
                        AdminStat("العملاء", customers.size.toString())
                    }

                    val tabs = listOf("الطلبات", "المحلات", "السائقون", "العملاء", "الشركة")
                    ScrollableTabRow(selectedTabIndex = activeTab, edgePadding = 12.dp) {
                        tabs.forEachIndexed { idx, label ->
                            Tab(
                                selected = activeTab == idx,
                                onClick = { activeTab = idx },
                                modifier = Modifier.testTag("admin_tab_$idx"),
                                text = { Text(label) }
                            )
                        }
                    }

                    PullToRefreshBox(
                        isRefreshing = isRefreshing,
                        onRefresh = viewModel::refreshAll,
                        modifier = Modifier.weight(1f)
                    ) {
                        when (activeTab) {
                            0 -> if (orders.isEmpty()) {
                                LazyColumn(modifier = Modifier.fillMaxSize()) {
                                    item {
                                        EmptyStatePanel(
                                            Icons.Rounded.ReceiptLong,
                                            "لا توجد طلبات مسجلة بعد",
                                            "ستظهر هنا جميع طلبات العملاء في دراو فور وصولها."
                                        )
                                    }
                                }
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(orders, key = { it.id }) { order ->
                                        val isAssigning = busyOrderId == order.id
                                        Card(
                                            shape = RoundedCornerShape(18.dp),
                                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(14.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Row(
                                                    Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(Modifier.weight(1f)) {
                                                        Text(
                                                            "طلب ${order.trackingCode} — ${order.storeName}",
                                                            style = MaterialTheme.typography.titleMedium
                                                        )
                                                        Text(
                                                            "${order.displayCustomerName} • ${order.customerPhone}",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    OrderStatusBadge(order.status)
                                                }
                                                Text("التوصيل: ${order.deliveryAddress}", style = MaterialTheme.typography.bodyMedium)
                                                Text(
                                                    "الإجمالي: ${formatEgp(order.grandTotal)} • عمولة (${order.storeCommissionPercent}%): ${formatEgp(order.resolvedCommissionAmount)} (غير مخصومة تلقائيًا)",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.secondary
                                                )
                                                HorizontalDivider()
                                                if (!order.assignedDriverName.isNullOrBlank()) {
                                                    Surface(
                                                        color = StatusSuccessContainer,
                                                        shape = RoundedCornerShape(10.dp),
                                                        modifier = Modifier.fillMaxWidth()
                                                    ) {
                                                        Text(
                                                            "المندوب: ${order.assignedDriverName} — أسنده: ${order.assignedByAdminName ?: "المدير"} (${order.assignedAt ?: ""})",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = StatusSuccess,
                                                            modifier = Modifier.padding(10.dp)
                                                        )
                                                    }
                                                }
                                                Button(
                                                    onClick = { orderToAssign = order },
                                                    enabled = !isAssigning,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .heightIn(min = 48.dp)
                                                ) {
                                                    if (isAssigning) {
                                                        CircularProgressIndicator(
                                                            modifier = Modifier.size(18.dp),
                                                            color = MaterialTheme.colorScheme.onPrimary,
                                                            strokeWidth = 2.dp
                                                        )
                                                    } else {
                                                        Icon(Icons.Rounded.AssignmentInd, contentDescription = null, modifier = Modifier.size(18.dp))
                                                        Spacer(Modifier.width(6.dp))
                                                        Text(if (!order.isDriverAssigned) "إسناد الطلب لسائق يدويًا" else "تغيير السائق")
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            1 -> LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                item {
                                    Button(
                                        onClick = { showAddStoreDialog = true },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("إضافة محل جديد")
                                    }
                                }
                                if (stores.isEmpty()) {
                                    item {
                                        EmptyStatePanel(
                                            Icons.Rounded.Storefront,
                                            "لا توجد محلات مسجلة",
                                            "أضف محلًا جديدًا ليظهر في قائمة الإدارة والاعتماد."
                                        )
                                    }
                                } else {
                                    items(stores, key = { it.id }) { store ->
                                        Card(
                                            shape = RoundedCornerShape(18.dp),
                                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(14.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Row(
                                                    Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(Modifier.weight(1f)) {
                                                        Text(store.name, style = MaterialTheme.typography.titleMedium)
                                                        Text(
                                                            "${store.resolvedCategory().labelAr} • ${store.address}",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    Switch(
                                                        checked = store.isApproved,
                                                        onCheckedChange = { viewModel.setStoreApproval(store.id, it) }
                                                    )
                                                }
                                                Row(
                                                    Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        "عمولة: ${store.commissionPercent}% (غير مخصومة تلقائيًا)",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.secondary
                                                    )
                                                    TextButton(onClick = { commissionStore = store }) {
                                                        Icon(Icons.Rounded.Percent, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("تعديل")
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            2 -> LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                item {
                                    Button(
                                        onClick = {
                                            editingDriver = null
                                            showDriverDialog = true
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("إضافة سائق جديد")
                                    }
                                }
                                items(drivers, key = { it.id }) { driver ->
                                    Card(
                                        shape = RoundedCornerShape(18.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                    ) {
                                        Row(
                                            Modifier
                                                .fillMaxWidth()
                                                .padding(14.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Text(driver.fullName, style = MaterialTheme.typography.titleMedium)
                                                Text(
                                                    "${driver.displayVehicleLabel} • ${driver.phone}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    if (driver.isActive) "نشط" else "موقوف",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (driver.isActive) StatusSuccess else StatusError
                                                )
                                            }
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                IconButton(
                                                    onClick = {
                                                        editingDriver = driver
                                                        showDriverDialog = true
                                                    }
                                                ) {
                                                    Icon(Icons.Rounded.Edit, contentDescription = "تعديل")
                                                }
                                                Switch(
                                                    checked = driver.isActive,
                                                    onCheckedChange = { viewModel.toggleDriverActive(driver.id, it) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            3 -> if (customers.isEmpty()) {
                                LazyColumn(modifier = Modifier.fillMaxSize()) {
                                    item {
                                        EmptyStatePanel(
                                            Icons.Rounded.People,
                                            "لا يوجد عملاء بعد",
                                            "ستظهر بيانات العملاء تلقائيًا بمجرد إرسال أول طلب."
                                        )
                                    }
                                }
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(customers, key = { it.phone }) { customer ->
                                        Card(
                                            shape = RoundedCornerShape(18.dp),
                                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                        ) {
                                            Row(
                                                Modifier
                                                    .fillMaxWidth()
                                                    .padding(14.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column(Modifier.weight(1f)) {
                                                    Text(customer.name, style = MaterialTheme.typography.titleMedium)
                                                    Text(
                                                        customer.lastAddress,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    Text(
                                                        "${customer.ordersCount} طلب • ${formatEgp(customer.totalSpent)}",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                                OutlinedButton(
                                                    onClick = { dialPhone(context, customer.phone) },
                                                    modifier = Modifier.heightIn(min = 48.dp)
                                                ) {
                                                    Icon(Icons.Rounded.Phone, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(customer.phone)
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            4 -> {
                                var name by remember(companySettings.companyName) { mutableStateOf(companySettings.companyName) }
                                var address by remember(companySettings.address) { mutableStateOf(companySettings.address) }
                                var p1 by remember(companySettings.phonePrimary) { mutableStateOf(companySettings.phonePrimary) }
                                var p2 by remember(companySettings.phoneSecondary) { mutableStateOf(companySettings.phoneSecondary) }
                                var fee by remember(companySettings.defaultDeliveryFee) {
                                    mutableStateOf(
                                        if (companySettings.defaultDeliveryFee % 1.0 == 0.0) {
                                            companySettings.defaultDeliveryFee.toInt().toString()
                                        } else {
                                            companySettings.defaultDeliveryFee.toString()
                                        }
                                    )
                                }
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    item {
                                        Card(
                                            shape = RoundedCornerShape(20.dp),
                                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                        ) {
                                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                                Text("بيانات الشركة", style = MaterialTheme.typography.titleMedium)
                                                OutlinedTextField(name, { name = it }, label = { Text("اسم الشركة") }, enabled = !isSaving, modifier = Modifier.fillMaxWidth())
                                                OutlinedTextField(address, { address = it }, label = { Text("العنوان") }, enabled = !isSaving, modifier = Modifier.fillMaxWidth())
                                                OutlinedTextField(p1, { p1 = it }, label = { Text("الهاتف الأول") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), enabled = !isSaving, modifier = Modifier.fillMaxWidth())
                                                OutlinedTextField(p2, { p2 = it }, label = { Text("الهاتف الثاني") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), enabled = !isSaving, modifier = Modifier.fillMaxWidth())
                                                OutlinedTextField(fee, { fee = it }, label = { Text("رسوم التوصيل (ج.م)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), enabled = !isSaving, modifier = Modifier.fillMaxWidth())
                                                Button(
                                                    onClick = { viewModel.saveCompanySettings(name, address, p1, p2, fee) },
                                                    enabled = !isSaving,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .heightIn(min = 50.dp)
                                                ) {
                                                    if (isSaving) {
                                                        CircularProgressIndicator(
                                                            modifier = Modifier.size(20.dp),
                                                            color = MaterialTheme.colorScheme.onPrimary,
                                                            strokeWidth = 2.dp
                                                        )
                                                    } else {
                                                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                                        Spacer(Modifier.width(6.dp))
                                                        Text("حفظ إعدادات الشركة")
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    orderToAssign?.let { order ->
                        val activeDrivers = drivers.filter { it.isActive }
                        AlertDialog(
                            onDismissRequest = { orderToAssign = null },
                            title = { Text("إسناد الطلب ${order.trackingCode}") },
                            text = {
                                if (activeDrivers.isEmpty()) {
                                    Text("لا يوجد سائقون نشطون حاليًا. فعّل أو أضف سائقًا من تبويب «السائقون».")
                                } else {
                                    Column(
                                        modifier = Modifier.verticalScroll(rememberScrollState()),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        activeDrivers.forEach { driver ->
                                            OutlinedButton(
                                                onClick = {
                                                    viewModel.assignOrderToDriver(order.id, driver.id)
                                                    orderToAssign = null
                                                },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 48.dp)
                                            ) { Text("${driver.fullName} — ${driver.displayVehicleLabel}") }
                                        }
                                    }
                                }
                            },
                            confirmButton = {},
                            dismissButton = { TextButton(onClick = { orderToAssign = null }) { Text("إلغاء") } }
                        )
                    }

                    commissionStore?.let { store ->
                        var text by remember(store.id) { mutableStateOf(store.commissionPercent.toString()) }
                        AlertDialog(
                            onDismissRequest = { if (!isSaving) commissionStore = null },
                            title = { Text("عمولة ${store.name}") },
                            text = {
                                OutlinedTextField(
                                    text,
                                    { text = it },
                                    label = { Text("النسبة % (للتسوية اليدوية فقط)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    enabled = !isSaving
                                )
                            },
                            confirmButton = {
                                Button(
                                    enabled = !isSaving,
                                    onClick = {
                                        viewModel.setStoreCommission(store.id, text) { commissionStore = null }
                                    }
                                ) { Text("حفظ") }
                            },
                            dismissButton = {
                                TextButton(onClick = { commissionStore = null }, enabled = !isSaving) { Text("إلغاء") }
                            }
                        )
                    }

                    if (showAddStoreDialog) {
                        var n by remember { mutableStateOf("") }
                        var a by remember { mutableStateOf("") }
                        var p by remember { mutableStateOf("") }
                        var d by remember { mutableStateOf("") }
                        var c by remember { mutableStateOf("10") }
                        var approve by remember { mutableStateOf(false) }
                        AlertDialog(
                            onDismissRequest = { if (!isSaving) showAddStoreDialog = false },
                            title = { Text("إضافة محل جديد") },
                            text = {
                                Column(
                                    modifier = Modifier.verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(n, { n = it }, label = { Text("الاسم *") }, singleLine = true, enabled = !isSaving)
                                    OutlinedTextField(a, { a = it }, label = { Text("العنوان *") }, singleLine = true, enabled = !isSaving)
                                    OutlinedTextField(p, { p = it }, label = { Text("الهاتف *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true, enabled = !isSaving)
                                    OutlinedTextField(d, { d = it }, label = { Text("الوصف") }, enabled = !isSaving)
                                    OutlinedTextField(c, { c = it }, label = { Text("العمولة %") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, enabled = !isSaving)
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("موافقة فورية")
                                        Switch(approve, { approve = it }, enabled = !isSaving)
                                    }
                                }
                            },
                            confirmButton = {
                                Button(
                                    enabled = !isSaving,
                                    onClick = {
                                        viewModel.addStore(n, StoreCategory.RESTAURANT, a, p, d, c, approve) {
                                            showAddStoreDialog = false
                                        }
                                    }
                                ) { Text("إضافة") }
                            },
                            dismissButton = {
                                TextButton(onClick = { showAddStoreDialog = false }, enabled = !isSaving) { Text("إلغاء") }
                            }
                        )
                    }

                    if (showDriverDialog) {
                        var userId by remember(editingDriver) { mutableStateOf(editingDriver?.userId ?: "") }
                        var n by remember(editingDriver) { mutableStateOf(editingDriver?.fullName ?: "") }
                        var p by remember(editingDriver) { mutableStateOf(editingDriver?.phone ?: "") }
                        var vehicleType by remember(editingDriver) {
                            mutableStateOf(
                                editingDriver?.vehicleType?.ifBlank { editingDriver?.displayVehicleLabel ?: "دراجة نارية" }
                                    ?: "دراجة نارية"
                            )
                        }
                        var vehicleNumber by remember(editingDriver) { mutableStateOf(editingDriver?.vehicleNumber ?: "") }
                        AlertDialog(
                            onDismissRequest = { if (!isSaving) showDriverDialog = false },
                            title = { Text(if (editingDriver == null) "إضافة سائق جديد" else "تعديل بيانات السائق") },
                            text = {
                                Column(
                                    modifier = Modifier.verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (editingDriver == null && !viewModel.isPreviewMode) {
                                        OutlinedTextField(
                                            value = userId,
                                            onValueChange = { userId = it },
                                            label = { Text("معرّف Neon Auth (userId) *") },
                                            singleLine = true,
                                            enabled = !isSaving
                                        )
                                    }
                                    OutlinedTextField(n, { n = it }, label = { Text("الاسم *") }, singleLine = true, enabled = !isSaving)
                                    OutlinedTextField(p, { p = it }, label = { Text("الهاتف *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true, enabled = !isSaving)
                                    OutlinedTextField(vehicleType, { vehicleType = it }, label = { Text("نوع المركبة") }, singleLine = true, enabled = !isSaving)
                                    OutlinedTextField(vehicleNumber, { vehicleNumber = it }, label = { Text("رقم المركبة (اختياري)") }, singleLine = true, enabled = !isSaving)
                                }
                            },
                            confirmButton = {
                                Button(
                                    enabled = !isSaving,
                                    onClick = {
                                        viewModel.saveDriver(
                                            existingId = editingDriver?.id,
                                            userId = userId,
                                            fullName = n,
                                            phone = p,
                                            vehicleType = vehicleType,
                                            vehicleNumber = vehicleNumber,
                                            onSaved = { showDriverDialog = false }
                                        )
                                    }
                                ) { Text("حفظ") }
                            },
                            dismissButton = {
                                TextButton(onClick = { showDriverDialog = false }, enabled = !isSaving) { Text("إلغاء") }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminStat(label: String, value: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(value, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
