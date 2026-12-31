package com.altayer.shop

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.altayer.core.R as CoreR
import com.altayer.core.data.model.DeliveryOrder
import com.altayer.core.data.model.OrderStatus
import com.altayer.core.data.model.Product
import com.altayer.core.data.model.UiMessage
import com.altayer.core.ui.components.DeliveryAsyncImage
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

class ShopMainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AlTayerTheme(accent = AppAccent.SHOP) {
                AlTayerShopApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlTayerShopApp(viewModel: ShopViewModel = viewModel()) {
    val session by viewModel.session.collectAsStateWithLifecycle()
    val stores by viewModel.stores.collectAsStateWithLifecycle()
    val allProducts by viewModel.products.collectAsStateWithLifecycle()
    val allOrders by viewModel.orders.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val isSavingProduct by viewModel.isSavingProduct.collectAsStateWithLifecycle()
    val updatingOrderId by viewModel.updatingOrderId.collectAsStateWithLifecycle()
    val deletingProductId by viewModel.deletingProductId.collectAsStateWithLifecycle()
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
    var editingProduct by remember { mutableStateOf<Product?>(null) }
    var showProductDialog by remember { mutableStateOf(false) }
    var productToDelete by remember { mutableStateOf<Product?>(null) }
    var orderToReject by remember { mutableStateOf<DeliveryOrder?>(null) }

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
        },
        floatingActionButton = {
            if (session != null && activeTab == 1) {
                FloatingActionButton(
                    onClick = {
                        editingProduct = null
                        showProductDialog = true
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("shop_add_product_fab")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "إضافة منتج")
                }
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
                    appTitle = "ع الطاير - المحل",
                    subtitle = "إدارة المنتجات والطلبات الخاصة بمحلّك فقط",
                    badgeLabel = "تطبيق المحل",
                    icon = Icons.Rounded.Storefront,
                    trailingAction = if (session != null) {
                        {
                            Row {
                                if (!viewModel.isPreviewMode) {
                                    IconButton(
                                        onClick = viewModel::refreshData,
                                        enabled = !isRefreshing,
                                        modifier = Modifier.testTag("shop_refresh_button")
                                    ) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = "تحديث")
                                    }
                                }
                                IconButton(
                                    onClick = viewModel::signOut,
                                    modifier = Modifier.testTag("shop_logout_button")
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
                if (currentSession == null || currentSession.storeId == null) {
                    SecureLoginCard(
                        title = "دخول صاحب المحل",
                        subtitle = "كل محل معزول تمامًا ولا يرى بيانات محلات أخرى.",
                        isLoading = isLoading,
                        onServerLogin = viewModel::loginWithServer,
                        previewContent = if (viewModel.isPreviewMode) {
                            {
                                Text(
                                    "معاينة بدون خادم — اختر محلًا:",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                stores.forEach { store ->
                                    OutlinedButton(
                                        onClick = { viewModel.enterPreview(store.id) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                    ) {
                                        Text(if (store.isApproved) store.name else "${store.name} (بانتظار الموافقة)")
                                    }
                                }
                            }
                        } else null
                    )
                } else {
                    val currentStore = stores.find { it.id == currentSession.storeId }
                    val storeName = currentStore?.name ?: currentSession.displayName
                    val storeFallbackRes = currentStore?.resolvedBannerRes()
                        ?: CoreR.drawable.img_store_restaurant_1798692515173
                    val myProducts = remember(allProducts, currentSession.storeId, currentSession.isPreviewSession) {
                        if (currentSession.isPreviewSession) allProducts.filter { it.storeId == currentSession.storeId }
                        else allProducts
                    }
                    val myOrders = remember(allOrders, currentSession.storeId, currentSession.isPreviewSession) {
                        if (currentSession.isPreviewSession) allOrders.filter { it.storeId == currentSession.storeId }
                        else allOrders
                    }

                    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(storeName, style = MaterialTheme.typography.titleMedium)
                                    val sub = if (currentStore != null) {
                                        "عمولة الشركة: ${currentStore.commissionPercent}% (لا تُخصم تلقائيًا)"
                                    } else {
                                        "متصل بخادم Neon PostgreSQL • بيانات محلّك معزولة"
                                    }
                                    Text(
                                        sub,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Surface(
                                    color = if (currentStore?.isApproved != false) StatusSuccessContainer
                                    else MaterialTheme.colorScheme.tertiaryContainer,
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Text(
                                        if (currentStore?.isApproved != false) "معتمد" else "بانتظار الموافقة",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (currentStore?.isApproved != false) StatusSuccess
                                        else MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                                if (currentSession.isPreviewSession && currentStore != null) {
                                    Spacer(Modifier.width(8.dp))
                                    Switch(
                                        checked = currentStore.isOpen,
                                        onCheckedChange = { viewModel.toggleStoreOpen() }
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ShopStatPill("إجمالي الطلبات", myOrders.size.toString())
                                ShopStatPill(
                                    "بانتظار القبول",
                                    myOrders.count { it.status == OrderStatus.PENDING_STORE }.toString()
                                )
                                ShopStatPill(
                                    "قيد التجهيز",
                                    myOrders.count { it.status == OrderStatus.PREPARING }.toString()
                                )
                                ShopStatPill("المنتجات", myProducts.size.toString())
                            }
                        }
                    }

                    TabRow(selectedTabIndex = activeTab) {
                        Tab(
                            selected = activeTab == 0,
                            onClick = { activeTab = 0 },
                            modifier = Modifier.testTag("shop_tab_orders"),
                            text = { Text("الطلبات (${myOrders.size})") }
                        )
                        Tab(
                            selected = activeTab == 1,
                            onClick = { activeTab = 1 },
                            modifier = Modifier.testTag("shop_tab_products"),
                            text = { Text("المنتجات (${myProducts.size})") }
                        )
                    }

                    PullToRefreshBox(
                        isRefreshing = isRefreshing,
                        onRefresh = viewModel::refreshData,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (activeTab == 0) {
                            if (myOrders.isEmpty()) {
                                LazyColumn(modifier = Modifier.fillMaxSize()) {
                                    item {
                                        EmptyStatePanel(
                                            Icons.Rounded.ReceiptLong,
                                            "لا توجد طلبات حاليًا",
                                            "ستظهر هنا طلبات هذا المحل فقط. اسحب للأسفل للتحديث."
                                        )
                                    }
                                }
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(myOrders, key = { it.id }) { order ->
                                        val isBusy = updatingOrderId == order.id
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
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text("طلب ${order.trackingCode}", style = MaterialTheme.typography.titleMedium)
                                                        Text(
                                                            "${order.displayCustomerName} • ${order.createdAt}",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    OrderStatusBadge(order.status)
                                                }
                                                if (order.deliveryAddress.isNotBlank()) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        Icon(
                                                            Icons.Rounded.LocationOn,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                        Text(order.deliveryAddress, style = MaterialTheme.typography.bodySmall)
                                                    }
                                                }
                                                if (order.notes.isNotBlank()) {
                                                    Surface(
                                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                                        shape = RoundedCornerShape(10.dp)
                                                    ) {
                                                        Text(
                                                            "ملاحظات العميل: ${order.notes}",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                                        )
                                                    }
                                                }
                                                HorizontalDivider()
                                                if (order.items.isNotEmpty()) {
                                                    order.items.forEach {
                                                        Row(
                                                            Modifier.fillMaxWidth(),
                                                            horizontalArrangement = Arrangement.SpaceBetween
                                                        ) {
                                                            Text("${it.productName} × ${it.quantity}")
                                                            Text(formatEgp(it.total))
                                                        }
                                                    }
                                                }
                                                Row(
                                                    Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text("قيمة الطلب")
                                                    Text(
                                                        formatEgp(order.subtotal),
                                                        style = MaterialTheme.typography.titleMedium,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        fontWeight = FontWeight.Bold
                                                    )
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
                                                when (order.status) {
                                                    OrderStatus.PENDING_STORE -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        Button(
                                                            onClick = { viewModel.updateOrderStatus(order.id, OrderStatus.PREPARING) },
                                                            enabled = !isBusy,
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .heightIn(min = 48.dp)
                                                        ) {
                                                            if (isBusy) {
                                                                CircularProgressIndicator(
                                                                    modifier = Modifier.size(18.dp),
                                                                    color = MaterialTheme.colorScheme.onPrimary,
                                                                    strokeWidth = 2.dp
                                                                )
                                                            } else {
                                                                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                                                Spacer(Modifier.width(4.dp))
                                                                Text("قبول وتجهيز")
                                                            }
                                                        }
                                                        OutlinedButton(
                                                            onClick = { orderToReject = order },
                                                            enabled = !isBusy,
                                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusError),
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .heightIn(min = 48.dp)
                                                        ) {
                                                            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                                                            Spacer(Modifier.width(4.dp))
                                                            Text("رفض")
                                                        }
                                                    }
                                                    OrderStatus.PREPARING -> Button(
                                                        onClick = { viewModel.updateOrderStatus(order.id, OrderStatus.READY_FOR_PICKUP) },
                                                        enabled = !isBusy,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .heightIn(min = 48.dp)
                                                    ) {
                                                        if (isBusy) {
                                                            CircularProgressIndicator(
                                                                modifier = Modifier.size(18.dp),
                                                                color = MaterialTheme.colorScheme.onPrimary,
                                                                strokeWidth = 2.dp
                                                            )
                                                        } else {
                                                            Text("جاهز للاستلام")
                                                        }
                                                    }
                                                    else -> Unit
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            if (myProducts.isEmpty()) {
                                LazyColumn(modifier = Modifier.fillMaxSize()) {
                                    item {
                                        EmptyStatePanel(
                                            Icons.Rounded.Inventory2,
                                            "لا توجد منتجات بعد",
                                            "اضغط زر + لإضافة منتجاتك وعرضها للعملاء في دراو."
                                        )
                                    }
                                }
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 92.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    items(myProducts, key = { it.id }) { product ->
                                        Card(
                                            shape = RoundedCornerShape(16.dp),
                                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                DeliveryAsyncImage(
                                                    imageUriOrUrl = product.localImageUri ?: product.imageUrl,
                                                    fallbackRes = storeFallbackRes,
                                                    contentDescription = product.name,
                                                    modifier = Modifier
                                                        .size(64.dp)
                                                        .clip(RoundedCornerShape(12.dp))
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        product.name,
                                                        style = MaterialTheme.typography.titleMedium,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        Text(
                                                            formatEgp(product.price),
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.primary,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                        Text(
                                                            if (product.isAvailable) "متوفر" else "غير متوفر",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = if (product.isAvailable) StatusSuccess else StatusError
                                                        )
                                                    }
                                                }
                                                IconButton(
                                                    onClick = {
                                                        editingProduct = product
                                                        showProductDialog = true
                                                    }
                                                ) {
                                                    Icon(Icons.Rounded.Edit, contentDescription = "تعديل")
                                                }
                                                IconButton(
                                                    onClick = { productToDelete = product },
                                                    enabled = deletingProductId != product.id
                                                ) {
                                                    if (deletingProductId == product.id) {
                                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                                    } else {
                                                        Icon(Icons.Rounded.Delete, contentDescription = "حذف", tint = StatusError)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (showProductDialog) {
                        ShopProductDialog(
                            existing = editingProduct,
                            fallbackRes = storeFallbackRes,
                            isSaving = isSavingProduct,
                            isPreviewMode = viewModel.isPreviewMode,
                            onDismiss = { if (!isSavingProduct) showProductDialog = false },
                            onSave = { n, d, p, avail, imgUrl, uri ->
                                viewModel.saveProduct(
                                    existingId = editingProduct?.id,
                                    name = n,
                                    description = d,
                                    priceText = p,
                                    isAvailable = avail,
                                    imageUrlInput = imgUrl,
                                    localImageUri = uri,
                                    onSaved = { showProductDialog = false }
                                )
                            }
                        )
                    }

                    productToDelete?.let { product ->
                        AlertDialog(
                            onDismissRequest = { productToDelete = null },
                            title = { Text("حذف المنتج؟") },
                            text = { Text("هل تريد حذف «${product.name}» نهائيًا من قائمة منتجاتك؟") },
                            confirmButton = {
                                Button(
                                    onClick = {
                                        viewModel.deleteProduct(product.id)
                                        productToDelete = null
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = StatusError)
                                ) { Text("حذف") }
                            },
                            dismissButton = {
                                TextButton(onClick = { productToDelete = null }) { Text("إلغاء") }
                            }
                        )
                    }

                    orderToReject?.let { order ->
                        AlertDialog(
                            onDismissRequest = { orderToReject = null },
                            title = { Text("رفض الطلب ${order.trackingCode}؟") },
                            text = { Text("سيتم إبلاغ العميل والإدارة برفض هذا الطلب.") },
                            confirmButton = {
                                Button(
                                    onClick = {
                                        viewModel.updateOrderStatus(order.id, OrderStatus.REJECTED)
                                        orderToReject = null
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = StatusError)
                                ) { Text("تأكيد الرفض") }
                            },
                            dismissButton = {
                                TextButton(onClick = { orderToReject = null }) { Text("إلغاء") }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShopStatPill(label: String, value: String) {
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

@Composable
private fun ShopProductDialog(
    existing: Product?,
    fallbackRes: Int,
    isSaving: Boolean,
    isPreviewMode: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, String, Boolean, String?, String?) -> Unit
) {
    var name by remember(existing) { mutableStateOf(existing?.name ?: "") }
    var desc by remember(existing) { mutableStateOf(existing?.description ?: "") }
    var price by remember(existing) {
        mutableStateOf(
            existing?.price?.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() } ?: ""
        )
    }
    var imageUrl by remember(existing) { mutableStateOf(existing?.imageUrl ?: "") }
    var available by remember(existing) { mutableStateOf(existing?.isAvailable ?: true) }
    var pickedUri by remember(existing) { mutableStateOf(existing?.localImageUri) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) pickedUri = uri.toString()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "إضافة منتج" else "تعديل منتج") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isPreviewMode) {
                    OutlinedButton(
                        onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (pickedUri == null) "اختيار صورة (معاينة محلية)" else "تغيير الصورة")
                    }
                    if (pickedUri != null) {
                        DeliveryAsyncImage(
                            pickedUri,
                            fallbackRes,
                            "معاينة",
                            Modifier
                                .fillMaxWidth()
                                .height(100.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("اسم المنتج *") },
                    singleLine = true,
                    enabled = !isSaving,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("الوصف") },
                    enabled = !isSaving,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = price,
                    onValueChange = { price = it },
                    label = { Text("السعر (ج.م) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    enabled = !isSaving,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = imageUrl,
                    onValueChange = { imageUrl = it },
                    label = { Text("رابط صورة المنتج (اختياري)") },
                    placeholder = { Text("https://...") },
                    leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null) },
                    singleLine = true,
                    enabled = !isSaving,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("متوفر للطلب")
                    Switch(available, { available = it }, enabled = !isSaving)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, desc, price, available, imageUrl, pickedUri) },
                enabled = !isSaving,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text("حفظ")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) { Text("إلغاء") }
        }
    )
}
