package com.example.util

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import com.example.MainActivity
import com.example.data.local.*
import com.example.data.remote.CloudStoreRepository
import com.example.data.remote.CloudSyncEngine
import com.example.data.repository.KiranaRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED) {
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val prefs = StorePreferences(context)
                    val settings = prefs.settingsFlow.first()
                    DailyBackupHelper.scheduleDaily11PmAlarm(context, settings.auto11PmBackupEnabled)
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}

class DailyReportReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = KiranaDatabase.getInstance(context)
                val prefs = StorePreferences(context)
                val settings = prefs.settingsFlow.first()

                // Reschedule next day's 11:00 PM alarm automatically
                DailyBackupHelper.scheduleDaily11PmAlarm(context, settings.auto11PmBackupEnabled)
                if (!settings.auto11PmBackupEnabled) return@launch

                val cloud = CloudStoreRepository(context)
                val syncEngine = CloudSyncEngine(db.kiranaDao(), prefs, cloud)
                val repo = KiranaRepository(db.kiranaDao(), prefs, cloud, syncEngine)
                val parties = db.kiranaDao().getAllPartiesOnce()
                val transactions = db.kiranaDao().getAllTransactionsOnce()
                val products = db.kiranaDao().getAllProductsOnce()
                val bills = db.kiranaDao().getAllBillsOnce()

                val startOfDay = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                }.timeInMillis

                val txByParty = transactions.groupBy { it.partyId }
                val totalUdhar = parties.sumOf { p ->
                    val txs = txByParty[p.id].orEmpty()
                    val u = txs.filter { it.type == TransactionType.UDHAR.name }.sumOf { it.amount }
                    val j = txs.filter { it.type == TransactionType.JAMA.name }.sumOf { it.amount }
                    (u - j).coerceAtLeast(0.0)
                }
                val totalJama = transactions.filter { it.type == TransactionType.JAMA.name }.sumOf { it.amount }
                val todayBills = bills.filter { it.timestamp >= startOfDay }
                val todaySales = todayBills.sumOf { it.grandTotal }
                val todayTxs = transactions.filter { it.timestamp >= startOfDay }
                val partyNames = parties.associate { it.id to it.name }

                val subject = DailyBackupHelper.buildDailyEmailSubject()
                val body = DailyBackupHelper.buildDailyEmailBody(
                    todaySales = todaySales,
                    totalUdhar = totalUdhar,
                    totalJama = totalJama,
                    netKhata = totalUdhar,
                    todayBills = todayBills,
                    todayTransactions = todayTxs,
                    products = products,
                    partyNamesById = partyNames
                )
                val whatsappSummary = DailyBackupHelper.buildDailyWhatsappSummary(
                    todaySales = todaySales,
                    totalUdhar = totalUdhar,
                    totalJama = totalJama,
                    todayBillsCount = todayBills.size,
                    todayTxsCount = todayTxs.size,
                    products = products
                )
                val json = repo.exportBackupJson()
                val todayKey = DailyBackupHelper.todayDateKey()

                // Always save an automatic 11:00 PM backup snapshot on device storage
                val backupDir = File(context.filesDir, "daily_backups").apply { mkdirs() }
                val snapshotFile = File(backupDir, "radha-swami-general-kirana-backup-$todayKey.json")
                FileOutputStream(snapshotFile).use { it.write(json.toByteArray(Charsets.UTF_8)) }

                var autoEmailSent = false
                if (settings.emailWebhookUrl.isNotBlank()) {
                    val result = DailyBackupHelper.postBackupToWebhook(
                        webhookUrl = settings.emailWebhookUrl,
                        recipientEmail = settings.backupEmail,
                        subject = subject,
                        body = body,
                        jsonBackup = json
                    )
                    if (result.isSuccess) {
                        autoEmailSent = true
                        prefs.markDailyEmailSent(todayKey)
                    }
                }

                var autoWhatsappSent = false
                if (settings.whatsappWebhookUrl.isNotBlank()) {
                    val waResult = DailyBackupHelper.postWhatsappToWebhook(
                        webhookUrl = settings.whatsappWebhookUrl,
                        phone = settings.backupWhatsappNumber,
                        summaryText = whatsappSummary,
                        jsonBackup = json
                    )
                    if (waResult.isSuccess) {
                        autoWhatsappSent = true
                        prefs.markDailyWhatsappSent(todayKey)
                    }
                }

                val statusNote = "11:00 PM Auto-Run ($todayKey): Snapshot saved" +
                    " • Email(${settings.backupEmail}): ${if (autoEmailSent) "Auto-Sent" else "Ready"}" +
                    " • WhatsApp(${settings.backupWhatsappNumber}): ${if (autoWhatsappSent) "Auto-Sent" else "Ready"}"
                prefs.updateAutoBackupNote(statusNote)

                postBackupNotification(
                    context = context,
                    autoEmailSent = autoEmailSent,
                    autoWhatsappSent = autoWhatsappSent,
                    recipientEmail = settings.backupEmail,
                    whatsappPhone = settings.backupWhatsappNumber
                )
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun postBackupNotification(
        context: Context,
        autoEmailSent: Boolean,
        autoWhatsappSent: Boolean,
        recipientEmail: String,
        whatsappPhone: String
    ) {
        val channelId = "daily_kirana_backup"
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                channelId,
                "11:00 PM Daily Store Backup",
                NotificationManager.IMPORTANCE_HIGH
            )
            nm.createNotificationChannel(ch)
        }
        val bothAutoSent = autoEmailSent && autoWhatsappSent

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("trigger_daily_backup", !bothAutoSent)
        }
        val openPi = PendingIntent.getActivity(
            context,
            2300,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val emailIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("trigger_daily_email", true)
        }
        val emailPi = PendingIntent.getActivity(
            context,
            2301,
            emailIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val whatsappIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("trigger_daily_whatsapp", true)
        }
        val whatsappPi = PendingIntent.getActivity(
            context,
            2302,
            whatsappIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (bothAutoSent) {
            "11:00 PM Auto Backup Sent (Email & WhatsApp)"
        } else {
            "11:00 PM Daily Backup Ready"
        }
        val text = if (bothAutoSent) {
            "Daily report & JSON sent to $recipientEmail and WhatsApp $whatsappPhone."
        } else {
            "Daily JSON saved. Tap to send to Email ($recipientEmail) & WhatsApp ($whatsappPhone)."
        }

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_email)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(openPi)

        if (!autoEmailSent) {
            builder.addAction(android.R.drawable.ic_dialog_email, "Send Email", emailPi)
        }
        if (!autoWhatsappSent) {
            builder.addAction(android.R.drawable.ic_menu_share, "Send WhatsApp", whatsappPi)
        }

        try {
            nm.notify(2300, builder.build())
        } catch (_: SecurityException) {
        }
    }
}

object DailyBackupHelper {
    fun todayDateKey(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return sdf.format(Date())
    }

    fun scheduleDaily11PmAlarm(context: Context, enabled: Boolean) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, DailyReportReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            context,
            2300,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        if (!enabled) {
            am.cancel(pi)
            return
        }
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        am.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            cal.timeInMillis,
            pi
        )
    }

    fun shouldTriggerCatchUp(
        lastEmailDate: String,
        lastWhatsappDate: String,
        autoEnabled: Boolean
    ): Boolean {
        if (!autoEnabled) return false
        val today = todayDateKey()
        val bothDoneToday = lastEmailDate == today && lastWhatsappDate == today
        if (bothDoneToday) return false
        val cal = Calendar.getInstance()
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        return hour >= 23 || lastEmailDate.isNotBlank() || lastWhatsappDate.isNotBlank()
    }

    fun buildDailyEmailSubject(): String =
        "${StoreInfo.NAME_EN} - Daily Store Report & Backup (${todayDateKey()})"

    fun buildDailyEmailBody(
        todaySales: Double,
        totalUdhar: Double,
        totalJama: Double,
        netKhata: Double,
        todayBills: List<BillEntity>,
        todayTransactions: List<LedgerTransactionEntity>,
        products: List<ProductEntity>,
        partyNamesById: Map<Long, String>
    ): String {
        val lowStock = products.filter { it.stockQty <= it.lowStockThreshold }
        return buildString {
            appendLine("${StoreInfo.NAME_EN} (${StoreInfo.NAME_HI})")
            appendLine("Prop: ${StoreInfo.OWNER_EN} | Mob: ${StoreInfo.PHONE}")
            appendLine("Address: ${StoreInfo.ADDRESS_EN}")
            appendLine("Date: ${todayDateKey()} • Daily 11:00 PM Report")
            appendLine("==========================================")
            appendLine("1. DAILY SUMMARY")
            appendLine("- Today's Sales: ${formatRupees(todaySales)}")
            appendLine("- Total Pending Udhar: ${formatRupees(totalUdhar)}")
            appendLine("- Total Jama Collected: ${formatRupees(totalJama)}")
            appendLine("- Current Net Khata Balance: ${formatRupees(netKhata)}")
            appendLine()
            appendLine("2. ITEMIZED BILLS TODAY (${todayBills.size})")
            if (todayBills.isEmpty()) {
                appendLine("- No bills generated today.")
            } else {
                todayBills.forEach { b ->
                    appendLine("- #${b.billNumber} | ${b.customerName} | ${b.billType} | ${formatRupees(b.grandTotal)} (${b.paymentMode})")
                }
            }
            appendLine()
            appendLine("3. TODAY'S KHATA TRANSACTIONS (${todayTransactions.size})")
            if (todayTransactions.isEmpty()) {
                appendLine("- No Khata entries recorded today.")
            } else {
                todayTransactions.forEach { tx ->
                    val name = partyNamesById[tx.partyId] ?: "Customer #${tx.partyId}"
                    appendLine("- $name | ${tx.type} | ${formatRupees(tx.amount)} | ${tx.note}")
                }
            }
            appendLine()
            appendLine("4. STOCK STATUS & LOW-STOCK ALERTS (${lowStock.size} alerts / ${products.size} items)")
            if (lowStock.isNotEmpty()) {
                appendLine("LOW STOCK ALERTS:")
                lowStock.forEach { p ->
                    appendLine("  ! ${p.name}: ${formatQty(p.stockQty)} ${p.unit} (Alert < ${formatQty(p.lowStockThreshold)})")
                }
            }
            appendLine("ALL INVENTORY:")
            products.forEach { p ->
                appendLine("  • ${p.name}: ${formatQty(p.stockQty)} ${p.unit} @ ${formatRupees(p.sellingPrice)}")
            }
            appendLine("==========================================")
            appendLine("Attached: radha-swami-general-kirana-backup-${todayDateKey()}.json")
        }
    }

    fun buildDailyWhatsappSummary(
        todaySales: Double,
        totalUdhar: Double,
        totalJama: Double,
        todayBillsCount: Int,
        todayTxsCount: Int,
        products: List<ProductEntity>
    ): String {
        val lowStock = products.filter { it.stockQty <= it.lowStockThreshold }
        return buildString {
            appendLine("*${StoreInfo.NAME_EN}*")
            appendLine("Daily Store Backup (${todayDateKey()})")
            appendLine("Prop: ${StoreInfo.OWNER_EN} | Mob: ${StoreInfo.PHONE}")
            appendLine("--------------------------------")
            appendLine("Today's Sales: *${formatRupees(todaySales)}* ($todayBillsCount bills)")
            appendLine("Total Udhar Due: *${formatRupees(totalUdhar)}*")
            appendLine("Total Jama Received: *${formatRupees(totalJama)}*")
            appendLine("Today's Khata Entries: $todayTxsCount")
            appendLine("Total Stock Items: ${products.size} | Low Stock: ${lowStock.size}")
            if (lowStock.isNotEmpty()) {
                appendLine("Low Stock Alerts:")
                lowStock.take(6).forEach { p ->
                    appendLine("• ${p.name}: ${formatQty(p.stockQty)} ${p.unit}")
                }
            }
            appendLine("--------------------------------")
            appendLine("Backup File: radha-swami-general-kirana-backup-${todayDateKey()}.json")
        }
    }

    fun createBackupJsonFile(context: Context, jsonContent: String): File {
        val file = File(context.cacheDir, "radha-swami-general-kirana-backup-${todayDateKey()}.json")
        FileOutputStream(file).use { it.write(jsonContent.toByteArray(Charsets.UTF_8)) }
        return file
    }

    fun launchEmailWithBackup(
        context: Context,
        recipientEmail: String,
        subject: String,
        body: String,
        jsonBackupFile: File
    ) {
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            jsonBackupFile
        )
        val emailIntent = Intent(Intent.ACTION_SEND).apply {
            type = "message/rfc822"
            putExtra(Intent.EXTRA_EMAIL, arrayOf(recipientEmail))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            context.startActivity(Intent.createChooser(emailIntent, "Send Daily Backup Email"))
        } catch (_: Exception) {
            val fallback = Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_EMAIL, arrayOf(recipientEmail))
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, body)
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(fallback, "Send Backup to $recipientEmail"))
        }
    }

    fun launchWhatsappBackupDirect(
        context: Context,
        phone: String,
        summaryText: String
    ) {
        val digits = phone.filter { it.isDigit() }.takeLast(10)
        val formatted = if (digits.length == 10) "91$digits" else digits
        val encoded = URLEncoder.encode(summaryText, "UTF-8")
        val uri = Uri.parse("https://wa.me/$formatted?text=$encoded")
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, summaryText)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Send Backup on WhatsApp"))
        }
    }

    fun shareBackupJsonOnWhatsapp(
        context: Context,
        summaryText: String,
        jsonBackupFile: File
    ) {
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            jsonBackupFile
        )
        val whatsappIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            setPackage("com.whatsapp")
            putExtra(Intent.EXTRA_TEXT, summaryText)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            context.startActivity(whatsappIntent)
        } catch (_: Exception) {
            val fallback = Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_TEXT, summaryText)
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(fallback, "Share Backup JSON on WhatsApp"))
        }
    }

    suspend fun postBackupToWebhook(
        webhookUrl: String,
        recipientEmail: String,
        subject: String,
        body: String,
        jsonBackup: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val url = URL(webhookUrl)
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Content-Type", "application/json")
            }
            val payload = JSONObject().apply {
                put("to", recipientEmail)
                put("subject", subject)
                put("text", body)
                put("attachmentName", "radha-swami-general-kirana-backup-${todayDateKey()}.json")
                put("attachmentJson", jsonBackup)
            }.toString()
            OutputStreamWriter(conn.outputStream).use { it.write(payload) }
            val code = conn.responseCode
            conn.disconnect()
            if (code in 200..299) Result.success(Unit)
            else Result.failure(IllegalStateException("Webhook HTTP $code"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun postWhatsappToWebhook(
        webhookUrl: String,
        phone: String,
        summaryText: String,
        jsonBackup: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val digits = phone.filter { it.isDigit() }.takeLast(10)
            val fullPhone = if (digits.length == 10) "91$digits" else digits
            if (webhookUrl.contains("{text}") || webhookUrl.contains("callmebot.com", ignoreCase = true)) {
                val encodedText = URLEncoder.encode(summaryText, "UTF-8")
                val resolvedUrl = if (webhookUrl.contains("{text}")) {
                    webhookUrl
                        .replace("{phone}", fullPhone)
                        .replace("{text}", encodedText)
                } else {
                    val sep = if (webhookUrl.contains("?")) "&" else "?"
                    "${webhookUrl}${sep}phone=$fullPhone&text=$encodedText"
                }
                val conn = (URL(resolvedUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10_000
                    readTimeout = 10_000
                }
                val code = conn.responseCode
                conn.disconnect()
                if (code in 200..299) Result.success(Unit)
                else Result.failure(IllegalStateException("WhatsApp Webhook HTTP $code"))
            } else {
                val conn = (URL(webhookUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = 10_000
                    readTimeout = 10_000
                    setRequestProperty("Content-Type", "application/json")
                }
                val payload = JSONObject().apply {
                    put("to", fullPhone)
                    put("phone", digits)
                    put("message", summaryText)
                    put("attachmentName", "radha-swami-general-kirana-backup-${todayDateKey()}.json")
                    put("attachmentJson", jsonBackup)
                }.toString()
                OutputStreamWriter(conn.outputStream).use { it.write(payload) }
                val code = conn.responseCode
                conn.disconnect()
                if (code in 200..299) Result.success(Unit)
                else Result.failure(IllegalStateException("WhatsApp Webhook HTTP $code"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
