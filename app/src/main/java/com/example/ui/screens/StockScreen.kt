package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.KiranaMasterCatalog
import com.example.data.local.ProductEntity
import com.example.ui.components.BarcodeScannerDialog
import com.example.ui.components.VoiceInputDialog
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalLedgerColors
import com.example.util.BarcodeCatalogLookup
import com.example.util.BarcodeLookupResult
import com.example.util.StockVoiceCommand
import com.example.util.VoiceAssistantParser
import com.example.util.formatQty
import com.example.util.formatRupees
import com.example.viewmodel.KiranaUiState
import kotlinx.coroutines.launch

@Composable
fun StockScreen(
    uiState: KiranaUiState,
    showLowStockOnlyInitially: Boolean,
    onConsumeLowStockFlag: () -> Unit,
    onSaveProduct: (
        id: Long, name: String, category: String, unit: String,
        purchasePrice: Double, sellingPrice: Double, stockQty: Double, lowStockThreshold: Double, barcode: String
    ) -> Unit,
    onAdjustStock: (productId: Long, delta: Double) -> Unit,
    onSetOutOfStock: (ProductEntity) -> Unit,
    onDeleteProduct: (ProductEntity) -> Unit,
    onPinToOrderNote: (ProductEntity) -> Unit,
    onLoadFullCatalog: () -> Unit = {},
    onShowSnackbar: (String) -> Unit
) {
    val isHindi = uiState.settings.isHindi
    val ledgerColors = LocalLedgerColors.current
    val scope = rememberCoroutineScope()

    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(if (showLowStockOnlyInitially) "LOW_STOCK" else "ALL") }
    var editingProduct by remember { mutableStateOf<ProductEntity?>(null) }
    var prefilledBarcode by remember { mutableStateOf("") }
    var barcodeLookupPrefill by remember { mutableStateOf<BarcodeLookupResult?>(null) }
    var isLookingUpBarcode by remember { mutableStateOf(false) }
    var showProductDialog by remember { mutableStateOf(false) }

    var showVoiceStockDialog by remember { mutableStateOf(false) }
    var showBarcodeScanner by remember { mutableStateOf(false) }
    var scannedFoundProduct by remember { mutableStateOf<ProductEntity?>(null) }

    LaunchedEffect(showLowStockOnlyInitially) {
        if (showLowStockOnlyInitially) {
            selectedFilter = "LOW_STOCK"
            onConsumeLowStockFlag()
        }
    }

    val categories = remember(uiState.products) {
        listOf("ALL", "LOW_STOCK") + uiState.products.map { it.category }.distinct().sorted()
    }

    val filteredProducts by remember(uiState.products, searchQuery, selectedFilter) {
        derivedStateOf {
            var list = uiState.products
            if (searchQuery.isNotBlank()) {
                val q = searchQuery.trim().lowercase()
                list = list.filter {
                    it.name.lowercase().contains(q) ||
                        it.category.lowercase().contains(q) ||
                        it.barcode.contains(q)
                }
            }
            when (selectedFilter) {
                "ALL" -> list
                "LOW_STOCK" -> list.filter { it.stockQty <= it.lowStockThreshold }
                else -> list.filter { it.category == selectedFilter }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(top = 14.dp, bottom = 96.dp)
        ) {
            // Sleek Combined Summary Card + One-Tap Full Kirana Catalog Loader
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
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
                                Text(
                                    text = if (isHindi) "कुल माल मूल्य" else "Total Stock Value",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = formatRupees(uiState.stockValuation),
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontFamily = JetBrainsMono,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Surface(
                                color = if (uiState.lowStockCount > 0) ledgerColors.lowStockBg else ledgerColors.jamaBg,
                                shape = RoundedCornerShape(14.dp),
                                onClick = {
                                    selectedFilter = if (selectedFilter == "LOW_STOCK") "ALL" else "LOW_STOCK"
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("stock_low_pill")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (uiState.lowStockCount > 0) Icons.Default.WarningAmber else Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = if (uiState.lowStockCount > 0) ledgerColors.lowStock else ledgerColors.jama,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (uiState.lowStockCount > 0) {
                                            if (isHindi) "${uiState.lowStockCount} कम स्टॉक" else "${uiState.lowStockCount} Low"
                                        } else {
                                            if (isHindi) "स्टॉक ठीक" else "Healthy"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (uiState.lowStockCount > 0) ledgerColors.lowStock else ledgerColors.jama
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isHindi) {
                                    "${uiState.products.size} सामान सूची में"
                                } else {
                                    "${uiState.products.size} items in store list"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Medium
                            )
                            TextButton(
                                onClick = onLoadFullCatalog,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("load_full_catalog_button")
                            ) {
                                Icon(Icons.Default.PlaylistAddCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (isHindi) "पूरी सूची जोड़ें" else "Load Full List",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            // Quick Action Row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { showBarcodeScanner = true },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("scan_barcode_stock_button")
                    ) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isHindi) "बारकोड स्कैन" else "Scan Barcode", maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = { showVoiceStockDialog = true },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("voice_stock_update_button")
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isHindi) "आवाज़ से जोड़ें" else "Voice Stock", maxLines = 1)
                    }
                }
            }

            // Clean Search Bar
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(if (isHindi) "सामान, श्रेणी या बारकोड खोजें..." else "Search any kirana item or barcode...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("search_stock_input")
                )
            }

            // Category Filter Chips
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    categories.forEach { cat ->
                        val label = when (cat) {
                            "ALL" -> if (isHindi) "सभी (${uiState.products.size})" else "All (${uiState.products.size})"
                            "LOW_STOCK" -> if (isHindi) "कम स्टॉक (${uiState.lowStockCount})" else "Low (${uiState.lowStockCount})"
                            else -> cat
                        }
                        FilterChip(
                            selected = selectedFilter == cat,
                            onClick = { selectedFilter = cat },
                            label = { Text(label) },
                            shape = RoundedCornerShape(12.dp)
                        )
                    }
                }
            }

            if (filteredProducts.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 44.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.Default.Inventory2,
                                contentDescription = null,
                                modifier = Modifier.size(52.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = if (isHindi) "कोई सामान नहीं मिला" else "No items match this filter",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(filteredProducts, key = { it.id }) { product ->
                    val isLow = product.stockQty <= product.lowStockThreshold
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (isLow) ledgerColors.lowStockBg.copy(alpha = 0.42f) else MaterialTheme.colorScheme.surface
                        ),
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(
                            1.dp,
                            if (isLow) ledgerColors.lowStock.copy(alpha = 0.45f)
                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("stock_item_card_${product.id}")
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = product.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = buildString {
                                            append(product.category)
                                            if (product.barcode.isNotBlank()) append(" • #${product.barcode}")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Surface(
                                    color = if (isLow) ledgerColors.udhar else ledgerColors.jamaBg,
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        text = "${formatQty(product.stockQty)} ${product.unit}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isLow) Color.White else ledgerColors.jama,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }

                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text(
                                        text = "Buy ${formatRupees(product.purchasePrice)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = JetBrainsMono,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "Sell ${formatRupees(product.sellingPrice)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (isLow) {
                                    Text(
                                        text = "Min ${formatQty(product.lowStockThreshold)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = ledgerColors.lowStock
                                    )
                                }
                            }

                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { onAdjustStock(product.id, -1.0) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("−1", style = MaterialTheme.typography.labelMedium, fontFamily = JetBrainsMono)
                                }
                                FilledTonalButton(
                                    onClick = { onAdjustStock(product.id, 1.0) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("+1", style = MaterialTheme.typography.labelMedium, fontFamily = JetBrainsMono)
                                }
                                FilledTonalButton(
                                    onClick = { onAdjustStock(product.id, 5.0) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("+5", style = MaterialTheme.typography.labelMedium, fontFamily = JetBrainsMono)
                                }
                                Spacer(Modifier.weight(1f))
                                IconButton(
                                    onClick = { onPinToOrderNote(product) },
                                    modifier = Modifier.testTag("pin_stock_${product.id}")
                                ) {
                                    Icon(
                                        Icons.Default.StickyNote2,
                                        contentDescription = "Pin to Order Sticky Note",
                                        tint = ledgerColors.saffron,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        editingProduct = product
                                        prefilledBarcode = product.barcode
                                        barcodeLookupPrefill = null
                                        showProductDialog = true
                                    },
                                    modifier = Modifier.testTag("edit_stock_${product.id}")
                                ) {
                                    Icon(
                                        Icons.Default.Edit,
                                        contentDescription = "Edit Product",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = {
                editingProduct = null
                prefilledBarcode = ""
                barcodeLookupPrefill = null
                showProductDialog = true
            },
            icon = { Icon(Icons.Default.AddBox, contentDescription = null) },
            text = { Text(if (isHindi) "नया सामान" else "Add Item") },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = Color.White,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("add_product_button")
        )
    }

    if (showProductDialog) {
        ProductEditorDialog(
            initial = editingProduct,
            initialBarcode = prefilledBarcode,
            prefillLookup = barcodeLookupPrefill,
            onDismiss = {
                showProductDialog = false
                barcodeLookupPrefill = null
            },
            onSave = { name, cat, unit, buy, sell, qty, threshold, barcode ->
                onSaveProduct(editingProduct?.id ?: 0L, name, cat, unit, buy, sell, qty, threshold, barcode)
                showProductDialog = false
                barcodeLookupPrefill = null
            },
            onDelete = editingProduct?.let { prod ->
                {
                    onDeleteProduct(prod)
                    showProductDialog = false
                    barcodeLookupPrefill = null
                }
            }
        )
    }

    if (showVoiceStockDialog) {
        VoiceInputDialog(
            title = "Voice Stock Update",
            hintExample = "Add 20 bags Aashirvaad Atta • New item Sugar 50 kg rate 42 • Fortune Oil out of stock",
            initialHindi = isHindi,
            quickSuggestions = listOf(
                "Add 20 bags Aashirvaad Atta",
                "New item Sugar 50 kg rate 46",
                "Fortune Oil out of stock"
            ),
            onResult = { spoken ->
                when (val cmd = VoiceAssistantParser.parseStockCommand(spoken, uiState.products)) {
                    is StockVoiceCommand.AddStock -> {
                        onAdjustStock(cmd.product.id, cmd.deltaQty)
                        onShowSnackbar("Added +${formatQty(cmd.deltaQty)} ${cmd.product.unit} to ${cmd.product.name}")
                    }
                    is StockVoiceCommand.SetOutOfStock -> {
                        onSetOutOfStock(cmd.product)
                    }
                    is StockVoiceCommand.AddNewProduct -> {
                        onSaveProduct(
                            0L,
                            cmd.name,
                            "Atta & Grains",
                            cmd.unit,
                            (cmd.sellingPrice * 0.9).coerceAtLeast(0.0),
                            cmd.sellingPrice,
                            cmd.qty,
                            5.0,
                            ""
                        )
                        onShowSnackbar("Added new item: ${cmd.name} (${formatQty(cmd.qty)} ${cmd.unit})")
                    }
                    is StockVoiceCommand.Unmatched -> {
                        onShowSnackbar("Could not match stock command: \"${cmd.rawText}\"")
                    }
                }
                showVoiceStockDialog = false
            },
            onDismiss = { showVoiceStockDialog = false }
        )
    }

    if (showBarcodeScanner) {
        BarcodeScannerDialog(
            title = "Scan Product Barcode",
            sampleProducts = uiState.products,
            onBarcodeDetected = { code ->
                showBarcodeScanner = false
                val match = uiState.products.firstOrNull { it.barcode.equals(code, ignoreCase = true) }
                if (match != null) {
                    scannedFoundProduct = match
                } else {
                    scope.launch {
                        isLookingUpBarcode = true
                        val result = BarcodeCatalogLookup.lookup(code)
                        isLookingUpBarcode = false
                        editingProduct = null
                        prefilledBarcode = code
                        barcodeLookupPrefill = result
                        showProductDialog = true
                        if (result.foundMatch) {
                            onShowSnackbar("Auto-filled ${result.name} • Sell ${formatRupees(result.sellingPrice)}")
                        } else {
                            onShowSnackbar("New barcode $code — enter name & price")
                        }
                    }
                }
            },
            onDismiss = { showBarcodeScanner = false }
        )
    }

    if (isLookingUpBarcode) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Fetching Product Details...") },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                    Text("Looking up product name & prices from barcode...")
                }
            },
            confirmButton = {}
        )
    }

    scannedFoundProduct?.let { prod ->
        var addQtyStr by remember { mutableStateOf("10") }
        AlertDialog(
            onDismissRequest = { scannedFoundProduct = null },
            title = { Text("Found: ${prod.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Barcode: ${prod.barcode}", style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMono)
                    Text("Current Stock: ${formatQty(prod.stockQty)} ${prod.unit} • Sell: ${formatRupees(prod.sellingPrice)}")
                    OutlinedTextField(
                        value = addQtyStr,
                        onValueChange = { addQtyStr = it },
                        label = { Text("Add Quantity (${prod.unit})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val delta = addQtyStr.toDoubleOrNull() ?: 0.0
                    if (delta != 0.0) onAdjustStock(prod.id, delta)
                    scannedFoundProduct = null
                }) { Text("Add Stock") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        editingProduct = prod
                        prefilledBarcode = prod.barcode
                        scannedFoundProduct = null
                        showProductDialog = true
                    }) { Text("Edit Details") }
                    TextButton(onClick = { scannedFoundProduct = null }) { Text("Close") }
                }
            }
        )
    }
}

@Composable
private fun ProductEditorDialog(
    initial: ProductEntity?,
    initialBarcode: String,
    prefillLookup: BarcodeLookupResult?,
    onDismiss: () -> Unit,
    onSave: (String, String, String, Double, Double, Double, Double, String) -> Unit,
    onDelete: (() -> Unit)?
) {
    val scope = rememberCoroutineScope()
    val seedLookup = if (initial == null) prefillLookup else null
    var name by remember { mutableStateOf(initial?.name ?: seedLookup?.name ?: "") }
    var category by remember { mutableStateOf(initial?.category ?: seedLookup?.category ?: "Atta & Grains") }
    var unit by remember { mutableStateOf(initial?.unit ?: seedLookup?.unit ?: "kg") }
    var buyStr by remember {
        mutableStateOf(
            initial?.purchasePrice?.toString()
                ?: seedLookup?.takeIf { it.purchasePrice > 0.0 }?.purchasePrice?.toString()
                ?: ""
        )
    }
    var sellStr by remember {
        mutableStateOf(
            initial?.sellingPrice?.toString()
                ?: seedLookup?.takeIf { it.sellingPrice > 0.0 }?.sellingPrice?.toString()
                ?: ""
        )
    }
    var qtyStr by remember { mutableStateOf(initial?.stockQty?.toString() ?: "10") }
    var thresholdStr by remember { mutableStateOf(initial?.lowStockThreshold?.toString() ?: "5") }
    var barcode by remember { mutableStateOf(initialBarcode.ifBlank { initial?.barcode ?: "" }) }
    var lookupBadge by remember { mutableStateOf(seedLookup?.takeIf { it.foundMatch }?.sourceLabel) }
    var isFetchingInline by remember { mutableStateOf(false) }

    val units = listOf("kg", "g", "litre", "pcs", "packet", "bag", "box", "bottle", "jar")
    val cats = remember { KiranaMasterCatalog.allItems.map { it.category }.distinct() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add Kirana Item" else "Edit Item") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!lookupBadge.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Auto-filled from $lookupBadge",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Item Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("product_name_input")
                )
                OutlinedTextField(
                    value = barcode,
                    onValueChange = { barcode = it },
                    label = { Text("Barcode (Auto-Fill Name & Price)") },
                    trailingIcon = {
                        if (isFetchingInline) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else if (barcode.isNotBlank()) {
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        isFetchingInline = true
                                        val res = BarcodeCatalogLookup.lookup(barcode)
                                        isFetchingInline = false
                                        if (res.foundMatch) {
                                            name = res.name
                                            category = res.category
                                            unit = res.unit
                                            if (res.purchasePrice > 0.0) buyStr = res.purchasePrice.toString()
                                            if (res.sellingPrice > 0.0) sellStr = res.sellingPrice.toString()
                                            lookupBadge = res.sourceLabel
                                        }
                                    }
                                },
                                modifier = Modifier.testTag("inline_barcode_autofill_button")
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = "Auto-Fill Product from Barcode", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("product_barcode_input")
                )
                Text("Category", style = MaterialTheme.typography.labelSmall)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    cats.forEach { c ->
                        FilterChip(selected = category == c, onClick = { category = c }, label = { Text(c) })
                    }
                }
                Text("Unit", style = MaterialTheme.typography.labelSmall)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    units.forEach { u ->
                        FilterChip(selected = unit == u, onClick = { unit = u }, label = { Text(u) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = buyStr,
                        onValueChange = { buyStr = it },
                        label = { Text("Buy ₹") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = sellStr,
                        onValueChange = { sellStr = it },
                        label = { Text("Sell ₹") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = qtyStr,
                        onValueChange = { qtyStr = it },
                        label = { Text("Stock Qty") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = thresholdStr,
                        onValueChange = { thresholdStr = it },
                        label = { Text("Low Alert <") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (name.isNotBlank()) {
                    onSave(
                        name,
                        category,
                        unit,
                        buyStr.toDoubleOrNull() ?: 0.0,
                        sellStr.toDoubleOrNull() ?: 0.0,
                        qtyStr.toDoubleOrNull() ?: 0.0,
                        thresholdStr.toDoubleOrNull() ?: 5.0,
                        barcode
                    )
                }
            }) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text("Delete", color = LocalLedgerColors.current.udhar)
                    }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}
