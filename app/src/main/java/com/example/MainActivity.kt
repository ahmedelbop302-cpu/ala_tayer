package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.altayer.core.data.model.UiMessage
import com.altayer.core.ui.components.PreviewModeNoticeBanner
import com.altayer.core.ui.components.StandaloneAppHeader
import com.altayer.core.ui.theme.AlTayerTheme
import com.altayer.core.ui.theme.AppAccent
import com.altayer.core.ui.theme.StatusError
import com.altayer.core.ui.theme.StatusSuccess
import com.example.customer.CustomerPortalScreen
import com.example.customer.CustomerViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AlTayerTheme(accent = AppAccent.CUSTOMER) {
                AlTayerCustomerApp()
            }
        }
    }
}

@Composable
fun AlTayerCustomerApp(viewModel: CustomerViewModel = viewModel()) {
    val companySettings by viewModel.companySettings.collectAsStateWithLifecycle()
    val stores by viewModel.visibleStores.collectAsStateWithLifecycle()
    val visibleProducts by viewModel.visibleProducts.collectAsStateWithLifecycle()
    val allProducts by viewModel.allProducts.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedStore by viewModel.selectedStore.collectAsStateWithLifecycle()
    val cartStore by viewModel.cartStore.collectAsStateWithLifecycle()
    val cartItems by viewModel.cartItems.collectAsStateWithLifecycle()
    val cartSubtotal by viewModel.cartSubtotal.collectAsStateWithLifecycle()
    val cartCount by viewModel.cartCount.collectAsStateWithLifecycle()
    val pendingCartSwitch by viewModel.pendingCartSwitch.collectAsStateWithLifecycle()
    val isLoadingCatalog by viewModel.isLoadingCatalog.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val catalogError by viewModel.catalogError.collectAsStateWithLifecycle()
    val loadingStoreProductsId by viewModel.loadingStoreProductsId.collectAsStateWithLifecycle()
    val isSubmittingOrder by viewModel.isSubmittingOrder.collectAsStateWithLifecycle()
    val trackingQuery by viewModel.trackingQuery.collectAsStateWithLifecycle()
    val trackedOrders by viewModel.trackedOrders.collectAsStateWithLifecycle()
    val recentTrackingCodes by viewModel.recentTrackingCodes.collectAsStateWithLifecycle()
    val isTrackingLoading by viewModel.isTrackingLoading.collectAsStateWithLifecycle()
    val trackingError by viewModel.trackingError.collectAsStateWithLifecycle()
    val uiMessage by viewModel.uiMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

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
                    .widthIn(max = 900.dp)
            ) {
                StandaloneAppHeader(
                    appTitle = companySettings.companyName,
                    subtitle = companySettings.address,
                    badgeLabel = "تطبيق العميل",
                    icon = Icons.Rounded.ShoppingBag,
                    trailingAction = if (!viewModel.isPreviewMode) {
                        {
                            IconButton(
                                onClick = { viewModel.refreshFromServer(isManualRefresh = true) },
                                enabled = !isRefreshing && !isLoadingCatalog,
                                modifier = Modifier.testTag("header_refresh_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "تحديث المتاجر والمنتجات"
                                )
                            }
                        }
                    } else null
                )
                if (viewModel.isPreviewMode) {
                    PreviewModeNoticeBanner(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }
                CustomerPortalScreen(
                    companySettings = companySettings,
                    stores = stores,
                    visibleProducts = visibleProducts,
                    allProducts = allProducts,
                    selectedCategory = selectedCategory,
                    searchQuery = searchQuery,
                    selectedStore = selectedStore,
                    cartStore = cartStore,
                    cartItems = cartItems,
                    cartSubtotal = cartSubtotal,
                    cartCount = cartCount,
                    pendingCartSwitch = pendingCartSwitch,
                    isLoadingCatalog = isLoadingCatalog,
                    isRefreshing = isRefreshing,
                    catalogError = catalogError,
                    loadingStoreProductsId = loadingStoreProductsId,
                    isSubmittingOrder = isSubmittingOrder,
                    isPreviewMode = viewModel.isPreviewMode,
                    trackingQuery = trackingQuery,
                    trackedOrders = trackedOrders,
                    recentTrackingCodes = recentTrackingCodes,
                    isTrackingLoading = isTrackingLoading,
                    trackingError = trackingError,
                    events = viewModel.events,
                    onSelectCategory = viewModel::selectCategory,
                    onSearchChange = viewModel::updateSearchQuery,
                    onRefreshCatalog = { viewModel.refreshFromServer(isManualRefresh = true) },
                    onOpenStore = viewModel::openStore,
                    onCloseStore = viewModel::closeStore,
                    onAddToCart = viewModel::addToCart,
                    onDecrementCartItem = viewModel::decrementCartItem,
                    onClearCart = viewModel::clearCart,
                    onConfirmCartSwitch = viewModel::confirmCartSwitch,
                    onDismissCartSwitch = viewModel::dismissCartSwitch,
                    onSubmitOrder = viewModel::submitOrder,
                    onTrackingQueryChange = viewModel::updateTrackingQuery,
                    onRefreshTracking = viewModel::refreshTracking,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
