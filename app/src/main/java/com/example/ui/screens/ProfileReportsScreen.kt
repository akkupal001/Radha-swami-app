package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.local.BillEntity
import com.example.data.repository.KiranaRepository
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalLedgerColors
import com.example.util.*
import com.example.viewmodel.DailyEmailPayload
import com.example.viewmodel.KiranaUiState
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader

@Composable
fun ProfileReportsScreen(
    uiState: KiranaUiState,
    onToggleDarkMode: (Boolean) -> Unit,
    onToggleLanguage: (Boolean) -> Unit,
    onManualSync: () -> Unit,
    onAddDeviceSlot: (String, String) -> Unit,
    onRemoveDeviceSlot: (String) -> Unit,
    onLogout: () -> Unit,
    onOpenBill: (BillEntity) -> Unit,
    onExportBackupJson: suspend () -> String,
    onImportBackupJson: (String) -> Unit,
    onUpdateBackupSettings: (email: String, whatsappNumber: String, auto11Pm: Boolean, emailWebhookUrl: String, whatsappWebhookUrl: String) -> Unit,
    onBuildDailyEmailPayload: suspend () -> DailyEmailPayload,
    onMarkDailyEmailSent: () -> Unit,
    onMarkDailyWhatsappSent: () -> Unit,
    onOpenStickyNotes: () -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isHindi = uiState.settings.isHindi
    val ledgerColors = LocalLedgerColors.current

    var showAddDeviceDialog by remember { mutableStateOf(false) }
    var backupEmail by remember(uiState.settings.backupEmail) { mutableStateOf(uiState.settings.backupEmail) }
    var backupWhatsapp by remember(uiState.settings.backupWhatsappNumber) { mutableStateOf(uiState.settings.backupWhatsappNumber) }
    var auto11PmEnabled by remember(uiState.settings.auto11PmBackupEnabled) { mutableStateOf(uiState.settings.auto11PmBackupEnabled) }
    var emailWebhookUrl by remember(uiState.settings.emailWebhookUrl) { mutableStateOf(uiState.settings.emailWebhookUrl) }
    var whatsappWebhookUrl by remember(uiState.settings.whatsappWebhookUrl) { mutableStateOf(uiState.settings.whatsappWebhookUrl) }
    var showWebhookSection by remember { mutableStateOf(false) }
    var isSendingBackup by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            onShowSnackbar("Notification permission denied — 11:00 PM reminder will show when app opens")
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val json = onExportBackupJson()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
                onShowSnackbar("Exported JSON backup successfully")
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val content = context.contentResolver.openInputStream(uri)?.use { input ->
                    BufferedReader(InputStreamReader(input)).readText()
                }
                if (!content.isNullOrBlank()) {
                    onImportBackupJson(content)
                }
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(top = 14.dp, bottom = 28.dp)
    ) {
        // Storefront Banner & Profile Card
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Box(modifier = Modifier.fillMaxWidth().height(170.dp)) {
                        Image(
                            painter = painterResource(id = R.drawable.store_logo),
                            contentDescription = "Radha Swami General and Kirana Store Photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))))
                        )
                        Column(modifier = Modifier.align(Alignment.BottomStart).padding(14.dp)) {
                            Text(StoreInfo.NAME_EN, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color.White)
                            Text(StoreInfo.NAME_HI, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.9f))
                        }
                    }
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Prop: ${StoreInfo.OWNER_EN} (${StoreInfo.OWNER_HI})", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Phone, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Mob: ${StoreInfo.PHONE} • UPI: ${StoreInfo.UPI_ID}", style = MaterialTheme.typography.bodyMedium, fontFamily = JetBrainsMono)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(StoreInfo.ADDRESS_EN, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        // Theme, Language & Sticky Notes
        item {
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (isHindi) "ऐप सेटिंग्स और थीम" else "Appearance & Preferences",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.DarkMode, contentDescription = null)
                            Spacer(Modifier.width(10.dp))
                            Text(if (isHindi) "डार्क मोड (Dark Mode)" else "Dark Mode")
                        }
                        Switch(checked = uiState.settings.isDarkMode, onCheckedChange = onToggleDarkMode, modifier = Modifier.testTag("profile_dark_mode_switch"))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Translate, contentDescription = null)
                            Spacer(Modifier.width(10.dp))
                            Text("Hindi / हिंदी भाषा")
                        }
                        Switch(checked = uiState.settings.isHindi, onCheckedChange = onToggleLanguage, modifier = Modifier.testTag("profile_lang_switch"))
                    }
                    OutlinedButton(onClick = onOpenStickyNotes, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.StickyNote2, contentDescription = null, tint = ledgerColors.saffron)
                        Spacer(Modifier.width(8.dp))
                        Text("Open Owner Order Sticky Notes (${uiState.pendingStickyCount})")
                    }
                }
            }
        }

        // Automatic Daily 11:00 PM Email & WhatsApp Backup Card
        item {
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.ScheduleSend, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Daily 11:00 PM Auto Backup", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = "Email: ${uiState.settings.lastDailyEmailDate.ifBlank { "Pending" }} • WhatsApp: ${uiState.settings.lastDailyWhatsappDate.ifBlank { "Pending" }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Auto 11:00 PM Email & WhatsApp Backup", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Switch(
                            checked = auto11PmEnabled,
                            onCheckedChange = { checked ->
                                auto11PmEnabled = checked
                                if (checked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                                    if (!granted) notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                                DailyBackupHelper.scheduleDaily11PmAlarm(context, checked)
                                onUpdateBackupSettings(backupEmail, backupWhatsapp, checked, emailWebhookUrl, whatsappWebhookUrl)
                            },
                            modifier = Modifier.testTag("auto_11pm_switch")
                        )
                    }

                    OutlinedTextField(
                        value = backupEmail,
                        onValueChange = { backupEmail = it },
                        label = { Text("Store Backup Email") },
                        leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("backup_email_input")
                    )

                    OutlinedTextField(
                        value = backupWhatsapp,
                        onValueChange = { backupWhatsapp = it },
                        label = { Text("Backup WhatsApp Number") },
                        leadingIcon = { Icon(Icons.Default.Chat, contentDescription = null) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("backup_whatsapp_input")
                    )

                    if (uiState.settings.lastAutoBackupNote.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = uiState.settings.lastAutoBackupNote,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    TextButton(
                        onClick = { showWebhookSection = !showWebhookSection },
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            if (showWebhookSection) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (showWebhookSection) "Hide Background Auto-Send Webhooks" else "Configure Zero-Click Background Webhooks (Optional)",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }

                    if (showWebhookSection) {
                        OutlinedTextField(
                            value = emailWebhookUrl,
                            onValueChange = { emailWebhookUrl = it },
                            label = { Text("Email Webhook URL (EmailJS / Resend / Script)") },
                            placeholder = { Text("https://...") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("email_webhook_input")
                        )
                        OutlinedTextField(
                            value = whatsappWebhookUrl,
                            onValueChange = { whatsappWebhookUrl = it },
                            label = { Text("WhatsApp Webhook / CallMeBot URL") },
                            placeholder = { Text("https://api.callmebot.com/whatsapp.php?phone=919927652086&apikey=...&text={text}") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("whatsapp_webhook_input")
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            DailyBackupHelper.scheduleDaily11PmAlarm(context, auto11PmEnabled)
                            onUpdateBackupSettings(backupEmail, backupWhatsapp, auto11PmEnabled, emailWebhookUrl, whatsappWebhookUrl)
                        },
                        modifier = Modifier.fillMaxWidth().testTag("save_email_settings_button")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save Daily Auto-Backup Settings")
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            enabled = !isSendingBackup,
                            onClick = {
                                scope.launch {
                                    isSendingBackup = true
                                    val payload = onBuildDailyEmailPayload()
                                    val file = DailyBackupHelper.createBackupJsonFile(context, payload.jsonBackup)
                                    if (emailWebhookUrl.isNotBlank()) {
                                        val res = DailyBackupHelper.postBackupToWebhook(
                                            emailWebhookUrl, payload.recipientEmail, payload.subject, payload.body, payload.jsonBackup
                                        )
                                        if (res.isSuccess) {
                                            onShowSnackbar("Auto-sent backup email to ${payload.recipientEmail}!")
                                        }
                                    }
                                    DailyBackupHelper.launchEmailWithBackup(
                                        context, payload.recipientEmail, payload.subject, payload.body, file
                                    )
                                    onMarkDailyEmailSent()
                                    isSendingBackup = false
                                }
                            },
                            modifier = Modifier.weight(1f).testTag("send_backup_now_button")
                        ) {
                            Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Email Backup", maxLines = 1)
                        }

                        FilledTonalButton(
                            enabled = !isSendingBackup,
                            onClick = {
                                scope.launch {
                                    isSendingBackup = true
                                    val payload = onBuildDailyEmailPayload()
                                    if (whatsappWebhookUrl.isNotBlank()) {
                                        val res = DailyBackupHelper.postWhatsappToWebhook(
                                            whatsappWebhookUrl, payload.backupWhatsapp, payload.whatsappSummary, payload.jsonBackup
                                        )
                                        if (res.isSuccess) {
                                            onShowSnackbar("Auto-sent backup to WhatsApp ${payload.backupWhatsapp}!")
                                        }
                                    }
                                    DailyBackupHelper.launchWhatsappBackupDirect(
                                        context, payload.backupWhatsapp, payload.whatsappSummary
                                    )
                                    onMarkDailyWhatsappSent()
                                    isSendingBackup = false
                                }
                            },
                            modifier = Modifier.weight(1f).testTag("send_whatsapp_backup_now_button")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("WhatsApp", maxLines = 1)
                        }
                    }

                    OutlinedButton(
                        enabled = !isSendingBackup,
                        onClick = {
                            scope.launch {
                                isSendingBackup = true
                                val payload = onBuildDailyEmailPayload()
                                val file = DailyBackupHelper.createBackupJsonFile(context, payload.jsonBackup)
                                DailyBackupHelper.shareBackupJsonOnWhatsapp(context, payload.whatsappSummary, file)
                                onMarkDailyWhatsappSent()
                                isSendingBackup = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("share_json_whatsapp_button")
                    ) {
                        Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Attach .JSON Backup on WhatsApp (${backupWhatsapp})", maxLines = 1)
                    }
                }
            }
        }

        // Active Devices (Max 3)
        item {
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text("Active Devices (${uiState.deviceSessions.size}/${KiranaRepository.MAX_ACTIVE_DEVICES} Max)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Auto-refresh every 15s • Last: ${formatTimeOnly(uiState.settings.lastSyncTime)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = onManualSync) {
                            Icon(Icons.Default.Sync, contentDescription = "Sync Now", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    uiState.deviceSessions.forEach { session ->
                        Surface(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Devices, contentDescription = null, tint = if (session.isCurrentDevice) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${session.memberName} (${session.role})${if (session.isCurrentDevice) " • This Device" else ""}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text("${session.deviceId} • Synced ${formatTimeOnly(session.lastSyncAt)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (!session.isCurrentDevice) {
                                    IconButton(onClick = { onRemoveDeviceSlot(session.deviceId) }) {
                                        Icon(Icons.Default.Close, contentDescription = "Remove Device", tint = ledgerColors.udhar)
                                    }
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { showAddDeviceDialog = true }, enabled = uiState.deviceSessions.size < KiranaRepository.MAX_ACTIVE_DEVICES, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.AddCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Pair Device", maxLines = 1)
                        }
                        Button(onClick = onLogout, colors = ButtonDefaults.buttonColors(containerColor = ledgerColors.udhar), modifier = Modifier.weight(1f).testTag("logout_button")) {
                            Icon(Icons.Default.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Logout", maxLines = 1)
                        }
                    }
                }
            }
        }

        // Business Reports PDF
        item {
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(if (isHindi) "व्यापार रिपोर्ट (दैनिक / मासिक)" else "Business Reports (Daily & Monthly)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Today's Sales")
                        Text(formatRupees(uiState.todaySales), fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("This Month's Sales")
                        Text(formatRupees(uiState.monthSales), fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Pending Udhar (Due)")
                        Text(formatRupees(uiState.totalUdhar), fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold, color = ledgerColors.udhar)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Total Jama Collected")
                        Text(formatRupees(uiState.totalJama), fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold, color = ledgerColors.jama)
                    }
                    Button(
                        onClick = {
                            val pdf = PdfReportHelper.createBusinessReportPdf(
                                context, uiState.totalUdhar, uiState.totalJama, uiState.todaySales, uiState.monthSales,
                                uiState.stockValuation, uiState.lowStockCount, uiState.parties.map { it.party to it.netBalance }
                            )
                            PdfReportHelper.printPdfFile(context, pdf, "Radha_Swami_General_Kirana_Business_Report")
                        },
                        modifier = Modifier.fillMaxWidth().testTag("export_report_pdf_button")
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Print / Save Business Report PDF")
                    }
                }
            }
        }

        // Local JSON Backup & Restore
        item {
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Local JSON Backup & Restore", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Export full store data (customers, khata, stock, bills, sticky notes) or restore from any emailed .json backup file.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { exportLauncher.launch("radha-swami-general-kirana-backup-${DailyBackupHelper.todayDateKey()}.json") },
                            modifier = Modifier.weight(1f).testTag("export_json_button")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export JSON", maxLines = 1)
                        }
                        Button(
                            onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                            modifier = Modifier.weight(1f).testTag("import_json_button")
                        ) {
                            Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Restore JSON", maxLines = 1)
                        }
                    }
                }
            }
        }

        item { Text("Recent Bills (${uiState.bills.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }

        items(uiState.bills.take(15), key = { it.id }) { bill ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { onOpenBill(bill) }
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.ReceiptLong, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("#${bill.billNumber} • ${bill.customerName}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        Text("${bill.billType} • ${bill.paymentMode.replace("_", " ")} • ${formatDateTime(bill.timestamp)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(formatRupees(bill.grandTotal), style = MaterialTheme.typography.titleSmall, fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }

    if (showAddDeviceDialog) {
        var devName by remember { mutableStateOf("Staff Counter ${uiState.deviceSessions.size + 1}") }
        var devRole by remember { mutableStateOf("Counter ${uiState.deviceSessions.size + 1}") }
        AlertDialog(
            onDismissRequest = { showAddDeviceDialog = false },
            title = { Text("Authorize Staff Device Slot") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Maximum 3 concurrent devices can stay logged in under Store ID 6397717298.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(value = devName, onValueChange = { devName = it }, label = { Text("Member / Staff Name") }, singleLine = true)
                    OutlinedTextField(value = devRole, onValueChange = { devRole = it }, label = { Text("Device Label") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    onAddDeviceSlot(devName, devRole)
                    showAddDeviceDialog = false
                }) { Text("Add Slot") }
            },
            dismissButton = { TextButton(onClick = { showAddDeviceDialog = false }) { Text("Cancel") } }
        )
    }
}
