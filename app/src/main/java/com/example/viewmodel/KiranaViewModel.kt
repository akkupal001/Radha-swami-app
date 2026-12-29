package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.*
import com.example.data.remote.CloudCustomerSnapshot
import com.example.data.remote.CloudStoreDoc
import com.example.data.remote.CloudSyncStatus
import com.example.data.repository.KiranaRepository
import com.example.data.repository.LoginResult
import com.example.ui.theme.AppThemeStyle
import com.example.util.CustomerShareAndNotifyHelper
import com.example.util.DailyBackupHelper
import com.example.util.VoiceAssistantParser
import com.example.util.formatQty
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

data class PartyWithBalance(
    val party: PartyEntity,
    val totalUdhar: Double,
    val totalJama: Double,
    val netBalance: Double,
    val lastTxTimestamp: Long,
    val lastNote: String
)

data class CartLine(
    val productId: Long?,
    val name: String,
    val unit: String,
    val unitPrice: Double,
    val quantity: Double,
    val maxStock: Double?
) {
    val lineTotal: Double get() = unitPrice * quantity
}

data class DailyEmailPayload(
    val recipientEmail: String,
    val backupWhatsapp: String,
    val subject: String,
    val body: String,
    val whatsappSummary: String,
    val jsonBackup: String,
    val emailWebhookUrl: String,
    val whatsappWebhookUrl: String
)

data class CustomerPortalState(
    val customer: PartyWithBalance,
    val transactions: List<LedgerTransactionEntity>,
    val bills: List<BillEntity>,
    val orders: List<StickyNoteEntity>,
    val orderCatalog: List<CustomerOrderProduct>
)

data class CustomerOrderProduct(
    val id: Long,
    val name: String,
    val category: String,
    val unit: String,
    val inStock: Boolean
)

data class KiranaUiState(
    val isLoading: Boolean = true,
    val settings: AppSettings = AppSettings(),
    val parties: List<PartyWithBalance> = emptyList(),
    val allTransactions: List<LedgerTransactionEntity> = emptyList(),
    val products: List<ProductEntity> = emptyList(),
    val bills: List<BillEntity> = emptyList(),
    val stickyNotes: List<StickyNoteEntity> = emptyList(),
    val deviceSessions: List<DeviceSessionEntity> = emptyList(),
    val totalUdhar: Double = 0.0,
    val totalJama: Double = 0.0,
    val todayJama: Double = 0.0,
    val todayUdhar: Double = 0.0,
    val todaySales: Double = 0.0,
    val monthSales: Double = 0.0,
    val stockValuation: Double = 0.0,
    val lowStockCount: Int = 0,
    val pendingStickyCount: Int = 0,
    val cart: List<CartLine> = emptyList(),
    val prefilledBillCustomer: PartyEntity? = null,
    val newlyAddedCustomer: PartyEntity? = null,
    val customerPortal: CustomerPortalState? = null,
    val ownerOrderAlertBanner: String? = null,
    val lastGeneratedBill: BillEntity? = null,
    val loginError: String? = null,
    val limitReachedSessions: List<DeviceSessionEntity> = emptyList(),
    val pendingDailyEmailCatchUp: Boolean = false,
    val snackbarMessage: String? = null,
    val cloudStatus: CloudSyncStatus = CloudSyncStatus.SIGNED_OUT,
    val cloudMessage: String = "",
    val cloudStaffEmails: List<String> = emptyList(),
    val cloudOwnerEmail: String = "",
    val isCloudOwner: Boolean = false,
    val cloudMemberCount: Int = 0
)

class KiranaViewModel(
    private val repository: KiranaRepository
) : ViewModel() {

    private val _cart = MutableStateFlow<List<CartLine>>(emptyList())
    private val _prefilledBillCustomer = MutableStateFlow<PartyEntity?>(null)
    private val _newlyAddedCustomer = MutableStateFlow<PartyEntity?>(null)
    private val _ownerOrderAlertBanner = MutableStateFlow<String?>(null)
    private val _lastGeneratedBill = MutableStateFlow<BillEntity?>(null)
    private val _loginError = MutableStateFlow<String?>(null)
    private val _limitReachedSessions = MutableStateFlow<List<DeviceSessionEntity>>(emptyList())
    private val _pendingDailyCatchUp = MutableStateFlow(false)
    private val _snackbar = MutableStateFlow<String?>(null)

    private val baseDataFlow = combine(
        repository.settingsFlow,
        repository.partiesFlow,
        repository.transactionsFlow,
        repository.productsFlow,
        repository.billsFlow
    ) { settings, parties, transactions, products, bills ->
        BaseSnapshot(settings, parties, transactions, products, bills)
    }

    private val extraDataFlow = combine(
        repository.stickyNotesFlow,
        repository.deviceSessionsFlow,
        _cart,
        _lastGeneratedBill,
        _loginError
    ) { notes, sessions, cart, lastBill, loginErr ->
        ExtraSnapshot(notes, sessions, cart, lastBill, loginErr)
    }

    private val miscFlow = combine(
        _limitReachedSessions,
        _prefilledBillCustomer,
        _pendingDailyCatchUp,
        _snackbar,
        _newlyAddedCustomer
    ) { limitSessions, billCust, catchUp, snack, addedCust ->
        MiscSnapshot(limitSessions, billCust, catchUp, snack, addedCust)
    }

    private val cloudMetaFlow = combine(
        repository.cloudStatusFlow,
        repository.cloudMessageFlow,
        repository.cloudStoreDocFlow,
        repository.isCloudOwnerFlow,
        repository.cloudCustomerSnapshotFlow
    ) { status, msg, storeDoc, isOwner, custSnap ->
        CloudSnapshot(status, msg, storeDoc, isOwner, custSnap)
    }

    val uiState: StateFlow<KiranaUiState> = combine(
        baseDataFlow,
        extraDataFlow,
        miscFlow,
        combine(_ownerOrderAlertBanner, repository.liveAlertFlow) { local, remote -> remote ?: local },
        cloudMetaFlow
    ) { base, extra, misc, ownerAlert, cloud ->
        val txByParty = base.transactions.groupBy { it.partyId }
        val partiesWithBal = base.parties.map { p ->
            val txs = txByParty[p.id].orEmpty()
            val udhar = txs.filter { it.type == TransactionType.UDHAR.name }.sumOf { it.amount }
            val jama = txs.filter { it.type == TransactionType.JAMA.name }.sumOf { it.amount }
            val latest = txs.maxByOrNull { it.timestamp }
            PartyWithBalance(
                party = p,
                totalUdhar = udhar,
                totalJama = jama,
                netBalance = udhar - jama,
                lastTxTimestamp = latest?.timestamp ?: p.createdAt,
                lastNote = latest?.note?.ifBlank { "Account opened" } ?: "Account opened"
            )
        }

        val isCustomerMode = base.settings.isLoggedIn && base.settings.loginRole == LoginRole.CUSTOMER.name
        val customerPortalState = if (isCustomerMode) {
            val remoteCust = cloud.customerSnapshot
            if (remoteCust != null && remoteCust.party != null) {
                val udhar = remoteCust.transactions.filter { it.type == TransactionType.UDHAR.name }.sumOf { it.amount }
                val jama = remoteCust.transactions.filter { it.type == TransactionType.JAMA.name }.sumOf { it.amount }
                val latest = remoteCust.transactions.maxByOrNull { it.timestamp }
                val custBal = PartyWithBalance(
                    party = remoteCust.party,
                    totalUdhar = udhar,
                    totalJama = jama,
                    netBalance = udhar - jama,
                    lastTxTimestamp = latest?.timestamp ?: remoteCust.party.createdAt,
                    lastNote = latest?.note?.ifBlank { "Live Cloud Account" } ?: "Live Cloud Account"
                )
                CustomerPortalState(
                    customer = custBal,
                    transactions = remoteCust.transactions,
                    bills = remoteCust.bills,
                    orders = remoteCust.orders,
                    orderCatalog = remoteCust.catalog
                )
            } else {
                val custBal = partiesWithBal.firstOrNull { it.party.id == base.settings.loggedInCustomerId }
                if (custBal != null) {
                    val custPhone10 = CustomerShareAndNotifyHelper.normalizeIndianPhone(custBal.party.phone)
                    val custTxs = base.transactions.filter { it.partyId == custBal.party.id }
                    val custBills = base.bills.filter { b ->
                        b.customerId == custBal.party.id ||
                            (custPhone10.isNotBlank() &&
                                CustomerShareAndNotifyHelper.normalizeIndianPhone(b.customerPhone) == custPhone10)
                    }
                    val custOrders = extra.notes.filter { n ->
                        n.customerId == custBal.party.id ||
                            (custPhone10.isNotBlank() &&
                                CustomerShareAndNotifyHelper.normalizeIndianPhone(n.customerPhone) == custPhone10)
                    }
                    val safeCatalog = base.products.map { pr ->
                        CustomerOrderProduct(
                            id = pr.id,
                            name = pr.name,
                            category = pr.category,
                            unit = pr.unit,
                            inStock = pr.stockQty > 0.0
                        )
                    }
                    CustomerPortalState(
                        customer = custBal,
                        transactions = custTxs,
                        bills = custBills,
                        orders = custOrders,
                        orderCatalog = safeCatalog
                    )
                } else null
            }
        } else null

        if (isCustomerMode) {
            // Strictly isolated state for customer: zero owner khata, sales, or prices exposed
            KiranaUiState(
                isLoading = false,
                settings = base.settings,
                customerPortal = customerPortalState,
                loginError = extra.loginError,
                snackbarMessage = misc.snack,
                cloudStatus = cloud.status,
                cloudMessage = cloud.message
            )
        } else {
            val totalUdharPending = partiesWithBal.sumOf { it.netBalance.coerceAtLeast(0.0) }
            val totalJamaReceived = base.transactions
                .filter { it.type == TransactionType.JAMA.name }
                .sumOf { it.amount }

            val cal = Calendar.getInstance()
            val startOfDay = (cal.clone() as Calendar).apply {
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val startOfMonth = (cal.clone() as Calendar).apply {
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }.timeInMillis

            val todaySales = base.bills.filter { it.timestamp >= startOfDay }.sumOf { it.grandTotal }
            val todayJama = base.transactions
                .filter { it.timestamp >= startOfDay && it.type == TransactionType.JAMA.name }
                .sumOf { it.amount }
            val todayUdhar = base.transactions
                .filter { it.timestamp >= startOfDay && it.type == TransactionType.UDHAR.name }
                .sumOf { it.amount }
            val monthSales = base.bills.filter { it.timestamp >= startOfMonth }.sumOf { it.grandTotal }
            val lowStockCount = base.products.count { it.stockQty <= it.lowStockThreshold }
            val stockValue = base.products.sumOf { it.stockQty * it.purchasePrice }
            val pendingNotes = extra.notes.count { it.status != StickyStatus.SENT.name }

            KiranaUiState(
                isLoading = false,
                settings = base.settings,
                parties = partiesWithBal,
                allTransactions = base.transactions,
                products = base.products,
                bills = base.bills,
                stickyNotes = extra.notes,
                deviceSessions = extra.sessions,
                totalUdhar = totalUdharPending,
                totalJama = totalJamaReceived,
                todayJama = todayJama,
                todayUdhar = todayUdhar,
                todaySales = todaySales,
                monthSales = monthSales,
                stockValuation = stockValue,
                lowStockCount = lowStockCount,
                pendingStickyCount = pendingNotes,
                cart = extra.cart,
                prefilledBillCustomer = misc.billCustomer,
                newlyAddedCustomer = misc.addedCustomer,
                ownerOrderAlertBanner = ownerAlert,
                lastGeneratedBill = extra.lastBill,
                loginError = extra.loginError,
                limitReachedSessions = misc.limitSessions,
                pendingDailyEmailCatchUp = misc.catchUp,
                snackbarMessage = misc.snack,
                cloudStatus = cloud.status,
                cloudMessage = cloud.message,
                cloudStaffEmails = cloud.storeDoc?.staffEmails.orEmpty(),
                cloudOwnerEmail = cloud.storeDoc?.ownerEmail.orEmpty(),
                isCloudOwner = cloud.isOwner,
                cloudMemberCount = cloud.storeDoc?.memberUids?.size ?: 0
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = KiranaUiState()
    )

    init {
        viewModelScope.launch {
            repository.ensureSeeded()
            val settings = repository.settingsFlow.first()
            if (settings.loginRole == LoginRole.OWNER.name &&
                DailyBackupHelper.shouldTriggerCatchUp(
                    lastEmailDate = settings.lastDailyEmailDate,
                    lastWhatsappDate = settings.lastDailyWhatsappDate,
                    autoEnabled = settings.auto11PmBackupEnabled
                )
            ) {
                val today = DailyBackupHelper.todayDateKey()
                val payload = buildDailyEmailPayloadFromRepository(settings)
                var emailDone = settings.lastDailyEmailDate == today
                var whatsappDone = settings.lastDailyWhatsappDate == today

                if (!emailDone && settings.emailWebhookUrl.isNotBlank()) {
                    val res = DailyBackupHelper.postBackupToWebhook(
                        settings.emailWebhookUrl,
                        payload.recipientEmail,
                        payload.subject,
                        payload.body,
                        payload.jsonBackup
                    )
                    if (res.isSuccess) {
                        repository.markDailyEmailSent(today)
                        emailDone = true
                    }
                }
                if (!whatsappDone && settings.whatsappWebhookUrl.isNotBlank()) {
                    val res = DailyBackupHelper.postWhatsappToWebhook(
                        settings.whatsappWebhookUrl,
                        payload.backupWhatsapp,
                        payload.whatsappSummary,
                        payload.jsonBackup
                    )
                    if (res.isSuccess) {
                        repository.markDailyWhatsappSent(today)
                        whatsappDone = true
                    }
                }
                if (!emailDone || !whatsappDone) {
                    _pendingDailyCatchUp.value = true
                }
            }
        }
        viewModelScope.launch {
            while (isActive) {
                delay(15_000L)
                val s = uiState.value.settings
                if (s.isLoggedIn && s.loginRole == LoginRole.OWNER.name) {
                    repository.recordSyncTick()
                }
            }
        }
    }

    fun clearSnackbar() { _snackbar.value = null }
    fun showSnackbar(msg: String) { _snackbar.value = msg }
    fun dismissLastBill() { _lastGeneratedBill.value = null }
    fun dismissDailyCatchUp() { _pendingDailyCatchUp.value = false }
    fun consumePrefilledCustomer() { _prefilledBillCustomer.value = null }
    fun consumeNewlyAddedCustomer() { _newlyAddedCustomer.value = null }
    fun dismissOwnerOrderAlert() {
        _ownerOrderAlertBanner.value = null
        repository.clearLiveAlert()
    }
    fun clearLoginError() { _loginError.value = null }

    fun toggleDarkMode(enabled: Boolean) {
        viewModelScope.launch { repository.setDarkMode(enabled) }
    }

    fun toggleLanguage(hindi: Boolean) {
        viewModelScope.launch { repository.setHindi(hindi) }
    }

    fun setThemeStyle(style: AppThemeStyle) {
        viewModelScope.launch {
            repository.setThemeStyle(style.name)
            _snackbar.value = "Theme changed to ${style.displayName}"
        }
    }

    fun login(loginId: String, password: String, memberName: String, role: String) {
        viewModelScope.launch {
            _loginError.value = null
            _limitReachedSessions.value = emptyList()
            when (val res = repository.attemptLogin(loginId, password, memberName, role)) {
                is LoginResult.Success -> {
                    repository.startOwnerCloudSync(viewModelScope)
                    _snackbar.value = "Welcome to Radha Swami General and Kirana Store!"
                }
                is LoginResult.CustomerSuccess -> {
                    _snackbar.value = "Welcome ${res.customer.name}!"
                }
                is LoginResult.InvalidCredentials -> {
                    _loginError.value = "Invalid Store ID or Password. Please try again."
                }
                is LoginResult.InvalidCredentialsWithMessage -> {
                    _loginError.value = res.message
                }
                is LoginResult.DeviceLimitReached -> {
                    _limitReachedSessions.value = res.activeSessions
                    _loginError.value = "Maximum ${KiranaRepository.MAX_ACTIVE_DEVICES} devices are already logged in. Remove a device slot below to continue."
                }
            }
        }
    }

    fun customerLogin(mobile: String, password: String) {
        viewModelScope.launch {
            _loginError.value = null
            _limitReachedSessions.value = emptyList()
            when (val res = repository.attemptCustomerLogin(mobile, password, viewModelScope)) {
                is LoginResult.CustomerSuccess -> {
                    _snackbar.value = "Namaste ${res.customer.name}!"
                }
                is LoginResult.InvalidCredentialsWithMessage -> {
                    _loginError.value = res.message
                }
                else -> {
                    _loginError.value = "Customer not found or wrong password. Enter registered Mobile & first 4 digits as password."
                }
            }
        }
    }

    fun onGoogleAccountConnected() {
        viewModelScope.launch {
            val s = uiState.value.settings
            if (s.loginRole != LoginRole.CUSTOMER.name) {
                repository.startOwnerCloudSync(viewModelScope)
                    .onSuccess { membership ->
                        _snackbar.value = membership.message.ifBlank { "Live cloud sync active!" }
                    }
                    .onFailure { err ->
                        _snackbar.value = "Cloud sync error: ${err.localizedMessage ?: "Try again"}"
                    }
            }
        }
    }

    fun updateAuthorizedStaffEmails(rawEmails: List<String>) {
        viewModelScope.launch {
            repository.updateStaffEmails(rawEmails)
                .onSuccess {
                    _snackbar.value = "Authorized staff Gmail list updated! Devices can now share live store data."
                }
                .onFailure { err ->
                    _snackbar.value = "Could not update staff list: ${err.localizedMessage ?: "Owner access required"}"
                }
        }
    }

    fun prepareCloudSignOut() {
        repository.stopCloudSync()
    }

    fun removeDeviceSlot(deviceId: String) {
        viewModelScope.launch {
            repository.removeDeviceSession(deviceId)
            _limitReachedSessions.value = _limitReachedSessions.value.filterNot { it.deviceId == deviceId }
            _snackbar.value = "Device slot released"
        }
    }

    fun registerSecondOrThirdDevice(memberName: String, role: String) {
        viewModelScope.launch {
            val ok = repository.addSimulatedRemoteDevice(memberName, role)
            _snackbar.value = if (ok) "$memberName ($role) joined store sync" else "Maximum ${KiranaRepository.MAX_ACTIVE_DEVICES} devices already active!"
        }
    }

    fun logout() {
        viewModelScope.launch { repository.logoutCurrentDevice() }
    }

    fun triggerManualSync() {
        viewModelScope.launch {
            if (uiState.value.settings.loginRole != LoginRole.CUSTOMER.name &&
                uiState.value.cloudStatus != CloudSyncStatus.SIGNED_OUT
            ) {
                repository.syncCloudNow(viewModelScope)
                _snackbar.value = "Shared cloud database synced live!"
            } else {
                repository.recordSyncTick()
                _snackbar.value = "Store data refreshed"
            }
        }
    }

    // Party & Ledger Actions
    fun saveParty(id: Long = 0, name: String, phone: String, address: String, type: PartyType) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val entity = PartyEntity(
                id = id,
                name = name.trim(),
                phone = phone.trim(),
                address = address.trim(),
                partyType = type.name
            )
            repository.addOrUpdateParty(entity)
            _snackbar.value = "${name.trim()} saved to Khata"
        }
    }

    fun deleteParty(party: PartyEntity) {
        viewModelScope.launch {
            repository.deleteParty(party)
            _snackbar.value = "${party.name} removed"
        }
    }

    fun addTransaction(partyId: Long, type: TransactionType, amount: Double, note: String, attachmentNote: String = "") {
        if (amount <= 0.0) return
        viewModelScope.launch {
            repository.addTransaction(
                LedgerTransactionEntity(
                    partyId = partyId,
                    type = type.name,
                    amount = amount,
                    note = note.trim(),
                    attachmentNote = attachmentNote.trim()
                )
            )
            repository.recordSyncTick()
            _snackbar.value = if (type == TransactionType.UDHAR) "Udhar recorded" else "Jama payment recorded"
        }
    }

    fun deleteTransaction(txId: Long) {
        viewModelScope.launch {
            repository.deleteTransaction(txId)
            _snackbar.value = "Transaction deleted"
        }
    }

    // Customer Order Placement (from Customer Portal)
    fun placeCustomerOrder(
        customer: PartyEntity,
        itemsText: String,
        expectedTime: String,
        onPlaced: (orderId: Long) -> Unit
    ) {
        if (itemsText.isBlank()) return
        viewModelScope.launch {
            val note = StickyNoteEntity(
                title = "Customer App Order",
                customerId = customer.id,
                customerName = customer.name,
                customerPhone = customer.phone,
                itemsText = itemsText.trim(),
                expectedTime = expectedTime.trim().ifBlank { "As soon as possible" },
                priorityColor = StickyColor.SKY.name,
                status = StickyStatus.PENDING.name,
                pinned = true,
                updatedBy = "Customer (${customer.name})"
            )
            val orderId = repository.placeCustomerOrderCloudAware(customer, note)
            _ownerOrderAlertBanner.value = "New order from ${customer.name} (${note.expectedTime})"
            _snackbar.value = "Order placed! Store owner notified live."
            onPlaced(orderId)
        }
    }

    fun submitCustomerPayment(
        customer: PartyEntity,
        amount: Double,
        referenceOrNote: String,
        isOnline: Boolean = true,
        onResult: (Boolean) -> Unit
    ) {
        if (amount <= 0.0) return
        viewModelScope.launch {
            repository.submitCustomerPaymentCloudAware(customer, amount, referenceOrNote, isOnline)
                .onSuccess {
                    val modeLabel = if (isOnline) "UPI" else "Offline Cash"
                    _ownerOrderAlertBanner.value = "$modeLabel Payment ₹${amount.toInt()} from ${customer.name} — verify!"
                    _snackbar.value = "$modeLabel payment recorded & sent live to store owner!"
                    onResult(true)
                }
                .onFailure { err ->
                    _snackbar.value = "Could not record payment: ${err.localizedMessage ?: "Try again"}"
                    onResult(false)
                }
        }
    }

    // Stock Actions
    fun saveProduct(
        id: Long = 0,
        name: String,
        category: String,
        unit: String,
        purchasePrice: Double,
        sellingPrice: Double,
        stockQty: Double,
        lowStockThreshold: Double,
        barcode: String = ""
    ) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.saveProduct(
                ProductEntity(
                    id = id,
                    name = name.trim(),
                    category = category,
                    unit = unit,
                    purchasePrice = purchasePrice,
                    sellingPrice = sellingPrice,
                    stockQty = stockQty,
                    lowStockThreshold = lowStockThreshold,
                    barcode = barcode.trim()
                )
            )
            _snackbar.value = "${name.trim()} updated in stock"
        }
    }

    fun adjustStock(productId: Long, delta: Double) {
        viewModelScope.launch {
            repository.adjustStock(productId, delta)
            repository.recordSyncTick()
            _snackbar.value = "Stock quantity updated"
        }
    }

    fun setOutOfStock(product: ProductEntity) {
        viewModelScope.launch {
            repository.saveProduct(product.copy(stockQty = 0.0))
            _snackbar.value = "${product.name} marked Out of Stock (0)"
        }
    }

    fun deleteProduct(product: ProductEntity) {
        viewModelScope.launch {
            repository.deleteProduct(product)
            _snackbar.value = "${product.name} deleted"
        }
    }

    fun loadFullKiranaCatalog() {
        viewModelScope.launch {
            val added = repository.loadFullKiranaCatalog()
            _snackbar.value = if (added > 0) {
                "Added $added kirana store items to stock!"
            } else {
                "All master kirana items are already in stock."
            }
        }
    }

    fun saveAndAddBarcodeProduct(
        name: String,
        category: String,
        unit: String,
        purchasePrice: Double,
        sellingPrice: Double,
        stockQty: Double,
        barcode: String,
        billQty: Double = 1.0
    ) {
        if (name.isBlank() || sellingPrice <= 0.0) return
        viewModelScope.launch {
            val entity = ProductEntity(
                name = name.trim(),
                category = category.ifBlank { "FMCG & Snacks" },
                unit = unit.ifBlank { "packet" },
                purchasePrice = purchasePrice,
                sellingPrice = sellingPrice,
                stockQty = stockQty.coerceAtLeast(billQty),
                lowStockThreshold = 5.0,
                barcode = barcode.trim()
            )
            val newId = repository.saveProduct(entity)
            addProductToCart(entity.copy(id = newId), billQty)
            _snackbar.value = "Saved ${entity.name} & added to Bill!"
        }
    }

    fun addProductToCart(product: ProductEntity, qtyToAdd: Double = 1.0) {
        val current = _cart.value.toMutableList()
        val idx = current.indexOfFirst { it.productId == product.id }
        if (idx >= 0) {
            val existing = current[idx]
            current[idx] = existing.copy(quantity = existing.quantity + qtyToAdd)
        } else {
            current.add(
                CartLine(
                    productId = product.id,
                    name = product.name,
                    unit = product.unit,
                    unitPrice = product.sellingPrice,
                    quantity = qtyToAdd,
                    maxStock = product.stockQty
                )
            )
        }
        _cart.value = current
    }

    fun addCustomItemToCart(name: String, unit: String, price: Double, qty: Double) {
        if (name.isBlank() || price <= 0.0 || qty <= 0.0) return
        val current = _cart.value.toMutableList()
        current.add(
            CartLine(
                productId = null,
                name = name.trim(),
                unit = unit.ifBlank { "pcs" },
                unitPrice = price,
                quantity = qty,
                maxStock = null
            )
        )
        _cart.value = current
    }

    fun updateCartItemQty(index: Int, newQty: Double) {
        val current = _cart.value.toMutableList()
        if (index !in current.indices) return
        if (newQty <= 0.0) current.removeAt(index)
        else current[index] = current[index].copy(quantity = newQty)
        _cart.value = current
    }

    fun clearCart() { _cart.value = emptyList() }

    fun generateBill(
        billType: BillType,
        customer: PartyEntity?,
        walkInName: String,
        walkInPhone: String,
        discountAmount: Double,
        paymentMode: PaymentMode
    ) {
        val lines = _cart.value
        if (lines.isEmpty()) return

        viewModelScope.launch {
            val subtotal = lines.sumOf { it.lineTotal }
            val safeDiscount = discountAmount.coerceIn(0.0, subtotal)
            val taxable = (subtotal - safeDiscount).coerceAtLeast(0.0)
            val gst = if (billType == BillType.PAKKA) taxable * 0.05 else 0.0
            val grandTotal = taxable + gst
            val billNum = "RSK-${(1006 + uiState.value.bills.size)}"

            val jsonArray = JSONArray()
            val billLineItems = lines.map { line ->
                jsonArray.put(JSONObject().apply {
                    put("productId", line.productId ?: -1L)
                    put("name", line.name)
                    put("unit", line.unit)
                    put("quantity", line.quantity)
                    put("unitPrice", line.unitPrice)
                })
                BillLineItem(
                    productId = line.productId,
                    name = line.name,
                    unit = line.unit,
                    quantity = line.quantity,
                    unitPrice = line.unitPrice
                )
            }

            val resolvedName = customer?.name ?: walkInName.ifBlank { "Walk-in Customer" }
            val resolvedPhone = customer?.phone ?: walkInPhone

            val bill = BillEntity(
                billNumber = billNum,
                billType = billType.name,
                customerId = customer?.id,
                customerName = resolvedName,
                customerPhone = resolvedPhone,
                itemsJson = jsonArray.toString(),
                subtotal = subtotal,
                discountAmount = safeDiscount,
                gstAmount = gst,
                grandTotal = grandTotal,
                paymentMode = paymentMode.name,
                timestamp = System.currentTimeMillis()
            )

            val id = repository.createBill(
                bill = bill,
                items = billLineItems,
                addToCustomerUdhar = (paymentMode == PaymentMode.UDHAR && customer != null)
            )
            repository.recordSyncTick()
            _cart.value = emptyList()
            _lastGeneratedBill.value = bill.copy(id = id)
            _snackbar.value = "Bill #$billNum saved & stock deducted!"
        }
    }

    // Sticky Notes Actions
    fun saveStickyNote(
        id: Long = 0,
        title: String,
        customerName: String,
        customerPhone: String,
        itemsText: String,
        expectedTime: String,
        color: StickyColor,
        status: StickyStatus,
        pinned: Boolean
    ) {
        if (title.isBlank() && itemsText.isBlank()) return
        viewModelScope.launch {
            val member = uiState.value.settings.currentMemberName.ifBlank { "Arjun Singh" }
            repository.saveStickyNote(
                StickyNoteEntity(
                    id = id,
                    title = title.ifBlank { "Customer Order" }.trim(),
                    customerName = customerName.trim(),
                    customerPhone = customerPhone.trim(),
                    itemsText = itemsText.trim(),
                    expectedTime = expectedTime.trim(),
                    priorityColor = color.name,
                    status = status.name,
                    pinned = pinned,
                    updatedBy = "Owner ($member)"
                )
            )
            repository.recordSyncTick()
            _snackbar.value = "Order sticky note saved"
        }
    }

    fun pinLowStockToStickyNote(product: ProductEntity) {
        viewModelScope.launch {
            repository.saveStickyNote(
                StickyNoteEntity(
                    title = "Restock: ${product.name}",
                    itemsText = "• ${product.name} — Current: ${formatQty(product.stockQty)} ${product.unit}\n• Order Qty: 10 ${product.unit}",
                    priorityColor = StickyColor.ROSE.name,
                    status = StickyStatus.PENDING.name,
                    pinned = true,
                    updatedBy = "Owner (${uiState.value.settings.currentMemberName})"
                )
            )
            _snackbar.value = "${product.name} pinned to Order Sticky Notes"
        }
    }

    fun cycleStickyStatus(note: StickyNoteEntity) {
        val next = when (note.status) {
            StickyStatus.PENDING.name -> StickyStatus.PACKED.name
            StickyStatus.PACKED.name -> StickyStatus.SENT.name
            else -> StickyStatus.PENDING.name
        }
        viewModelScope.launch {
            repository.saveStickyNote(
                note.copy(
                    status = next,
                    updatedBy = "Owner (${uiState.value.settings.currentMemberName})"
                )
            )
        }
    }

    fun deleteStickyNote(note: StickyNoteEntity) {
        viewModelScope.launch {
            repository.deleteStickyNote(note)
            _snackbar.value = "Sticky note deleted"
        }
    }

    fun convertStickyNoteToBill(note: StickyNoteEntity) {
        val parsed = VoiceAssistantParser.parseBillingItems(
            note.itemsText.replace("•", ",").replace("\n", ","),
            uiState.value.products
        )
        var addedCount = 0
        parsed.forEach { item ->
            if (item.product != null) {
                addProductToCart(item.product, item.quantity)
                addedCount++
            }
        }
        val matchedParty = uiState.value.parties
            .firstOrNull {
                (note.customerPhone.isNotBlank() && it.party.phone.contains(note.customerPhone)) ||
                    (note.customerName.isNotBlank() && it.party.name.equals(note.customerName, ignoreCase = true))
            }?.party
        _prefilledBillCustomer.value = matchedParty
        _snackbar.value = if (addedCount > 0) {
            "Loaded $addedCount items from '${note.title}' into Bill!"
        } else {
            "Opened Bill tab for '${note.title}'"
        }
    }

    // Daily 11:00 PM Email & WhatsApp Backup/Restore
    fun updateBackupSettings(
        email: String,
        whatsappNumber: String,
        auto11Pm: Boolean,
        emailWebhookUrl: String,
        whatsappWebhookUrl: String
    ) {
        viewModelScope.launch {
            repository.updateBackupSettings(email, whatsappNumber, auto11Pm, emailWebhookUrl, whatsappWebhookUrl)
            _snackbar.value = "Auto-backup saved ($email & WhatsApp $whatsappNumber)"
        }
    }

    private suspend fun buildDailyEmailPayloadFromRepository(settings: AppSettings): DailyEmailPayload {
        val parties = repository.partiesFlow.first()
        val transactions = repository.transactionsFlow.first()
        val products = repository.productsFlow.first()
        val bills = repository.billsFlow.first()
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
        val json = repository.exportBackupJson()
        return DailyEmailPayload(
            recipientEmail = settings.backupEmail,
            backupWhatsapp = settings.backupWhatsappNumber,
            subject = subject,
            body = body,
            whatsappSummary = whatsappSummary,
            jsonBackup = json,
            emailWebhookUrl = settings.emailWebhookUrl,
            whatsappWebhookUrl = settings.whatsappWebhookUrl
        )
    }

    suspend fun buildDailyEmailPayload(): DailyEmailPayload {
        val state = uiState.value
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        val startOfDay = cal.timeInMillis
        val todayBills = state.bills.filter { it.timestamp >= startOfDay }
        val todayTxs = state.allTransactions.filter { it.timestamp >= startOfDay }
        val partyNames = state.parties.associate { it.party.id to it.party.name }

        val subject = DailyBackupHelper.buildDailyEmailSubject()
        val body = DailyBackupHelper.buildDailyEmailBody(
            todaySales = state.todaySales,
            totalUdhar = state.totalUdhar,
            totalJama = state.totalJama,
            netKhata = state.totalUdhar,
            todayBills = todayBills,
            todayTransactions = todayTxs,
            products = state.products,
            partyNamesById = partyNames
        )
        val whatsappSummary = DailyBackupHelper.buildDailyWhatsappSummary(
            todaySales = state.todaySales,
            totalUdhar = state.totalUdhar,
            totalJama = state.totalJama,
            todayBillsCount = todayBills.size,
            todayTxsCount = todayTxs.size,
            products = state.products
        )
        val json = repository.exportBackupJson()
        return DailyEmailPayload(
            recipientEmail = state.settings.backupEmail,
            backupWhatsapp = state.settings.backupWhatsappNumber,
            subject = subject,
            body = body,
            whatsappSummary = whatsappSummary,
            jsonBackup = json,
            emailWebhookUrl = state.settings.emailWebhookUrl,
            whatsappWebhookUrl = state.settings.whatsappWebhookUrl
        )
    }

    fun markDailyEmailDispatched() {
        viewModelScope.launch {
            val today = DailyBackupHelper.todayDateKey()
            repository.markDailyEmailSent(today)
            if (uiState.value.settings.lastDailyWhatsappDate == today) {
                _pendingDailyCatchUp.value = false
            }
            _snackbar.value = "Daily email backup prepared for ${uiState.value.settings.backupEmail}"
        }
    }

    fun markDailyWhatsappDispatched() {
        viewModelScope.launch {
            val today = DailyBackupHelper.todayDateKey()
            repository.markDailyWhatsappSent(today)
            if (uiState.value.settings.lastDailyEmailDate == today) {
                _pendingDailyCatchUp.value = false
            }
            _snackbar.value = "Daily WhatsApp backup prepared for ${uiState.value.settings.backupWhatsappNumber}"
        }
    }

    suspend fun exportBackupJson(): String = repository.exportBackupJson()

    fun importBackupJson(json: String) {
        viewModelScope.launch {
            repository.importBackupJson(json)
                .onSuccess { count ->
                    _snackbar.value = "Restored $count store records from backup!"
                }
                .onFailure {
                    _snackbar.value = "Invalid backup file: ${it.localizedMessage}"
                }
        }
    }
}

private data class BaseSnapshot(
    val settings: AppSettings,
    val parties: List<PartyEntity>,
    val transactions: List<LedgerTransactionEntity>,
    val products: List<ProductEntity>,
    val bills: List<BillEntity>
)

private data class ExtraSnapshot(
    val notes: List<StickyNoteEntity>,
    val sessions: List<DeviceSessionEntity>,
    val cart: List<CartLine>,
    val lastBill: BillEntity?,
    val loginError: String?
)

private data class MiscSnapshot(
    val limitSessions: List<DeviceSessionEntity>,
    val billCustomer: PartyEntity?,
    val catchUp: Boolean,
    val snack: String?,
    val addedCustomer: PartyEntity?
)

private data class CloudSnapshot(
    val status: CloudSyncStatus,
    val message: String,
    val storeDoc: CloudStoreDoc?,
    val isOwner: Boolean,
    val customerSnapshot: CloudCustomerSnapshot?
)
