package com.example.data.repository

import com.example.data.local.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject

class KiranaRepository(
    private val dao: KiranaDao,
    private val prefs: StorePreferences
) {
    companion object {
        const val STORE_LOGIN_ID = "6397717298"
        const val STORE_PASSWORD = "@1234"
        const val DEFAULT_OWNER_EMAIL = "eng.akashpal@gmail.com"
        const val DEFAULT_BACKUP_WHATSAPP = "9927652086"
        const val MAX_ACTIVE_DEVICES = 3
    }

    val settingsFlow: Flow<AppSettings> = prefs.settingsFlow
    val partiesFlow: Flow<List<PartyEntity>> = dao.observeAllParties()
    val transactionsFlow: Flow<List<LedgerTransactionEntity>> = dao.observeAllTransactions()
    val productsFlow: Flow<List<ProductEntity>> = dao.observeAllProducts()
    val billsFlow: Flow<List<BillEntity>> = dao.observeAllBills()
    val stickyNotesFlow: Flow<List<StickyNoteEntity>> = dao.observeAllStickyNotes()
    val deviceSessionsFlow: Flow<List<DeviceSessionEntity>> = dao.observeDeviceSessions()

    suspend fun ensureSeeded() {
        val current = prefs.settingsFlow.first()
        if (!current.isSeeded) {
            if (dao.getAllPartiesOnce().isEmpty() && dao.getAllProductsOnce().isEmpty()) {
                SeedData.populateInitialData(dao)
            }
            prefs.markSeeded()
        }
    }

    suspend fun setDarkMode(enabled: Boolean) = prefs.setDarkMode(enabled)
    suspend fun setHindi(enabled: Boolean) = prefs.setHindi(enabled)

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
        dao.upsertDeviceSession(
            DeviceSessionEntity(
                deviceId = deviceId,
                memberName = memberName.ifBlank { "Arjun Singh" },
                role = role.ifBlank { "Owner" },
                loggedInAt = existing?.loggedInAt ?: now,
                lastSyncAt = now,
                isCurrentDevice = true
            )
        )
        prefs.setSessionLoggedIn(true, memberName.ifBlank { "Arjun Singh" }, deviceId)
        return LoginResult.Success
    }

    suspend fun attemptCustomerLogin(mobile: String, password: String): LoginResult {
        val digits = mobile.filter { it.isDigit() }.takeLast(10)
        if (digits.length < 4) return LoginResult.InvalidCredentials
        val customer = dao.getAllPartiesOnce().firstOrNull { p ->
            p.partyType == PartyType.CUSTOMER.name &&
                p.phone.filter { it.isDigit() }.takeLast(10) == digits
        } ?: return LoginResult.InvalidCredentials

        val expectedPassword = digits.take(4)
        if (password.trim() != expectedPassword) {
            return LoginResult.InvalidCredentials
        }
        val updated = customer.copy(lastAppLoginAt = System.currentTimeMillis())
        dao.updateParty(updated)
        prefs.setCustomerLoggedIn(updated.id, updated.name)
        return LoginResult.CustomerSuccess(updated)
    }

    suspend fun removeDeviceSession(deviceId: String) {
        val current = prefs.settingsFlow.first()
        dao.deleteDeviceSession(deviceId)
        if (deviceId == current.currentDeviceId) {
            prefs.setSessionLoggedIn(false, current.currentMemberName, current.currentDeviceId)
        }
    }

    suspend fun addSimulatedRemoteDevice(memberName: String, role: String): Boolean {
        val sessions = dao.getDeviceSessionsOnce()
        if (sessions.size >= MAX_ACTIVE_DEVICES) return false
        val remoteId = "DEV-${(1000..9999).random()}"
        val now = System.currentTimeMillis()
        dao.upsertDeviceSession(
            DeviceSessionEntity(
                deviceId = remoteId,
                memberName = memberName,
                role = role,
                loggedInAt = now,
                lastSyncAt = now,
                isCurrentDevice = false
            )
        )
        return true
    }

    suspend fun logoutCurrentDevice() {
        val current = prefs.settingsFlow.first()
        if (current.loginRole == LoginRole.OWNER.name && current.currentDeviceId.isNotBlank()) {
            dao.deleteDeviceSession(current.currentDeviceId)
        }
        prefs.setSessionLoggedIn(false, "Arjun Singh", current.currentDeviceId)
    }

    suspend fun recordSyncTick() {
        val now = System.currentTimeMillis()
        dao.updateCurrentDeviceSync(now)
        prefs.updateSyncTime(now)
    }

    // Parties & Transactions
    suspend fun addOrUpdateParty(party: PartyEntity): Long {
        return dao.insertParty(party)
    }

    suspend fun deleteParty(party: PartyEntity) {
        dao.deleteParty(party)
    }

    suspend fun addTransaction(tx: LedgerTransactionEntity) {
        dao.insertTransaction(tx)
    }

    suspend fun deleteTransaction(id: Long) {
        dao.deleteTransactionById(id)
    }

    // Products
    suspend fun saveProduct(product: ProductEntity): Long {
        return dao.insertProduct(product.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteProduct(product: ProductEntity) {
        dao.deleteProduct(product)
    }

    suspend fun adjustStock(productId: Long, delta: Double) {
        dao.adjustStock(productId, delta, System.currentTimeMillis())
    }

    // Billing
    suspend fun createBill(
        bill: BillEntity,
        items: List<BillLineItem>,
        addToCustomerUdhar: Boolean
    ): Long {
        return dao.createBillAtomically(bill, items, addToCustomerUdhar)
    }

    // Sticky Notes & Customer Orders
    suspend fun saveStickyNote(note: StickyNoteEntity): Long {
        return dao.insertStickyNote(note.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteStickyNote(note: StickyNoteEntity) {
        dao.deleteStickyNote(note)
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
                    put("id", p.id); put("name", p.name); put("phone", p.phone)
                    put("address", p.address); put("partyType", p.partyType)
                    put("createdAt", p.createdAt); put("lastAppLoginAt", p.lastAppLoginAt)
                })
            }
        })

        root.put("transactions", JSONArray().apply {
            transactions.forEach { t ->
                put(JSONObject().apply {
                    put("id", t.id); put("partyId", t.partyId); put("type", t.type)
                    put("amount", t.amount); put("note", t.note); put("billNumber", t.billNumber)
                    put("attachmentNote", t.attachmentNote); put("timestamp", t.timestamp)
                })
            }
        })

        root.put("products", JSONArray().apply {
            products.forEach { pr ->
                put(JSONObject().apply {
                    put("id", pr.id); put("name", pr.name); put("category", pr.category)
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
                    put("id", b.id); put("billNumber", b.billNumber); put("billType", b.billType)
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
                    put("id", n.id); put("title", n.title)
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
                    lastAppLoginAt = o.optLong("lastAppLoginAt", 0L)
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
                    timestamp = o.optLong("timestamp", System.currentTimeMillis())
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
                    updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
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
                    timestamp = o.optLong("timestamp", System.currentTimeMillis())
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
                    updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
                )
            }

            dao.restoreFromBackup(parties, transactions, products, bills, notes)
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
    data class DeviceLimitReached(val activeSessions: List<DeviceSessionEntity>) : LoginResult
}
