package com.example.data.repository

import com.example.data.local.*
import com.example.data.remote.*
import com.example.util.CustomerShareAndNotifyHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject

class KiranaRepository(
    private val dao: KiranaDao,
    private val prefs: StorePreferences,
    private val cloud: CloudStoreRepository,
    val syncEngine: CloudSyncEngine
) {
    companion object {
        const val STORE_LOGIN_ID = "6397717298"
        const val STORE_PASSWORD = "@1234"
        const val DEFAULT_OWNER_EMAIL = "eng.akashpal@gmail.com"
        const val DEFAULT_BACKUP_WHATSAPP = "9927652086"
        const val MAX_ACTIVE_DEVICES = 4 // Owner + 3 shared devices
    }

    val settingsFlow: Flow<AppSettings> = prefs.settingsFlow
    val partiesFlow: Flow<List<PartyEntity>> = dao.observeAllParties()
    val transactionsFlow: Flow<List<LedgerTransactionEntity>> = dao.observeAllTransactions()
    val productsFlow: Flow<List<ProductEntity>> = dao.observeAllProducts()
    val billsFlow: Flow<List<BillEntity>> = dao.observeAllBills()
    val stickyNotesFlow: Flow<List<StickyNoteEntity>> = dao.observeAllStickyNotes()
    val deviceSessionsFlow: Flow<List<DeviceSessionEntity>> = dao.observeDeviceSessions()

    val cloudStatusFlow: StateFlow<CloudSyncStatus> = syncEngine.status
    val cloudMessageFlow: StateFlow<String> = syncEngine.message
    val cloudStoreDocFlow: StateFlow<CloudStoreDoc?> = syncEngine.storeDoc
    val isCloudOwnerFlow: StateFlow<Boolean> = syncEngine.isStoreOwner
    val cloudCustomerSnapshotFlow: StateFlow<CloudCustomerSnapshot?> = syncEngine.customerSnapshot
    val liveAlertFlow: StateFlow<String?> = syncEngine.liveAlert

    fun clearLiveAlert() = syncEngine.clearLiveAlert()

    private fun isOwnerCloudReady(): Boolean =
        cloud.currentUid() != null && syncEngine.status.value == CloudSyncStatus.SYNCED

    suspend fun ensureSeeded() {
        val current = prefs.settingsFlow.first()
        if (!current.isSeeded) {
            if (dao.getAllPartiesOnce().isEmpty() && dao.getAllProductsOnce().isEmpty()) {
                SeedData.populateInitialData(dao)
            }
            prefs.markSeeded()
        }
        // Always ensure full master kirana item list is present without overwriting existing items
        KiranaMasterCatalog.mergeMissingItemsIntoDao(dao)
    }

    suspend fun loadFullKiranaCatalog(): Int {
        val added = KiranaMasterCatalog.mergeMissingItemsIntoDao(dao)
        if (added > 0 && isOwnerCloudReady()) {
            dao.getAllProductsOnce().forEach { cloud.upsertProductAndCatalog(it) }
        }
        return added
    }

    suspend fun startOwnerCloudSync(scope: CoroutineScope): Result<CloudStoreMembership> {
        val email = cloud.currentEmail().orEmpty()
        if (email.isNotBlank()) prefs.setCloudGoogleEmail(email)
        return syncEngine.startOwnerSync(scope)
    }

    suspend fun updateStaffEmails(emails: List<String>): Result<Unit> =
        cloud.updateStaffEmails(emails)

    suspend fun syncCloudNow(scope: CoroutineScope): Result<CloudStoreMembership> {
        val s = prefs.settingsFlow.first()
        return if (s.loginRole == LoginRole.CUSTOMER.name) {
            Result.success(CloudStoreMembership(status = syncEngine.status.value, message = syncEngine.message.value))
        } else {
            val res = syncEngine.startOwnerSync(scope)
            prefs.updateSyncTime(System.currentTimeMillis())
            res
        }
    }

    fun stopCloudSync() = syncEngine.stopSync()

    suspend fun setDarkMode(enabled: Boolean) = prefs.setDarkMode(enabled)
    suspend fun setHindi(enabled: Boolean) = prefs.setHindi(enabled)
    suspend fun setThemeStyle(styleName: String) = prefs.setThemeStyle(styleName)

    suspend fun updateBackupSettings(
        email: String,
        whatsappNumber: String,
        auto11Pm: Boolean,
        emailWebhookUrl: String,
        whatsappWebhookUrl: String
    ) = prefs.updateBackupSettings(email, whatsappNumber, auto11Pm, emailWebhookUrl, whatsappWebhookUrl)

    suspend fun markDailyEmailSent(dateKey: String) = prefs.markDailyEmailSent(dateKey)
    suspend fun markDailyWhatsappSent(dateKey: String) = prefs.markDailyWhatsappSent(dateKey)
    suspend fun updateAutoBackupNote(note: String) = prefs.updateAutoBackupNote(note)

    suspend fun attemptLogin(
        loginId: String,
        password: String,
        memberName: String,
        role: String
    ): LoginResult {
        val trimmedId = loginId.trim()
        val idValid = trimmedId == STORE_LOGIN_ID || trimmedId.equals(DEFAULT_OWNER_EMAIL, ignoreCase = true)
        if (!idValid || password != STORE_PASSWORD) {
            return LoginResult.InvalidCredentials
        }
        val deviceId = prefs.getOrCreateDeviceId()
        val sessions = dao.getDeviceSessionsOnce()
        val existing = sessions.find { it.deviceId == deviceId }
        if (existing == null && sessions.size >= MAX_ACTIVE_DEVICES) {
            return LoginResult.DeviceLimitReached(sessions)
        }
        val now = System.currentTimeMillis()
        dao.clearCurrentDeviceFlags()
        val session = DeviceSessionEntity(
            deviceId = deviceId,
            memberName = memberName.ifBlank { "Arjun Singh" },
            role = role.ifBlank { "Owner" },
            loggedInAt = existing?.loggedInAt ?: now,
            lastSyncAt = now,
            isCurrentDevice = true,
            email = cloud.currentEmail().orEmpty()
        )
        dao.upsertDeviceSession(session)
        prefs.setSessionLoggedIn(true, memberName.ifBlank { "Arjun Singh" }, deviceId)
        if (isOwnerCloudReady()) {
            cloud.upsertDeviceSession(session)
        }
        return LoginResult.Success
    }

    suspend fun attemptCustomerLogin(
        mobile: String,
        password: String,
        scope: CoroutineScope
    ): LoginResult {
        val digits = CustomerShareAndNotifyHelper.normalizeIndianPhone(mobile)
        if (digits.length < 4) return LoginResult.InvalidCredentials

        // Prefer live cloud lookup when signed in with Google
        val uid = cloud.currentUid()
        if (uid != null) {
            val cloudRes = cloud.claimCustomerInvite(digits, password.trim())
            val invite = cloudRes.getOrNull()
            if (invite != null) {
                syncEngine.startCustomerSync(
                    scope = scope,
                    uid = uid,
                    partyCloudId = invite.partyCloudId,
                    fallbackName = invite.customerName,
                    fallbackPhone10 = invite.phone10,
                    fallbackBalance = invite.netBalance
                )
                val customerParty = PartyEntity(
                    id = 1L,
                    name = invite.customerName,
                    phone = invite.phone10,
                    address = "",
                    partyType = PartyType.CUSTOMER.name,
                    lastAppLoginAt = System.currentTimeMillis(),
                    cloudId = invite.partyCloudId,
                    customerUid = uid
                )
                prefs.setCustomerLoggedIn(1L, invite.customerName, invite.phone10)
                return LoginResult.CustomerSuccess(customerParty)
            }
            // If cloud explicitly rejected due to PIN or unregistered number, check local fallback only when offline
            val errMsg = cloudRes.exceptionOrNull()?.message.orEmpty()
            if (errMsg.contains("Wrong password", ignoreCase = true) ||
                errMsg.contains("another Google account", ignoreCase = true)
            ) {
                return LoginResult.InvalidCredentialsWithMessage(errMsg)
            }
        }

        // Offline / local fallback
        val customer = dao.getAllPartiesOnce().firstOrNull { p ->
            p.partyType == PartyType.CUSTOMER.name &&
                CustomerShareAndNotifyHelper.normalizeIndianPhone(p.phone) == digits
        } ?: return LoginResult.InvalidCredentials

        val expectedPassword = digits.take(4)
        if (password.trim() != expectedPassword) {
            return LoginResult.InvalidCredentials
        }
        val updated = customer.copy(lastAppLoginAt = System.currentTimeMillis())
        dao.updateParty(updated)
        prefs.setCustomerLoggedIn(updated.id, updated.name, digits)
        return LoginResult.CustomerSuccess(updated)
    }

    suspend fun removeDeviceSession(deviceId: String) {
        val current = prefs.settingsFlow.first()
        dao.deleteDeviceSession(deviceId)
        if (isOwnerCloudReady()) {
            cloud.deleteDeviceSession(deviceId)
        }
        if (deviceId == current.currentDeviceId) {
            prefs.setSessionLoggedIn(false, current.currentMemberName, current.currentDeviceId)
        }
    }

    suspend fun addSimulatedRemoteDevice(memberName: String, role: String): Boolean {
        val sessions = dao.getDeviceSessionsOnce()
        if (sessions.size >= MAX_ACTIVE_DEVICES) return false
        val remoteId = "DEV-${(1000..9999).random()}"
        val now = System.currentTimeMillis()
        val session = DeviceSessionEntity(
            deviceId = remoteId,
            memberName = memberName,
            role = role,
            loggedInAt = now,
            lastSyncAt = now,
            isCurrentDevice = false,
            email = cloud.currentEmail().orEmpty()
        )
        dao.upsertDeviceSession(session)
        if (isOwnerCloudReady()) {
            cloud.upsertDeviceSession(session)
        }
        return true
    }

    suspend fun logoutCurrentDevice() {
        val current = prefs.settingsFlow.first()
        if (current.loginRole == LoginRole.OWNER.name && current.currentDeviceId.isNotBlank()) {
            if (isOwnerCloudReady()) {
                runCatching { cloud.deleteDeviceSession(current.currentDeviceId) }
            }
            dao.deleteDeviceSession(current.currentDeviceId)
        }
        syncEngine.stopSync()
        prefs.setSessionLoggedIn(false, "Arjun Singh", current.currentDeviceId)
    }

    suspend fun recordSyncTick() {
        val now = System.currentTimeMillis()
        dao.updateCurrentDeviceSync(now)
        prefs.updateSyncTime(now)
    }

    // Parties & Transactions
    suspend fun addOrUpdateParty(party: PartyEntity): Long {
        val existing = if (party.id > 0L) dao.getPartyById(party.id) else null
        val prepared = party.copy(
            cloudId = existing?.cloudId?.ifBlank { newCloudId("p") } ?: party.cloudId.ifBlank { newCloudId("p") },
            customerUid = existing?.customerUid?.ifBlank { party.customerUid } ?: party.customerUid,
            lastAppLoginAt = maxOf(existing?.lastAppLoginAt ?: 0L, party.lastAppLoginAt),
            createdAt = existing?.createdAt ?: party.createdAt
        )
        val localId = dao.insertParty(prepared)
        if (isOwnerCloudReady()) {
            val saved = prepared.copy(id = localId)
            val net = computePartyNetBalance(localId)
            cloud.upsertParty(saved, net)
        }
        return localId
    }

    suspend fun deleteParty(party: PartyEntity) {
        dao.deleteParty(party)
        if (isOwnerCloudReady()) {
            cloud.deleteParty(party.cloudId, party.phone)
        }
    }

    suspend fun addTransaction(tx: LedgerTransactionEntity) {
        val prepared = tx.copy(cloudId = tx.cloudId.ifBlank { newCloudId("tx") })
        val id = dao.insertTransaction(prepared)
        if (isOwnerCloudReady()) {
            val party = dao.getPartyById(prepared.partyId)
            cloud.upsertTransaction(prepared.copy(id = id), party)
            if (party != null && party.partyType == PartyType.CUSTOMER.name) {
                val phone10 = CustomerShareAndNotifyHelper.normalizeIndianPhone(party.phone)
                if (phone10.length == 10) {
                    cloud.upsertCustomerInvite(phone10, party.cloudId, party.name, party.customerUid, computePartyNetBalance(party.id))
                }
            }
        }
    }

    suspend fun deleteTransaction(id: Long) {
        val existing = dao.getTransactionById(id)
        dao.deleteTransactionById(id)
        if (isOwnerCloudReady() && existing != null) {
            cloud.deleteTransaction(existing.cloudId)
            val party = dao.getPartyById(existing.partyId)
            if (party != null && party.partyType == PartyType.CUSTOMER.name) {
                val phone10 = CustomerShareAndNotifyHelper.normalizeIndianPhone(party.phone)
                if (phone10.length == 10) {
                    cloud.upsertCustomerInvite(phone10, party.cloudId, party.name, party.customerUid, computePartyNetBalance(party.id))
                }
            }
        }
    }

    private suspend fun computePartyNetBalance(partyId: Long): Double {
        val txs = dao.getAllTransactionsOnce().filter { it.partyId == partyId }
        val udhar = txs.filter { it.type == TransactionType.UDHAR.name }.sumOf { it.amount }
        val jama = txs.filter { it.type == TransactionType.JAMA.name }.sumOf { it.amount }
        return udhar - jama
    }

    // Products
    suspend fun saveProduct(product: ProductEntity): Long {
        val existing = if (product.id > 0L) dao.getProductById(product.id) else null
        val prepared = product.copy(
            cloudId = existing?.cloudId?.ifBlank { newCloudId("pr") } ?: product.cloudId.ifBlank { newCloudId("pr") },
            updatedAt = System.currentTimeMillis()
        )
        val localId = dao.insertProduct(prepared)
        if (isOwnerCloudReady()) {
            cloud.upsertProductAndCatalog(prepared.copy(id = localId))
        }
        return localId
    }

    suspend fun deleteProduct(product: ProductEntity) {
        dao.deleteProduct(product)
        if (isOwnerCloudReady()) {
            cloud.deleteProductAndCatalog(product.cloudId)
        }
    }

    suspend fun adjustStock(productId: Long, delta: Double) {
        dao.adjustStock(productId, delta, System.currentTimeMillis())
        if (isOwnerCloudReady()) {
            dao.getProductById(productId)?.let { updated ->
                cloud.upsertProductAndCatalog(updated)
            }
        }
    }

    // Billing
    suspend fun createBill(
        bill: BillEntity,
        items: List<BillLineItem>,
        addToCustomerUdhar: Boolean
    ): Long {
        val preparedBill = bill.copy(cloudId = bill.cloudId.ifBlank { newCloudId("b") })
        val (billId, createdTx) = dao.createBillAtomically(preparedBill, items, addToCustomerUdhar)
        if (isOwnerCloudReady()) {
            val cust = preparedBill.customerId?.let { dao.getPartyById(it) }
            cloud.upsertBill(preparedBill.copy(id = billId), cust)
            items.forEach { line ->
                line.productId?.let { pid ->
                    dao.getProductById(pid)?.let { updatedProd ->
                        cloud.upsertProductAndCatalog(updatedProd)
                    }
                }
            }
            if (createdTx != null) {
                cloud.upsertTransaction(createdTx, cust)
                if (cust != null && cust.partyType == PartyType.CUSTOMER.name) {
                    val phone10 = CustomerShareAndNotifyHelper.normalizeIndianPhone(cust.phone)
                    if (phone10.length == 10) {
                        cloud.upsertCustomerInvite(phone10, cust.cloudId, cust.name, cust.customerUid, computePartyNetBalance(cust.id))
                    }
                }
            }
        }
        return billId
    }

    // Sticky Notes & Customer Orders
    suspend fun saveStickyNote(note: StickyNoteEntity): Long {
        val prepared = note.copy(
            cloudId = note.cloudId.ifBlank { newCloudId("n") },
            updatedAt = System.currentTimeMillis()
        )
        val id = dao.insertStickyNote(prepared)
        if (isOwnerCloudReady()) {
            val party = prepared.customerId?.let { dao.getPartyById(it) }
            cloud.upsertStickyNote(prepared.copy(id = id), party?.customerUid.orEmpty(), party?.cloudId.orEmpty())
        }
        return id
    }

    suspend fun placeCustomerOrderCloudAware(
        customer: PartyEntity,
        note: StickyNoteEntity
    ): Long {
        val prepared = note.copy(
            cloudId = note.cloudId.ifBlank { newCloudId("ord") },
            updatedAt = System.currentTimeMillis()
        )
        val uid = cloud.currentUid()
        return if (uid != null && syncEngine.customerSnapshot.value != null) {
            cloud.placeCustomerOrder(prepared, customer.cloudId)
            prepared.updatedAt
        } else {
            val id = dao.insertStickyNote(prepared)
            if (isOwnerCloudReady()) {
                cloud.upsertStickyNote(prepared.copy(id = id), customer.customerUid, customer.cloudId)
            }
            id
        }
    }

    suspend fun submitCustomerPaymentCloudAware(
        customer: PartyEntity,
        amount: Double,
        referenceOrNote: String,
        isOnline: Boolean = true
    ): Result<Unit> {
        val cleanRef = referenceOrNote.trim()
        val marker = if (isOnline) "CUSTOMER_UPI_PENDING" else "CUSTOMER_CASH_PENDING"
        val noteText = if (isOnline) {
            buildString {
                append("UPI Online Payment (Customer App)")
                if (cleanRef.isNotBlank()) append(" • Ref: $cleanRef")
                append(" • Verify in UPI")
            }
        } else {
            buildString {
                append("Cash Offline Payment (Customer App)")
                if (cleanRef.isNotBlank()) append(" • $cleanRef")
                append(" • Verify Cash")
            }
        }
        val tx = LedgerTransactionEntity(
            partyId = customer.id,
            type = TransactionType.JAMA.name,
            amount = amount,
            note = noteText,
            attachmentNote = marker,
            timestamp = System.currentTimeMillis(),
            cloudId = newCloudId(if (isOnline) "pay" else "cash")
        )
        val uid = cloud.currentUid()
        return if (uid != null && syncEngine.customerSnapshot.value != null) {
            cloud.submitCustomerPayment(
                tx = tx,
                partyCloudId = customer.cloudId,
                customerName = customer.name,
                customerPhone = customer.phone,
                upiRef = cleanRef,
                isOnline = isOnline
            )
        } else {
            dao.insertTransaction(tx)
            val noteTitle = if (isOnline) "Payment Received (Verify UPI)" else "Offline Cash Payment (Verify)"
            val noteBody = if (isOnline) {
                "Customer paid ₹${String.format("%.2f", amount)} online via UPI.\n${if (cleanRef.isNotBlank()) "UPI Ref: $cleanRef" else "Check UPI App"}"
            } else {
                "Customer marked ₹${String.format("%.2f", amount)} paid offline (Cash).\n${if (cleanRef.isNotBlank()) "Note: $cleanRef" else "Confirm cash received at counter"}"
            }
            val alertNote = StickyNoteEntity(
                title = noteTitle,
                customerId = customer.id,
                customerName = customer.name,
                customerPhone = customer.phone,
                itemsText = noteBody,
                expectedTime = if (isOnline) "Online UPI" else "Offline Cash",
                priorityColor = if (isOnline) StickyColor.MINT.name else StickyColor.AMBER.name,
                status = StickyStatus.PENDING.name,
                pinned = true,
                updatedBy = "Customer (${customer.name})",
                cloudId = "pay_${tx.cloudId}"
            )
            dao.insertStickyNote(alertNote)
            if (isOwnerCloudReady()) {
                cloud.upsertTransaction(tx, customer)
                cloud.upsertStickyNote(alertNote, customer.customerUid, customer.cloudId)
            }
            Result.success(Unit)
        }
    }

    suspend fun deleteStickyNote(note: StickyNoteEntity) {
        dao.deleteStickyNote(note)
        if (isOwnerCloudReady()) {
            cloud.deleteStickyNote(note.cloudId)
        }
    }

    // JSON Backup & Restore
    suspend fun exportBackupJson(): String {
        val parties = dao.getAllPartiesOnce()
        val transactions = dao.getAllTransactionsOnce()
        val products = dao.getAllProductsOnce()
        val bills = dao.getAllBillsOnce()
        val notes = dao.getAllStickyNotesOnce()

        val root = JSONObject()
        root.put("app", "Radha Swami General and Kirana Store")
        root.put("owner", "Arjun Singh")
        root.put("phone", STORE_LOGIN_ID)
        val settingsSnapshot = prefs.settingsFlow.first()
        root.put("backupEmail", settingsSnapshot.backupEmail)
        root.put("backupWhatsappNumber", settingsSnapshot.backupWhatsappNumber)
        root.put("exportedAt", System.currentTimeMillis())

        root.put("parties", JSONArray().apply {
            parties.forEach { p ->
                put(JSONObject().apply {
                    put("id", p.id); put("cloudId", p.cloudId); put("customerUid", p.customerUid)
                    put("name", p.name); put("phone", p.phone)
                    put("address", p.address); put("partyType", p.partyType)
                    put("createdAt", p.createdAt); put("lastAppLoginAt", p.lastAppLoginAt)
                })
            }
        })

        root.put("transactions", JSONArray().apply {
            transactions.forEach { t ->
                put(JSONObject().apply {
                    put("id", t.id); put("cloudId", t.cloudId); put("partyId", t.partyId); put("type", t.type)
                    put("amount", t.amount); put("note", t.note); put("billNumber", t.billNumber)
                    put("attachmentNote", t.attachmentNote); put("timestamp", t.timestamp)
                })
            }
        })

        root.put("products", JSONArray().apply {
            products.forEach { pr ->
                put(JSONObject().apply {
                    put("id", pr.id); put("cloudId", pr.cloudId); put("name", pr.name); put("category", pr.category)
                    put("unit", pr.unit); put("purchasePrice", pr.purchasePrice)
                    put("sellingPrice", pr.sellingPrice); put("stockQty", pr.stockQty)
                    put("lowStockThreshold", pr.lowStockThreshold); put("barcode", pr.barcode)
                    put("updatedAt", pr.updatedAt)
                })
            }
        })

        root.put("bills", JSONArray().apply {
            bills.forEach { b ->
                put(JSONObject().apply {
                    put("id", b.id); put("cloudId", b.cloudId); put("billNumber", b.billNumber); put("billType", b.billType)
                    put("customerId", b.customerId ?: -1L); put("customerName", b.customerName)
                    put("customerPhone", b.customerPhone); put("itemsJson", b.itemsJson)
                    put("subtotal", b.subtotal); put("discountAmount", b.discountAmount)
                    put("gstAmount", b.gstAmount); put("grandTotal", b.grandTotal)
                    put("paymentMode", b.paymentMode); put("timestamp", b.timestamp)
                })
            }
        })

        root.put("stickyNotes", JSONArray().apply {
            notes.forEach { n ->
                put(JSONObject().apply {
                    put("id", n.id); put("cloudId", n.cloudId); put("title", n.title)
                    put("customerId", n.customerId ?: -1L)
                    put("customerName", n.customerName); put("customerPhone", n.customerPhone)
                    put("itemsText", n.itemsText); put("expectedTime", n.expectedTime)
                    put("priorityColor", n.priorityColor); put("status", n.status)
                    put("pinned", n.pinned); put("updatedBy", n.updatedBy); put("updatedAt", n.updatedAt)
                })
            }
        })

        return root.toString(2)
    }

    suspend fun importBackupJson(jsonString: String): Result<Int> {
        return try {
            val root = JSONObject(jsonString)
            val partiesArr = root.optJSONArray("parties") ?: JSONArray()
            val txArr = root.optJSONArray("transactions") ?: JSONArray()
            val prodArr = root.optJSONArray("products") ?: JSONArray()
            val billArr = root.optJSONArray("bills") ?: JSONArray()
            val noteArr = root.optJSONArray("stickyNotes") ?: JSONArray()

            val parties = (0 until partiesArr.length()).map { i ->
                val o = partiesArr.getJSONObject(i)
                PartyEntity(
                    id = o.getLong("id"),
                    name = o.getString("name"),
                    phone = o.optString("phone", ""),
                    address = o.optString("address", ""),
                    partyType = o.optString("partyType", PartyType.CUSTOMER.name),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                    lastAppLoginAt = o.optLong("lastAppLoginAt", 0L),
                    cloudId = o.optString("cloudId", "").ifBlank { newCloudId("p") },
                    customerUid = o.optString("customerUid", "")
                )
            }
            val transactions = (0 until txArr.length()).map { i ->
                val o = txArr.getJSONObject(i)
                LedgerTransactionEntity(
                    id = o.getLong("id"),
                    partyId = o.getLong("partyId"),
                    type = o.getString("type"),
                    amount = o.getDouble("amount"),
                    note = o.optString("note", ""),
                    billNumber = o.optString("billNumber", ""),
                    attachmentNote = o.optString("attachmentNote", ""),
                    timestamp = o.optLong("timestamp", System.currentTimeMillis()),
                    cloudId = o.optString("cloudId", "").ifBlank { newCloudId("tx") }
                )
            }
            val products = (0 until prodArr.length()).map { i ->
                val o = prodArr.getJSONObject(i)
                ProductEntity(
                    id = o.getLong("id"),
                    name = o.getString("name"),
                    category = o.optString("category", "General"),
                    unit = o.optString("unit", "pcs"),
                    purchasePrice = o.optDouble("purchasePrice", 0.0),
                    sellingPrice = o.optDouble("sellingPrice", 0.0),
                    stockQty = o.optDouble("stockQty", 0.0),
                    lowStockThreshold = o.optDouble("lowStockThreshold", 5.0),
                    barcode = o.optString("barcode", ""),
                    updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
                    cloudId = o.optString("cloudId", "").ifBlank { newCloudId("pr") }
                )
            }
            val bills = (0 until billArr.length()).map { i ->
                val o = billArr.getJSONObject(i)
                val cid = o.optLong("customerId", -1L)
                BillEntity(
                    id = o.getLong("id"),
                    billNumber = o.getString("billNumber"),
                    billType = o.optString("billType", BillType.KACHA.name),
                    customerId = if (cid > 0L) cid else null,
                    customerName = o.optString("customerName", "Walk-in Customer"),
                    customerPhone = o.optString("customerPhone", ""),
                    itemsJson = o.getString("itemsJson"),
                    subtotal = o.optDouble("subtotal", 0.0),
                    discountAmount = o.optDouble("discountAmount", 0.0),
                    gstAmount = o.optDouble("gstAmount", 0.0),
                    grandTotal = o.optDouble("grandTotal", 0.0),
                    paymentMode = o.optString("paymentMode", PaymentMode.CASH_PAID.name),
                    timestamp = o.optLong("timestamp", System.currentTimeMillis()),
                    cloudId = o.optString("cloudId", "").ifBlank { newCloudId("b") }
                )
            }
            val notes = (0 until noteArr.length()).map { i ->
                val o = noteArr.getJSONObject(i)
                val custId = o.optLong("customerId", -1L)
                StickyNoteEntity(
                    id = o.getLong("id"),
                    title = o.getString("title"),
                    customerId = if (custId > 0L) custId else null,
                    customerName = o.optString("customerName", ""),
                    customerPhone = o.optString("customerPhone", ""),
                    itemsText = o.getString("itemsText"),
                    expectedTime = o.optString("expectedTime", ""),
                    priorityColor = o.optString("priorityColor", StickyColor.AMBER.name),
                    status = o.optString("status", StickyStatus.PENDING.name),
                    pinned = o.optBoolean("pinned", false),
                    updatedBy = o.optString("updatedBy", "Owner (Arjun Singh)"),
                    updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
                    cloudId = o.optString("cloudId", "").ifBlank { newCloudId("n") }
                )
            }

            dao.restoreFromBackup(parties, transactions, products, bills, notes)
            if (isOwnerCloudReady()) {
                syncEngine.pushAllLocalToCloud()
            }
            val totalRecords = parties.size + transactions.size + products.size + bills.size + notes.size
            Result.success(totalRecords)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

sealed interface LoginResult {
    data object Success : LoginResult
    data class CustomerSuccess(val customer: PartyEntity) : LoginResult
    data object InvalidCredentials : LoginResult
    data class InvalidCredentialsWithMessage(val message: String) : LoginResult
    data class DeviceLimitReached(val activeSessions: List<DeviceSessionEntity>) : LoginResult
}
