package com.example.customer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeliveryDining
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.altayer.core.data.model.DeliveryOrder
import com.altayer.core.ui.components.EmptyStatePanel
import com.altayer.core.ui.components.OrderStatusBadge
import com.altayer.core.ui.components.OrderStatusStepper
import com.altayer.core.ui.components.formatEgp

@Composable
internal fun CustomerTrackingContent(
    trackingQuery: String,
    trackedOrders: List<DeliveryOrder>,
    recentTrackingCodes: List<String>,
    isPreviewMode: Boolean,
    isTrackingLoading: Boolean,
    trackingError: String?,
    onQueryChange: (String) -> Unit,
    onRefreshTracking: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "tracking_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("متابعة حالة الطلب", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "أدخل كود المتابعة أو رقم الهاتف لمعرفة آخر تحديث لطلبك.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (trackingQuery.isNotBlank() && !isPreviewMode) {
                    IconButton(
                        onClick = onRefreshTracking,
                        enabled = !isTrackingLoading,
                        modifier = Modifier.testTag("refresh_tracking_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "تحديث حالة الطلب")
                    }
                }
            }
        }

        item(key = "tracking_search") {
            OutlinedTextField(
                value = trackingQuery,
                onValueChange = onQueryChange,
                label = { Text("كود الطلب (مثال: AT-4821) أو رقم الهاتف") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (isTrackingLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp
                        )
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tracking_search_input")
            )
        }

        val quickCodes = buildList {
            addAll(recentTrackingCodes)
            if (isPreviewMode && "AT-4821" !in this) add("AT-4821")
        }
        if (quickCodes.isNotEmpty()) {
            item(key = "quick_tracking_chips") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickCodes.forEach { code ->
                        OutlinedButton(
                            onClick = { onQueryChange(code) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(if (isPreviewMode && code == "AT-4821" && code !in recentTrackingCodes) "مثال: $code" else code)
                        }
                    }
                }
            }
        }

        if (trackingError != null) {
            item(key = "tracking_error") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                        Text(
                            trackingError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
        }

        if (trackingQuery.isBlank()) {
            item(key = "tracking_prompt") {
                EmptyStatePanel(
                    icon = Icons.Rounded.ReceiptLong,
                    title = "ابحث عن طلبك",
                    subtitle = "بعد إرسال الطلب ستظهر لك رسالة بكود المتابعة، أو ابحث برقم هاتفك."
                )
            }
        } else if (!isTrackingLoading && trackedOrders.isEmpty() && trackingError == null) {
            item(key = "tracking_empty") {
                EmptyStatePanel(
                    icon = Icons.Rounded.ReceiptLong,
                    title = "لم يتم العثور على طلب",
                    subtitle = "تأكد من كتابة كود الطلب أو رقم الهاتف بشكل صحيح."
                )
            }
        } else {
            items(trackedOrders, key = { it.id }) { order ->
                TrackedOrderCard(order = order)
            }
        }
    }
}

@Composable
private fun TrackedOrderCard(order: DeliveryOrder) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tracked_order_${order.id}"),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("طلب ${order.trackingCode}", style = MaterialTheme.typography.titleLarge)
                    val subtitle = listOfNotNull(
                        order.storeName.takeIf { it.isNotBlank() },
                        order.createdAt.takeIf { it.isNotBlank() }
                    ).joinToString(" • ")
                    if (subtitle.isNotBlank()) {
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                OrderStatusBadge(order.status)
            }

            OrderStatusStepper(order.status)

            if (order.items.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        order.items.forEach { line ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "${line.quantity}× ${line.productName}",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    formatEgp(line.total),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            if (order.deliveryAddress.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Rounded.LocationOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text("التوصيل إلى: ${order.deliveryAddress}", style = MaterialTheme.typography.bodyMedium)
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    Icons.Rounded.DeliveryDining,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = if (!order.assignedDriverName.isNullOrBlank()) {
                        "المندوب: ${order.assignedDriverName}"
                    } else {
                        "لم يتم إسناد مندوب بعد من الإدارة."
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("الإجمالي مع التوصيل", style = MaterialTheme.typography.titleSmall)
                Text(
                    formatEgp(order.grandTotal),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}
