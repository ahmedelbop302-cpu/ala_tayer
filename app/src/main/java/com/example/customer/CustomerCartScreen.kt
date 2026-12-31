package com.example.customer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.altayer.core.data.model.CartItem
import com.altayer.core.data.model.CompanySettings
import com.altayer.core.data.model.Product
import com.altayer.core.data.model.Store
import com.altayer.core.ui.components.EmptyStatePanel
import com.altayer.core.ui.components.formatEgp

private val DARAW_LANDMARKS = listOf(
    "شارع المحطة – دراو",
    "ميدان السوق – دراو",
    "حي شرق – دراو",
    "حي غرب – دراو",
    "طريق أسوان الزراعي – دراو"
)

@Composable
internal fun CustomerCartCheckoutContent(
    companySettings: CompanySettings,
    currentStore: Store?,
    cartItems: List<CartItem>,
    cartSubtotal: Double,
    isSubmitting: Boolean,
    isPreviewMode: Boolean,
    onAddToCart: (Product) -> Unit,
    onDecrementCartItem: (String) -> Unit,
    onClearCart: () -> Unit,
    onSubmitOrder: (pickup: String, delivery: String, name: String, phone: String, notes: String) -> Unit,
    onBrowseClick: () -> Unit
) {
    if (cartItems.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            EmptyStatePanel(
                icon = Icons.Rounded.ShoppingCart,
                title = "سلتك فارغة حاليًا",
                subtitle = "اختر محلًا أو منتجًا من دراو لإرسال طلبك مباشرة بدون تسجيل حساب."
            )
            Button(
                onClick = onBrowseClick,
                modifier = Modifier
                    .heightIn(min = 50.dp)
                    .testTag("empty_cart_browse_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("تصفح المتاجر والمنتجات")
            }
        }
        return
    }

    var pickupAddress by remember(currentStore?.id) {
        mutableStateOf(currentStore?.address ?: "دراو – أسوان")
    }
    var deliveryAddress by remember { mutableStateOf("") }
    var customerName by remember { mutableStateOf("") }
    var customerPhone by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var addressError by remember { mutableStateOf<String?>(null) }
    var phoneError by remember { mutableStateOf<String?>(null) }

    val deliveryFee = companySettings.defaultDeliveryFee

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "cart_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "سلة الطلب",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    if (currentStore != null) {
                        Text(
                            text = "من: ${currentStore.name}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                TextButton(
                    onClick = onClearCart,
                    enabled = !isSubmitting,
                    modifier = Modifier.testTag("clear_cart_button")
                ) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("إفراغ السلة", color = MaterialTheme.colorScheme.error)
                }
            }
        }

        items(cartItems, key = { it.product.id }) { item ->
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            item.product.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "${formatEgp(item.product.price)} × ${item.quantity} = ${formatEgp(item.lineTotal)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                    ) {
                        IconButton(
                            onClick = { onDecrementCartItem(item.product.id) },
                            enabled = !isSubmitting
                        ) {
                            Icon(Icons.Rounded.Remove, contentDescription = "إنقاص الكمية")
                        }
                        Text(
                            item.quantity.toString(),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                        IconButton(
                            onClick = { onAddToCart(item.product) },
                            enabled = !isSubmitting
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "زيادة الكمية")
                        }
                    }
                }
            }
        }

        item(key = "checkout_form") {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("بيانات الاستلام والتوصيل (بدون حساب)", style = MaterialTheme.typography.titleMedium)

                    OutlinedTextField(
                        value = pickupAddress,
                        onValueChange = { pickupAddress = it },
                        label = { Text("عنوان الاستلام (المحل)") },
                        leadingIcon = { Icon(Icons.Rounded.Storefront, contentDescription = null) },
                        enabled = !isSubmitting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("checkout_pickup_input")
                    )

                    OutlinedTextField(
                        value = deliveryAddress,
                        onValueChange = {
                            deliveryAddress = it
                            if (addressError != null && it.trim().length >= 4) addressError = null
                        },
                        label = { Text("عنوان التوصيل داخل دراو *") },
                        placeholder = { Text("مثال: بجوار مسجد النور – الدور الثاني") },
                        leadingIcon = { Icon(Icons.Rounded.LocationOn, contentDescription = null) },
                        isError = addressError != null,
                        supportingText = addressError?.let { msg -> { Text(msg) } },
                        enabled = !isSubmitting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("checkout_delivery_input")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DARAW_LANDMARKS.forEach { landmark ->
                            Surface(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(enabled = !isSubmitting) {
                                        deliveryAddress = if (deliveryAddress.isBlank()) {
                                            landmark
                                        } else {
                                            "$landmark – ${deliveryAddress.trim()}"
                                        }
                                        addressError = null
                                    },
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = landmark.substringBefore(" –"),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = customerName,
                        onValueChange = { customerName = it },
                        label = { Text("الاسم (اختياري)") },
                        leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                        singleLine = true,
                        enabled = !isSubmitting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("checkout_name_input")
                    )

                    OutlinedTextField(
                        value = customerPhone,
                        onValueChange = {
                            customerPhone = it
                            val sanitized = CustomerViewModel.sanitizePhone(it)
                            if (phoneError != null && CustomerViewModel.isValidEgyptianOrIntlPhone(sanitized)) {
                                phoneError = null
                            }
                        },
                        label = { Text("رقم الهاتف للتواصل (إجباري) *") },
                        placeholder = { Text("01xxxxxxxxx") },
                        leadingIcon = { Icon(Icons.Rounded.Phone, contentDescription = null) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        isError = phoneError != null,
                        supportingText = phoneError?.let { msg -> { Text(msg) } },
                        singleLine = true,
                        enabled = !isSubmitting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("checkout_phone_input")
                    )

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("ملاحظات إضافية للمحل أو المندوب") },
                        enabled = !isSubmitting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("checkout_notes_input")
                    )
                }
            }
        }

        item(key = "checkout_summary") {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("قيمة المنتجات")
                        Text(formatEgp(cartSubtotal), fontWeight = FontWeight.Medium)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("رسوم التوصيل داخل دراو")
                        Text(formatEgp(deliveryFee), fontWeight = FontWeight.Medium)
                    }
                    HorizontalDivider()
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("الإجمالي الدفع عند الاستلام", fontWeight = FontWeight.Bold)
                        Text(
                            formatEgp(cartSubtotal + deliveryFee),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Text(
                        text = if (isPreviewMode) {
                            "تنبيه: التطبيق في وضع المعاينة المحلية. اربط API_BASE_URL لإرسال الطلب فعليًا إلى Neon PostgreSQL."
                        } else {
                            "يتم حفظ الطلب والتحقق من الأسعار مباشرة على خادم Neon PostgreSQL."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item(key = "submit_button") {
            Button(
                onClick = {
                    val sanitizedPhone = CustomerViewModel.sanitizePhone(customerPhone)
                    var valid = true
                    if (deliveryAddress.trim().length < 4) {
                        addressError = "أدخل عنوان التوصيل في دراو بوضوح."
                        valid = false
                    }
                    if (!CustomerViewModel.isValidEgyptianOrIntlPhone(sanitizedPhone)) {
                        phoneError = "أدخل رقم هاتف صحيحًا من 10 إلى 15 رقمًا."
                        valid = false
                    }
                    if (valid) {
                        onSubmitOrder(pickupAddress, deliveryAddress, customerName, customerPhone, notes)
                    }
                },
                enabled = !isSubmitting,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .testTag("submit_order_button"),
                shape = RoundedCornerShape(16.dp)
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.5.dp
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("جاري إرسال الطلب...", style = MaterialTheme.typography.titleMedium)
                } else {
                    Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "إرسال الطلب • ${formatEgp(cartSubtotal + deliveryFee)}",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
        }
    }
}

@Composable
internal fun CartStoreSwitchDialog(
    pendingSwitch: PendingCartSwitch,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("بدء طلب من محل آخر؟", style = MaterialTheme.typography.titleLarge) },
        text = {
            Text(
                "سلتك الحالية تحتوي على منتجات من «${pendingSwitch.currentStoreName}». " +
                    "للطلب من «${pendingSwitch.newStoreName}» سيتم إفراغ السلة الحالية وإضافة «${pendingSwitch.newProduct.name}».",
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_cart_switch_button")
            ) {
                Text("استبدال السلة")
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("إلغاء")
            }
        }
    )
}
