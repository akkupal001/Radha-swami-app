package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

enum class PartyType { CUSTOMER, SUPPLIER }
enum class TransactionType { UDHAR, JAMA } // UDHAR = You Gave (Due), JAMA = You Got (Received)
enum class BillType { KACHA, PAKKA }
enum class PaymentMode { CASH_PAID, UPI_PAID, UDHAR }
enum class StickyColor { AMBER, MINT, SKY, ROSE }
enum class StickyStatus { PENDING, PACKED, SENT }
enum class LoginRole { OWNER, CUSTOMER }

fun newCloudId(prefix: String): String = "${prefix}-${UUID.randomUUID().toString().replace("-", "").take(16)}"

@Entity(tableName = "parties")
data class PartyEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phone: String,
    val address: String,
    val partyType: String = PartyType.CUSTOMER.name,
    val createdAt: Long = System.currentTimeMillis(),
    val lastAppLoginAt: Long = 0L,
    val cloudId: String = newCloudId("p"),
    val customerUid: String = ""
)

@Entity(tableName = "transactions")
data class LedgerTransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val partyId: Long,
    val type: String, // UDHAR or JAMA
    val amount: Double,
    val note: String = "",
    val billNumber: String = "",
    val attachmentNote: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val cloudId: String = newCloudId("tx")
)

@Entity(tableName = "products")
data class ProductEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val category: String,
    val unit: String,
    val purchasePrice: Double,
    val sellingPrice: Double,
    val stockQty: Double,
    val lowStockThreshold: Double = 5.0,
    val barcode: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
    val cloudId: String = newCloudId("pr")
)

data class BillLineItem(
    val productId: Long?,
    val name: String,
    val unit: String,
    val quantity: Double,
    val unitPrice: Double
) {
    val total: Double get() = quantity * unitPrice
}

@Entity(tableName = "bills")
data class BillEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val billNumber: String,
    val billType: String, // KACHA or PAKKA
    val customerId: Long? = null,
    val customerName: String = "Walk-in Customer",
    val customerPhone: String = "",
    val itemsJson: String,
    val subtotal: Double,
    val discountAmount: Double,
    val gstAmount: Double,
    val grandTotal: Double,
    val paymentMode: String, // CASH_PAID, UPI_PAID, UDHAR
    val timestamp: Long = System.currentTimeMillis(),
    val cloudId: String = newCloudId("b")
)

@Entity(tableName = "sticky_notes")
data class StickyNoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val customerId: Long? = null,
    val customerName: String = "",
    val customerPhone: String = "",
    val itemsText: String,
    val expectedTime: String = "",
    val priorityColor: String = StickyColor.AMBER.name,
    val status: String = StickyStatus.PENDING.name,
    val pinned: Boolean = false,
    val updatedBy: String = "Owner (Arjun Singh)",
    val updatedAt: Long = System.currentTimeMillis(),
    val cloudId: String = newCloudId("n")
)

@Entity(tableName = "device_sessions")
data class DeviceSessionEntity(
    @PrimaryKey val deviceId: String,
    val memberName: String,
    val role: String,
    val loggedInAt: Long = System.currentTimeMillis(),
    val lastSyncAt: Long = System.currentTimeMillis(),
    val isCurrentDevice: Boolean = false,
    val email: String = ""
)
