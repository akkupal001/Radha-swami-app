package com.example.data.remote

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.local.*
import com.example.util.CustomerShareAndNotifyHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

enum class CloudSyncStatus {
    SIGNED_OUT, CONNECTING, SYNCED, ACCESS_REQUIRED, ERROR
}

data class CloudStoreMembership(
    val store: CloudStoreDoc? = null,
    val isOwner: Boolean = false,
    val isAuthorizedMember: Boolean = false,
    val status: CloudSyncStatus = CloudSyncStatus.SIGNED_OUT,
    val message: String = ""
)

class CloudStoreRepository(
    context: Context
) {
    companion object {
        const val STORE_ID = "radha-swami-store"
        const val DEFAULT_OWNER_EMAIL = "eng.akashpal@gmail.com"
        const val MAX_STAFF_EMAILS = 5
        private const val TAG = "CloudStoreRepo"
    }

    private val db: FirebaseFirestore =
        FirebaseFirestore.getInstance(context.applicationContext.getString(R.string.firestore_database_id))

    private fun storeRef() = db.collection("stores").document(STORE_ID)
    private fun partiesCol() = storeRef().collection("parties")
    private fun transactionsCol() = storeRef().collection("transactions")
    private fun productsCol() = storeRef().collection("products")
    private fun catalogCol() = storeRef().collection("catalog")
    private fun billsCol() = storeRef().collection("bills")
    private fun stickyNotesCol() = storeRef().collection("sticky_notes")
    private fun deviceSessionsCol() = storeRef().collection("device_sessions")
    private fun customerInvitesCol() = storeRef().collection("customer_invites")
    private fun customerLinksCol() = storeRef().collection("customer_links")

    fun currentUid(): String? = Firebase.auth.currentUser?.uid
    fun currentEmail(): String? = Firebase.auth.currentUser?.email?.trim()?.lowercase()

    private fun requireUid(): String =
        currentUid() ?: throw IllegalStateException("Please sign in with Google to sync.")

    /**
     * Checks whether the signed-in Google account owns or belongs to the shared store database.
     * - If the store doc doesn't exist yet, initializes it with this account as owner.
     * - If this account's verified email is listed in staffEmails, automatically adds its UID to memberUids.
     */
    suspend fun ensureStoreMembership(): Result<CloudStoreMembership> {
        val user = Firebase.auth.currentUser
            ?: return Result.success(CloudStoreMembership(status = CloudSyncStatus.SIGNED_OUT))
        val uid = user.uid
        val email = user.email?.trim()?.lowercase().orEmpty()
        val emailVerified = user.isEmailVerified

        return try {
            val snap = storeRef().get().await()
            if (!snap.exists()) {
                val initialStaff = if (email.isNotBlank() && email != DEFAULT_OWNER_EMAIL) {
                    listOf(DEFAULT_OWNER_EMAIL)
                } else {
                    emptyList()
                }
                val newStore = CloudStoreDoc(
                    storeId = STORE_ID,
                    storeName = "Radha Swami General and Kirana Store",
                    ownerUid = uid,
                    ownerEmail = email.ifBlank { DEFAULT_OWNER_EMAIL },
                    staffEmails = initialStaff,
                    memberUids = listOf(uid)
                )
                storeRef().set(newStore.toCreateMap()).await()
                return Result.success(
                    CloudStoreMembership(
                        store = newStore,
                        isOwner = true,
                        isAuthorizedMember = true,
                        status = CloudSyncStatus.SYNCED,
                        message = "Shared cloud store created"
                    )
                )
            }

            val existing = snap.toObject(CloudStoreDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.success(
                    CloudStoreMembership(
                        status = CloudSyncStatus.ERROR,
                        message = "Unable to read cloud store settings."
                    )
                )

            val isOwner = existing.ownerUid == uid || (emailVerified && email == DEFAULT_OWNER_EMAIL)
            val alreadyMember = isOwner || existing.memberUids.contains(uid)
            val invitedStaff = emailVerified && email.isNotBlank() && existing.staffEmails.any {
                it.equals(email, ignoreCase = true)
            }

            if (alreadyMember) {
                return Result.success(
                    CloudStoreMembership(
                        store = existing,
                        isOwner = isOwner,
                        isAuthorizedMember = true,
                        status = CloudSyncStatus.SYNCED,
                        message = "Live cloud sync active"
                    )
                )
            }

            if (invitedStaff) {
                val updatedMembers = (existing.memberUids + uid).distinct().take(5)
                storeRef().update(
                    mapOf(
                        "memberUids" to updatedMembers,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                return Result.success(
                    CloudStoreMembership(
                        store = existing.copy(memberUids = updatedMembers),
                        isOwner = false,
                        isAuthorizedMember = true,
                        status = CloudSyncStatus.SYNCED,
                        message = "Joined shared store as authorized staff"
                    )
                )
            }

            Result.success(
                CloudStoreMembership(
                    store = existing,
                    isOwner = false,
                    isAuthorizedMember = false,
                    status = CloudSyncStatus.ACCESS_REQUIRED,
                    message = "Ask store owner to add $email in Profile -> Shared Cloud Staff Emails."
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "stores/$STORE_ID")
            Result.failure(e)
        }
    }

    suspend fun updateStaffEmails(emails: List<String>): Result<Unit> = runCatchingFirestore(OperationType.UPDATE, "stores/$STORE_ID") {
        requireUid()
        val cleaned = emails
            .map { it.trim().lowercase() }
            .filter { it.isNotBlank() && it.contains("@") }
            .distinct()
            .take(MAX_STAFF_EMAILS)
        storeRef().update(
            mapOf(
                "staffEmails" to cleaned,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    fun observeStoreDoc(): Flow<CloudStoreDoc?> = storeRef()
        .snapshots()
        .map { snap ->
            if (snap.exists()) snap.toObject(CloudStoreDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            else null
        }
        .catch { e ->
            if (e is CancellationException) throw e
            handleFirestoreError(e, OperationType.GET, "stores/$STORE_ID")
            emit(null)
        }

    // ---- Real-Time Owner/Staff Streams ----

    fun observeAllParties(): Flow<List<CloudPartyDoc>> = partiesCol().snapshots()
        .map { qs -> qs.documents.mapNotNull { it.toObject(CloudPartyDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) } }
        .catch { e -> handleStreamError(e, "parties"); emit(emptyList()) }

    fun observeAllTransactions(): Flow<List<CloudTransactionDoc>> = transactionsCol().snapshots()
        .map { qs -> qs.documents.mapNotNull { it.toObject(CloudTransactionDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) } }
        .catch { e -> handleStreamError(e, "transactions"); emit(emptyList()) }

    fun observeAllProducts(): Flow<List<CloudProductDoc>> = productsCol().snapshots()
        .map { qs -> qs.documents.mapNotNull { it.toObject(CloudProductDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) } }
        .catch { e -> handleStreamError(e, "products"); emit(emptyList()) }

    fun observeAllBills(): Flow<List<CloudBillDoc>> = billsCol().snapshots()
        .map { qs -> qs.documents.mapNotNull { it.toObject(CloudBillDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) } }
        .catch { e -> handleStreamError(e, "bills"); emit(emptyList()) }

    fun observeAllStickyNotes(): Flow<List<CloudStickyNoteDoc>> = stickyNotesCol().snapshots()
        .map { qs -> qs.documents.mapNotNull { it.toObject(CloudStickyNoteDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) } }
        .catch { e -> handleStreamError(e, "sticky_notes"); emit(emptyList()) }

    fun observeAllDeviceSessions(): Flow<List<CloudDeviceSessionDoc>> = deviceSessionsCol().snapshots()
        .map { qs -> qs.documents.mapNotNull { it.toObject(CloudDeviceSessionDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) } }
        .catch { e -> handleStreamError(e, "device_sessions"); emit(emptyList()) }

    fun observeAllCustomerLinks(): Flow<List<CloudCustomerLinkDoc>> = customerLinksCol().snapshots()
        .map { qs -> qs.documents.mapNotNull { it.toObject(CloudCustomerLinkDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) } }
        .catch { e -> handleStreamError(e, "customer_links"); emit(emptyList()) }

    // ---- Real-Time Customer-Scoped Streams (Zero Owner Khata / Zero Prices!) ----

    fun observeCatalogForCustomers(): Flow<List<CloudCatalogItemDoc>> = catalogCol().snapshots()
        .map { qs -> qs.documents.mapNotNull { it.toObject(CloudCatalogItemDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) } }
        .catch { e -> handleStreamError(e, "catalog"); emit(emptyList()) }

    fun observeCustomerBills(uid: String): Flow<List<CloudBillDoc>> =
        billsCol().whereEqualTo("customerUid", uid).snapshots()
            .map { qs -> qs.documents.mapNotNull { it.toObject(CloudBillDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) } }
            .catch { e -> handleStreamError(e, "bills?customerUid"); emit(emptyList()) }

    fun observeCustomerTransactions(uid: String): Flow<List<CloudTransactionDoc>> =
        transactionsCol().whereEqualTo("customerUid", uid).snapshots()
            .map { qs -> qs.documents.mapNotNull { it.toObject(CloudTransactionDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) } }
            .catch { e -> handleStreamError(e, "transactions?customerUid"); emit(emptyList()) }

    fun observeCustomerOrders(uid: String): Flow<List<CloudStickyNoteDoc>> =
        stickyNotesCol().whereEqualTo("customerUid", uid).snapshots()
            .map { qs -> qs.documents.mapNotNull { it.toObject(CloudStickyNoteDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) } }
            .catch { e -> handleStreamError(e, "sticky_notes?customerUid"); emit(emptyList()) }

    fun observeCustomerParty(partyCloudId: String): Flow<CloudPartyDoc?> =
        partiesCol().document(partyCloudId).snapshots()
            .map { snap -> if (snap.exists()) snap.toObject(CloudPartyDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) else null }
            .catch { e -> handleStreamError(e, "parties/$partyCloudId"); emit(null) }

    // ---- Owner / Staff Mutations ----

    suspend fun upsertParty(party: PartyEntity, netBalance: Double? = null): Result<Unit> =
        runCatchingFirestore(OperationType.WRITE, "stores/$STORE_ID/parties/${party.cloudId}") {
            requireUid()
            val phone10 = CustomerShareAndNotifyHelper.normalizeIndianPhone(party.phone)
            val docRef = partiesCol().document(party.cloudId)
            val existing = docRef.get().await()
            val cloud = CloudPartyDoc(
                storeId = STORE_ID,
                name = party.name,
                phone = party.phone,
                phone10 = phone10,
                address = party.address,
                partyType = party.partyType,
                customerUid = party.customerUid,
                lastAppLoginAt = party.lastAppLoginAt,
                clientCreatedAt = party.createdAt
            )
            if (existing.exists()) {
                docRef.update(cloud.toUpdateMap()).await()
            } else {
                docRef.set(cloud.toCreateMap()).await()
            }

            if (party.partyType == PartyType.CUSTOMER.name && phone10.length == 10) {
                upsertCustomerInvite(
                    phone10 = phone10,
                    partyCloudId = party.cloudId,
                    customerName = party.name,
                    customerUid = party.customerUid,
                    netBalance = netBalance ?: 0.0
                )
            }
        }

    suspend fun deleteParty(cloudId: String, phone: String): Result<Unit> =
        runCatchingFirestore(OperationType.DELETE, "stores/$STORE_ID/parties/$cloudId") {
            requireUid()
            partiesCol().document(cloudId).delete().await()
            val phone10 = CustomerShareAndNotifyHelper.normalizeIndianPhone(phone)
            if (phone10.length == 10) {
                runCatching { customerInvitesCol().document(phone10).delete().await() }
            }
        }

    suspend fun upsertCustomerInvite(
        phone10: String,
        partyCloudId: String,
        customerName: String,
        customerUid: String,
        netBalance: Double
    ): Result<Unit> = runCatchingFirestore(OperationType.WRITE, "stores/$STORE_ID/customer_invites/$phone10") {
        requireUid()
        if (phone10.length != 10) return@runCatchingFirestore
        val ref = customerInvitesCol().document(phone10)
        val snap = ref.get().await()
        val resolvedUid = if (customerUid.isNotBlank()) customerUid else snap.getString("customerUid").orEmpty()
        if (snap.exists()) {
            ref.update(
                mapOf(
                    "partyCloudId" to partyCloudId.take(128),
                    "customerName" to customerName.trim().take(120).ifBlank { "Customer" },
                    "customerUid" to resolvedUid.take(128),
                    "netBalance" to netBalance.coerceIn(-100_000_000.0, 100_000_000.0),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            val invite = CloudCustomerInviteDoc(
                storeId = STORE_ID,
                phone10 = phone10,
                partyCloudId = partyCloudId,
                customerName = customerName,
                customerUid = resolvedUid,
                pinPrefix = phone10.take(4),
                netBalance = netBalance
            )
            ref.set(invite.toCreateMap()).await()
        }
    }

    suspend fun upsertTransaction(tx: LedgerTransactionEntity, party: PartyEntity?): Result<Unit> =
        runCatchingFirestore(OperationType.WRITE, "stores/$STORE_ID/transactions/${tx.cloudId}") {
            requireUid()
            val phone10 = CustomerShareAndNotifyHelper.normalizeIndianPhone(party?.phone.orEmpty())
            val ref = transactionsCol().document(tx.cloudId)
            val snap = ref.get().await()
            val cloud = CloudTransactionDoc(
                storeId = STORE_ID,
                partyCloudId = party?.cloudId ?: "unknown",
                partyPhone10 = phone10,
                customerUid = party?.customerUid.orEmpty(),
                type = tx.type,
                amount = tx.amount,
                note = tx.note,
                billNumber = tx.billNumber,
                attachmentNote = tx.attachmentNote,
                timestampMs = tx.timestamp
            )
            if (snap.exists()) {
                ref.update(
                    cloud.toCreateMap().filterKeys { it != "createdAt" && it != "storeId" }
                ).await()
            } else {
                ref.set(cloud.toCreateMap()).await()
            }
        }

    suspend fun deleteTransaction(cloudId: String): Result<Unit> =
        runCatchingFirestore(OperationType.DELETE, "stores/$STORE_ID/transactions/$cloudId") {
            requireUid()
            transactionsCol().document(cloudId).delete().await()
        }

    suspend fun upsertProductAndCatalog(product: ProductEntity): Result<Unit> =
        runCatchingFirestore(OperationType.WRITE, "stores/$STORE_ID/products/${product.cloudId}") {
            requireUid()
            val ref = productsCol().document(product.cloudId)
            val snap = ref.get().await()
            val cloud = CloudProductDoc(
                storeId = STORE_ID,
                name = product.name,
                category = product.category,
                unit = product.unit,
                purchasePrice = product.purchasePrice,
                sellingPrice = product.sellingPrice,
                stockQty = product.stockQty,
                lowStockThreshold = product.lowStockThreshold,
                barcode = product.barcode,
                updatedAtMs = product.updatedAt
            )
            if (snap.exists()) {
                ref.update(cloud.toCreateMap().filterKeys { it != "createdAt" && it != "storeId" }).await()
            } else {
                ref.set(cloud.toCreateMap()).await()
            }

            // Mirror price-free availability record for customer ordering
            val catRef = catalogCol().document(product.cloudId)
            val catSnap = catRef.get().await()
            if (catSnap.exists()) {
                catRef.update(
                    mapOf(
                        "name" to product.name.trim().take(140).ifBlank { "Item" },
                        "category" to product.category.trim().take(80),
                        "unit" to product.unit.trim().take(32),
                        "inStock" to (product.stockQty > 0.0),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                catRef.set(cloud.toCatalogCreateMap()).await()
            }
        }

    suspend fun deleteProductAndCatalog(cloudId: String): Result<Unit> =
        runCatchingFirestore(OperationType.DELETE, "stores/$STORE_ID/products/$cloudId") {
            requireUid()
            productsCol().document(cloudId).delete().await()
            runCatching { catalogCol().document(cloudId).delete().await() }
        }

    suspend fun upsertBill(bill: BillEntity, customerParty: PartyEntity?): Result<Unit> =
        runCatchingFirestore(OperationType.WRITE, "stores/$STORE_ID/bills/${bill.cloudId}") {
            requireUid()
            val phone10 = CustomerShareAndNotifyHelper.normalizeIndianPhone(bill.customerPhone)
            val ref = billsCol().document(bill.cloudId)
            val snap = ref.get().await()
            val cloud = CloudBillDoc(
                storeId = STORE_ID,
                billNumber = bill.billNumber,
                billType = bill.billType,
                customerCloudId = customerParty?.cloudId.orEmpty(),
                customerName = bill.customerName,
                customerPhone = bill.customerPhone,
                customerPhone10 = phone10,
                customerUid = customerParty?.customerUid.orEmpty(),
                itemsJson = bill.itemsJson,
                subtotal = bill.subtotal,
                discountAmount = bill.discountAmount,
                gstAmount = bill.gstAmount,
                grandTotal = bill.grandTotal,
                paymentMode = bill.paymentMode,
                timestampMs = bill.timestamp
            )
            if (snap.exists()) {
                ref.update(cloud.toCreateMap().filterKeys { it != "createdAt" && it != "storeId" }).await()
            } else {
                ref.set(cloud.toCreateMap()).await()
            }
        }

    suspend fun upsertStickyNote(note: StickyNoteEntity, customerUid: String = "", customerCloudId: String = ""): Result<Unit> =
        runCatchingFirestore(OperationType.WRITE, "stores/$STORE_ID/sticky_notes/${note.cloudId}") {
            requireUid()
            val phone10 = CustomerShareAndNotifyHelper.normalizeIndianPhone(note.customerPhone)
            val ref = stickyNotesCol().document(note.cloudId)
            val snap = ref.get().await()
            val cloud = CloudStickyNoteDoc(
                storeId = STORE_ID,
                title = note.title,
                customerCloudId = customerCloudId,
                customerName = note.customerName,
                customerPhone = note.customerPhone,
                customerPhone10 = phone10,
                customerUid = customerUid,
                itemsText = note.itemsText,
                expectedTime = note.expectedTime,
                priorityColor = note.priorityColor,
                status = note.status,
                pinned = note.pinned,
                updatedBy = note.updatedBy,
                updatedAtMs = note.updatedAt
            )
            if (snap.exists()) {
                ref.update(cloud.toCreateMap().filterKeys { it != "createdAt" && it != "storeId" }).await()
            } else {
                ref.set(cloud.toCreateMap()).await()
            }
        }

    suspend fun deleteStickyNote(cloudId: String): Result<Unit> =
        runCatchingFirestore(OperationType.DELETE, "stores/$STORE_ID/sticky_notes/$cloudId") {
            requireUid()
            stickyNotesCol().document(cloudId).delete().await()
        }

    suspend fun upsertDeviceSession(session: DeviceSessionEntity): Result<Unit> =
        runCatchingFirestore(OperationType.WRITE, "stores/$STORE_ID/device_sessions/${session.deviceId}") {
            val uid = requireUid()
            val ref = deviceSessionsCol().document(session.deviceId)
            val snap = ref.get().await()
            val cloud = CloudDeviceSessionDoc(
                storeId = STORE_ID,
                memberName = session.memberName,
                role = session.role,
                email = session.email.ifBlank { currentEmail().orEmpty() },
                ownerUid = uid,
                loggedInAtMs = session.loggedInAt,
                lastSyncAtMs = session.lastSyncAt
            )
            if (snap.exists()) {
                ref.update(cloud.toCreateMap().filterKeys { it != "createdAt" && it != "storeId" }).await()
            } else {
                ref.set(cloud.toCreateMap()).await()
            }
        }

    suspend fun deleteDeviceSession(deviceId: String): Result<Unit> =
        runCatchingFirestore(OperationType.DELETE, "stores/$STORE_ID/device_sessions/$deviceId") {
            requireUid()
            deviceSessionsCol().document(deviceId).delete().await()
        }

    /**
     * Customer-side verification & linking using single-doc get on customer_invites/{phone10}.
     */
    suspend fun claimCustomerInvite(mobile: String, pin: String): Result<CloudCustomerInviteDoc> {
        val uid = try {
            requireUid()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val phone10 = CustomerShareAndNotifyHelper.normalizeIndianPhone(mobile)
        if (phone10.length != 10) {
            return Result.failure(IllegalArgumentException("Enter a valid 10-digit mobile number."))
        }
        if (pin.trim() != phone10.take(4)) {
            return Result.failure(IllegalArgumentException("Wrong password. Enter the first 4 digits of your mobile number."))
        }

        return try {
            val ref = customerInvitesCol().document(phone10)
            val snap = ref.get().await()
            if (!snap.exists()) {
                return Result.failure(IllegalStateException("Mobile number not registered by store yet."))
            }
            val invite = snap.toObject(CloudCustomerInviteDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("Could not load customer account."))

            if (invite.pinPrefix != pin.trim()) {
                return Result.failure(IllegalArgumentException("Wrong password."))
            }

            if (invite.customerUid.isNotBlank() && invite.customerUid != uid) {
                return Result.failure(IllegalStateException("This mobile is linked to another Google account. Contact store owner to reset."))
            }

            if (invite.customerUid.isBlank()) {
                ref.update(
                    mapOf(
                        "customerUid" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val linkRef = customerLinksCol().document(uid)
            val linkSnap = linkRef.get().await()
            val link = CloudCustomerLinkDoc(
                storeId = STORE_ID,
                uid = uid,
                phone10 = phone10,
                partyCloudId = invite.partyCloudId,
                customerName = invite.customerName
            )
            if (linkSnap.exists()) {
                linkRef.update(link.toCreateMap().filterKeys { it != "createdAt" && it != "storeId" && it != "uid" }).await()
            } else {
                linkRef.set(link.toCreateMap(), SetOptions.merge()).await()
            }

            Result.success(invite.copy(customerUid = uid))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "stores/$STORE_ID/customer_invites/$phone10")
            Result.failure(e)
        }
    }

    /**
     * Customer-side order creation (always PENDING and stamped with customer's Auth UID).
     */
    suspend fun placeCustomerOrder(note: StickyNoteEntity, customerCloudId: String): Result<Unit> =
        runCatchingFirestore(OperationType.CREATE, "stores/$STORE_ID/sticky_notes/${note.cloudId}") {
            val uid = requireUid()
            val phone10 = CustomerShareAndNotifyHelper.normalizeIndianPhone(note.customerPhone)
            val cloud = CloudStickyNoteDoc(
                storeId = STORE_ID,
                title = note.title,
                customerCloudId = customerCloudId,
                customerName = note.customerName,
                customerPhone = note.customerPhone,
                customerPhone10 = phone10,
                customerUid = uid,
                itemsText = note.itemsText,
                expectedTime = note.expectedTime,
                priorityColor = StickyColor.SKY.name,
                status = StickyStatus.PENDING.name,
                pinned = true,
                updatedBy = "Customer (${note.customerName})",
                updatedAtMs = System.currentTimeMillis()
            )
            stickyNotesCol().document(note.cloudId).set(cloud.toCreateMap()).await()
        }

    /**
     * Customer-side payment (Online UPI or Offline Cash): writes a JAMA transaction scoped to the
     * customer's Auth UID (attachmentNote = CUSTOMER_UPI_PENDING or CUSTOMER_CASH_PENDING) and
     * creates a pinned PENDING alert sticky note so owner and all 3 counters immediately see it.
     */
    suspend fun submitCustomerPayment(
        tx: LedgerTransactionEntity,
        partyCloudId: String,
        customerName: String,
        customerPhone: String,
        upiRef: String,
        isOnline: Boolean = true
    ): Result<Unit> = runCatchingFirestore(OperationType.CREATE, "stores/$STORE_ID/transactions/${tx.cloudId}") {
        val uid = requireUid()
        val phone10 = CustomerShareAndNotifyHelper.normalizeIndianPhone(customerPhone)
        val marker = if (isOnline) "CUSTOMER_UPI_PENDING" else "CUSTOMER_CASH_PENDING"
        val cloudTx = CloudTransactionDoc(
            storeId = STORE_ID,
            partyCloudId = partyCloudId.ifBlank { "unknown" },
            partyPhone10 = phone10,
            customerUid = uid,
            type = TransactionType.JAMA.name,
            amount = tx.amount.coerceIn(0.01, 1_000_000.0),
            note = tx.note.take(300),
            billNumber = tx.billNumber.take(64),
            attachmentNote = marker,
            timestampMs = tx.timestamp
        )
        transactionsCol().document(tx.cloudId).set(cloudTx.toCreateMap()).await()

        val noteTitle = if (isOnline) "Payment Received (Verify UPI)" else "Offline Cash Payment (Verify)"
        val noteItems = if (isOnline) {
            val refText = if (upiRef.isNotBlank()) "UPI Ref: $upiRef" else "Check UPI App"
            "Customer paid ₹${String.format("%.2f", tx.amount)} online via UPI.\n$refText"
        } else {
            val detail = if (upiRef.isNotBlank()) "Note: $upiRef" else "Confirm cash received at counter"
            "Customer marked ₹${String.format("%.2f", tx.amount)} paid offline (Cash).\n$detail"
        }
        val alertNote = CloudStickyNoteDoc(
            storeId = STORE_ID,
            title = noteTitle,
            customerCloudId = partyCloudId,
            customerName = customerName,
            customerPhone = customerPhone,
            customerPhone10 = phone10,
            customerUid = uid,
            itemsText = noteItems,
            expectedTime = if (isOnline) "Online UPI" else "Offline Cash",
            priorityColor = if (isOnline) StickyColor.MINT.name else StickyColor.AMBER.name,
            status = StickyStatus.PENDING.name,
            pinned = true,
            updatedBy = "Customer ($customerName)",
            updatedAtMs = System.currentTimeMillis()
        )
        stickyNotesCol().document("pay_${tx.cloudId}").set(alertNote.toCreateMap()).await()
    }

    /**
     * Owner-side backfill: whenever a customer links their Google account, stamp their customerUid
     * onto their party record, past bills, past transactions, and past orders so they appear live.
     */
    suspend fun backfillCustomerUid(link: CloudCustomerLinkDoc): Result<Unit> =
        runCatchingFirestore(OperationType.UPDATE, "stores/$STORE_ID/backfill/${link.phone10}") {
            requireUid()
            val uid = link.uid
            val phone10 = link.phone10
            if (uid.isBlank() || phone10.length != 10) return@runCatchingFirestore

            if (link.partyCloudId.isNotBlank()) {
                val pRef = partiesCol().document(link.partyCloudId)
                val pSnap = pRef.get().await()
                if (pSnap.exists() && pSnap.getString("customerUid") != uid) {
                    pRef.update(
                        mapOf(
                            "customerUid" to uid,
                            "lastAppLoginAt" to System.currentTimeMillis(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            val txQuery = transactionsCol().whereEqualTo("partyPhone10", phone10).get().await()
            for (doc in txQuery.documents) {
                if (doc.getString("customerUid") != uid) {
                    doc.reference.update(mapOf("customerUid" to uid, "updatedAt" to FieldValue.serverTimestamp())).await()
                }
            }

            val billQuery = billsCol().whereEqualTo("customerPhone10", phone10).get().await()
            for (doc in billQuery.documents) {
                if (doc.getString("customerUid") != uid) {
                    doc.reference.update(mapOf("customerUid" to uid, "updatedAt" to FieldValue.serverTimestamp())).await()
                }
            }

            val noteQuery = stickyNotesCol().whereEqualTo("customerPhone10", phone10).get().await()
            for (doc in noteQuery.documents) {
                if (doc.getString("customerUid") != uid) {
                    doc.reference.update(mapOf("customerUid" to uid, "updatedAt" to FieldValue.serverTimestamp())).await()
                }
            }
        }

    suspend fun hasAnyCloudData(): Boolean = try {
        partiesCol().limit(1).get().await().documents.isNotEmpty() ||
            productsCol().limit(1).get().await().documents.isNotEmpty()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "hasAnyCloudData check failed: ${e.message}")
        false
    }

    private suspend inline fun runCatchingFirestore(
        op: OperationType,
        path: String,
        crossinline block: suspend () -> Unit
    ): Result<Unit> = try {
        block()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, op, path)
        Result.failure(e)
    }

    private fun handleStreamError(e: Throwable, path: String) {
        if (e is CancellationException) throw e
        val fsEx = e.findFirestoreException()
        handleFirestoreError(fsEx ?: e, OperationType.LIST, "stores/$STORE_ID/$path")
    }
}
