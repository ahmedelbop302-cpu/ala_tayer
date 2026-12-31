package com.altayer.driver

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeliveryDining
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.altayer.core.data.model.OrderStatus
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
import com.altayer.core.ui.theme.StatusErrorContainer
import com.altayer.core.ui.theme.StatusSuccess

class DriverMainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AlTayerTheme(accent = AppAccent.DRIVER) {
                AlTayerDriverApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlTayerDriverApp(viewModel: DriverViewModel = viewModel()) {
    val session by viewModel.session.collectAsStateWithLifecycle()
    val drivers by viewModel.drivers.collectAsStateWithLifecycle()
    val allOrders by viewModel.orders.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val updatingOrderId by viewModel.updatingOrderId.collectAsStateWithLifecycle()
    val isSuspended by viewModel.isSuspended.collectAsStateWithLifecycle()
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
                    .widthIn(max = 860.dp)
            ) {
                StandaloneAppHeader(
                    appTitle = "ع الطاير - السائق",
                    subtitle = "الطلبات المسندة إليك من المدير فقط",
                    badgeLabel = "تطبيق السائق",
                    icon = Icons.Rounded.DeliveryDining,
                    trailingAction = if (session != null) {
                        {
                            Row {
                                if (!viewModel.isPreviewMode) {
                                    IconButton(
                                        onClick = viewModel::refreshOrders,
                                        enabled = !isRefreshing,
                                        modifier = Modifier.testTag("driver_refresh_button")
                                    ) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = "تحديث الطلبات")
                                    }
                                }
                                IconButton(
                                    onClick = viewModel::signOut,
                                    modifier = Modifier.testTag("driver_logout_button")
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

                val currentSession = session
                if (currentSession == null || currentSession.driverId == null) {
                    SecureLoginCard(
                        title = "دخول السائق",
                        subtitle = "يرى السائق الطلبات التي وزّعها المدير عليه فقط.",
                        isLoading = isLoading,
                        onServerLogin = viewModel::loginWithServer,
                        previewContent = if (viewModel.isPreviewMode) {
                            {
                                Text(
                                    "معاينة بدون خادم — اختر سائقًا:",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                drivers.forEach { driver ->
                                    OutlinedButton(
                                        onClick = { viewModel.enterPreview(driver.id) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                    ) {
                                        Text("${driver.fullName} (${if (driver.isActive) "نشط" else "موقوف"})")
                                    }
                                }
                            }
                        } else null
                    )
                } else {
                    val assignedOrders = remember(allOrders, currentSession.driverId, currentSession.isPreviewSession) {
                        if (currentSession.isPreviewSession) {
                            allOrders.filter { it.assignedDriverId == currentSession.driverId }
                        } else {
                            // Server /api/driver/orders already strictly scopes by JWT driver_user_id.
                            allOrders
                        }
                    }

                    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("مرحبًا، ${currentSession.displayName}", style = MaterialTheme.typography.titleMedium)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                DriverStatPill("المسندة", assignedOrders.size.toString())
                                DriverStatPill(
                                    "في الطريق",
                                    assignedOrders.count { it.status == OrderStatus.OUT_FOR_DELIVERY }.toString()
                                )
                                DriverStatPill(
                                    "تم التوصيل",
                                    assignedOrders.count { it.status == OrderStatus.DELIVERED }.toString()
                                )
                            }
                        }
                    }

                    if (isSuspended) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            color = StatusErrorContainer,
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Block, contentDescription = null, tint = StatusError)
                                Column {
                                    Text(
                                        "حساب السائق موقوف مؤقتًا",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = StatusError,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        "تواصل مع الإدارة لإعادة تفعيل الحساب.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = StatusError
                                    )
                                }
                            }
                        }
                    } else {
                        PullToRefreshBox(
                            isRefreshing = isRefreshing,
                            onRefresh = viewModel::refreshOrders,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (assignedOrders.isEmpty()) {
                                LazyColumn(modifier = Modifier.fillMaxSize()) {
                                    item {
                                        EmptyStatePanel(
                                            icon = Icons.Rounded.DeliveryDining,
                                            title = "لا توجد طلبات مسندة إليك حاليًا",
                                            subtitle = "ستظهر الطلبات هنا فور إسنادها من المدير يدويًا. اسحب للأسفل للتحديث."
                                        )
                                    }
                                }
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(assignedOrders, key = { it.id }) { order ->
                                        val isBusy = updatingOrderId == order.id
                                        Card(
                                            shape = RoundedCornerShape(20.dp),
                                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(16.dp),
                                                verticalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Row(
                                                    Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text("طلب ${order.trackingCode}", style = MaterialTheme.typography.titleLarge)
                                                    OrderStatusBadge(order.status)
                                                }
                                                if (!order.assignedByAdminName.isNullOrBlank() || !order.assignedAt.isNullOrBlank()) {
                                                    Surface(
                                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                                        shape = RoundedCornerShape(10.dp)
                                                    ) {
                                                        Text(
                                                            buildString {
                                                                append("إسناد الإدارة")
                                                                if (!order.assignedByAdminName.isNullOrBlank()) append(": ${order.assignedByAdminName}")
                                                                if (!order.assignedAt.isNullOrBlank()) append(" • ${order.assignedAt}")
                                                            },
                                                            style = MaterialTheme.typography.bodySmall,
                                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                                        )
                                                    }
                                                }
                                                HorizontalDivider()
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.Storefront,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(18.dp),
                                                        tint = MaterialTheme.colorScheme.secondary
                                                    )
                                                    Text("الاستلام: ${order.storeName} (${order.pickupAddress})")
                                                }
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.LocationOn,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(18.dp),
                                                        tint = MaterialTheme.colorScheme.primary
                                                    )
                                                    Text("التوصيل: ${order.deliveryAddress}", fontWeight = FontWeight.SemiBold)
                                                }
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(Icons.Rounded.Person, contentDescription = null, modifier = Modifier.size(18.dp))
                                                    Text("العميل: ${order.displayCustomerName}")
                                                }
                                                if (order.notes.isNotBlank()) {
                                                    Surface(
                                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                                        shape = RoundedCornerShape(10.dp)
                                                    ) {
                                                        Text(
                                                            "ملاحظات: ${order.notes}",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                                        )
                                                    }
                                                }
                                                if (order.customerPhone.isNotBlank()) {
                                                    OutlinedButton(
                                                        onClick = { dialPhone(context, order.customerPhone) },
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .heightIn(min = 48.dp)
                                                    ) {
                                                        Icon(Icons.Rounded.Phone, contentDescription = null, modifier = Modifier.size(18.dp))
                                                        Spacer(Modifier.width(6.dp))
                                                        Text("اتصال بالعميل: ${order.customerPhone}")
                                                    }
                                                }
                                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                    Text("المبلغ المطلوب تحصيله")
                                                    Text(
                                                        formatEgp(order.grandTotal),
                                                        style = MaterialTheme.typography.titleMedium,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                                when (order.status) {
                                                    OrderStatus.PENDING_STORE,
                                                    OrderStatus.PREPARING,
                                                    OrderStatus.READY_FOR_PICKUP -> Button(
                                                        onClick = { viewModel.updateOrderStatus(order.id, OrderStatus.OUT_FOR_DELIVERY) },
                                                        enabled = !isBusy,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .heightIn(min = 48.dp)
                                                    ) {
                                                        if (isBusy) {
                                                            CircularProgressIndicator(
                                                                modifier = Modifier.size(20.dp),
                                                                color = MaterialTheme.colorScheme.onPrimary,
                                                                strokeWidth = 2.dp
                                                            )
                                                        } else {
                                                            Text("استلمت الطلب — في الطريق للعميل")
                                                        }
                                                    }
                                                    OrderStatus.OUT_FOR_DELIVERY -> Button(
                                                        onClick = { viewModel.updateOrderStatus(order.id, OrderStatus.DELIVERED) },
                                                        enabled = !isBusy,
                                                        colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess),
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .heightIn(min = 48.dp)
                                                    ) {
                                                        if (isBusy) {
                                                            CircularProgressIndicator(
                                                                modifier = Modifier.size(20.dp),
                                                                color = MaterialTheme.colorScheme.onPrimary,
                                                                strokeWidth = 2.dp
                                                            )
                                                        } else {
                                                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                                            Spacer(Modifier.width(6.dp))
                                                            Text("تم التوصيل")
                                                        }
                                                    }
                                                    else -> Unit
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DriverStatPill(label: String, value: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
            Text(value, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
