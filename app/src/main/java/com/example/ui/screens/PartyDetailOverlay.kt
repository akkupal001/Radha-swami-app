package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.LedgerTransactionEntity
import com.example.data.local.PartyEntity
import com.example.data.local.PartyType
import com.example.data.local.TransactionType
import com.example.ui.components.ShareCustomerApkDialog
import com.example.ui.components.UpiQrCodeView
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalLedgerColors
import com.example.util.*
import java.net.URLEncoder

@Composable
fun PartyDetailOverlay(
    partyWithBalance: PartyWithBalanceWrapper,
    transactions: List<LedgerTransactionEntity>,
    isHindi: Boolean,
    onBack: () -> Unit,
    onAddTransaction: (type: TransactionType, amount: Double, note: String, attachmentNote: String) -> Unit,
    onDeleteTransaction: (Long) -> Unit,
    onDeleteParty: (PartyEntity) -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val ledgerColors = LocalLedgerColors.current
    val copy = AppCopy(isHindi)

    val party = partyWithBalance.party
    val netBalance = partyWithBalance.netBalance

    var showTxDialog by remember { mutableStateOf<TransactionType?>(null) }
    var showReminderUpiDialog by remember { mutableStateOf(false) }
    var showShareApkDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Scaffold(
            topBar = {
                Surface(tonalElevation = 2.dp, color = MaterialTheme.colorScheme.surface) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("party_detail_back")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = party.name.take(1).uppercase(),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(party.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = "${party.phone.ifBlank { "No phone" }} • ${party.address.ifBlank { "Hathras" }}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Delete Party", tint = ledgerColors.udhar)
                        }
                    }
                }
            },
            bottomBar = {
                Surface(tonalElevation = 4.dp, color = MaterialTheme.colorScheme.surface) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = { showTxDialog = TransactionType.UDHAR },
                            colors = ButtonDefaults.buttonColors(containerColor = ledgerColors.udhar),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("gave_udhar_button")
                        ) {
                            Icon(Icons.Default.ArrowUpward, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(copy.youGave, maxLines = 1)
                        }
                        Button(
                            onClick = { showTxDialog = TransactionType.JAMA },
                            colors = ButtonDefaults.buttonColors(containerColor = ledgerColors.jama),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("got_jama_button")
                        ) {
                            Icon(Icons.Default.ArrowDownward, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(copy.youGot, maxLines = 1)
                        }
                    }
                }
            }
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 14.dp)
            ) {
                // Balance Summary Card
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (netBalance > 0) ledgerColors.udharBg else ledgerColors.jamaBg
                        ),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = when {
                                            netBalance > 0 -> if (isHindi) "बाकी उधार (लेना है)" else "Pending Udhar (You Will Get)"
                                            netBalance < 0 -> if (isHindi) "अग्रिम जमा" else "Advance / Credit"
                                            else -> if (isHindi) "हिसाब बराबर" else "Account Settled"
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = formatRupees(kotlin.math.abs(netBalance)),
                                        style = MaterialTheme.typography.headlineMedium,
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.Bold,
                                        color = if (netBalance > 0) ledgerColors.udhar else ledgerColors.jama
                                    )
                                }
                                Surface(
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalAlignment = Alignment.End
                                    ) {
                                        Text("Gave: ${formatRupees(partyWithBalance.totalUdhar)}", style = MaterialTheme.typography.labelSmall, color = ledgerColors.udhar)
                                        Text("Got: ${formatRupees(partyWithBalance.totalJama)}", style = MaterialTheme.typography.labelSmall, color = ledgerColors.jama)
                                    }
                                }
                            }

                            Spacer(Modifier.height(14.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton(
                                    onClick = { showReminderUpiDialog = true },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("send_reminder_button")
                                ) {
                                    Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("${copy.sendReminder} / UPI", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = {
                                        val file = PdfReportHelper.createCustomerStatementPdf(
                                            context = context,
                                            party = party,
                                            transactions = transactions,
                                            netUdhar = netBalance
                                        )
                                        PdfReportHelper.printPdfFile(context, file, "Statement_${party.name}")
                                    },
                                    modifier = Modifier.testTag("statement_pdf_button")
                                ) {
                                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("PDF")
                                }
                            }
                            if (party.partyType == PartyType.CUSTOMER.name) {
                                Spacer(Modifier.height(8.dp))
                                Button(
                                    onClick = { showShareApkDialog = true },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("party_share_apk_button")
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(if (isHindi) "ग्राहक को ऐप APK WhatsApp पर भेजें" else "Share App APK on WhatsApp")
                                }
                            }
                        }
                    }
                }

                item {
                    Text(
                        text = if (isHindi) "लेन-देन का विवरण (${transactions.size})" else "Transaction History (${transactions.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }

                if (transactions.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No transactions yet. Tap You Gave or You Got below.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(transactions, key = { it.id }) { tx ->
                        val isUdhar = tx.type == TransactionType.UDHAR.name
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(if (isUdhar) ledgerColors.udharBg else ledgerColors.jamaBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isUdhar) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                                        contentDescription = null,
                                        tint = if (isUdhar) ledgerColors.udhar else ledgerColors.jama,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tx.note.ifBlank { if (isUdhar) "Udhar Given" else "Payment Received" },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = buildString {
                                            append(formatDateTime(tx.timestamp))
                                            if (tx.billNumber.isNotBlank()) append(" • #${tx.billNumber}")
                                            if (tx.attachmentNote.isNotBlank()) append(" • 📎 ${tx.attachmentNote}")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "${if (isUdhar) "+" else "-"}${formatRupees(tx.amount)}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isUdhar) ledgerColors.udhar else ledgerColors.jama
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (party.phone.isNotBlank()) {
                                            IconButton(
                                                onClick = {
                                                    val msg = PdfReportHelper.buildTransactionSmsMessage(
                                                        partyName = party.name,
                                                        type = if (isUdhar) TransactionType.UDHAR else TransactionType.JAMA,
                                                        amount = tx.amount,
                                                        updatedNetBalance = netBalance,
                                                        note = tx.note,
                                                        isHindi = isHindi
                                                    )
                                                    PdfReportHelper.sendSms(context, party.phone, msg)
                                                },
                                                modifier = Modifier.testTag("tx_sms_${tx.id}")
                                            ) {
                                                Icon(
                                                    Icons.Default.Sms,
                                                    contentDescription = "Send SMS",
                                                    modifier = Modifier.size(18.dp),
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = { onDeleteTransaction(tx.id) },
                                            modifier = Modifier.testTag("tx_delete_${tx.id}")
                                        ) {
                                            Icon(
                                                Icons.Default.DeleteOutline,
                                                contentDescription = "Delete Entry",
                                                modifier = Modifier.size(18.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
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

    // Add Transaction Dialog
    showTxDialog?.let { txType ->
        var amountStr by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("") }
        var attachmentNote by remember { mutableStateOf("") }
        var sendSmsOnSave by remember(party.phone) { mutableStateOf(party.phone.isNotBlank()) }
        val isUdhar = txType == TransactionType.UDHAR

        AlertDialog(
            onDismissRequest = { showTxDialog = null },
            title = {
                Text(
                    text = if (isUdhar) copy.youGave else copy.youGot,
                    color = if (isUdhar) ledgerColors.udhar else ledgerColors.jama,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = amountStr,
                        onValueChange = { amountStr = it },
                        label = { Text("Amount (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tx_amount_input")
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Note (Items / Cash / UPI)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = attachmentNote,
                        onValueChange = { attachmentNote = it },
                        label = { Text("Bill Ref / Attachment Note (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (party.phone.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        Icons.Default.Sms,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column {
                                        Text(
                                            text = if (isHindi) "मोबाइल पर SMS भेजें" else "Send SMS Alert",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = party.phone,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Switch(
                                    checked = sendSmsOnSave,
                                    onCheckedChange = { sendSmsOnSave = it },
                                    modifier = Modifier.testTag("tx_send_sms_switch")
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val amt = amountStr.toDoubleOrNull() ?: 0.0
                        if (amt > 0.0) {
                            val updatedBalance = if (isUdhar) netBalance + amt else netBalance - amt
                            onAddTransaction(txType, amt, note, attachmentNote)
                            showTxDialog = null
                            if (sendSmsOnSave && party.phone.isNotBlank()) {
                                val smsMsg = PdfReportHelper.buildTransactionSmsMessage(
                                    partyName = party.name,
                                    type = txType,
                                    amount = amt,
                                    updatedNetBalance = updatedBalance,
                                    note = note.trim(),
                                    isHindi = isHindi
                                )
                                PdfReportHelper.sendSms(context, party.phone, smsMsg)
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isUdhar) ledgerColors.udhar else ledgerColors.jama
                    ),
                    modifier = Modifier.testTag("tx_save_button")
                ) {
                    Text(if (sendSmsOnSave && party.phone.isNotBlank()) (if (isHindi) "सेव + SMS" else "Save & SMS") else "Save Entry")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTxDialog = null }) { Text("Cancel") }
            }
        )
    }

    // Reminder + UPI QR Dialog
    if (showReminderUpiDialog) {
        val payAmt = netBalance.coerceAtLeast(0.0)
        val reminderText = PdfReportHelper.buildReminderMessage(party, payAmt, isHindi)
        val encodedName = URLEncoder.encode(StoreInfo.NAME_EN, "UTF-8")
        val upiUri = if (payAmt > 0) {
            "upi://pay?pa=${StoreInfo.UPI_ID}&pn=$encodedName&am=${String.format("%.2f", payAmt)}&cu=INR"
        } else {
            "upi://pay?pa=${StoreInfo.UPI_ID}&pn=$encodedName&cu=INR"
        }

        AlertDialog(
            onDismissRequest = { showReminderUpiDialog = false },
            title = { Text(if (isHindi) "पेमेंट रिमाइंडर & UPI QR" else "Payment Reminder & UPI QR") },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    UpiQrCodeView(
                        upiLink = upiUri,
                        modifier = Modifier.size(170.dp)
                    )
                    Text(
                        text = "UPI: ${StoreInfo.UPI_ID} • ${formatRupees(payAmt)}",
                        style = MaterialTheme.typography.titleSmall,
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = reminderText,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { PdfReportHelper.openWhatsAppDirect(context, party.phone, reminderText) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("WhatsApp", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { PdfReportHelper.sendSms(context, party.phone, reminderText) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("SMS", maxLines = 1)
                        }
                        IconButton(onClick = { clipboard.setText(AnnotatedString(reminderText)) }) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy Reminder")
                        }
                    }
                    if (payAmt > 0) {
                        Button(
                            onClick = {
                                onAddTransaction(
                                    TransactionType.JAMA,
                                    payAmt,
                                    "UPI QR Auto-Settlement",
                                    "UPI ${StoreInfo.UPI_ID}"
                                )
                                showReminderUpiDialog = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ledgerColors.jama),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Record UPI Payment & Settle")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showReminderUpiDialog = false }) { Text("Close") }
            }
        )
    }

    if (showShareApkDialog) {
        ShareCustomerApkDialog(
            customer = party,
            isHindi = isHindi,
            onDismiss = { showShareApkDialog = false },
            onShowSnackbar = onShowSnackbar
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete ${party.name}?") },
            text = { Text("This will remove ${party.name} from your Khata list.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteParty(party)
                        showDeleteConfirm = false
                        onBack()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ledgerColors.udhar)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

data class PartyWithBalanceWrapper(
    val party: PartyEntity,
    val totalUdhar: Double,
    val totalJama: Double,
    val netBalance: Double
)
