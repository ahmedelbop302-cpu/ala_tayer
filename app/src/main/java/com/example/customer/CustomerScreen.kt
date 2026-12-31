package com.example.customer

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.altayer.core.data.model.CartItem
import com.altayer.core.data.model.CompanySettings
import com.altayer.core.data.model.DeliveryOrder
import com.altayer.core.data.model.Product
import com.altayer.core.data.model.Store
import com.altayer.core.data.model.StoreCategory
import com.altayer.core.ui.components.formatEgp
import kotlinx.coroutines.flow.SharedFlow

private data class CustomerNavItem(
    val index: Int,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val customerNavItems = listOf(
    CustomerNavItem(0, "المتاجر", Icons.Rounded.Storefront, Icons.Outlined.Storefront),
    CustomerNavItem(1, "السلة", Icons.Rounded.ShoppingCart, Icons.Outlined.ShoppingCart),
    CustomerNavItem(2, "طلباتي", Icons.Rounded.ReceiptLong, Icons.Outlined.ReceiptLong)
)

@Composable
fun CustomerPortalScreen(
    companySettings: CompanySettings,
    stores: List<Store>,
    visibleProducts: List<Product>,
    allProducts: List<Product>,
    selectedCategory: StoreCategory,
    searchQuery: String,
    selectedStore: Store?,
    cartStore: Store?,
    cartItems: List<CartItem>,
    cartSubtotal: Double,
    cartCount: Int,
    pendingCartSwitch: PendingCartSwitch?,
    isLoadingCatalog: Boolean,
    isRefreshing: Boolean,
    catalogError: String?,
    loadingStoreProductsId: String?,
    isSubmittingOrder: Boolean,
    isPreviewMode: Boolean,
    trackingQuery: String,
    trackedOrders: List<DeliveryOrder>,
    recentTrackingCodes: List<String>,
    isTrackingLoading: Boolean,
    trackingError: String?,
    events: SharedFlow<CustomerEvent>,
    onSelectCategory: (StoreCategory) -> Unit,
    onSearchChange: (String) -> Unit,
    onRefreshCatalog: () -> Unit,
    onOpenStore: (String) -> Unit,
    onCloseStore: () -> Unit,
    onAddToCart: (Product) -> Unit,
    onDecrementCartItem: (String) -> Unit,
    onClearCart: () -> Unit,
    onConfirmCartSwitch: () -> Unit,
    onDismissCartSwitch: () -> Unit,
    onSubmitOrder: (pickup: String, delivery: String, name: String, phone: String, notes: String) -> Unit,
    onTrackingQueryChange: (String) -> Unit,
    onRefreshTracking: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeTab by rememberSaveable { mutableIntStateOf(0) }

    // Switch to the Tracking tab ONLY after the order is confirmed by the Neon server (or preview handler).
    LaunchedEffect(events) {
        events.collect { event ->
            if (event is CustomerEvent.OrderPlaced) {
                activeTab = 2
            }
        }
    }

    if (selectedStore != null && activeTab == 0) {
        BackHandler { onCloseStore() }
    } else if (activeTab != 0) {
        BackHandler { activeTab = 0 }
    }

    if (pendingCartSwitch != null) {
        CartStoreSwitchDialog(
            pendingSwitch = pendingCartSwitch,
            onConfirm = onConfirmCartSwitch,
            onDismiss = onDismissCartSwitch
        )
    }

    val contentPane: @Composable (Modifier) -> Unit = { paneModifier ->
        Box(modifier = paneModifier.fillMaxSize()) {
            when (activeTab) {
                0 -> {
                    if (selectedStore != null) {
                        StoreDetailsContent(
                            store = selectedStore,
                            products = allProducts.filter { it.storeId == selectedStore.id },
                            isLoadingProducts = loadingStoreProductsId == selectedStore.id,
                            cartItems = cartItems,
                            onBack = onCloseStore,
                            onAddToCart = onAddToCart,
                            onDecrementCartItem = onDecrementCartItem
                        )
                    } else {
                        CustomerBrowseContent(
                            companySettings = companySettings,
                            stores = stores,
                            products = visibleProducts,
                            allProducts = allProducts,
                            cartItems = cartItems,
                            selectedCategory = selectedCategory,
                            searchQuery = searchQuery,
                            isLoading = isLoadingCatalog,
                            isRefreshing = isRefreshing,
                            catalogError = catalogError,
                            onSelectCategory = onSelectCategory,
                            onSearchChange = onSearchChange,
                            onRefresh = onRefreshCatalog,
                            onOpenStore = onOpenStore,
                            onAddToCart = onAddToCart,
                            onDecrementCartItem = onDecrementCartItem
                        )
                    }
                }
                1 -> CustomerCartCheckoutContent(
                    companySettings = companySettings,
                    currentStore = cartStore,
                    cartItems = cartItems,
                    cartSubtotal = cartSubtotal,
                    isSubmitting = isSubmittingOrder,
                    isPreviewMode = isPreviewMode,
                    onAddToCart = onAddToCart,
                    onDecrementCartItem = onDecrementCartItem,
                    onClearCart = onClearCart,
                    onSubmitOrder = onSubmitOrder,
                    onBrowseClick = { activeTab = 0 }
                )
                2 -> CustomerTrackingContent(
                    trackingQuery = trackingQuery,
                    trackedOrders = trackedOrders,
                    recentTrackingCodes = recentTrackingCodes,
                    isPreviewMode = isPreviewMode,
                    isTrackingLoading = isTrackingLoading,
                    trackingError = trackingError,
                    onQueryChange = onTrackingQueryChange,
                    onRefreshTracking = onRefreshTracking
                )
            }

            AnimatedVisibility(
                visible = activeTab == 0 && cartCount > 0,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { activeTab = 1 }
                        .testTag("floating_cart_button"),
                    color = MaterialTheme.colorScheme.primary,
                    shadowElevation = 6.dp,
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.22f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    cartCount.toString(),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                "عرض السلة وإرسال الطلب",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            formatEgp(cartSubtotal),
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp
        if (useRail) {
            Row(modifier = Modifier.fillMaxSize()) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxHeight()
                ) {
                    customerNavItems.forEach { item ->
                        val selected = activeTab == item.index
                        NavigationRailItem(
                            selected = selected,
                            onClick = { activeTab = item.index },
                            modifier = Modifier.testTag("customer_tab_${item.index}"),
                            icon = {
                                NavIconWithBadge(item, selected, cartCount)
                            },
                            label = {
                                Text(item.label, style = MaterialTheme.typography.labelMedium)
                            }
                        )
                    }
                }
                contentPane(Modifier.weight(1f))
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                contentPane(Modifier.weight(1f))
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 4.dp,
                    modifier = Modifier.navigationBarsPadding()
                ) {
                    customerNavItems.forEach { item ->
                        val selected = activeTab == item.index
                        NavigationBarItem(
                            selected = selected,
                            onClick = { activeTab = item.index },
                            modifier = Modifier.testTag("customer_tab_${item.index}"),
                            icon = {
                                NavIconWithBadge(item, selected, cartCount)
                            },
                            label = {
                                Text(item.label, style = MaterialTheme.typography.labelMedium)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NavIconWithBadge(
    item: CustomerNavItem,
    selected: Boolean,
    cartCount: Int
) {
    val iconVector = if (selected) item.selectedIcon else item.unselectedIcon
    if (item.index == 1 && cartCount > 0) {
        BadgedBox(
            badge = {
                Badge(containerColor = MaterialTheme.colorScheme.primary) {
                    Text(cartCount.toString())
                }
            }
        ) {
            Icon(iconVector, contentDescription = item.label)
        }
    } else {
        Icon(iconVector, contentDescription = item.label)
    }
}
