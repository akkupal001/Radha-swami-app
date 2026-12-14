package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.ui.components.BarcodeScannerDialog
import com.example.ui.components.VoiceInputDialog
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalLedgerColors
import com.example.util.AppCopy
import com.example.util.BarcodeCatalogLookup
import com.example.util.BarcodeLookupResult
import com.example.util.VoiceAssistantParser
import com.example.util.formatQty
import com.example.util.formatRupees
import com.example.viewmodel.KiranaUiState
import kotlinx.coroutines.launch

@Composable
fun BillingScreen(
    uiState: KiranaUiState,
    onAddProductToCart: (ProductEntity, Double) -> Unit,
    onAddCustomItem: (name: String, unit: String, price: Double, qty: Double) -> Unit,
    onSaveAndAddBarcodeProduct: (
        name: String,
        category: String,
        unit: String,
        purchasePrice: Double,
        sellingPrice: Double,
        stockQty: Double,
        barcode: String,
        billQty: Double
    ) -> Unit,
    onUpdateCartQty: (index: Int, newQty: Double) -> Unit,
    onClearCart: () -> Unit,
    onConsumePrefilledCustomer: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    onGenerateBill: (
        billType: BillType,
        customer: PartyEntity?,
        walkInName: String,
        walkInPhone: String,
        discountAmount: Double,
        paymentMode: PaymentMode
    ) -> Unit
) {
    val isHindi = uiState.settings.isHindi
    val copy = AppCopy(isHindi)
    val ledgerColors = LocalLedgerColors.current
    val scope = rememberCoroutineScope()

    var billType by remember { mutableStateOf(BillType.KACHA) }
    var paymentMode by remember { mutableStateOf(PaymentMode.CASH_PAID) }
    var selectedCustomer by remember { mutableStateOf<PartyEntity?>(null) }
    var walkInName by remember { mutableStateOf("") }
    var walkInPhone by remember { mutableStateOf("") }
    var discountStr by remember { mutableStateOf("") }
    var itemSearch by remember { mutableStateOf("") }

    var showCustomerPicker by remember { mutableStateOf(false) }
    var showCustomItemDialog by remember { mutableStateOf(false) }
    var customInitialName by remember { mutableStateOf("") }
    var customInitialUnit by remember { mutableStateOf("pcs") }
    var customInitialQty by remember { mutableStateOf("1") }
    var showVoiceBilling by remember { mutableStateOf(false) }
    var showBarcodeScanner by remember { mutableStateOf(false) }
    var isLookingUpBarcode by remember { mutableStateOf(false) }
    var barcodeLookupForBill by remember { mutableStateOf<BarcodeLookupResult?>(null) }

    LaunchedEffect(uiState.prefilledBillCustomer) {
        val prefilled = uiState.prefilledBillCustomer
        if (prefilled != null) {
            selectedCustomer = prefilled
            onConsumePrefilledCustomer()
        }
    }

    val matchingProducts by remember(uiState.products, itemSearch) {
        derivedStateOf {
            val q = itemSearch.trim().lowercase()
            if (q.isBlank()) uiState.products
            else uiState.products.filter {
                it.name.lowercase().contains(q) || it.barcode.contains(q)
            }
        }
    }

    val subtotal = uiState.cart.sumOf { it.lineTotal }
    val discount = (discountStr.toDoubleOrNull() ?: 0.0).coerceIn(0.0, subtotal)
    val taxable = (subtotal - discount).coerceAtLeast(0.0)
    val gst = if (billType == BillType.PAKKA) taxable * 0.05 else 0.0
    val grandTotal = taxable + gst

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 14.dp, bottom = 28.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = billType == BillType.KACHA,
                    onClick = { billType = BillType.KACHA },
                    label = { Text(copy.kachaBill) },
                    leadingIcon = if (billType == BillType.KACHA) {
                        { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    } else null,
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = billType == BillType.PAKKA,
                    onClick = { billType = BillType.PAKKA },
                    label = { Text(copy.pakkaBill) },
                    leadingIcon = if (billType == BillType.PAKKA) {
                        { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    } else null,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = selectedCustomer?.let { "Khata Customer: ${it.name}" } ?: "Walk-in / Cash Customer",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        TextButton(
                            onClick = { showCustomerPicker = true },
                            modifier = Modifier.testTag("pick_bill_customer_button")
                        ) {
                            Icon(Icons.Default.PersonSearch, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (selectedCustomer == null) "Link Khata" else "Change")
                        }
                    }
                    if (selectedCustomer == null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = walkInName,
                                onValueChange = { walkInName = it },
                                label = { Text("Customer Name (Opt.)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = walkInPhone,
                                onValueChange = { walkInPhone = it },
                                label = { Text("Phone (Opt.)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // Voice Billing & Barcode Scanner Actions
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledTonalButton(
                    onClick = { showVoiceBilling = true },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("voice_billing_button")
                ) {
                    Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isHindi) "बोलकर बिल" else "Speak Items", maxLines = 1)
                }
                Button(
                    onClick = { showBarcodeScanner = true },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("scan_barcode_bill_button")
                ) {
                    Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isHindi) "बारकोड स्कैन" else "Scan Barcode", maxLines = 1)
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
                    value = itemSearch,
                    onValueChange = { itemSearch = it },
                    placeholder = { Text("Tap item or search barcode...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(
                    onClick = {
                        customInitialName = ""
                        customInitialUnit = "pcs"
                        customInitialQty = "1"
                        showCustomItemDialog = true
                    },
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("add_custom_bill_item")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Custom")
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                matchingProducts.take(12).forEach { prod ->
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .width(156.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onAddProductToCart(prod, 1.0) }
                            .testTag("quick_add_prod_${prod.id}")
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = prod.name,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    text = formatRupees(prod.sellingPrice),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontFamily = JetBrainsMono,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "${formatQty(prod.stockQty)} ${prod.unit}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (prod.stockQty <= prod.lowStockThreshold) ledgerColors.udhar else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Bill Items (${uiState.cart.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (uiState.cart.isNotEmpty()) {
                    TextButton(onClick = onClearCart) {
                        Text("Clear Cart", color = ledgerColors.udhar)
                    }
                }
            }
        }

        if (uiState.cart.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.ShoppingCartCheckout, contentDescription = null, modifier = Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Tap items above, Speak Items, or Scan Barcode to start billing",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            itemsIndexed(uiState.cart) { index, line ->
                val stockWarn = line.maxStock != null && (line.maxStock <= 0.0 || line.quantity > line.maxStock)
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(line.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = "${formatRupees(line.unitPrice)} / ${line.unit}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (stockWarn) {
                                Text(
                                    text = "Low/Out of stock (${formatQty(line.maxStock ?: 0.0)} left)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ledgerColors.udhar
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { onUpdateCartQty(index, line.quantity - 1.0) }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Default.RemoveCircleOutline, contentDescription = "Decrease")
                            }
                            Text(
                                text = formatQty(line.quantity),
                                style = MaterialTheme.typography.titleSmall,
                                fontFamily = JetBrainsMono,
                                modifier = Modifier.padding(horizontal = 6.dp)
                            )
                            IconButton(onClick = { onUpdateCartQty(index, line.quantity + 1.0) }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Default.AddCircleOutline, contentDescription = "Increase")
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = formatRupees(line.lineTotal),
                            style = MaterialTheme.typography.titleSmall,
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = discountStr,
                            onValueChange = { discountStr = it },
                            label = { Text("Optional Discount (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Subtotal", style = MaterialTheme.typography.bodyMedium)
                            Text(formatRupees(subtotal), fontFamily = JetBrainsMono)
                        }
                        if (discount > 0) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Discount", color = ledgerColors.jama)
                                Text("-${formatRupees(discount)}", fontFamily = JetBrainsMono, color = ledgerColors.jama)
                            }
                        }
                        if (billType == BillType.PAKKA) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("GST (5%)", style = MaterialTheme.typography.bodyMedium)
                                Text("+${formatRupees(gst)}", fontFamily = JetBrainsMono)
                            }
                        }
                        HorizontalDivider()
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Grand Total", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text(
                                text = formatRupees(grandTotal),
                                style = MaterialTheme.typography.titleLarge,
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text("Payment Settlement", style = MaterialTheme.typography.labelLarge)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = paymentMode == PaymentMode.CASH_PAID,
                                onClick = { paymentMode = PaymentMode.CASH_PAID },
                                label = { Text("Cash Paid") }
                            )
                            FilterChip(
                                selected = paymentMode == PaymentMode.UPI_PAID,
                                onClick = { paymentMode = PaymentMode.UPI_PAID },
                                label = { Text("UPI Paid") }
                            )
                            FilterChip(
                                selected = paymentMode == PaymentMode.UDHAR,
                                onClick = {
                                    paymentMode = PaymentMode.UDHAR
                                    if (selectedCustomer == null) showCustomerPicker = true
                                },
                                label = { Text(copy.addToUdhar) }
                            )
                        }
                        if (paymentMode == PaymentMode.UDHAR && selectedCustomer == null) {
                            Text(
                                text = "Select a Khata customer above to add this bill to their Udhar.",
                                style = MaterialTheme.typography.bodySmall,
                                color = ledgerColors.udhar
                            )
                        }
                        Button(
                            onClick = {
                                onGenerateBill(billType, selectedCustomer, walkInName, walkInPhone, discount, paymentMode)
                            },
                            enabled = uiState.cart.isNotEmpty() && (paymentMode != PaymentMode.UDHAR || selectedCustomer != null),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("generate_bill_button")
                        ) {
                            Icon(Icons.Default.Receipt, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("${copy.generateBill} • ${formatRupees(grandTotal)}", style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
        }
    }

    if (showCustomerPicker) {
        AlertDialog(
            onDismissRequest = { showCustomerPicker = false },
            title = { Text("Select Khata Customer") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                    item {
                        ListItem(
                            headlineContent = { Text("Walk-in Customer (No Khata)") },
                            modifier = Modifier.clickable {
                                selectedCustomer = null
                                if (paymentMode == PaymentMode.UDHAR) paymentMode = PaymentMode.CASH_PAID
                                showCustomerPicker = false
                            }
                        )
                    }
                    itemsIndexed(uiState.parties.filter { it.party.partyType == PartyType.CUSTOMER.name }) { _, item ->
                        ListItem(
                            headlineContent = { Text(item.party.name) },
                            supportingContent = { Text("${item.party.phone} • Bal: ${formatRupees(item.netBalance)}") },
                            modifier = Modifier.clickable {
                                selectedCustomer = item.party
                                showCustomerPicker = false
                            }
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showCustomerPicker = false }) { Text("Close") } }
        )
    }

    if (showCustomItemDialog) {
        var name by remember(customInitialName) { mutableStateOf(customInitialName) }
        var unit by remember(customInitialUnit) { mutableStateOf(customInitialUnit) }
        var priceStr by remember { mutableStateOf("") }
        var qtyStr by remember(customInitialQty) { mutableStateOf(customInitialQty) }

        AlertDialog(
            onDismissRequest = { showCustomItemDialog = false },
            title = { Text("Add Custom Item") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Item Name *") }, singleLine = true)
                    OutlinedTextField(value = unit, onValueChange = { unit = it }, label = { Text("Unit (kg, pcs, pkt)") }, singleLine = true)
                    OutlinedTextField(
                        value = priceStr, onValueChange = { priceStr = it }, label = { Text("Price ₹ *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true
                    )
                    OutlinedTextField(
                        value = qtyStr, onValueChange = { qtyStr = it }, label = { Text("Qty") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val price = priceStr.toDoubleOrNull() ?: 0.0
                    val qty = qtyStr.toDoubleOrNull() ?: 1.0
                    if (name.isNotBlank() && price > 0.0) {
                        onAddCustomItem(name, unit, price, qty)
                        showCustomItemDialog = false
                    }
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showCustomItemDialog = false }) { Text("Cancel") } }
        )
    }

    if (showVoiceBilling) {
        VoiceInputDialog(
            title = "Speak Items to Sell",
            hintExample = "2 kg Sugar, 1 litre Fortune Oil, 5 packet Parle G • दो किलो आटा और एक पैकेट नमक जोड़ो",
            initialHindi = isHindi,
            quickSuggestions = listOf(
                "2 kg Sugar, 1 litre Fortune Oil, 5 packet Parle G",
                "दो किलो आटा और एक पैकेट नमक जोड़ो"
            ),
            onResult = { spoken ->
                val parsed = VoiceAssistantParser.parseBillingItems(spoken, uiState.products)
                var matchedCount = 0
                val unmatched = mutableListOf<String>()
                parsed.forEach { item ->
                    if (item.product != null) {
                        onAddProductToCart(item.product, item.quantity)
                        matchedCount++
                    } else {
                        unmatched.add("${formatQty(item.quantity)} ${item.unit} ${item.spokenName}")
                    }
                }
                showVoiceBilling = false
                if (matchedCount > 0 && unmatched.isEmpty()) {
                    onShowSnackbar("Added $matchedCount spoken items to Bill!")
                } else if (matchedCount > 0) {
                    onShowSnackbar("Added $matchedCount items. Not in stock: ${unmatched.joinToString()}")
                } else if (parsed.isNotEmpty()) {
                    val first = parsed.first()
                    customInitialName = first.spokenName
                    customInitialUnit = first.unit
                    customInitialQty = formatQty(first.quantity)
                    showCustomItemDialog = true
                    onShowSnackbar("Item not in stock — enter price to add as Custom Item")
                } else {
                    onShowSnackbar("Could not recognize items from \"$spoken\"")
                }
            },
            onDismiss = { showVoiceBilling = false }
        )
    }

    if (showBarcodeScanner) {
        BarcodeScannerDialog(
            title = "Scan Item for Bill",
            sampleProducts = uiState.products,
            onBarcodeDetected = { code ->
                showBarcodeScanner = false
                val match = uiState.products.firstOrNull { it.barcode.equals(code, ignoreCase = true) }
                if (match != null) {
                    onAddProductToCart(match, 1.0)
                    val warn = when {
                        match.stockQty <= 0.0 -> " • ⚠️ OUT OF STOCK!"
                        match.stockQty <= match.lowStockThreshold -> " • ⚠️ Low stock (${formatQty(match.stockQty)} left)"
                        else -> ""
                    }
                    onShowSnackbar("Added 1 ${match.unit} ${match.name} (${formatRupees(match.sellingPrice)})$warn")
                } else {
                    scope.launch {
                        isLookingUpBarcode = true
                        val result = BarcodeCatalogLookup.lookup(code)
                        isLookingUpBarcode = false
                        barcodeLookupForBill = result
                    }
                }
            },
            onDismiss = { showBarcodeScanner = false }
        )
    }

    if (isLookingUpBarcode) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Looking Up Barcode...") },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                    Text("Fetching product name & price automatically...")
                }
            },
            confirmButton = {}
        )
    }

    barcodeLookupForBill?.let { lookup ->
        var itemName by remember(lookup.barcode) { mutableStateOf(lookup.name) }
        var itemUnit by remember(lookup.barcode) { mutableStateOf(lookup.unit) }
        var buyStr by remember(lookup.barcode) {
            mutableStateOf(if (lookup.purchasePrice > 0.0) lookup.purchasePrice.toString() else "")
        }
        var sellStr by remember(lookup.barcode) {
            mutableStateOf(if (lookup.sellingPrice > 0.0) lookup.sellingPrice.toString() else "")
        }
        var qtyStr by remember(lookup.barcode) { mutableStateOf("1") }
        var stockStr by remember(lookup.barcode) { mutableStateOf("10") }

        AlertDialog(
            onDismissRequest = { barcodeLookupForBill = null },
            title = {
                Text(
                    if (lookup.foundMatch) "Barcode Auto-Detected" else "New Barcode Item",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "#${lookup.barcode} • ${lookup.sourceLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (lookup.foundMatch) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = itemName,
                        onValueChange = { itemName = it },
                        label = { Text("Product Name *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("barcode_bill_name_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = sellStr,
                            onValueChange = { sellStr = it },
                            label = { Text("Sell Price ₹ *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("barcode_bill_sell_input")
                        )
                        OutlinedTextField(
                            value = buyStr,
                            onValueChange = { buyStr = it },
                            label = { Text("Buy Price ₹") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = qtyStr,
                            onValueChange = { qtyStr = it },
                            label = { Text("Bill Qty") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = itemUnit,
                            onValueChange = { itemUnit = it },
                            label = { Text("Unit") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = stockStr,
                            onValueChange = { stockStr = it },
                            label = { Text("Stock") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val sell = sellStr.toDoubleOrNull() ?: 0.0
                        val buy = buyStr.toDoubleOrNull() ?: (sell * 0.85)
                        val qty = (qtyStr.toDoubleOrNull() ?: 1.0).coerceAtLeast(0.1)
                        val stock = (stockStr.toDoubleOrNull() ?: 10.0).coerceAtLeast(qty)
                        if (itemName.isNotBlank() && sell > 0.0) {
                            onSaveAndAddBarcodeProduct(
                                itemName,
                                lookup.category,
                                itemUnit,
                                buy,
                                sell,
                                stock,
                                lookup.barcode,
                                qty
                            )
                            barcodeLookupForBill = null
                        }
                    },
                    modifier = Modifier.testTag("barcode_bill_save_add_button")
                ) { Text("Add to Bill & Save") }
            },
            dismissButton = {
                TextButton(onClick = { barcodeLookupForBill = null }) { Text("Cancel") }
            }
        )
    }
}
