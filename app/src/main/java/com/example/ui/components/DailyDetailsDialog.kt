package com.example.ui.components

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.*
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalLedgerColors
import com.example.util.formatRupees
import com.example.util.formatTimeOnly
import com.example.viewmodel.PartyWithBalance
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class DailyDetailTab { SALES, JAMA, UDHAR, ALL_PENDING }

private fun startOfDayMillis(anyTimeMs: Long): Long = Calendar.getInstance().apply {
    timeInMillis = anyTimeMs
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

private fun shiftDays(dayStartMs: Long, deltaDays: Int): Long = Calendar.getInstance().apply {
    timeInMillis = dayStartMs
    add(Calendar.DAY_OF_YEAR, deltaDays)
}.timeInMillis

fun formatDayLabel(dayStartMs: Long, isHindi: Boolean): String {
    val today = startOfDayMillis(System.currentTimeMillis())
    val yesterday = shiftDays(today, -1)
    return when (dayStartMs) {
        today -> if (isHindi) "आज (Today)" else "Today"
        yesterday -> if (isHindi) "कल (Yesterday)" else "Yesterday"
        else -> SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(dayStartMs))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyDetailsDialog(
    initialTab: DailyDetailTab,
    initialDateMs: Long,
    parties: List<PartyWithBalance>,
    allTransactions: List<LedgerTransactionEntity>,
    allBills: List<BillEntity>,
    isHindi: Boolean,
    onDateChanged: (Long) -> Unit,
    onOpenBill: (BillEntity) -> Unit,
    onOpenParty: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val ledgerColors = LocalLedgerColors.current
    var selectedTab by remember(initialTab) { mutableStateOf(initialTab) }
    var selectedDayStart by remember(initialDateMs) { mutableStateOf(startOfDayMillis(initialDateMs)) }
    var showDatePicker by remember { mutableStateOf(false) }

    val dayEnd = remember(selectedDayStart) { shiftDays(selectedDayStart, 1) }
    val partyNames = remember(parties) { parties.associate { it.party.id to it.party.name } }
    val partyPhones = remember(parties) { parties.associate { it.party.id to it.party.phone } }

    val dayBills by remember(allBills, selectedDayStart, dayEnd) {
        derivedStateOf {
            allBills.filter { it.timestamp in selectedDayStart until dayEnd }
                .sortedByDescending { it.timestamp }
        }
    }
    val dayJamaTxs by remember(allTransactions, selectedDayStart, dayEnd) {
        derivedStateOf {
            allTransactions.filter {
                it.timestamp in selectedDayStart until dayEnd && it.type == TransactionType.JAMA.name
            }.sortedByDescending { it.timestamp }
        }
    }
    val dayUdharTxs by remember(allTransactions, selectedDayStart, dayEnd) {
        derivedStateOf {
            allTransactions.filter {
                it.timestamp in selectedDayStart until dayEnd && it.type == TransactionType.UDHAR.name
            }.sortedByDescending { it.timestamp }
        }
    }

    val daySalesTotal = remember(dayBills) { dayBills.sumOf { it.grandTotal } }
    val dayCashTotal = remember(dayBills) { dayBills.filter { it.paymentMode == PaymentMode.CASH_PAID.name }.sumOf { it.grandTotal } }
    val dayUpiTotal = remember(dayBills) { dayBills.filter { it.paymentMode == PaymentMode.UPI_PAID.name }.sumOf { it.grandTotal } }
    val dayBillUdharTotal = remember(dayBills) { dayBills.filter { it.paymentMode == PaymentMode.UDHAR.name }.sumOf { it.grandTotal } }
    val dayJamaTotal = remember(dayJamaTxs) { dayJamaTxs.sumOf { it.amount } }
    val dayUdharTotal = remember(dayUdharTxs) { dayUdharTxs.sumOf { it.amount } }

    val pendingParties by remember(parties) {
        derivedStateOf { parties.filter { it.netBalance > 0.0 }.sortedByDescending { it.netBalance } }
    }
    val totalPendingUdhar = remember(pendingParties) { pendingParties.sumOf { it.netBalance } }

    fun setDay(dayMs: Long) {
        val normalized = startOfDayMillis(dayMs)
        selectedDayStart = normalized
        onDateChanged(normalized)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .fillMaxHeight(0.92f)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header with Date & Calendar Picker
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isHindi) "दैनिक पूरा हिसाब" else "Daily Full Details",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = SimpleDateFormat("EEEE, dd MMMM yyyy", Locale.getDefault()).format(Date(selectedDayStart)),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.testTag("daily_details_close_button")
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                            }
                        }

                        // Date Navigation + Calendar Picker Button
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilledTonalIconButton(
                                onClick = { setDay(shiftDays(selectedDayStart, -1)) },
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = Color.White.copy(alpha = 0.16f),
                                    contentColor = Color.White
                                ),
                                modifier = Modifier.testTag("daily_prev_day_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous Day")
                            }
                            FilledTonalButton(
                                onClick = { showDatePicker = true },
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = Color.White.copy(alpha = 0.2f),
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("daily_calendar_picker_button")
                            ) {
                                Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(formatDayLabel(selectedDayStart, isHindi), fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                            FilledTonalIconButton(
                                onClick = { setDay(shiftDays(selectedDayStart, 1)) },
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = Color.White.copy(alpha = 0.16f),
                                    contentColor = Color.White
                                ),
                                modifier = Modifier.testTag("daily_next_day_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next Day")
                            }
                        }

                        // Quick Summary Strip for Selected Date
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DayMiniStat(
                                label = if (isHindi) "बिक्री" else "Sales",
                                value = formatRupees(daySalesTotal),
                                bgColor = Color.White.copy(alpha = 0.16f),
                                modifier = Modifier.weight(1f)
                            )
                            DayMiniStat(
                                label = if (isHindi) "जमा" else "Jama",
                                value = formatRupees(dayJamaTotal),
                                bgColor = Color(0xFF138046).copy(alpha = 0.65f),
                                modifier = Modifier.weight(1f)
                            )
                            DayMiniStat(
                                label = if (isHindi) "उधार" else "Udhar",
                                value = formatRupees(dayUdharTotal),
                                bgColor = Color(0xFFC82D2D).copy(alpha = 0.65f),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Filter Tabs
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedTab == DailyDetailTab.SALES,
                        onClick = { selectedTab = DailyDetailTab.SALES },
                        label = { Text(if (isHindi) "बिक्री बिल (${dayBills.size})" else "Sales Bills (${dayBills.size})") },
                        modifier = Modifier.testTag("daily_tab_sales")
                    )
                    FilterChip(
                        selected = selectedTab == DailyDetailTab.JAMA,
                        onClick = { selectedTab = DailyDetailTab.JAMA },
                        label = { Text(if (isHindi) "जमा (${dayJamaTxs.size})" else "Jama (${dayJamaTxs.size})") },
                        modifier = Modifier.testTag("daily_tab_jama")
                    )
                    FilterChip(
                        selected = selectedTab == DailyDetailTab.UDHAR,
                        onClick = { selectedTab = DailyDetailTab.UDHAR },
                        label = { Text(if (isHindi) "दिन का उधार (${dayUdharTxs.size})" else "Day Udhar (${dayUdharTxs.size})") },
                        modifier = Modifier.testTag("daily_tab_udhar")
                    )
                    FilterChip(
                        selected = selectedTab == DailyDetailTab.ALL_PENDING,
                        onClick = { selectedTab = DailyDetailTab.ALL_PENDING },
                        label = { Text(if (isHindi) "कुल बकाया (${pendingParties.size})" else "All Due (${pendingParties.size})") },
                        modifier = Modifier.testTag("daily_tab_all_pending")
                    )
                }

                // Body List
                LazyColumn(
                    modifier = Modifier.weight(1f).padding(horizontal = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 18.dp)
                ) {
                    when (selectedTab) {
                        DailyDetailTab.SALES -> {
                            item {
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        SplitPill("Cash", formatRupees(dayCashTotal), ledgerColors.jama)
                                        SplitPill("Online/UPI", formatRupees(dayUpiTotal), MaterialTheme.colorScheme.primary)
                                        SplitPill("Udhar", formatRupees(dayBillUdharTotal), ledgerColors.udhar)
                                    }
                                }
                            }
                            if (dayBills.isEmpty()) {
                                item { EmptyDayCard(if (isHindi) "इस तारीख को कोई बिल नहीं है।" else "No bills found on this date.") }
                            } else {
                                items(dayBills, key = { "bill_${it.id}" }) { bill ->
                                    Card(
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(16.dp))
                                            .clickable { onOpenBill(bill) }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(Icons.Default.ReceiptLong, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                            }
                                            Spacer(Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "#${bill.billNumber} • ${bill.customerName}",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${formatTimeOnly(bill.timestamp)} • ${bill.billType} • ${bill.paymentMode.replace("_", " ")}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Text(
                                                text = formatRupees(bill.grandTotal),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontFamily = JetBrainsMono,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        DailyDetailTab.JAMA -> {
                            if (dayJamaTxs.isEmpty()) {
                                item { EmptyDayCard(if (isHindi) "इस तारीख को कोई जमा नहीं मिला।" else "No Jama payments recorded on this date.") }
                            } else {
                                items(dayJamaTxs, key = { "jama_${it.id}" }) { tx ->
                                    DailyTxCard(
                                        partyName = partyNames[tx.partyId] ?: "Customer",
                                        partyPhone = partyPhones[tx.partyId].orEmpty(),
                                        tx = tx,
                                        isUdhar = false,
                                        onClick = { onOpenParty(tx.partyId) }
                                    )
                                }
                            }
                        }

                        DailyDetailTab.UDHAR -> {
                            if (dayUdharTxs.isEmpty()) {
                                item { EmptyDayCard(if (isHindi) "इस तारीख को कोई नया उधार नहीं है।" else "No Udhar entries recorded on this date.") }
                            } else {
                                items(dayUdharTxs, key = { "udhar_${it.id}" }) { tx ->
                                    DailyTxCard(
                                        partyName = partyNames[tx.partyId] ?: "Customer",
                                        partyPhone = partyPhones[tx.partyId].orEmpty(),
                                        tx = tx,
                                        isUdhar = true,
                                        onClick = { onOpenParty(tx.partyId) }
                                    )
                                }
                            }
                        }

                        DailyDetailTab.ALL_PENDING -> {
                            item {
                                Surface(
                                    color = ledgerColors.udharBg,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (isHindi) "कुल बकाया उधार" else "Total Pending Udhar",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = ledgerColors.udhar
                                        )
                                        Text(
                                            text = formatRupees(totalPendingUdhar),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontFamily = JetBrainsMono,
                                            fontWeight = FontWeight.Bold,
                                            color = ledgerColors.udhar
                                        )
                                    }
                                }
                            }
                            if (pendingParties.isEmpty()) {
                                item { EmptyDayCard(if (isHindi) "किसी ग्राहक पर उधार बाकी नहीं है!" else "All customer accounts are settled!") }
                            } else {
                                items(pendingParties, key = { "pend_${it.party.id}" }) { item ->
                                    Card(
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(16.dp))
                                            .clickable { onOpenParty(item.party.id) }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(item.party.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                                Text(
                                                    text = "${item.party.phone} • ${item.lastNote}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Text(
                                                text = formatRupees(item.netBalance),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontFamily = JetBrainsMono,
                                                fontWeight = FontWeight.Bold,
                                                color = ledgerColors.udhar
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = selectedDayStart)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { picked -> setDay(picked) }
                        showDatePicker = false
                    },
                    modifier = Modifier.testTag("calendar_confirm_button")
                ) { Text(if (isHindi) "चुनें" else "Select Date") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        setDay(System.currentTimeMillis())
                        showDatePicker = false
                    }) { Text(if (isHindi) "आज" else "Today") }
                    TextButton(onClick = { showDatePicker = false }) { Text(if (isHindi) "रद्द" else "Cancel") }
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@Composable
private fun DayMiniStat(
    label: String,
    value: String,
    bgColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = bgColor,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.85f), maxLines = 1)
            Text(value, style = MaterialTheme.typography.labelLarge, fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
        }
    }
}

@Composable
private fun SplitPill(label: String, amount: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(amount, style = MaterialTheme.typography.labelLarge, fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold, color = color)
    }
}

@Composable
private fun EmptyDayCard(message: String) {
    Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Default.EventNote, contentDescription = null, modifier = Modifier.size(44.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f))
            Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun DailyTxCard(
    partyName: String,
    partyPhone: String,
    tx: LedgerTransactionEntity,
    isUdhar: Boolean,
    onClick: () -> Unit
) {
    val ledgerColors = LocalLedgerColors.current
    val isCustomerUpi = tx.attachmentNote == "CUSTOMER_UPI_PENDING"
    val isCustomerCash = tx.attachmentNote == "CUSTOMER_CASH_PENDING"
    val isCustomerAppPay = isCustomerUpi || isCustomerCash
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (isCustomerAppPay) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(if (isUdhar) ledgerColors.udharBg else ledgerColors.jamaBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (isUdhar) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                    contentDescription = null,
                    tint = if (isUdhar) ledgerColors.udhar else ledgerColors.jama,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(partyName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    text = tx.note.ifBlank { if (isUdhar) "Udhar given" else "Jama payment" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        append(formatTimeOnly(tx.timestamp))
                        if (partyPhone.isNotBlank()) append(" • $partyPhone")
                        if (isCustomerUpi) append(" • UPI App")
                        if (isCustomerCash) append(" • Cash App")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isCustomerAppPay) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "${if (isUdhar) "+" else "-"}${formatRupees(tx.amount)}",
                style = MaterialTheme.typography.titleSmall,
                fontFamily = JetBrainsMono,
                fontWeight = FontWeight.Bold,
                color = if (isUdhar) ledgerColors.udhar else ledgerColors.jama
            )
        }
    }
}
