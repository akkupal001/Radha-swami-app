package com.example.util

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object StoreInfo {
    const val NAME_EN = "Radha Swami General and Kirana Store"
    const val NAME_HI = "राधा स्वामी जनरल एवं किराना स्टोर"
    const val OWNER_EN = "Arjun Singh"
    const val OWNER_HI = "अर्जुन सिंह"
    const val PHONE = "6397717298"
    const val ADDRESS_EN = "Rati ka Nagla, Hasayan, Hathras"
    const val ADDRESS_HI = "रति का नगला, हसायन, हाथरस"
    const val UPI_ID = "6397717298@upi"
    const val FOOTER_EN = "Thank you for shopping with us!"
    const val FOOTER_HI = "खरीदारी के लिए धन्यवाद!"
}

fun formatRupees(amount: Double): String {
    val formatter = NumberFormat.getNumberInstance(Locale("en", "IN")).apply {
        minimumFractionDigits = if (amount % 1.0 == 0.0) 0 else 2
        maximumFractionDigits = 2
    }
    return "₹${formatter.format(amount)}"
}

fun formatQty(qty: Double): String {
    return if (qty % 1.0 == 0.0) qty.toInt().toString() else String.format(Locale.US, "%.2f", qty)
}

fun formatDateTime(timestamp: Long): String {
    if (timestamp <= 0L) return "--"
    val sdf = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())
    return sdf.format(Date(timestamp))
}

fun formatTimeOnly(timestamp: Long): String {
    if (timestamp <= 0L) return "--"
    val sdf = SimpleDateFormat("hh:mm:ss a", Locale.getDefault())
    return sdf.format(Date(timestamp))
}

fun formatDateOnly(timestamp: Long): String {
    if (timestamp <= 0L) return "--"
    val sdf = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
    return sdf.format(Date(timestamp))
}

data class AppCopy(
    val isHindi: Boolean
) {
    val storeName: String get() = if (isHindi) "${StoreInfo.NAME_HI}" else StoreInfo.NAME_EN
    val storeSubName: String get() = if (isHindi) StoreInfo.NAME_EN else StoreInfo.NAME_HI
    val tabKhata: String get() = if (isHindi) "खाता" else "Khata"
    val tabStock: String get() = if (isHindi) "स्टॉक" else "Stock"
    val tabBill: String get() = if (isHindi) "नया बिल" else "Create Bill"
    val tabProfile: String get() = if (isHindi) "रिपोर्ट/स्टोर" else "Profile"

    val totalUdhar: String get() = if (isHindi) "कुल उधार (बाकी)" else "Total Udhar (Due)"
    val totalJama: String get() = if (isHindi) "कुल जमा (मिला)" else "Total Jama (Got)"
    val todaySales: String get() = if (isHindi) "आज की बिक्री" else "Today's Sales"
    val lowStock: String get() = if (isHindi) "कम स्टॉक अलर्ट" else "Low Stock Alerts"

    val youGave: String get() = if (isHindi) "दिए (उधार)" else "You Gave (Udhar)"
    val youGot: String get() = if (isHindi) "मिले (जमा)" else "You Got (Jama)"
    val grahak: String get() = if (isHindi) "ग्राहक" else "Customers"
    val vyapari: String get() = if (isHindi) "व्यापारी" else "Suppliers"
    val all: String get() = if (isHindi) "सभी" else "All"
    val duePending: String get() = if (isHindi) "बकाया" else "Due Only"
    val highestBal: String get() = if (isHindi) "ज्यादा बाकी" else "Highest Due"

    val sendReminder: String get() = if (isHindi) "रिमाइंडर भेजें" else "Send Reminder"
    val upiCollect: String get() = if (isHindi) "UPI पेमेंट" else "UPI QR / Pay"
    val statementPdf: String get() = if (isHindi) "स्टेटमेंट PDF" else "Statement PDF"
    val addCustomer: String get() = if (isHindi) "+ नया ग्राहक" else "+ Add Party"

    val stickyNotesTitle: String get() = if (isHindi) "ऑर्डर स्टिकी नोट्स (मालिकाना)" else "Owner Order Sticky Notes"
    val addStickyNote: String get() = if (isHindi) "+ नया ऑर्डर नोट" else "+ New Order Note"

    val kachaBill: String get() = if (isHindi) "कच्चा बिल (Estimate)" else "Kacha Bill (Estimate)"
    val pakkaBill: String get() = if (isHindi) "पक्का / GST बिल" else "Pakka / GST Bill"
    val cashUpiPaid: String get() = if (isHindi) "नकद / UPI जमा" else "Cash / UPI Paid"
    val addToUdhar: String get() = if (isHindi) "ग्राहक उधार में जोड़ें" else "Add to Customer Udhar"
    val generateBill: String get() = if (isHindi) "बिल बनाएं" else "Generate Bill"
    val shareWhatsapp: String get() = if (isHindi) "WhatsApp भेजें" else "Share on WhatsApp"
    val printSavePdf: String get() = if (isHindi) "प्रिंट / PDF सेव" else "Print / Save PDF"

    val loginTitle: String get() = if (isHindi) "स्टोर लॉगिन" else "Store Login"
    val loginSubtitle: String get() = if (isHindi) "एक साथ अधिकतम 3 डिवाइस लॉगिन" else "Max 3 concurrent devices • Live sync"
    val syncedLabel: String get() = if (isHindi) "अपडेट:" else "Updated:"
}
