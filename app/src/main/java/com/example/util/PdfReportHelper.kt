package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import com.example.R
import com.example.data.local.*
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder

object PdfReportHelper {

    fun parseBillItems(itemsJson: String): List<BillLineItem> {
        return try {
            val arr = JSONArray(itemsJson)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val pid = o.optLong("productId", -1L)
                BillLineItem(
                    productId = if (pid > 0L) pid else null,
                    name = o.optString("name", "Item"),
                    unit = o.optString("unit", "pcs"),
                    quantity = o.optDouble("quantity", 1.0),
                    unitPrice = o.optDouble("unitPrice", 0.0)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun buildBillShareText(bill: BillEntity): String {
        val items = parseBillItems(bill.itemsJson)
        return buildString {
            appendLine("*${StoreInfo.NAME_EN}*")
            appendLine("Prop: ${StoreInfo.OWNER_EN} | Mob: ${StoreInfo.PHONE}")
            appendLine("Address: ${StoreInfo.ADDRESS_EN}")
            appendLine("--------------------------------")
            appendLine("${if (bill.billType == BillType.PAKKA.name) "PAKKA / GST BILL" else "KACHA ESTIMATE"}: #${bill.billNumber}")
            appendLine("Customer: ${bill.customerName}")
            appendLine("Date: ${formatDateTime(bill.timestamp)}")
            appendLine("--------------------------------")
            items.forEachIndexed { idx, item ->
                appendLine("${idx + 1}. ${item.name} (${formatQty(item.quantity)} ${item.unit} x ${formatRupees(item.unitPrice)}) = ${formatRupees(item.total)}")
            }
            appendLine("--------------------------------")
            appendLine("Subtotal: ${formatRupees(bill.subtotal)}")
            if (bill.discountAmount > 0) appendLine("Discount: -${formatRupees(bill.discountAmount)}")
            if (bill.gstAmount > 0) appendLine("GST (5%): +${formatRupees(bill.gstAmount)}")
            appendLine("*Grand Total: ${formatRupees(bill.grandTotal)}*")
            appendLine("Payment: ${bill.paymentMode.replace("_", " ")}")
            appendLine("--------------------------------")
            appendLine(StoreInfo.FOOTER_EN)
        }
    }

    fun buildReminderMessage(party: PartyEntity, pendingUdhar: Double, isHindi: Boolean): String {
        return if (isHindi) {
            "नमस्ते ${party.name} जी,\n${StoreInfo.NAME_HI} (${StoreInfo.NAME_EN}) में आपका कुल बकाया ${formatRupees(pendingUdhar)} है।\nकृपया शीघ्र भुगतान करें।\nUPI: ${StoreInfo.UPI_ID}\nसंपर्क: ${StoreInfo.OWNER_EN} (${StoreInfo.PHONE})\nपता: ${StoreInfo.ADDRESS_EN}"
        } else {
            "Namaste ${party.name},\nFriendly payment reminder from ${StoreInfo.NAME_EN}.\nYour pending Udhar balance is ${formatRupees(pendingUdhar)}.\nPay via UPI: ${StoreInfo.UPI_ID}\nProp: ${StoreInfo.OWNER_EN} | Mob: ${StoreInfo.PHONE}\nAddress: ${StoreInfo.ADDRESS_EN}"
        }
    }

    fun shareTextOnWhatsApp(context: Context, phone: String?, message: String) {
        val cleanPhone = phone?.filter { it.isDigit() }?.takeLast(10) ?: ""
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message)
        }
        val chooser = Intent.createChooser(intent, "Share via WhatsApp / App")
        context.startActivity(chooser)
    }

    fun openWhatsAppDirect(context: Context, phone: String, message: String) {
        val digits = phone.filter { it.isDigit() }.takeLast(10)
        val formatted = if (digits.length == 10) "91$digits" else digits
        val encoded = URLEncoder.encode(message, "UTF-8")
        val uri = Uri.parse("https://wa.me/$formatted?text=$encoded")
        val intent = Intent(Intent.ACTION_VIEW, uri)
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            shareTextOnWhatsApp(context, phone, message)
        }
    }

    fun buildTransactionSmsMessage(
        partyName: String,
        type: TransactionType,
        amount: Double,
        updatedNetBalance: Double,
        note: String = "",
        isHindi: Boolean = false
    ): String {
        val isUdhar = type == TransactionType.UDHAR
        val balTextEn = when {
            updatedNetBalance > 0.0 -> "Updated Pending Udhar: ${formatRupees(updatedNetBalance)}"
            updatedNetBalance < 0.0 -> "Advance Balance: ${formatRupees(-updatedNetBalance)}"
            else -> "Account Balance: Settled (₹0)"
        }
        val balTextHi = when {
            updatedNetBalance > 0.0 -> "कुल बाकी उधार: ${formatRupees(updatedNetBalance)}"
            updatedNetBalance < 0.0 -> "अग्रिम जमा राशि: ${formatRupees(-updatedNetBalance)}"
            else -> "हिसाब बराबर (₹0)"
        }
        return if (isHindi) {
            buildString {
                appendLine("नमस्ते $partyName जी,")
                if (isUdhar) {
                    appendLine("${StoreInfo.NAME_HI} से आपके खाते में ${formatRupees(amount)} उधार जोड़ा गया है।")
                } else {
                    appendLine("${StoreInfo.NAME_HI} में आपका ${formatRupees(amount)} भुगतान (जमा) प्राप्त हुआ। धन्यवाद!")
                }
                if (note.isNotBlank()) appendLine("विवरण: $note")
                appendLine(balTextHi)
                if (updatedNetBalance > 0.0) appendLine("ऑनलाइन भुगतान UPI: ${StoreInfo.UPI_ID}")
                append("संपर्क: ${StoreInfo.OWNER_EN} (${StoreInfo.PHONE})")
            }
        } else {
            buildString {
                appendLine("Namaste $partyName,")
                if (isUdhar) {
                    appendLine("Udhar of ${formatRupees(amount)} has been added to your account at ${StoreInfo.NAME_EN}.")
                } else {
                    appendLine("Payment of ${formatRupees(amount)} received at ${StoreInfo.NAME_EN}. Thank you!")
                }
                if (note.isNotBlank()) appendLine("Note: $note")
                appendLine(balTextEn)
                if (updatedNetBalance > 0.0) appendLine("Pay via UPI: ${StoreInfo.UPI_ID}")
                append("Contact: ${StoreInfo.OWNER_EN} (${StoreInfo.PHONE})")
            }
        }
    }

    fun buildBillSmsMessage(bill: BillEntity, updatedNetBalance: Double? = null, isHindi: Boolean = false): String {
        val modeLabel = when (bill.paymentMode) {
            PaymentMode.UDHAR.name -> if (isHindi) "उधार (Khata)" else "Udhar (Added to Khata)"
            PaymentMode.UPI_PAID.name -> if (isHindi) "ऑनलाइन UPI भुगतान" else "Paid Online (UPI)"
            else -> if (isHindi) "नकद भुगतान" else "Paid in Cash"
        }
        return if (isHindi) {
            buildString {
                appendLine("नमस्ते ${bill.customerName} जी,")
                appendLine("${StoreInfo.NAME_HI} बिल #${bill.billNumber}: ${formatRupees(bill.grandTotal)}")
                appendLine("भुगतान प्रकार: $modeLabel")
                if (updatedNetBalance != null && updatedNetBalance > 0.0) {
                    appendLine("कुल बाकी उधार: ${formatRupees(updatedNetBalance)}")
                }
                append("संपर्क: ${StoreInfo.OWNER_EN} (${StoreInfo.PHONE})")
            }
        } else {
            buildString {
                appendLine("Namaste ${bill.customerName},")
                appendLine("${StoreInfo.NAME_EN} Bill #${bill.billNumber}: ${formatRupees(bill.grandTotal)}")
                appendLine("Payment: $modeLabel")
                if (updatedNetBalance != null && updatedNetBalance > 0.0) {
                    appendLine("Total Pending Udhar: ${formatRupees(updatedNetBalance)}")
                    appendLine("Pay UPI: ${StoreInfo.UPI_ID}")
                }
                append("Contact: ${StoreInfo.OWNER_EN} (${StoreInfo.PHONE})")
            }
        }
    }

    fun sendSms(context: Context, phone: String, message: String) {
        val digits = phone.filter { it.isDigit() }.let { raw ->
            if (raw.length > 10) raw.takeLast(10) else raw
        }
        val uri = if (digits.isNotBlank()) Uri.parse("smsto:$digits") else Uri.parse("smsto:")
        val intent = Intent(Intent.ACTION_SENDTO, uri).apply {
            putExtra("sms_body", message)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            shareTextOnWhatsApp(context, phone, message)
        }
    }

    fun createBillPdf(context: Context, bill: BillEntity): File {
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = doc.startPage(pageInfo)
        val canvas = page.canvas
        drawBillOnCanvas(context, canvas, bill)
        doc.finishPage(page)

        val file = File(context.cacheDir, "Bill_${bill.billNumber}.pdf")
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    fun createCustomerStatementPdf(
        context: Context,
        party: PartyEntity,
        transactions: List<LedgerTransactionEntity>,
        netUdhar: Double
    ): File {
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = doc.startPage(pageInfo)
        val canvas = page.canvas

        val titlePaint = Paint().apply { color = Color.parseColor("#0F766E"); textSize = 20f; typeface = Typeface.DEFAULT_BOLD }
        val boldPaint = Paint().apply { color = Color.BLACK; textSize = 12f; typeface = Typeface.DEFAULT_BOLD }
        val bodyPaint = Paint().apply { color = Color.DKGRAY; textSize = 11f }
        val redPaint = Paint().apply { color = Color.parseColor("#DC2626"); textSize = 11f; typeface = Typeface.DEFAULT_BOLD }
        val greenPaint = Paint().apply { color = Color.parseColor("#16A34A"); textSize = 11f; typeface = Typeface.DEFAULT_BOLD }
        val linePaint = Paint().apply { color = Color.LTGRAY; strokeWidth = 1f }

        var y = 44f
        canvas.drawText(StoreInfo.NAME_EN, 40f, y, titlePaint); y += 18f
        canvas.drawText("Prop: ${StoreInfo.OWNER_EN} | Mob: ${StoreInfo.PHONE}", 40f, y, boldPaint); y += 15f
        canvas.drawText("Address: ${StoreInfo.ADDRESS_EN}", 40f, y, bodyPaint); y += 16f
        canvas.drawLine(40f, y, 555f, y, linePaint); y += 22f

        canvas.drawText("KHATA ACCOUNT STATEMENT", 40f, y, boldPaint); y += 18f
        canvas.drawText("Party: ${party.name} (${party.partyType})", 40f, y, bodyPaint); y += 15f
        canvas.drawText("Phone: ${party.phone} | Address: ${party.address}", 40f, y, bodyPaint); y += 15f
        val balLabel = if (netUdhar >= 0) "Net Pending Udhar: ${formatRupees(netUdhar)}" else "Advance / Settled: ${formatRupees(-netUdhar)}"
        canvas.drawText(balLabel, 40f, y, if (netUdhar > 0) redPaint else greenPaint); y += 22f

        canvas.drawLine(40f, y, 555f, y, linePaint); y += 16f
        canvas.drawText("DATE", 40f, y, boldPaint)
        canvas.drawText("TYPE", 175f, y, boldPaint)
        canvas.drawText("NOTE", 250f, y, boldPaint)
        canvas.drawText("AMOUNT", 470f, y, boldPaint)
        y += 8f
        canvas.drawLine(40f, y, 555f, y, linePaint); y += 16f

        for (tx in transactions.take(28)) {
            if (y > 770f) break
            val isUdhar = tx.type == TransactionType.UDHAR.name
            canvas.drawText(formatDateOnly(tx.timestamp), 40f, y, bodyPaint)
            canvas.drawText(if (isUdhar) "UDHAR (Gave)" else "JAMA (Got)", 175f, y, if (isUdhar) redPaint else greenPaint)
            canvas.drawText(tx.note.take(32), 250f, y, bodyPaint)
            canvas.drawText(formatRupees(tx.amount), 470f, y, if (isUdhar) redPaint else greenPaint)
            y += 18f
        }

        y = 805f
        canvas.drawLine(40f, y - 16f, 555f, y - 16f, linePaint)
        canvas.drawText("${StoreInfo.FOOTER_EN} • Generated by ${StoreInfo.NAME_EN}", 40f, y, bodyPaint)

        doc.finishPage(page)
        val file = File(context.cacheDir, "Statement_${party.name.replace(" ", "_")}.pdf")
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    fun createBusinessReportPdf(
        context: Context,
        totalUdhar: Double,
        totalJama: Double,
        todaySales: Double,
        monthSales: Double,
        stockValue: Double,
        lowStockCount: Int,
        partyBalances: List<Pair<PartyEntity, Double>>
    ): File {
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = doc.startPage(pageInfo)
        val canvas = page.canvas

        val titlePaint = Paint().apply { color = Color.parseColor("#0F766E"); textSize = 20f; typeface = Typeface.DEFAULT_BOLD }
        val boldPaint = Paint().apply { color = Color.BLACK; textSize = 12f; typeface = Typeface.DEFAULT_BOLD }
        val bodyPaint = Paint().apply { color = Color.DKGRAY; textSize = 11f }
        val linePaint = Paint().apply { color = Color.LTGRAY; strokeWidth = 1f }

        var y = 44f
        canvas.drawText(StoreInfo.NAME_EN, 40f, y, titlePaint); y += 18f
        canvas.drawText("Prop: ${StoreInfo.OWNER_EN} | Mob: ${StoreInfo.PHONE}", 40f, y, boldPaint); y += 15f
        canvas.drawText("Address: ${StoreInfo.ADDRESS_EN}", 40f, y, bodyPaint); y += 18f
        canvas.drawLine(40f, y, 555f, y, linePaint); y += 22f

        canvas.drawText("DAILY & MONTHLY BUSINESS REPORT (${formatDateOnly(System.currentTimeMillis())})", 40f, y, boldPaint); y += 22f
        canvas.drawText("Today's Sales: ${formatRupees(todaySales)}", 40f, y, bodyPaint); y += 16f
        canvas.drawText("This Month's Sales: ${formatRupees(monthSales)}", 40f, y, bodyPaint); y += 16f
        canvas.drawText("Total Udhar Given: ${formatRupees(totalUdhar)}", 40f, y, bodyPaint); y += 16f
        canvas.drawText("Total Jama Received: ${formatRupees(totalJama)}", 40f, y, bodyPaint); y += 16f
        canvas.drawText("Inventory Valuation: ${formatRupees(stockValue)} ($lowStockCount low-stock items)", 40f, y, bodyPaint); y += 24f

        canvas.drawLine(40f, y, 555f, y, linePaint); y += 18f
        canvas.drawText("CUSTOMER / SUPPLIER BALANCES", 40f, y, boldPaint); y += 18f
        for ((party, bal) in partyBalances.take(24)) {
            if (y > 780f) break
            val status = when {
                bal > 0.0 -> "Udhar Due: ${formatRupees(bal)}"
                bal < 0.0 -> "Advance: ${formatRupees(-bal)}"
                else -> "Settled (₹0)"
            }
            canvas.drawText("${party.name} (${party.phone})", 40f, y, bodyPaint)
            canvas.drawText(status, 380f, y, boldPaint)
            y += 17f
        }

        doc.finishPage(page)
        val file = File(context.cacheDir, "Kirana_Business_Report.pdf")
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    private fun drawBillOnCanvas(context: Context, canvas: Canvas, bill: BillEntity) {
        val titlePaint = Paint().apply { color = Color.parseColor("#0F766E"); textSize = 18f; typeface = Typeface.DEFAULT_BOLD }
        val totalPaint = Paint().apply { color = Color.parseColor("#0F766E"); textSize = 15f; typeface = Typeface.DEFAULT_BOLD }
        val boldPaint = Paint().apply { color = Color.BLACK; textSize = 12f; typeface = Typeface.DEFAULT_BOLD }
        val bodyPaint = Paint().apply { color = Color.DKGRAY; textSize = 11f }
        val linePaint = Paint().apply { color = Color.LTGRAY; strokeWidth = 1f }
        val borderPaint = Paint().apply {
            color = Color.parseColor("#0F766E")
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }

        val shopBitmap: Bitmap? = try {
            BitmapFactory.decodeResource(context.resources, R.drawable.store_logo)
        } catch (_: Exception) {
            null
        }
        val textStartX = if (shopBitmap != null) {
            val dest = RectF(40f, 34f, 118f, 112f)
            canvas.drawBitmap(shopBitmap, null, dest, null)
            canvas.drawRect(dest, borderPaint)
            shopBitmap.recycle()
            130f
        } else {
            40f
        }

        var y = 52f
        canvas.drawText(StoreInfo.NAME_EN, textStartX, y, titlePaint); y += 18f
        canvas.drawText("Prop: ${StoreInfo.OWNER_EN} | Mob: ${StoreInfo.PHONE}", textStartX, y, boldPaint); y += 16f
        canvas.drawText("Address: ${StoreInfo.ADDRESS_EN}", textStartX, y, bodyPaint)
        y = 124f
        canvas.drawLine(40f, y, 555f, y, linePaint); y += 20f

        val billHeading = if (bill.billType == BillType.PAKKA.name) "TAX / PAKKA INVOICE" else "KACHA BILL (ESTIMATE)"
        canvas.drawText("$billHeading  •  #${bill.billNumber}", 40f, y, boldPaint)
        canvas.drawText("Date: ${formatDateTime(bill.timestamp)}", 360f, y, bodyPaint); y += 16f
        canvas.drawText("Customer: ${bill.customerName} ${if (bill.customerPhone.isNotBlank()) "(${bill.customerPhone})" else ""}", 40f, y, bodyPaint); y += 20f

        canvas.drawLine(40f, y, 555f, y, linePaint); y += 16f
        canvas.drawText("ITEM", 40f, y, boldPaint)
        canvas.drawText("QTY", 310f, y, boldPaint)
        canvas.drawText("RATE", 390f, y, boldPaint)
        canvas.drawText("TOTAL", 480f, y, boldPaint)
        y += 8f
        canvas.drawLine(40f, y, 555f, y, linePaint); y += 16f

        val items = parseBillItems(bill.itemsJson)
        for (item in items) {
            if (y > 720f) break
            canvas.drawText(item.name.take(38), 40f, y, bodyPaint)
            canvas.drawText("${formatQty(item.quantity)} ${item.unit}", 310f, y, bodyPaint)
            canvas.drawText(formatRupees(item.unitPrice), 390f, y, bodyPaint)
            canvas.drawText(formatRupees(item.total), 480f, y, boldPaint)
            y += 18f
        }

        y += 8f
        canvas.drawLine(40f, y, 555f, y, linePaint); y += 18f
        canvas.drawText("Subtotal: ${formatRupees(bill.subtotal)}", 380f, y, bodyPaint); y += 16f
        if (bill.discountAmount > 0) {
            canvas.drawText("Discount: -${formatRupees(bill.discountAmount)}", 380f, y, bodyPaint); y += 16f
        }
        if (bill.gstAmount > 0) {
            canvas.drawText("GST (5%): +${formatRupees(bill.gstAmount)}", 380f, y, bodyPaint); y += 16f
        }
        canvas.drawText("Grand Total: ${formatRupees(bill.grandTotal)}", 380f, y, totalPaint); y += 18f
        canvas.drawText("Payment Status: ${bill.paymentMode.replace("_", " ")}", 40f, y, boldPaint)

        y = 795f
        canvas.drawLine(40f, y - 16f, 555f, y - 16f, linePaint)
        canvas.drawText(StoreInfo.FOOTER_EN, 40f, y, boldPaint)
    }

    fun printPdfFile(context: Context, file: File, jobName: String) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback?,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback?.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(file.name)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(1)
                    .build()
                callback?.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor?,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback?
            ) {
                try {
                    file.inputStream().use { input ->
                        FileOutputStream(destination?.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback?.onWriteFailed(e.message)
                }
            }
        }
        printManager.print(jobName, adapter, null)
    }

    fun sharePdfFile(context: Context, file: File, subject: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, subject))
    }
}
