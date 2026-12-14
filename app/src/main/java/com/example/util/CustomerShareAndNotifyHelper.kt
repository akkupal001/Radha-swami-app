package com.example.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import com.example.MainActivity
import com.example.data.local.PartyEntity
import java.io.File

object CustomerShareAndNotifyHelper {

    fun normalizeIndianPhone(phone: String): String {
        val digits = phone.filter { it.isDigit() }
        return if (digits.length >= 10) digits.takeLast(10) else digits
    }

    fun customerDefaultPassword(phone: String): String {
        val digits = normalizeIndianPhone(phone)
        return digits.take(4)
    }

    fun buildCustomerInviteMessage(customer: PartyEntity): String {
        val phone10 = normalizeIndianPhone(customer.phone).ifBlank { customer.phone }
        val pass4 = customerDefaultPassword(customer.phone).ifBlank { "first 4 digits" }
        return buildString {
            appendLine("Namaste ${customer.name} ji,")
            appendLine("Welcome to *${StoreInfo.NAME_EN}* (${StoreInfo.NAME_HI})!")
            appendLine()
            appendLine("Install the *Radha Swami Ji* Android app to check your account, view previous bills, and place orders directly:")
            appendLine("• Login Role: *Customer*")
            appendLine("• Mobile ID: *$phone10*")
            appendLine("• Password: *$pass4* (first 4 digits of your mobile number)")
            appendLine()
            appendLine("Prop: ${StoreInfo.OWNER_EN} | Mob: ${StoreInfo.PHONE}")
            appendLine("Address: ${StoreInfo.ADDRESS_EN}")
        }
    }

    fun shareApkToWhatsApp(context: Context, customer: PartyEntity): Result<Unit> {
        return try {
            val sourceApk = File(context.applicationInfo.sourceDir)
            val shareApk = File(context.cacheDir, "Radha_Swami_Ji_App.apk")
            sourceApk.copyTo(shareApk, overwrite = true)

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                shareApk
            )
            val message = buildCustomerInviteMessage(customer)
            val waIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/vnd.android.package-archive"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, message)
                putExtra(Intent.EXTRA_SUBJECT, "Radha Swami Ji App - Customer Access")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                setPackage("com.whatsapp")
            }
            try {
                context.startActivity(waIntent)
            } catch (_: Exception) {
                val chooser = Intent(Intent.ACTION_SEND).apply {
                    type = "application/vnd.android.package-archive"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_TEXT, message)
                    putExtra(Intent.EXTRA_SUBJECT, "Radha Swami Ji App - Customer Access")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(chooser, "Share App APK to ${customer.name}"))
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun notifyCustomerOrderPlaced(
        context: Context,
        customerName: String,
        orderId: Long,
        itemCount: Int
    ) {
        val channelId = "customer_order_confirm"
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(
                    channelId,
                    "Customer Order Confirmations",
                    NotificationManager.IMPORTANCE_HIGH
                )
            )
        }
        val pi = PendingIntent.getActivity(
            context,
            3100 + (orderId % 500).toInt(),
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val msg = "Namaste $customerName, your order #$orderId ($itemCount items) is placed with ${StoreInfo.OWNER_EN}."
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_menu_send)
            .setContentTitle("Order Placed • ${StoreInfo.NAME_EN}")
            .setContentText(msg)
            .setStyle(NotificationCompat.BigTextStyle().bigText(msg))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        try {
            nm.notify(3100 + (orderId % 500).toInt(), notification)
        } catch (_: SecurityException) {
        }
    }

    fun notifyOwnerNewOrder(
        context: Context,
        customerName: String,
        shortItems: String,
        orderId: Long
    ) {
        val channelId = "owner_short_order_alerts"
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(
                    channelId,
                    "Owner New Order Alerts",
                    NotificationManager.IMPORTANCE_HIGH
                )
            )
        }
        val pi = PendingIntent.getActivity(
            context,
            4100 + (orderId % 500).toInt(),
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("open_sticky_notes", true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val summary = shortItems.replace("•", "").replace("\n", ", ").trim().take(90)
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("New Order #$orderId • $customerName")
            .setContentText(summary)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        try {
            nm.notify(4100 + (orderId % 500).toInt(), notification)
        } catch (_: SecurityException) {
        }
    }
}
