package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.*
import com.example.ui.components.BarcodeScannerDialog
import com.example.ui.components.UpiQrCodeView
import com.example.ui.components.VoiceInputDialog
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalLedgerColors
import com.example.util.*
import com.example.viewmodel.KiranaUiState
import kotlinx.coroutines.launch
import java.net.URLEncoder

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
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var billType by remember { mutableStateOf(BillType.KACHA) }
    var paymentMode by remember { mutableStateOf(PaymentMode.CASH_PAID) }
    var selectedCustomer by remember { mutableStateOf<PartyEntity?>(null) }
    var walkInName by remember { mutableStateOf("") }
    var walkInPhone by remember { mutableStateOf("") }
    var discountStr by remember { mutableStateOf("") }
    var itemSearch by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("ALL") }

    var showCustomerPicker by remember { mutableStateOf(false) }
    var showCheckoutDialog by remember { mutableStateOf(false) }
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

    val categories = remember(uiState.products) {
        listOf("ALL") + uiState.products.map { it.category }.distinct().sorted()
    }

    val matchingProducts by remember(uiState.products, itemSearch, selectedCategory) {
        derivedStateOf {
            val q = itemSearch.trim().lowercase()
            uiState.products.filter { prod ->
                val catOk = selectedCategory == "ALL" || prod.category == selectedCategory
                val searchOk = q.isBlank() ||
                    prod.name.lowercase().contains(q) ||
                    prod.category.lowercase().contains(q) ||
                    prod.barcode.contains(q)
                catOk && searchOk
            }.sortedBy { it.name.lowercase() }
        }
    }

    val qtyByProductId = remember(uiState.cart) {
        uiState.cart.filter { it.productId != null }.associate { it.productId!! to it.quantity }
    }

    val subtotal = uiState.cart.sumOf { it.lineTotal }
    val discount = (discountStr.toDoubleOrNull() ?: 0.0).coerceIn(0.0, subtotal)
    val taxable = (subtotal - discount).coerceAtLeast(0.0)
    val gst = if (billType == BillType.PAKKA) taxable * 0.05 else 0.0
    val grandTotal = taxable + gst

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = if (uiState.cart.isNotEmpty()) 112.dp else 28.dp)
        ) {
            // Simple Top Controls: Bill Type + Customer Pill
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(20.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = billType == BillType.KACHA,
                                onClick = { billType = BillType.KACHA },
                                label = { Text(if (isHindi) "कच्चा बिल" else "Kacha Bill") },
                                leadingIcon = if (billType == BillType.KACHA) {
                                    { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                } else null,
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = billType == BillType.PAKKA,
                                onClick = { billType = BillType.PAKKA },
                                label = { Text(if (isHindi) "पक्का (5% GST)" else "Pakka (GST)") },
                                leadingIcon = if (billType == BillType.PAKKA) {
                                    { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                } else null,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { showCustomerPicker = true }
                                .testTag("pick_bill_customer_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Person,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = selectedCustomer?.name ?: if (isHindi) "ग्राहक चुनें (वॉक-इन / खाता)" else "Walk-in Customer",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = selectedCustomer?.phone?.ifBlank { "Khata Customer" }
                                            ?: if (isHindi) "खाता जोड़ने के लिए टैप करें" else "Tap to select Khata customer",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(Icons.Default.ChevronRight, contentDescription = "Select Customer", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            // Quick Scan / Speak / Custom Row
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { showBarcodeScanner = true },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("scan_barcode_bill_button")
                    ) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isHindi) "स्कैन करें" else "Scan", maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = { showVoiceBilling = true },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("voice_billing_button")
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isHindi) "बोलकर जोड़ें" else "Speak", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            customInitialName = ""
                            customInitialUnit = "pcs"
                            customInitialQty = "1"
                            showCustomItemDialog = true
                        },
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("add_custom_bill_item")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(2.dp))
                        Text("Custom", maxLines = 1)
                    }
                }
            }

            // Current Cart Preview (Collapsible-feel clean card)
            if (uiState.cart.isNotEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isHindi) "बिल में सामान (${uiState.cart.size})" else "Cart (${uiState.cart.size} items)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                TextButton(onClick = onClearCart) {
                                    Text(if (isHindi) "खाली करें" else "Clear", color = ledgerColors.udhar)
                                }
                            }
                            uiState.cart.forEachIndexed { index, line ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                line.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                "${formatRupees(line.unitPrice)} / ${line.unit}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(onClick = { onUpdateCartQty(index, line.quantity - 1.0) }) {
                                            Icon(Icons.Default.RemoveCircleOutline, contentDescription = "Decrease quantity", modifier = Modifier.size(22.dp))
                                        }
                                        Text(
                                            text = formatQty(line.quantity),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontFamily = JetBrainsMono,
                                            fontWeight = FontWeight.Bold
                                        )
                                        IconButton(onClick = { onUpdateCartQty(index, line.quantity + 1.0) }) {
                                            Icon(Icons.Default.AddCircleOutline, contentDescription = "Increase quantity", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                                        }
                                        Text(
                                            text = formatRupees(line.lineTotal),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontFamily = JetBrainsMono,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.widthIn(min = 58.dp),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Easy Search + Category Chips for ALL Kirana Items
            item {
                OutlinedTextField(
                    value = itemSearch,
                    onValueChange = { itemSearch = it },
                    placeholder = { Text(if (isHindi) "कोई भी किराना सामान खोजें..." else "Search all ${uiState.products.size} kirana items...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (itemSearch.isNotBlank()) {
                            IconButton(onClick = { itemSearch = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().testTag("billing_item_search_input")
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(if (cat == "ALL") "All (${uiState.products.size})" else cat) }
                        )
                    }
                }
            }

            // Vertical Clean Full List of Available Items (Zero Difficulty Finding Any Item)
            items(matchingProducts, key = { it.id }) { prod ->
                val inCartQty = qtyByProductId[prod.id] ?: 0.0
                val isLow = prod.stockQty <= prod.lowStockThreshold
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (inCartQty > 0.0) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                    ),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(
                        width = if (inCartQty > 0.0) 1.5.dp else 1.dp,
                        color = if (inCartQty > 0.0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onAddProductToCart(prod, 1.0) }
                        .testTag("quick_add_prod_${prod.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = prod.name,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${formatRupees(prod.sellingPrice)} / ${prod.unit}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontFamily = JetBrainsMono,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "• ${formatQty(prod.stockQty)} left",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isLow) ledgerColors.udhar else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (inCartQty > 0.0) {
                            Surface(
                                color = MaterialTheme.colorScheme.primary,
                                shape = CircleShape
                            ) {
                                Text(
                                    text = "+ ${formatQty(inCartQty)}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontFamily = JetBrainsMono,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        } else {
                            FilledTonalButton(
                                onClick = { onAddProductToCart(prod, 1.0) },
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add")
                            }
                        }
                    }
                }
            }
        }

        // Premium Sticky Bottom Checkout Bar
        AnimatedVisibility(
            visible = uiState.cart.isNotEmpty(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 10.dp,
                tonalElevation = 4.dp,
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "${uiState.cart.size} items • ${if (billType == BillType.PAKKA) "GST incl." else "Kacha"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatRupees(grandTotal),
                            style = MaterialTheme.typography.headlineSmall,
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Button(
                        onClick = { showCheckoutDialog = true },
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
                        modifier = Modifier
                            .heightIn(min = 52.dp)
                            .testTag("generate_bill_button")
                    ) {
                        Text(
                            text = if (isHindi) "बिल बनाएं और भुगतान चुनें" else "Pay & Generate Bill",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.Default.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }

    // Premium Payment Selection Dialog with Live Scannable UPI QR Code
    if (showCheckoutDialog) {
        val upiAmountStr = "%.2f".format(grandTotal)
        val upiLink = "upi://pay?pa=${StoreInfo.UPI_ID}&pn=${URLEncoder.encode(StoreInfo.NAME_EN, "UTF-8")}&am=$upiAmountStr&cu=INR&tn=${URLEncoder.encode("Kirana Store Bill", "UTF-8")}"
        val recipientPhone = selectedCustomer?.phone?.ifBlank { "" } ?: walkInPhone
        var sendSmsOnBill by remember(recipientPhone) { mutableStateOf(recipientPhone.isNotBlank()) }

        Dialog(
            onDismissRequest = { showCheckoutDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .fillMaxHeight(0.88f)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = if (isHindi) "भुगतान कैसे लेंगे?" else "How is customer paying?",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = selectedCustomer?.name ?: walkInName.ifBlank { "Walk-in Customer" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { showCheckoutDialog = false }) {
                            Icon(Icons.Default.Close, contentDescription = "Close Checkout")
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Amount & Optional Discount Card
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Total Bill Amount", style = MaterialTheme.typography.labelLarge)
                                    Text(
                                        formatRupees(grandTotal),
                                        style = MaterialTheme.typography.headlineMedium,
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (billType == BillType.PAKKA) {
                                    Text("Includes 5% GST (${formatRupees(gst)})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                OutlinedTextField(
                                    value = discountStr,
                                    onValueChange = { discountStr = it },
                                    label = { Text("Discount ₹ (Optional)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        if (selectedCustomer == null) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = walkInName,
                                    onValueChange = { walkInName = it },
                                    label = { Text("Name (Opt.)") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = walkInPhone,
                                    onValueChange = { walkInPhone = it },
                                    label = { Text("Phone (Opt.)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        // 3 Unmistakable Payment Choices
                        PaymentOptionCard(
                            selected = paymentMode == PaymentMode.CASH_PAID,
                            icon = Icons.Default.Payments,
                            title = if (isHindi) "नकद भुगतान (Cash)" else "Cash Payment",
                            subtitle = if (isHindi) "ग्राहक ने नकद रुपये दिए" else "Paid in cash at counter",
                            onClick = { paymentMode = PaymentMode.CASH_PAID },
                            testTag = "checkout_payment_cash"
                        )
                        PaymentOptionCard(
                            selected = paymentMode == PaymentMode.UPI_PAID,
                            icon = Icons.Default.QrCode2,
                            title = if (isHindi) "ऑनलाइन / UPI QR भुगतान" else "Online Payment (UPI QR)",
                            subtitle = if (isHindi) "PhonePe, GPay, Paytm से QR स्कैन करें" else "Show QR for instant scan & pay",
                            onClick = { paymentMode = PaymentMode.UPI_PAID },
                            testTag = "checkout_payment_online"
                        )
                        PaymentOptionCard(
                            selected = paymentMode == PaymentMode.UDHAR,
                            icon = Icons.Default.MenuBook,
                            title = if (isHindi) "उधार / खाता में जोड़ें" else "Add to Udhar (Khata)",
                            subtitle = selectedCustomer?.let { "Add to ${it.name}'s account" }
                                ?: "Tap to choose Khata customer",
                            onClick = {
                                paymentMode = PaymentMode.UDHAR
                                if (selectedCustomer == null) showCustomerPicker = true
                            },
                            testTag = "checkout_payment_udhar"
                        )

                        // Live UPI QR Code — Shown Immediately when Online/UPI is selected!
                        AnimatedVisibility(visible = paymentMode == PaymentMode.UPI_PAID) {
                            Surface(
                                color = Color.White,
                                shape = RoundedCornerShape(20.dp),
                                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Scan & Pay ${formatRupees(grandTotal)}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF0A5C4E)
                                    )
                                    UpiQrCodeView(
                                        upiLink = upiLink,
                                        modifier = Modifier
                                            .size(188.dp)
                                            .testTag("checkout_upi_qr_view")
                                    )
                                    Text(
                                        text = "${StoreInfo.NAME_EN} • ${StoreInfo.UPI_ID}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontFamily = JetBrainsMono,
                                        color = Color(0xFF111C19)
                                    )
                                    Text(
                                        text = "Supports GPay • PhonePe • Paytm • BHIM",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF56635E)
                                    )
                                }
                            }
                        }
                    }

                    // Bottom SMS Toggle + Confirm Button
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (recipientPhone.isNotBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.Sms, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                        Text(
                                            text = if (isHindi) "बिल पर SMS भेजें ($recipientPhone)" else "Send SMS Alert ($recipientPhone)",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Switch(
                                        checked = sendSmsOnBill,
                                        onCheckedChange = { sendSmsOnBill = it },
                                        modifier = Modifier.testTag("checkout_send_sms_switch")
                                    )
                                }
                            }
                        }
                        Button(
                            onClick = {
                                val resolvedName = selectedCustomer?.name ?: walkInName.ifBlank { "Walk-in Customer" }
                                val prevBal = selectedCustomer?.let { c ->
                                    uiState.parties.firstOrNull { it.party.id == c.id }?.netBalance
                                }
                                val updatedBal = if (paymentMode == PaymentMode.UDHAR && prevBal != null) prevBal + grandTotal else prevBal
                                val nextBillNum = "RSK-${1006 + uiState.bills.size}"
                                val totalForSms = grandTotal
                                val modeForSms = paymentMode
                                val phoneForSms = recipientPhone
                                showCheckoutDialog = false
                                onGenerateBill(billType, selectedCustomer, walkInName, walkInPhone, discount, paymentMode)
                                discountStr = ""
                                if (sendSmsOnBill && phoneForSms.isNotBlank()) {
                                    val draftBill = BillEntity(
                                        billNumber = nextBillNum,
                                        billType = billType.name,
                                        customerName = resolvedName,
                                        customerPhone = phoneForSms,
                                        itemsJson = "[]",
                                        subtotal = subtotal,
                                        discountAmount = discount,
                                        gstAmount = gst,
                                        grandTotal = totalForSms,
                                        paymentMode = modeForSms.name
                                    )
                                    PdfReportHelper.sendSms(
                                        context = context,
                                        phone = phoneForSms,
                                        message = PdfReportHelper.buildBillSmsMessage(draftBill, updatedBal, isHindi)
                                    )
                                }
                            },
                            enabled = paymentMode != PaymentMode.UDHAR || selectedCustomer != null,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 54.dp)
                                .testTag("confirm_generate_bill_button")
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = when (paymentMode) {
                                    PaymentMode.CASH_PAID -> "Cash Received • Generate Bill"
                                    PaymentMode.UPI_PAID -> "Online Paid • Generate Bill"
                                    PaymentMode.UDHAR -> "Add to Udhar • Generate Bill"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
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
                            headlineContent = { Text("Walk-in Customer (Cash / Online)") },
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
                        match.stockQty <= 0.0 -> " • OUT OF STOCK!"
                        match.stockQty <= match.lowStockThreshold -> " • Low stock (${formatQty(match.stockQty)} left)"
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

@Composable
private fun PaymentOptionCard(
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        ),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                shape = CircleShape,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            RadioButton(selected = selected, onClick = onClick)
        }
    }
}
