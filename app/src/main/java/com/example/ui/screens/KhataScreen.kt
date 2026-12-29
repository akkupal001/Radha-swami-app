package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.ui.components.DailyDetailTab
import com.example.ui.components.DailyDetailsDialog
import com.example.ui.components.ShareCustomerApkDialog
import com.example.ui.components.VoiceInputDialog
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalLedgerColors
import com.example.util.AppCopy
import com.example.util.VoiceAssistantParser
import com.example.util.formatDateTime
import com.example.util.formatRupees
import com.example.viewmodel.KiranaUiState

private enum class KhataFilter { ALL, CUSTOMERS, SUPPLIERS, DUE_ONLY, HIGHEST }
private enum class CustomerVoiceTarget { SEARCH, FULL_DETAILS, NAME_ONLY, PHONE_ONLY }

@Composable
fun KhataScreen(
    uiState: KiranaUiState,
    onNavigateToStockLow: () -> Unit,
    onOpenStickyNotes: () -> Unit,
    onSaveParty: (name: String, phone: String, address: String, type: PartyType) -> Unit,
    onDeleteParty: (PartyEntity) -> Unit,
    onAddTransaction: (partyId: Long, type: TransactionType, amount: Double, note: String, attachment: String) -> Unit,
    onDeleteTransaction: (Long) -> Unit,
    onOpenBill: (BillEntity) -> Unit = {},
    onShowSnackbar: (String) -> Unit
) {
    val isHindi = uiState.settings.isHindi
    val copy = AppCopy(isHindi)
    val ledgerColors = LocalLedgerColors.current

    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(KhataFilter.ALL) }
    var selectedPartyId by remember { mutableStateOf<Long?>(null) }
    var showAddPartyDialog by remember { mutableStateOf(false) }
    var shareApkCustomer by remember { mutableStateOf<PartyEntity?>(null) }
    var dailyDialogTab by remember { mutableStateOf<DailyDetailTab?>(null) }
    var selectedCalendarDateMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    var voiceTarget by remember { mutableStateOf<CustomerVoiceTarget?>(null) }
    var newPartyName by remember { mutableStateOf("") }
    var newPartyPhone by remember { mutableStateOf("") }
    var newPartyAddress by remember { mutableStateOf("") }
    var newPartyType by remember { mutableStateOf(PartyType.CUSTOMER) }

    val filteredParties by remember(uiState.parties, searchQuery, activeFilter) {
        derivedStateOf {
            var list = uiState.parties
            if (searchQuery.isNotBlank()) {
                val q = searchQuery.trim().lowercase()
                list = list.filter {
                    it.party.name.lowercase().contains(q) ||
                        it.party.phone.contains(q) ||
                        it.party.address.lowercase().contains(q)
                }
            }
            list = when (activeFilter) {
                KhataFilter.ALL -> list
                KhataFilter.CUSTOMERS -> list.filter { it.party.partyType == PartyType.CUSTOMER.name }
                KhataFilter.SUPPLIERS -> list.filter { it.party.partyType == PartyType.SUPPLIER.name }
                KhataFilter.DUE_ONLY -> list.filter { it.netBalance > 0.0 }
                KhataFilter.HIGHEST -> list.sortedByDescending { it.netBalance }
            }
            if (activeFilter != KhataFilter.HIGHEST) {
                list.sortedByDescending { it.lastTxTimestamp }
            } else list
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
            // Single Luxury Theme-Adaptive Hero Summary Card (Clickable metrics + Calendar)
            item {
                val heroGradient = Brush.linearGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primary,
                        ledgerColors.heroEnd
                    )
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(heroGradient)
                        .padding(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { dailyDialogTab = DailyDetailTab.ALL_PENDING }
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                                    .testTag("hero_udhar_button")
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = copy.totalUdhar,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White.copy(alpha = 0.85f)
                                    )
                                    Icon(
                                        Icons.Default.ChevronRight,
                                        contentDescription = "Open Udhar Details",
                                        tint = Color.White.copy(alpha = 0.7f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Text(
                                    text = formatRupees(uiState.totalUdhar),
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontFamily = JetBrainsMono,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = if (isHindi) "आज: ${formatRupees(uiState.todayUdhar)} • टैप करें" else "Today: ${formatRupees(uiState.todayUdhar)} • Tap",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.72f)
                                )
                            }
                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilledTonalIconButton(
                                    onClick = { dailyDialogTab = DailyDetailTab.SALES },
                                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = Color.White.copy(alpha = 0.18f),
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier.testTag("home_calendar_button")
                                ) {
                                    Icon(Icons.Default.CalendarMonth, contentDescription = "View Previous Dates")
                                }
                                Surface(
                                    color = if (uiState.lowStockCount > 0) Color(0xFFF6B756) else Color.White.copy(alpha = 0.18f),
                                    shape = RoundedCornerShape(50),
                                    onClick = onNavigateToStockLow,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("khata_low_stock_pill")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.WarningAmber,
                                            contentDescription = null,
                                            tint = if (uiState.lowStockCount > 0) Color(0xFF3E2400) else Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = if (isHindi) "${uiState.lowStockCount} कम" else "${uiState.lowStockCount} Low",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (uiState.lowStockCount > 0) Color(0xFF3E2400) else Color.White
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = Color.White.copy(alpha = 0.16f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            HeroMetric(
                                label = copy.totalJama,
                                value = formatRupees(uiState.totalJama),
                                subValue = if (isHindi) "आज: ${formatRupees(uiState.todayJama)}" else "Today: ${formatRupees(uiState.todayJama)}",
                                accent = Color(0xFF9DF0C8),
                                onClick = { dailyDialogTab = DailyDetailTab.JAMA },
                                modifier = Modifier.weight(1f).testTag("hero_jama_button")
                            )
                            HeroMetric(
                                label = copy.todaySales,
                                value = formatRupees(uiState.todaySales),
                                subValue = if (isHindi) "पूरा विवरण ›" else "Full details ›",
                                accent = Color(0xFFFFD892),
                                onClick = { dailyDialogTab = DailyDetailTab.SALES },
                                modifier = Modifier.weight(1f).testTag("hero_sales_button")
                            )
                        }
                    }
                }
            }

            // Compact Owner Order Sticky Notes Strip
            item {
                val latestNote = uiState.stickyNotes.firstOrNull { it.status != StickyStatus.SENT.name }
                    ?: uiState.stickyNotes.firstOrNull()
                Card(
                    colors = CardDefaults.cardColors(containerColor = ledgerColors.stickyAmber.copy(alpha = 0.85f)),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, ledgerColors.saffron.copy(alpha = 0.3f)),
                    onClick = onOpenStickyNotes,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("khata_sticky_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.StickyNote2,
                            contentDescription = null,
                            tint = ledgerColors.saffron,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = copy.stickyNotesTitle,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = latestNote?.let {
                                    val cust = if (it.customerName.isNotBlank()) "(${it.customerName}) " else ""
                                    "${it.title} $cust• ${it.itemsText.replace('\n', ' ')}"
                                } ?: if (isHindi) "नए ग्राहक ऑर्डर देखने या जोड़ने के लिए टैप करें" else "Tap to view or add customer orders",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            color = ledgerColors.saffron,
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = "${uiState.pendingStickyCount}",
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // Airy Search Bar with Voice Search Mic Icon
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(if (isHindi) "ग्राहक खोजें या बोलें..." else "Search customer or tap mic...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (searchQuery.isNotBlank()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Clear, contentDescription = "Clear Search")
                                }
                            }
                            IconButton(
                                onClick = { voiceTarget = CustomerVoiceTarget.SEARCH },
                                modifier = Modifier.testTag("voice_search_customer_button")
                            ) {
                                Icon(
                                    Icons.Default.Mic,
                                    contentDescription = "Voice Search Customer",
                                    tint = MaterialTheme.colorScheme.primary
                                )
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
                        .testTag("search_party_input")
                )
            }

            // Filter Chips
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val chips = listOf(
                        KhataFilter.ALL to copy.all,
                        KhataFilter.CUSTOMERS to copy.grahak,
                        KhataFilter.SUPPLIERS to copy.vyapari,
                        KhataFilter.DUE_ONLY to copy.duePending,
                        KhataFilter.HIGHEST to copy.highestBal
                    )
                    chips.forEach { (filter, label) ->
                        FilterChip(
                            selected = activeFilter == filter,
                            onClick = { activeFilter = filter },
                            label = { Text(label) },
                            shape = RoundedCornerShape(12.dp)
                        )
                    }
                }
            }

            // Party List
            if (filteredParties.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.Default.PeopleOutline,
                                contentDescription = null,
                                modifier = Modifier.size(52.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "No matching customers or suppliers",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(filteredParties, key = { it.party.id }) { item ->
                    val bal = item.netBalance
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                        onClick = { selectedPartyId = item.party.id },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("party_card_${item.party.id}")
                    ) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (item.party.partyType == PartyType.SUPPLIER.name)
                                                MaterialTheme.colorScheme.secondaryContainer
                                            else
                                                MaterialTheme.colorScheme.primaryContainer
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = item.party.name.take(1).uppercase(),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (item.party.partyType == PartyType.SUPPLIER.name)
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        else
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = item.party.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (item.party.partyType == PartyType.SUPPLIER.name) {
                                            Spacer(Modifier.width(6.dp))
                                            Surface(
                                                color = MaterialTheme.colorScheme.secondaryContainer,
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = "Supplier",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = item.lastNote,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${item.party.phone} • ${formatDateTime(item.lastTxTimestamp)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = formatRupees(kotlin.math.abs(bal)),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.Bold,
                                        color = when {
                                            bal > 0.0 -> ledgerColors.udhar
                                            bal < 0.0 -> ledgerColors.jama
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                    Surface(
                                        color = when {
                                            bal > 0.0 -> ledgerColors.udharBg
                                            bal < 0.0 -> ledgerColors.jamaBg
                                            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                        },
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = when {
                                                bal > 0.0 -> if (isHindi) "उधार" else "Due"
                                                bal < 0.0 -> if (isHindi) "जमा" else "Advance"
                                                else -> if (isHindi) "बराबर" else "Settled"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = when {
                                                bal > 0.0 -> ledgerColors.udhar
                                                bal < 0.0 -> ledgerColors.jama
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            if (item.party.partyType == PartyType.CUSTOMER.name && item.party.phone.isNotBlank()) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (item.party.lastAppLoginAt > 0L) Icons.Default.VerifiedUser else Icons.Default.PhoneAndroid,
                                            contentDescription = null,
                                            tint = if (item.party.lastAppLoginAt > 0L) ledgerColors.jama else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = if (item.party.lastAppLoginAt > 0L) {
                                                if (isHindi) "ऐप सक्रिय" else "Active on App"
                                            } else {
                                                if (isHindi) "ऐप भेजें" else "Invite to App"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (item.party.lastAppLoginAt > 0L) ledgerColors.jama else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    TextButton(
                                        onClick = { shareApkCustomer = item.party },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("share_apk_card_${item.party.id}")
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = "Share APK on WhatsApp", modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = if (isHindi) "APK शेयर" else "Share APK",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = {
                newPartyName = ""
                newPartyPhone = ""
                newPartyAddress = ""
                newPartyType = PartyType.CUSTOMER
                showAddPartyDialog = true
            },
            icon = { Icon(Icons.Default.PersonAdd, contentDescription = null) },
            text = { Text(copy.addCustomer) },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = Color.White,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("add_party_button")
        )

        val selected = uiState.parties.find { it.party.id == selectedPartyId }
        if (selected != null) {
            val partyTxs = uiState.allTransactions.filter { it.partyId == selected.party.id }
            PartyDetailOverlay(
                partyWithBalance = PartyWithBalanceWrapper(
                    party = selected.party,
                    totalUdhar = selected.totalUdhar,
                    totalJama = selected.totalJama,
                    netBalance = selected.netBalance
                ),
                transactions = partyTxs,
                isHindi = isHindi,
                onBack = { selectedPartyId = null },
                onAddTransaction = { type, amount, note, attach ->
                    onAddTransaction(selected.party.id, type, amount, note, attach)
                },
                onDeleteTransaction = onDeleteTransaction,
                onDeleteParty = onDeleteParty,
                onShowSnackbar = onShowSnackbar
            )
        }
    }

    dailyDialogTab?.let { initialTab ->
        DailyDetailsDialog(
            initialTab = initialTab,
            initialDateMs = selectedCalendarDateMs,
            parties = uiState.parties,
            allTransactions = uiState.allTransactions,
            allBills = uiState.bills,
            isHindi = isHindi,
            onDateChanged = { selectedCalendarDateMs = it },
            onOpenBill = { bill ->
                dailyDialogTab = null
                onOpenBill(bill)
            },
            onOpenParty = { partyId ->
                dailyDialogTab = null
                selectedPartyId = partyId
            },
            onDismiss = { dailyDialogTab = null }
        )
    }

    shareApkCustomer?.let { targetCustomer ->
        ShareCustomerApkDialog(
            customer = targetCustomer,
            isHindi = isHindi,
            onDismiss = { shareApkCustomer = null },
            onShowSnackbar = onShowSnackbar
        )
    }

    if (showAddPartyDialog) {
        AlertDialog(
            onDismissRequest = { showAddPartyDialog = false },
            title = { Text(if (isHindi) "नया ग्राहक / व्यापारी जोड़ें" else "Add Customer / Supplier") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilledTonalButton(
                        onClick = { voiceTarget = CustomerVoiceTarget.FULL_DETAILS },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("voice_customer_details_button")
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isHindi) "बोलकर ग्राहक विवरण भरें" else "Speak Customer Details")
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = newPartyType == PartyType.CUSTOMER,
                            onClick = { newPartyType = PartyType.CUSTOMER },
                            label = { Text(copy.grahak) }
                        )
                        FilterChip(
                            selected = newPartyType == PartyType.SUPPLIER,
                            onClick = { newPartyType = PartyType.SUPPLIER },
                            label = { Text(copy.vyapari) }
                        )
                    }
                    OutlinedTextField(
                        value = newPartyName,
                        onValueChange = { newPartyName = it },
                        label = { Text("Full Name *") },
                        trailingIcon = {
                            IconButton(
                                onClick = { voiceTarget = CustomerVoiceTarget.NAME_ONLY },
                                modifier = Modifier.testTag("voice_customer_name_button")
                            ) {
                                Icon(Icons.Default.Mic, contentDescription = "Speak Customer Name", tint = MaterialTheme.colorScheme.primary)
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("new_party_name_input")
                    )
                    OutlinedTextField(
                        value = newPartyPhone,
                        onValueChange = { newPartyPhone = it },
                        label = { Text("Mobile Number") },
                        trailingIcon = {
                            IconButton(
                                onClick = { voiceTarget = CustomerVoiceTarget.PHONE_ONLY },
                                modifier = Modifier.testTag("voice_customer_phone_button")
                            ) {
                                Icon(Icons.Default.Mic, contentDescription = "Speak Mobile Number", tint = MaterialTheme.colorScheme.primary)
                            }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("new_party_phone_input")
                    )
                    OutlinedTextField(
                        value = newPartyAddress,
                        onValueChange = { newPartyAddress = it },
                        label = { Text("Address / Village") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newPartyName.isNotBlank()) {
                            onSaveParty(newPartyName, newPartyPhone, newPartyAddress, newPartyType)
                            showAddPartyDialog = false
                        }
                    },
                    modifier = Modifier.testTag("save_party_button")
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showAddPartyDialog = false }) { Text("Cancel") }
            }
        )
    }

    voiceTarget?.let { target ->
        val (title, hint, suggestions) = when (target) {
            CustomerVoiceTarget.SEARCH -> Triple(
                "Voice Search Customer",
                "Ramesh, Vijay dikhao, or 98374",
                listOf("Ramesh", "Sunita dikhao", "98374")
            )
            CustomerVoiceTarget.FULL_DETAILS -> Triple(
                "Speak Customer Details",
                "Ramesh Kumar 9876543210 or नया ग्राहक सुरेश नंबर 9812345678",
                listOf("Ramesh Kumar 9876543210", "नया ग्राहक सुरेश नंबर 9812345678")
            )
            CustomerVoiceTarget.NAME_ONLY -> Triple(
                "Speak Customer Name",
                "Suresh Sharma",
                listOf("Suresh Sharma", "Ramesh Verma")
            )
            CustomerVoiceTarget.PHONE_ONLY -> Triple(
                "Speak Mobile Number",
                "9876543210 or नौ आठ सात...",
                listOf("9876543210", "nau aath ek do teen char panch chhe saat aath")
            )
        }

        VoiceInputDialog(
            title = title,
            hintExample = hint,
            initialHindi = isHindi,
            quickSuggestions = suggestions,
            onResult = { spoken ->
                when (target) {
                    CustomerVoiceTarget.SEARCH -> {
                        val query = VoiceAssistantParser.parseCustomerSearch(spoken)
                        searchQuery = query
                        val matches = uiState.parties.filter {
                            it.party.name.lowercase().contains(query.lowercase()) ||
                                it.party.phone.contains(query)
                        }
                        val exact = matches.firstOrNull {
                            it.party.name.equals(query, ignoreCase = true) || it.party.phone == query
                        } ?: if (matches.size == 1) matches.first() else null

                        if (exact != null) {
                            selectedPartyId = exact.party.id
                            onShowSnackbar("Opened ${exact.party.name}'s Khata")
                        } else {
                            onShowSnackbar("Filtered Khata for \"$query\" (${matches.size} matches)")
                        }
                    }
                    CustomerVoiceTarget.FULL_DETAILS -> {
                        val parsed = VoiceAssistantParser.parseCustomerDetails(spoken)
                        if (parsed.name.isNotBlank()) newPartyName = parsed.name
                        if (parsed.phone.isNotBlank()) newPartyPhone = parsed.phone
                        onShowSnackbar("Filled: ${parsed.name} (${parsed.phone})")
                    }
                    CustomerVoiceTarget.NAME_ONLY -> {
                        val parsed = VoiceAssistantParser.parseCustomerDetails(spoken)
                        newPartyName = parsed.name.ifBlank { spoken }
                        onShowSnackbar("Name set: $newPartyName")
                    }
                    CustomerVoiceTarget.PHONE_ONLY -> {
                        val digits = VoiceAssistantParser.extractPhoneDigits(spoken)
                        newPartyPhone = digits
                        onShowSnackbar("Mobile set: $digits")
                    }
                }
                voiceTarget = null
            },
            onDismiss = { voiceTarget = null }
        )
    }
}

@Composable
private fun HeroMetric(
    label: String,
    value: String,
    subValue: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color.White.copy(alpha = 0.12f),
        shape = RoundedCornerShape(14.dp),
        onClick = onClick,
        modifier = modifier.heightIn(min = 64.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.size(14.dp)
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontFamily = JetBrainsMono,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1
            )
            Text(
                text = subValue,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.72f),
                maxLines = 1
            )
        }
    }
}
