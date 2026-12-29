package com.example.data.remote

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class CloudStoreDoc(
    @DocumentId val id: String = "",
    val storeId: String = "",
    val storeName: String = "Radha Swami General and Kirana Store",
    val ownerUid: String = "",
    val ownerEmail: String = "",
    val staffEmails: List<String> = emptyList(),
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "storeId" to storeId.take(64),
        "storeName" to storeName.take(140),
        "ownerUid" to ownerUid.take(128),
        "ownerEmail" to ownerEmail.take(160),
        "staffEmails" to staffEmails.map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().take(6),
        "memberUids" to memberUids.filter { it.isNotBlank() }.distinct().take(5),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class CloudPartyDoc(
    @DocumentId val id: String = "",
    val storeId: String = "",
    val name: String = "",
    val phone: String = "",
    val phone10: String = "",
    val address: String = "",
    val partyType: String = "CUSTOMER",
    val customerUid: String = "",
    val lastAppLoginAt: Long = 0L,
    val clientCreatedAt: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "storeId" to storeId.take(64),
        "name" to name.trim().take(120).ifBlank { "Customer" },
        "phone" to phone.trim().take(30),
        "phone10" to phone10.filter { it.isDigit() }.takeLast(10),
        "address" to address.trim().take(240),
        "partyType" to if (partyType == "SUPPLIER") "SUPPLIER" else "CUSTOMER",
        "customerUid" to customerUid.take(128),
        "lastAppLoginAt" to lastAppLoginAt.coerceAtLeast(0L),
        "clientCreatedAt" to clientCreatedAt.coerceAtLeast(0L),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toUpdateMap(): Map<String, Any> = mapOf(
        "name" to name.trim().take(120).ifBlank { "Customer" },
        "phone" to phone.trim().take(30),
        "phone10" to phone10.filter { it.isDigit() }.takeLast(10),
        "address" to address.trim().take(240),
        "partyType" to if (partyType == "SUPPLIER") "SUPPLIER" else "CUSTOMER",
        "customerUid" to customerUid.take(128),
        "lastAppLoginAt" to lastAppLoginAt.coerceAtLeast(0L),
        "clientCreatedAt" to clientCreatedAt.coerceAtLeast(0L),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class CloudTransactionDoc(
    @DocumentId val id: String = "",
    val storeId: String = "",
    val partyCloudId: String = "",
    val partyPhone10: String = "",
    val customerUid: String = "",
    val type: String = "UDHAR",
    val amount: Double = 0.0,
    val note: String = "",
    val billNumber: String = "",
    val attachmentNote: String = "",
    val timestampMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "storeId" to storeId.take(64),
        "partyCloudId" to partyCloudId.take(128),
        "partyPhone10" to partyPhone10.filter { it.isDigit() }.takeLast(10),
        "customerUid" to customerUid.take(128),
        "type" to if (type == "JAMA") "JAMA" else "UDHAR",
        "amount" to amount.coerceIn(0.0, 100_000_000.0),
        "note" to note.trim().take(300),
        "billNumber" to billNumber.trim().take(64),
        "attachmentNote" to attachmentNote.trim().take(240),
        "timestampMs" to timestampMs.coerceAtLeast(0L),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class CloudProductDoc(
    @DocumentId val id: String = "",
    val storeId: String = "",
    val name: String = "",
    val category: String = "",
    val unit: String = "",
    val purchasePrice: Double = 0.0,
    val sellingPrice: Double = 0.0,
    val stockQty: Double = 0.0,
    val lowStockThreshold: Double = 5.0,
    val barcode: String = "",
    val updatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "storeId" to storeId.take(64),
        "name" to name.trim().take(140).ifBlank { "Item" },
        "category" to category.trim().take(80),
        "unit" to unit.trim().take(32),
        "purchasePrice" to purchasePrice.coerceIn(0.0, 10_000_000.0),
        "sellingPrice" to sellingPrice.coerceIn(0.0, 10_000_000.0),
        "stockQty" to stockQty.coerceIn(0.0, 10_000_000.0),
        "lowStockThreshold" to lowStockThreshold.coerceIn(0.0, 1_000_000.0),
        "barcode" to barcode.trim().take(64),
        "updatedAtMs" to updatedAtMs.coerceAtLeast(0L),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toCatalogCreateMap(): Map<String, Any> = mapOf(
        "storeId" to storeId.take(64),
        "name" to name.trim().take(140).ifBlank { "Item" },
        "category" to category.trim().take(80),
        "unit" to unit.trim().take(32),
        "inStock" to (stockQty > 0.0),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class CloudCatalogItemDoc(
    @DocumentId val id: String = "",
    val storeId: String = "",
    val name: String = "",
    val category: String = "",
    val unit: String = "",
    val inStock: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudBillDoc(
    @DocumentId val id: String = "",
    val storeId: String = "",
    val billNumber: String = "",
    val billType: String = "KACHA",
    val customerCloudId: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val customerPhone10: String = "",
    val customerUid: String = "",
    val itemsJson: String = "[]",
    val subtotal: Double = 0.0,
    val discountAmount: Double = 0.0,
    val gstAmount: Double = 0.0,
    val grandTotal: Double = 0.0,
    val paymentMode: String = "CASH_PAID",
    val timestampMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "storeId" to storeId.take(64),
        "billNumber" to billNumber.trim().take(64).ifBlank { "RSK-0" },
        "billType" to if (billType == "PAKKA") "PAKKA" else "KACHA",
        "customerCloudId" to customerCloudId.take(128),
        "customerName" to customerName.trim().take(120),
        "customerPhone" to customerPhone.trim().take(30),
        "customerPhone10" to customerPhone10.filter { it.isDigit() }.takeLast(10),
        "customerUid" to customerUid.take(128),
        "itemsJson" to itemsJson.take(20_000),
        "subtotal" to subtotal.coerceIn(0.0, 100_000_000.0),
        "discountAmount" to discountAmount.coerceIn(0.0, 100_000_000.0),
        "gstAmount" to gstAmount.coerceIn(0.0, 100_000_000.0),
        "grandTotal" to grandTotal.coerceIn(0.0, 100_000_000.0),
        "paymentMode" to when (paymentMode) {
            "UPI_PAID" -> "UPI_PAID"
            "UDHAR" -> "UDHAR"
            else -> "CASH_PAID"
        },
        "timestampMs" to timestampMs.coerceAtLeast(0L),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class CloudStickyNoteDoc(
    @DocumentId val id: String = "",
    val storeId: String = "",
    val title: String = "",
    val customerCloudId: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val customerPhone10: String = "",
    val customerUid: String = "",
    val itemsText: String = "",
    val expectedTime: String = "",
    val priorityColor: String = "AMBER",
    val status: String = "PENDING",
    val pinned: Boolean = false,
    val updatedBy: String = "",
    val updatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "storeId" to storeId.take(64),
        "title" to title.trim().take(140).ifBlank { "Customer Order" },
        "customerCloudId" to customerCloudId.take(128),
        "customerName" to customerName.trim().take(120),
        "customerPhone" to customerPhone.trim().take(30),
        "customerPhone10" to customerPhone10.filter { it.isDigit() }.takeLast(10),
        "customerUid" to customerUid.take(128),
        "itemsText" to itemsText.trim().take(4000).ifBlank { "Order items" },
        "expectedTime" to expectedTime.trim().take(120),
        "priorityColor" to when (priorityColor) {
            "MINT", "SKY", "ROSE" -> priorityColor
            else -> "AMBER"
        },
        "status" to when (status) {
            "PACKED", "SENT" -> status
            else -> "PENDING"
        },
        "pinned" to pinned,
        "updatedBy" to updatedBy.trim().take(120),
        "updatedAtMs" to updatedAtMs.coerceAtLeast(0L),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class CloudDeviceSessionDoc(
    @DocumentId val id: String = "",
    val storeId: String = "",
    val memberName: String = "",
    val role: String = "",
    val email: String = "",
    val ownerUid: String = "",
    val loggedInAtMs: Long = 0L,
    val lastSyncAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "storeId" to storeId.take(64),
        "memberName" to memberName.trim().take(120).ifBlank { "Store Device" },
        "role" to role.trim().take(60).ifBlank { "Staff" },
        "email" to email.trim().take(160),
        "ownerUid" to ownerUid.take(128),
        "loggedInAtMs" to loggedInAtMs.coerceAtLeast(0L),
        "lastSyncAtMs" to lastSyncAtMs.coerceAtLeast(0L),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class CloudCustomerInviteDoc(
    @DocumentId val id: String = "",
    val storeId: String = "",
    val phone10: String = "",
    val partyCloudId: String = "",
    val customerName: String = "",
    val customerUid: String = "",
    val pinPrefix: String = "",
    val netBalance: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "storeId" to storeId.take(64),
        "phone10" to phone10.filter { it.isDigit() }.takeLast(10),
        "partyCloudId" to partyCloudId.take(128),
        "customerName" to customerName.trim().take(120).ifBlank { "Customer" },
        "customerUid" to customerUid.take(128),
        "pinPrefix" to pinPrefix.filter { it.isDigit() }.take(4),
        "netBalance" to netBalance.coerceIn(-100_000_000.0, 100_000_000.0),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class CloudCustomerLinkDoc(
    @DocumentId val id: String = "",
    val storeId: String = "",
    val uid: String = "",
    val phone10: String = "",
    val partyCloudId: String = "",
    val customerName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "storeId" to storeId.take(64),
        "uid" to uid.take(128),
        "phone10" to phone10.filter { it.isDigit() }.takeLast(10),
        "partyCloudId" to partyCloudId.take(128),
        "customerName" to customerName.trim().take(120).ifBlank { "Customer" },
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}
