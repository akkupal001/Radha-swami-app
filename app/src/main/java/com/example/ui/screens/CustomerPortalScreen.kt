package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.local.*
import com.example.ui.components.BillPreviewDialog
import com.example.ui.components.UpiQrCodeView
import com.example.ui.components.VoiceInputDialog
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalLedgerColors
import com.example.util.*
import com.example.viewmodel.CustomerOrderProduct
import com.example.viewmodel.CustomerPortalState
import java.net.URLEncoder

private enum class CustomerTab { MAKE_ORDER, MY_ORDERS, MY_BILLS }

private data class CustomerOrderDraftItem(
    val key: String,
    val name: String,
    val unit: String,
    val quantity: Double
)

@Composable
fun CustomerPortalScreen(
    portal: CustomerPortalState,
    isHindi: Boolean,
    isDarkMode: Boolean,
    snackbarHostState: SnackbarHostState,
    onToggleLanguage: (Boolean) -> Unit,
    onToggleDarkMode: (Boolean) -> Unit,
    onOpenThemePicker: () -> Unit = {},
    onPlaceOrder: (customer: PartyEntity, itemsText: String, expectedTime: String, onPlaced: (Long) -> Unit) -> Unit,
    onSubmitPayment: (customer: PartyEntity, amount: Double, referenceOrNote: String, isOnline: Boolean, onResult: (Boolean) -> Unit) -> Unit = { _, _, _, _, cb -> cb(true) },
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    val ledgerColors = LocalLedgerColors.current
    val customer = portal.customer.party

    var currentTab by remember { mutableStateOf(CustomerTab.MAKE_ORDER) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("ALL") }
    var orderCart by remember { mutableStateOf<List<CustomerOrderDraftItem>>(emptyList()) }
    var expectedTime by remember { mutableStateOf("") }
    var showCustomItemDialog by remember { mutableStateOf(false) }
    var showVoiceOrderDialog by remember { mutableStateOf(false) }
    var showUpiDialog by remember { mutableStateOf(false) }
    var previewBill by remember { mutableStateOf<BillEntity?>(null) }
    var lastPlacedOrderMessage by remember { mutableStateOf<String?>(null) }
    var lastPaymentReceipt by remember { mutableStateOf<String?>(null) }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            if (!granted) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val categories = remember(portal.orderCatalog) {
        listOf("ALL") + portal.orderCatalog.map { it.category }.distinct()
    }
    val filteredCatalog by remember(portal.orderCatalog, searchQuery, selectedCategory) {
        derivedStateOf {
            portal.orderCatalog.filter { item ->
                val matchesSearch = searchQuery.isBlank() || item.name.contains(searchQuery.trim(), ignoreCase = true)
                val matchesCat = selectedCategory == "ALL" || item.category == selectedCategory
                matchesSearch && matchesCat
            }
        }
    }

    fun addCatalogItem(prod: CustomerOrderProduct) {
        val list = orderCart.toMutableList()
        val key = "prod_${prod.id}"
        val idx = list.indexOfFirst { it.key == key }
        if (idx >= 0) {
            list[idx] = list[idx].copy(quantity = list[idx].quantity + 1.0)
        } else {
            list.add(CustomerOrderDraftItem(key, prod.name, prod.unit, 1.0))
        }
        orderCart = list
    }

    fun updateDraftQty(index: Int, newQty: Double) {
        val list = orderCart.toMutableList()
        if (index !in list.indices) return
        if (newQty <= 0.0) list.removeAt(index) else list[index] = list[index].copy(quantity = newQty)
        orderCart = list
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp, shadowElevation = 2.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.store_logo),
                        contentDescription = "Store Logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = StoreInfo.NAME_EN,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isHindi) "नमस्ते, ${customer.name} (ग्राहक)" else "Welcome, ${customer.name} (Customer)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1
                        )
                    }
                    IconButton(
                        onClick = onOpenThemePicker,
                        modifier = Modifier.testTag("customer_palette_button")
                    ) {
                        Icon(Icons.Default.Palette, contentDescription = "Change Color Theme", tint = MaterialTheme.colorScheme.primary)
                    }
                    TextButton(
                        onClick = { onToggleLanguage(!isHindi) },
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                        modifier = Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp)
                    ) {
                        Text(if (isHindi) "EN" else "हिं", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                    IconButton(
                        onClick = onLogout,
                        modifier = Modifier.testTag("customer_logout_button")
                    ) {
                        Icon(Icons.Default.Logout, contentDescription = "Logout", tint = ledgerColors.udhar)
                    }
                }
            }
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = currentTab == CustomerTab.MAKE_ORDER,
                    onClick = { currentTab = CustomerTab.MAKE_ORDER },
                    icon = {
                        BadgedBox(badge = { if (orderCart.isNotEmpty()) Badge { Text("${orderCart.size}") } }) {
                            Icon(if (currentTab == CustomerTab.MAKE_ORDER) Icons.Filled.AddShoppingCart else Icons.Outlined.AddShoppingCart, contentDescription = "Make Order")
                        }
                    },
                    label = { Text(if (isHindi) "ऑर्डर करें" else "Make Order") },
                    modifier = Modifier.testTag("customer_tab_order")
                )
                NavigationBarItem(
                    selected = currentTab == CustomerTab.MY_ORDERS,
                    onClick = { currentTab = CustomerTab.MY_ORDERS },
                    icon = {
                        BadgedBox(badge = { if (portal.orders.isNotEmpty()) Badge { Text("${portal.orders.size}") } }) {
                            Icon(if (currentTab == CustomerTab.MY_ORDERS) Icons.Filled.LocalMall else Icons.Outlined.LocalMall, contentDescription = "My Orders")
                        }
                    },
                    label = { Text(if (isHindi) "मेरे ऑर्डर" else "My Orders") },
                    modifier = Modifier.testTag("customer_tab_my_orders")
                )
                NavigationBarItem(
                    selected = currentTab == CustomerTab.MY_BILLS,
                    onClick = { currentTab = CustomerTab.MY_BILLS },
                    icon = {
                        Icon(if (currentTab == CustomerTab.MY_BILLS) Icons.Filled.ReceiptLong else Icons.Outlined.ReceiptLong, contentDescription = "My Bills & Account")
                    },
                    label = { Text(if (isHindi) "मेरे बिल" else "My Bills") },
                    modifier = Modifier.testTag("customer_tab_bills")
                )
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            when (currentTab) {
                CustomerTab.MAKE_ORDER -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(top = 14.dp, bottom = 28.dp)
                    ) {
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Storefront, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (isHindi) "अपना किराना ऑर्डर चुनें" else "Pick Items to Order from Store",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Prop: ${StoreInfo.OWNER_EN} • Mob: ${StoreInfo.PHONE}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        if (lastPlacedOrderMessage != null) {
                            item {
                                Surface(
                                    color = ledgerColors.jamaBg,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = ledgerColors.jama)
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = if (isHindi) "ऑर्डर भेज दिया गया!" else "Order Sent! Notification delivered.",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = ledgerColors.jama
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(
                                                onClick = {
                                                    PdfReportHelper.openWhatsAppDirect(context, StoreInfo.PHONE, lastPlacedOrderMessage!!)
                                                },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Send to Owner WhatsApp", maxLines = 1)
                                            }
                                            TextButton(onClick = { lastPlacedOrderMessage = null }) { Text("Done") }
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    placeholder = { Text(if (isHindi) "सामान खोजें..." else "Search grocery items...") },
                                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { showVoiceOrderDialog = true },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer)
                                ) {
                                    Icon(Icons.Default.Mic, contentDescription = "Voice Order", tint = MaterialTheme.colorScheme.primary)
                                }
                                FilledTonalButton(
                                    onClick = { showCustomItemDialog = true },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Other")
                                }
                            }
                        }

                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                categories.forEach { cat ->
                                    FilterChip(
                                        selected = selectedCategory == cat,
                                        onClick = { selectedCategory = cat },
                                        label = { Text(if (cat == "ALL") "All Items" else cat) }
                                    )
                                }
                            }
                        }

                        // Catalog WITHOUT prices or owner stock counts
                        items(filteredCatalog, key = { it.id }) { prod ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(prod.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = "${prod.category} • Unit: ${prod.unit}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Surface(
                                        color = if (prod.inStock) ledgerColors.jamaBg else ledgerColors.udharBg,
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = if (prod.inStock) "Available" else "Out of Stock",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (prod.inStock) ledgerColors.jama else ledgerColors.udhar,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    FilledTonalButton(
                                        onClick = { addCatalogItem(prod) },
                                        enabled = prod.inStock,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                        modifier = Modifier.height(38.dp).testTag("cust_add_item_${prod.id}")
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Add")
                                    }
                                }
                            }
                        }

                        if (orderCart.isNotEmpty()) {
                            item {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)),
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("Your Order Basket (${orderCart.size} items)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                            TextButton(onClick = { orderCart = emptyList() }) { Text("Clear") }
                                        }
                                        orderCart.forEachIndexed { idx, line ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text("${line.name} (${line.unit})", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                                IconButton(onClick = { updateDraftQty(idx, line.quantity - 1.0) }, modifier = Modifier.size(34.dp)) {
                                                    Icon(Icons.Default.RemoveCircleOutline, contentDescription = "Less")
                                                }
                                                Text(formatQty(line.quantity), fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold)
                                                IconButton(onClick = { updateDraftQty(idx, line.quantity + 1.0) }, modifier = Modifier.size(34.dp)) {
                                                    Icon(Icons.Default.AddCircleOutline, contentDescription = "More")
                                                }
                                            }
                                        }
                                        OutlinedTextField(
                                            value = expectedTime,
                                            onValueChange = { expectedTime = it },
                                            label = { Text("Pickup / Delivery Note (Optional)") },
                                            placeholder = { Text("e.g., Evening 6 PM, Home Delivery") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Button(
                                            onClick = {
                                                val itemsSummary = orderCart.joinToString("\n") {
                                                    "• ${it.name} x ${formatQty(it.quantity)} ${it.unit}"
                                                }
                                                val count = orderCart.size
                                                onPlaceOrder(customer, itemsSummary, expectedTime) { orderId ->
                                                    CustomerShareAndNotifyHelper.notifyCustomerOrderPlaced(
                                                        context = context,
                                                        customerName = customer.name,
                                                        orderId = orderId,
                                                        itemCount = count
                                                    )
                                                    CustomerShareAndNotifyHelper.notifyOwnerNewOrder(
                                                        context = context,
                                                        customerName = customer.name,
                                                        shortItems = itemsSummary,
                                                        orderId = orderId
                                                    )
                                                    lastPlacedOrderMessage = buildString {
                                                        appendLine("*New Order #$orderId — ${StoreInfo.NAME_EN}*")
                                                        appendLine("Customer: ${customer.name} (${customer.phone})")
                                                        if (expectedTime.isNotBlank()) appendLine("Time: $expectedTime")
                                                        appendLine("Items:")
                                                        appendLine(itemsSummary)
                                                    }
                                                    orderCart = emptyList()
                                                    expectedTime = ""
                                                }
                                            },
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("customer_place_order_button")
                                        ) {
                                            Icon(Icons.Default.Send, contentDescription = null)
                                            Spacer(Modifier.width(8.dp))
                                            Text(if (isHindi) "ऑर्डर भेजें (${orderCart.size} आइटम)" else "Place Order (${orderCart.size} Items)")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                CustomerTab.MY_ORDERS -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(top = 14.dp, bottom = 28.dp)
                    ) {
                        item {
                            Text(
                                text = if (isHindi) "मेरे ऑर्डर (${portal.orders.size})" else "My Orders (${portal.orders.size})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (portal.orders.isEmpty()) {
                            item {
                                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                                    Text("No orders placed yet. Use Make Order tab to send your grocery list!", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        } else {
                            items(portal.orders, key = { it.id }) { order ->
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Text("${order.title} #${order.id}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            AssistChip(onClick = {}, label = { Text(order.status) })
                                        }
                                        if (order.expectedTime.isNotBlank()) {
                                            Text("Time: ${order.expectedTime}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                        }
                                        Text(order.itemsText, style = MaterialTheme.typography.bodyMedium)
                                        Text(formatDateTime(order.updatedAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }

                CustomerTab.MY_BILLS -> {
                    val netBal = portal.customer.netBalance
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(top = 14.dp, bottom = 28.dp)
                    ) {
                        // Own Account Summary ONLY
                        item {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = if (netBal > 0) ledgerColors.udharBg else ledgerColors.jamaBg),
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = if (netBal > 0) "Your Pending Udhar (To Pay)" else if (netBal < 0) "Your Advance Balance" else "Account Settled",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = formatRupees(kotlin.math.abs(netBal)),
                                        style = MaterialTheme.typography.headlineMedium,
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.Bold,
                                        color = if (netBal > 0) ledgerColors.udhar else ledgerColors.jama
                                    )
                                    Text("${customer.name} • ${customer.phone}", style = MaterialTheme.typography.bodySmall)
                                    Button(
                                        onClick = { showUpiDialog = true },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("customer_pay_now_button")
                                    ) {
                                        Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = if (netBal > 0) {
                                                if (isHindi) "भुगतान करें (ऑनलाइन / ऑफलाइन)" else "Make Payment (Online / Offline)"
                                            } else {
                                                if (isHindi) "अग्रिम भुगतान (ऑनलाइन / ऑफलाइन)" else "Pay Advance (Online / Offline)"
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        if (lastPaymentReceipt != null) {
                            item {
                                Surface(
                                    color = ledgerColors.jamaBg,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth().testTag("customer_payment_receipt_banner")
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = ledgerColors.jama)
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = if (isHindi) "भुगतान दर्ज हुआ! दुकानदार को लाइव अपडेट मिला।" else "Payment Recorded! Store notified live.",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = ledgerColors.jama
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(
                                                onClick = {
                                                    PdfReportHelper.sendSms(context, StoreInfo.PHONE, lastPaymentReceipt!!)
                                                },
                                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("customer_receipt_sms_button")
                                            ) {
                                                Icon(Icons.Default.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Send SMS", maxLines = 1)
                                            }
                                            Button(
                                                onClick = {
                                                    PdfReportHelper.openWhatsAppDirect(context, StoreInfo.PHONE, lastPaymentReceipt!!)
                                                },
                                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("customer_receipt_whatsapp_button")
                                            ) {
                                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("WhatsApp", maxLines = 1)
                                            }
                                            TextButton(
                                                onClick = { lastPaymentReceipt = null },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) { Text("Done") }
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Text("My Previous Bills (${portal.bills.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        if (portal.bills.isEmpty()) {
                            item { Text("No previous bills found for your account.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        } else {
                            items(portal.bills, key = { it.id }) { bill ->
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { previewBill = bill }
                                ) {
                                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.ReceiptLong, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("#${bill.billNumber} • ${bill.billType}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                            Text("${bill.paymentMode.replace("_", " ")} • ${formatDateTime(bill.timestamp)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Text(formatRupees(bill.grandTotal), fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }

                        item {
                            Text("My Account Ledger (${portal.transactions.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        items(portal.transactions, key = { it.id }) { tx ->
                            val isUdhar = tx.type == TransactionType.UDHAR.name
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(14.dp)) {
                                Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier.size(34.dp).clip(CircleShape).background(if (isUdhar) ledgerColors.udharBg else ledgerColors.jamaBg),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(if (isUdhar) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward, contentDescription = null, tint = if (isUdhar) ledgerColors.udhar else ledgerColors.jama, modifier = Modifier.size(16.dp))
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(tx.note.ifBlank { if (isUdhar) "Purchase (Udhar)" else "Payment (Jama)" }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                        Text(formatDateTime(tx.timestamp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(
                                        text = "${if (isUdhar) "+" else "-"}${formatRupees(tx.amount)}",
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isUdhar) ledgerColors.udhar else ledgerColors.jama
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCustomItemDialog) {
        var name by remember { mutableStateOf("") }
        var qtyStr by remember { mutableStateOf("1") }
        var unit by remember { mutableStateOf("kg") }
        AlertDialog(
            onDismissRequest = { showCustomItemDialog = false },
            title = { Text("Add Custom Item to Order") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Item Name *") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = qtyStr, onValueChange = { qtyStr = it }, label = { Text("Qty") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(value = unit, onValueChange = { unit = it }, label = { Text("Unit") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val qty = qtyStr.toDoubleOrNull() ?: 1.0
                    if (name.isNotBlank() && qty > 0) {
                        orderCart = orderCart + CustomerOrderDraftItem("custom_${System.nanoTime()}", name.trim(), unit.ifBlank { "pcs" }, qty)
                        showCustomItemDialog = false
                    }
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showCustomItemDialog = false }) { Text("Cancel") } }
        )
    }

    if (showVoiceOrderDialog) {
        VoiceInputDialog(
            title = "Speak Items to Order",
            hintExample = "2 kg Sugar, 1 litre Oil, 5 packet Parle G",
            initialHindi = isHindi,
            quickSuggestions = listOf("2 kg Sugar, 1 litre Oil", "दो किलो आटा और एक पैकेट नमक"),
            onResult = { spoken ->
                val list = orderCart.toMutableList()
                val chunks = VoiceAssistantParser.normalizeSpokenNumbers(spoken)
                    .split(Regex("(?:,|\\band\\b|\\baur\\b|&|और)"))
                    .map { it.trim() }.filter { it.isNotBlank() }
                chunks.forEach { chunk ->
                    val qtyMatch = Regex("(\\d+(?:\\.\\d+)?)").find(chunk)
                    val qty = qtyMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 1.0
                    val name = chunk.replace(Regex("\\d+(?:\\.\\d+)?"), "").trim().ifBlank { spoken }
                    list.add(CustomerOrderDraftItem("voice_${System.nanoTime()}", name.replaceFirstChar { it.uppercase() }, "pcs", qty))
                }
                orderCart = list
                showVoiceOrderDialog = false
            },
            onDismiss = { showVoiceOrderDialog = false }
        )
    }

    if (showUpiDialog) {
        val dueAmt = portal.customer.netBalance.coerceAtLeast(0.0)
        var isOnlineMode by remember { mutableStateOf(true) }
        var amountStr by remember { mutableStateOf(if (dueAmt > 0.0) String.format("%.0f", dueAmt) else "") }
        var refOrNote by remember { mutableStateOf("") }
        var isSubmitting by remember { mutableStateOf(false) }

        val enteredAmt = amountStr.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        val encoded = URLEncoder.encode(StoreInfo.NAME_EN, "UTF-8")
        val upiUri = if (enteredAmt > 0.0) {
            "upi://pay?pa=${StoreInfo.UPI_ID}&pn=$encoded&am=${String.format("%.2f", enteredAmt)}&cu=INR&tn=KhataPayment"
        } else {
            "upi://pay?pa=${StoreInfo.UPI_ID}&pn=$encoded&cu=INR&tn=KhataPayment"
        }

        AlertDialog(
            onDismissRequest = { if (!isSubmitting) showUpiDialog = false },
            title = {
                Text(
                    text = if (isHindi) "भुगतान का तरीका चुनें" else "Make Payment to Store",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Online vs Offline Selector
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = isOnlineMode,
                            onClick = { isOnlineMode = true },
                            leadingIcon = {
                                Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                            },
                            label = {
                                Text(if (isHindi) "ऑनलाइन (UPI)" else "Online (UPI)", maxLines = 1)
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("customer_pay_mode_online")
                        )
                        FilterChip(
                            selected = !isOnlineMode,
                            onClick = { isOnlineMode = false },
                            leadingIcon = {
                                Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                            },
                            label = {
                                Text(if (isHindi) "ऑफलाइन (नकद)" else "Offline (Cash)", maxLines = 1)
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("customer_pay_mode_offline")
                        )
                    }

                    if (dueAmt > 0.0) {
                        Text(
                            text = if (isHindi) "बकाया राशि: ${formatRupees(dueAmt)}" else "Pending Due: ${formatRupees(dueAmt)}",
                            style = MaterialTheme.typography.labelLarge,
                            color = ledgerColors.udhar,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (dueAmt > 0.0) {
                            FilterChip(
                                selected = enteredAmt == dueAmt,
                                onClick = { amountStr = String.format("%.0f", dueAmt) },
                                label = { Text("Full ₹${dueAmt.toInt()}") },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                        listOf(500, 1000, 2000).forEach { quick ->
                            FilterChip(
                                selected = enteredAmt.toInt() == quick,
                                onClick = { amountStr = quick.toString() },
                                label = { Text("₹$quick") },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                    OutlinedTextField(
                        value = amountStr,
                        onValueChange = { amountStr = it },
                        label = { Text(if (isHindi) "भुगतान राशि (₹) *" else "Payment Amount (₹) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("customer_payment_amount_input")
                    )

                    if (isOnlineMode) {
                        UpiQrCodeView(
                            upiLink = upiUri,
                            modifier = Modifier.size(168.dp).testTag("customer_payment_qr_view")
                        )
                        Text(
                            text = "UPI ID: ${StoreInfo.UPI_ID}",
                            fontFamily = JetBrainsMono,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )

                        FilledTonalButton(
                            onClick = {
                                runCatching {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(upiUri))
                                    context.startActivity(intent)
                                }
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("customer_open_upi_app_button")
                        ) {
                            Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isHindi) "UPI ऐप खोलें (GPay/PhonePe)" else "Open UPI App (GPay/PhonePe)")
                        }

                        OutlinedTextField(
                            value = refOrNote,
                            onValueChange = { refOrNote = it },
                            label = { Text(if (isHindi) "UPI Ref / UTR नंबर (वैकल्पिक)" else "UPI Ref / UTR No. (Optional)") },
                            placeholder = { Text("e.g., 436482192831") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("customer_payment_ref_input")
                        )
                        Text(
                            text = if (isHindi)
                                "भुगतान करने के बाद नीचे 'ऑनलाइन भुगतान हो गया' दबाएँ। आपका खाता और दुकानदार को तुरंत लाइव अपडेट मिलेगा।"
                            else
                                "After paying online, tap 'I Have Paid' below. Your Khata & store counters update live immediately.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Default.Storefront, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = if (isHindi) "दुकान पर नकद भुगतान" else "Cash Paid at Store Counter",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = if (isHindi)
                                        "यदि आपने दुकान पर नकद रुपये दे दिए हैं, तो नीचे लिखें और सबमिट करें। दुकानदार पुष्टि करते ही आपका बैलेंस अपडेट रहेगा।"
                                    else
                                        "If you paid cash at the shop counter or to a family member, submit below so the owner can verify and confirm immediately.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        OutlinedTextField(
                            value = refOrNote,
                            onValueChange = { refOrNote = it },
                            label = { Text(if (isHindi) "किसको दिया / नोट (वैकल्पिक)" else "Paid To / Note (Optional)") },
                            placeholder = { Text(if (isHindi) "जैसे: अर्जुन जी को नकद दिया" else "e.g., Paid cash to Arjun at counter") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("customer_offline_note_input")
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = enteredAmt > 0.0 && !isSubmitting,
                    onClick = {
                        isSubmitting = true
                        onSubmitPayment(customer, enteredAmt, refOrNote, isOnlineMode) { ok ->
                            isSubmitting = false
                            if (ok) {
                                showUpiDialog = false
                                val modeText = if (isOnlineMode) "Online UPI" else "Offline Cash"
                                val msg = buildString {
                                    appendLine("$modeText Payment Receipt - ${StoreInfo.NAME_EN}")
                                    appendLine("Customer: ${customer.name} (${customer.phone})")
                                    appendLine("Amount Paid: ${formatRupees(enteredAmt)}")
                                    if (refOrNote.isNotBlank()) {
                                        appendLine(if (isOnlineMode) "UPI Ref: ${refOrNote.trim()}" else "Note: ${refOrNote.trim()}")
                                    }
                                    val newBal = portal.customer.netBalance - enteredAmt
                                    appendLine(if (newBal > 0) "Remaining Due: ${formatRupees(newBal)}" else "Account Settled / Advance")
                                    if (isOnlineMode) appendLine("Paid to: ${StoreInfo.UPI_ID}")
                                }
                                lastPaymentReceipt = msg
                                currentTab = CustomerTab.MY_BILLS
                            }
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("customer_confirm_payment_button")
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        when {
                            isOnlineMode -> if (isHindi) "ऑनलाइन भुगतान हो गया" else "I Have Paid (Online)"
                            else -> if (isHindi) "ऑफलाइन भुगतान दर्ज करें" else "Submit Cash Payment"
                        }
                    )
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isSubmitting,
                    onClick = { showUpiDialog = false }
                ) { Text(if (isHindi) "रद्द करें" else "Cancel") }
            }
        )
    }

    previewBill?.let { bill ->
        BillPreviewDialog(bill = bill, isHindi = isHindi, onDismiss = { previewBill = null })
    }
}
