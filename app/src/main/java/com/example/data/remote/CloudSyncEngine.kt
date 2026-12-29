package com.example.data.remote

import android.util.Log
import com.example.data.local.*
import com.example.util.CustomerShareAndNotifyHelper
import com.example.viewmodel.CustomerOrderProduct
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

data class CloudCustomerSnapshot(
    val party: PartyEntity? = null,
    val bills: List<BillEntity> = emptyList(),
    val transactions: List<LedgerTransactionEntity> = emptyList(),
    val orders: List<StickyNoteEntity> = emptyList(),
    val catalog: List<CustomerOrderProduct> = emptyList()
)

class CloudSyncEngine(
    private val dao: KiranaDao,
    private val prefs: StorePreferences,
    private val cloud: CloudStoreRepository
) {
    private val _status = MutableStateFlow(CloudSyncStatus.SIGNED_OUT)
    val status: StateFlow<CloudSyncStatus> = _status.asStateFlow()

    private val _message = MutableStateFlow("")
    val message: StateFlow<String> = _message.asStateFlow()

    private val _storeDoc = MutableStateFlow<CloudStoreDoc?>(null)
    val storeDoc: StateFlow<CloudStoreDoc?> = _storeDoc.asStateFlow()

    private val _isStoreOwner = MutableStateFlow(false)
    val isStoreOwner: StateFlow<Boolean> = _isStoreOwner.asStateFlow()

    private val _customerSnapshot = MutableStateFlow<CloudCustomerSnapshot?>(null)
    val customerSnapshot: StateFlow<CloudCustomerSnapshot?> = _customerSnapshot.asStateFlow()

    private val _liveAlert = MutableStateFlow<String?>(null)
    val liveAlert: StateFlow<String?> = _liveAlert.asStateFlow()

    private var activeJobs = mutableListOf<Job>()
    private val seenLinkUids = mutableSetOf<String>()
    private var initialTransactionsLoaded = false
    private var initialNotesLoaded = false

    fun clearLiveAlert() {
        _liveAlert.value = null
    }

    fun stopSync() {
        activeJobs.forEach { it.cancel() }
        activeJobs.clear()
        seenLinkUids.clear()
        initialTransactionsLoaded = false
        initialNotesLoaded = false
        _customerSnapshot.value = null
        _liveAlert.value = null
        _status.value = CloudSyncStatus.SIGNED_OUT
        _message.value = ""
    }

    suspend fun startOwnerSync(scope: CoroutineScope): Result<CloudStoreMembership> {
        stopSync()
        _status.value = CloudSyncStatus.CONNECTING
        _message.value = "Connecting to shared cloud database..."

        val membershipRes = cloud.ensureStoreMembership()
        val membership = membershipRes.getOrElse { err ->
            _status.value = CloudSyncStatus.ERROR
            _message.value = err.localizedMessage ?: "Cloud sync error"
            return Result.failure(err)
        }

        _storeDoc.value = membership.store
        _isStoreOwner.value = membership.isOwner
        _status.value = membership.status
        _message.value = membership.message

        if (!membership.isAuthorizedMember) {
            return Result.success(membership)
        }

        // Bootstrap cloud database from local seed if cloud is brand new & empty
        if (!cloud.hasAnyCloudData()) {
            pushAllLocalToCloud()
        }

        // Watch store doc (staff emails, member UIDs)
        activeJobs += scope.launch {
            cloud.observeStoreDoc().collectLatest { doc ->
                if (doc != null) {
                    _storeDoc.value = doc
                    _isStoreOwner.value = doc.ownerUid == cloud.currentUid() ||
                        cloud.currentEmail() == CloudStoreRepository.DEFAULT_OWNER_EMAIL
                }
            }
        }

        // Watch parties
        activeJobs += scope.launch {
            cloud.observeAllParties().collectLatest { remote ->
                applyRemoteParties(remote)
            }
        }

        // Watch transactions
        activeJobs += scope.launch {
            cloud.observeAllTransactions().collectLatest { remote ->
                applyRemoteTransactions(remote)
            }
        }

        // Watch products
        activeJobs += scope.launch {
            cloud.observeAllProducts().collectLatest { remote ->
                applyRemoteProducts(remote)
            }
        }

        // Watch bills
        activeJobs += scope.launch {
            cloud.observeAllBills().collectLatest { remote ->
                applyRemoteBills(remote)
            }
        }

        // Watch sticky notes & customer orders
        activeJobs += scope.launch {
            cloud.observeAllStickyNotes().collectLatest { remote ->
                applyRemoteStickyNotes(remote)
            }
        }

        // Watch active devices
        activeJobs += scope.launch {
            cloud.observeAllDeviceSessions().collectLatest { remote ->
                applyRemoteDeviceSessions(remote)
            }
        }

        // Watch customer links and backfill customerUid onto history
        activeJobs += scope.launch {
            cloud.observeAllCustomerLinks().collectLatest { links ->
                for (link in links) {
                    if (link.uid.isNotBlank() && seenLinkUids.add(link.uid)) {
                        cloud.backfillCustomerUid(link)
                    }
                }
            }
        }

        _status.value = CloudSyncStatus.SYNCED
        _message.value = "Live cloud sync active across devices"
        prefs.updateSyncTime(System.currentTimeMillis())
        return Result.success(membership)
    }

    fun startCustomerSync(
        scope: CoroutineScope,
        uid: String,
        partyCloudId: String,
        fallbackName: String,
        fallbackPhone10: String,
        fallbackBalance: Double
    ) {
        stopSync()
        _status.value = CloudSyncStatus.SYNCED
        _message.value = "Connected to Radha Swami Store"

        val initialParty = PartyEntity(
            id = 1L,
            name = fallbackName,
            phone = fallbackPhone10,
            address = "",
            partyType = PartyType.CUSTOMER.name,
            cloudId = partyCloudId,
            customerUid = uid,
            lastAppLoginAt = System.currentTimeMillis()
        )
        val initialTx = if (fallbackBalance > 0.0) {
            listOf(
                LedgerTransactionEntity(
                    id = 1L,
                    partyId = 1L,
                    type = TransactionType.UDHAR.name,
                    amount = fallbackBalance,
                    note = "Current Pending Balance",
                    cloudId = "summary-$fallbackPhone10"
                )
            )
        } else {
            emptyList()
        }
        _customerSnapshot.value = CloudCustomerSnapshot(
            party = initialParty,
            transactions = initialTx
        )

        activeJobs += scope.launch {
            cloud.observeCatalogForCustomers().collectLatest { items ->
                val mapped = items.mapIndexed { idx, doc ->
                    CustomerOrderProduct(
                        id = (doc.id.hashCode().toLong() and 0x7fffffffL) + idx,
                        name = doc.name,
                        category = doc.category,
                        unit = doc.unit,
                        inStock = doc.inStock
                    )
                }
                val cur = _customerSnapshot.value ?: CloudCustomerSnapshot(party = initialParty)
                _customerSnapshot.value = cur.copy(catalog = mapped)
            }
        }

        if (partyCloudId.isNotBlank()) {
            activeJobs += scope.launch {
                cloud.observeCustomerParty(partyCloudId).collectLatest { doc ->
                    if (doc != null) {
                        val cur = _customerSnapshot.value ?: CloudCustomerSnapshot()
                        _customerSnapshot.value = cur.copy(
                            party = PartyEntity(
                                id = 1L,
                                name = doc.name,
                                phone = doc.phone,
                                address = doc.address,
                                partyType = PartyType.CUSTOMER.name,
                                createdAt = doc.clientCreatedAt,
                                lastAppLoginAt = doc.lastAppLoginAt,
                                cloudId = doc.id,
                                customerUid = doc.customerUid
                            )
                        )
                    }
                }
            }
        }

        activeJobs += scope.launch {
            cloud.observeCustomerBills(uid).collectLatest { docs ->
                val mapped = docs.sortedByDescending { it.timestampMs }.mapIndexed { idx, doc ->
                    BillEntity(
                        id = (idx + 1).toLong(),
                        billNumber = doc.billNumber,
                        billType = doc.billType,
                        customerId = 1L,
                        customerName = doc.customerName,
                        customerPhone = doc.customerPhone,
                        itemsJson = doc.itemsJson,
                        subtotal = doc.subtotal,
                        discountAmount = doc.discountAmount,
                        gstAmount = doc.gstAmount,
                        grandTotal = doc.grandTotal,
                        paymentMode = doc.paymentMode,
                        timestamp = doc.timestampMs,
                        cloudId = doc.id
                    )
                }
                val cur = _customerSnapshot.value ?: CloudCustomerSnapshot(party = initialParty)
                _customerSnapshot.value = cur.copy(bills = mapped)
            }
        }

        activeJobs += scope.launch {
            cloud.observeCustomerTransactions(uid).collectLatest { docs ->
                val mapped = docs.sortedByDescending { it.timestampMs }.mapIndexed { idx, doc ->
                    LedgerTransactionEntity(
                        id = (idx + 1).toLong(),
                        partyId = 1L,
                        type = doc.type,
                        amount = doc.amount,
                        note = doc.note,
                        billNumber = doc.billNumber,
                        attachmentNote = doc.attachmentNote,
                        timestamp = doc.timestampMs,
                        cloudId = doc.id
                    )
                }
                val cur = _customerSnapshot.value ?: CloudCustomerSnapshot(party = initialParty)
                _customerSnapshot.value = cur.copy(
                    transactions = if (mapped.isNotEmpty()) mapped else cur.transactions
                )
            }
        }

        activeJobs += scope.launch {
            cloud.observeCustomerOrders(uid).collectLatest { docs ->
                val mapped = docs.sortedByDescending { it.updatedAtMs }.mapIndexed { idx, doc ->
                    StickyNoteEntity(
                        id = (idx + 1).toLong(),
                        title = doc.title,
                        customerId = 1L,
                        customerName = doc.customerName,
                        customerPhone = doc.customerPhone,
                        itemsText = doc.itemsText,
                        expectedTime = doc.expectedTime,
                        priorityColor = doc.priorityColor,
                        status = doc.status,
                        pinned = doc.pinned,
                        updatedBy = doc.updatedBy,
                        updatedAt = doc.updatedAtMs,
                        cloudId = doc.id
                    )
                }
                val cur = _customerSnapshot.value ?: CloudCustomerSnapshot(party = initialParty)
                _customerSnapshot.value = cur.copy(orders = mapped)
            }
        }
    }

    suspend fun pushAllLocalToCloud() {
        try {
            val parties = dao.getAllPartiesOnce()
            val txs = dao.getAllTransactionsOnce()
            val txByParty = txs.groupBy { it.partyId }
            val partyById = parties.associateBy { it.id }

            parties.forEach { p ->
                val pTxs = txByParty[p.id].orEmpty()
                val net = pTxs.filter { it.type == TransactionType.UDHAR.name }.sumOf { it.amount } -
                    pTxs.filter { it.type == TransactionType.JAMA.name }.sumOf { it.amount }
                cloud.upsertParty(p, net)
            }
            txs.forEach { tx ->
                cloud.upsertTransaction(tx, partyById[tx.partyId])
            }
            dao.getAllProductsOnce().forEach { pr ->
                cloud.upsertProductAndCatalog(pr)
            }
            dao.getAllBillsOnce().forEach { b ->
                cloud.upsertBill(b, b.customerId?.let { partyById[it] })
            }
            dao.getAllStickyNotesOnce().forEach { n ->
                val matched = n.customerId?.let { partyById[it] }
                cloud.upsertStickyNote(n, matched?.customerUid.orEmpty(), matched?.cloudId.orEmpty())
            }
            dao.getDeviceSessionsOnce().forEach { s ->
                cloud.upsertDeviceSession(s)
            }
            prefs.updateSyncTime(System.currentTimeMillis())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("CloudSyncEngine", "Initial cloud push partial error: ${e.message}")
        }
    }

    private suspend fun applyRemoteParties(remote: List<CloudPartyDoc>) {
        val localAll = dao.getAllPartiesOnce()
        val remoteIds = remote.map { it.id }.toSet()

        for (doc in remote) {
            val existing = localAll.firstOrNull { it.cloudId == doc.id }
            val merged = PartyEntity(
                id = existing?.id ?: 0L,
                name = doc.name,
                phone = doc.phone,
                address = doc.address,
                partyType = doc.partyType,
                createdAt = if (doc.clientCreatedAt > 0L) doc.clientCreatedAt else (existing?.createdAt ?: System.currentTimeMillis()),
                lastAppLoginAt = maxOf(doc.lastAppLoginAt, existing?.lastAppLoginAt ?: 0L),
                cloudId = doc.id,
                customerUid = doc.customerUid.ifBlank { existing?.customerUid.orEmpty() }
            )
            if (existing == null || existing != merged) {
                dao.insertParty(merged)
            }
        }
        // Delete local records removed remotely
        localAll.filter { it.cloudId.isNotBlank() && it.cloudId !in remoteIds }.forEach {
            dao.deletePartyByCloudId(it.cloudId)
        }
        prefs.updateSyncTime(System.currentTimeMillis())
    }

    private suspend fun applyRemoteTransactions(remote: List<CloudTransactionDoc>) {
        val parties = dao.getAllPartiesOnce()
        val partyIdByCloud = parties.associate { it.cloudId to it.id }
        val partyNameByCloud = parties.associate { it.cloudId to it.name }
        val partyIdByPhone = parties.associate {
            CustomerShareAndNotifyHelper.normalizeIndianPhone(it.phone) to it.id
        }
        val localAll = dao.getAllTransactionsOnce()
        val localCloudIds = localAll.map { it.cloudId }.toSet()
        val remoteIds = remote.map { it.id }.toSet()

        for (doc in remote) {
            val localPartyId = partyIdByCloud[doc.partyCloudId]
                ?: partyIdByPhone[doc.partyPhone10]
                ?: continue
            val existing = localAll.firstOrNull { it.cloudId == doc.id }
            val merged = LedgerTransactionEntity(
                id = existing?.id ?: 0L,
                partyId = localPartyId,
                type = doc.type,
                amount = doc.amount,
                note = doc.note,
                billNumber = doc.billNumber,
                attachmentNote = doc.attachmentNote,
                timestamp = if (doc.timestampMs > 0L) doc.timestampMs else (existing?.timestamp ?: System.currentTimeMillis()),
                cloudId = doc.id
            )
            if (existing == null || existing != merged) {
                dao.insertTransaction(merged)
                if (initialTransactionsLoaded && doc.id !in localCloudIds &&
                    (doc.attachmentNote == "CUSTOMER_UPI_PENDING" || doc.attachmentNote == "CUSTOMER_CASH_PENDING")
                ) {
                    val cname = partyNameByCloud[doc.partyCloudId] ?: "Customer"
                    val mode = if (doc.attachmentNote == "CUSTOMER_UPI_PENDING") "UPI" else "Offline Cash"
                    _liveAlert.value = "$mode payment ₹${doc.amount.toInt()} received from $cname — verify!"
                }
            }
        }
        initialTransactionsLoaded = true
        localAll.filter { it.cloudId.isNotBlank() && it.cloudId !in remoteIds }.forEach {
            dao.deleteTransactionByCloudId(it.cloudId)
        }
        prefs.updateSyncTime(System.currentTimeMillis())
    }

    private suspend fun applyRemoteProducts(remote: List<CloudProductDoc>) {
        val localAll = dao.getAllProductsOnce()
        val remoteIds = remote.map { it.id }.toSet()

        for (doc in remote) {
            val existing = localAll.firstOrNull { it.cloudId == doc.id }
            val merged = ProductEntity(
                id = existing?.id ?: 0L,
                name = doc.name,
                category = doc.category,
                unit = doc.unit,
                purchasePrice = doc.purchasePrice,
                sellingPrice = doc.sellingPrice,
                stockQty = doc.stockQty,
                lowStockThreshold = doc.lowStockThreshold,
                barcode = doc.barcode,
                updatedAt = if (doc.updatedAtMs > 0L) doc.updatedAtMs else (existing?.updatedAt ?: System.currentTimeMillis()),
                cloudId = doc.id
            )
            if (existing == null || existing != merged) {
                dao.insertProduct(merged)
            }
        }
        localAll.filter { it.cloudId.isNotBlank() && it.cloudId !in remoteIds }.forEach {
            dao.deleteProductByCloudId(it.cloudId)
        }
        prefs.updateSyncTime(System.currentTimeMillis())
    }

    private suspend fun applyRemoteBills(remote: List<CloudBillDoc>) {
        val parties = dao.getAllPartiesOnce()
        val partyIdByCloud = parties.associate { it.cloudId to it.id }
        val localAll = dao.getAllBillsOnce()
        val remoteIds = remote.map { it.id }.toSet()

        for (doc in remote) {
            val existing = localAll.firstOrNull { it.cloudId == doc.id }
            val merged = BillEntity(
                id = existing?.id ?: 0L,
                billNumber = doc.billNumber,
                billType = doc.billType,
                customerId = partyIdByCloud[doc.customerCloudId],
                customerName = doc.customerName,
                customerPhone = doc.customerPhone,
                itemsJson = doc.itemsJson,
                subtotal = doc.subtotal,
                discountAmount = doc.discountAmount,
                gstAmount = doc.gstAmount,
                grandTotal = doc.grandTotal,
                paymentMode = doc.paymentMode,
                timestamp = if (doc.timestampMs > 0L) doc.timestampMs else (existing?.timestamp ?: System.currentTimeMillis()),
                cloudId = doc.id
            )
            if (existing == null || existing != merged) {
                dao.insertBill(merged)
            }
        }
        localAll.filter { it.cloudId.isNotBlank() && it.cloudId !in remoteIds }.forEach {
            dao.deleteBillByCloudId(it.cloudId)
        }
        prefs.updateSyncTime(System.currentTimeMillis())
    }

    private suspend fun applyRemoteStickyNotes(remote: List<CloudStickyNoteDoc>) {
        val parties = dao.getAllPartiesOnce()
        val partyIdByCloud = parties.associate { it.cloudId to it.id }
        val localAll = dao.getAllStickyNotesOnce()
        val localCloudIds = localAll.map { it.cloudId }.toSet()
        val remoteIds = remote.map { it.id }.toSet()

        for (doc in remote) {
            val existing = localAll.firstOrNull { it.cloudId == doc.id }
            val merged = StickyNoteEntity(
                id = existing?.id ?: 0L,
                title = doc.title,
                customerId = partyIdByCloud[doc.customerCloudId],
                customerName = doc.customerName,
                customerPhone = doc.customerPhone,
                itemsText = doc.itemsText,
                expectedTime = doc.expectedTime,
                priorityColor = doc.priorityColor,
                status = doc.status,
                pinned = doc.pinned,
                updatedBy = doc.updatedBy,
                updatedAt = if (doc.updatedAtMs > 0L) doc.updatedAtMs else (existing?.updatedAt ?: System.currentTimeMillis()),
                cloudId = doc.id
            )
            if (existing == null || existing != merged) {
                dao.insertStickyNote(merged)
                if (initialNotesLoaded && doc.id !in localCloudIds && doc.updatedBy.startsWith("Customer (")) {
                    _liveAlert.value = "${doc.title} from ${doc.customerName.ifBlank { "Customer" }}"
                }
            }
        }
        initialNotesLoaded = true
        localAll.filter { it.cloudId.isNotBlank() && it.cloudId !in remoteIds }.forEach {
            dao.deleteStickyNoteByCloudId(it.cloudId)
        }
        prefs.updateSyncTime(System.currentTimeMillis())
    }

    private suspend fun applyRemoteDeviceSessions(remote: List<CloudDeviceSessionDoc>) {
        val currentDevId = prefs.getOrCreateDeviceId()
        val localAll = dao.getDeviceSessionsOnce()
        val remoteIds = remote.map { it.id }.toSet()

        for (doc in remote) {
            dao.upsertDeviceSession(
                DeviceSessionEntity(
                    deviceId = doc.id,
                    memberName = doc.memberName,
                    role = doc.role,
                    loggedInAt = doc.loggedInAtMs,
                    lastSyncAt = doc.lastSyncAtMs,
                    isCurrentDevice = (doc.id == currentDevId),
                    email = doc.email
                )
            )
        }
        localAll.filter { it.deviceId !in remoteIds && it.deviceId != currentDevId }.forEach {
            dao.deleteDeviceSession(it.deviceId)
        }
    }
}
