package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.local.BillEntity
import com.example.data.local.KiranaDatabase
import com.example.data.local.LoginRole
import com.example.data.local.PartyEntity
import com.example.data.local.StorePreferences
import com.example.data.remote.CloudStoreRepository
import com.example.data.remote.CloudSyncEngine
import com.example.data.remote.CloudSyncStatus
import com.example.data.remote.GoogleAuthHelper
import com.example.data.repository.KiranaRepository
import com.example.ui.components.BillPreviewDialog
import com.example.ui.components.CustomerUsageChartDialog
import com.example.ui.components.ShareCustomerApkDialog
import com.example.ui.components.StickyNotesDialog
import com.example.ui.components.StoreTopBar
import com.example.ui.components.ThemePickerDialog
import com.example.ui.screens.*
import com.example.ui.theme.AppThemeStyle
import com.example.ui.theme.KiranaTheme
import com.example.util.AppCopy
import com.example.util.DailyBackupHelper
import com.example.viewmodel.KiranaViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

enum class MainTab { KHATA, STOCK, BILL, PROFILE }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val openStickyFromNotif = intent?.getBooleanExtra("open_sticky_notes", false) == true
        val triggerDailyEmailFromNotif = intent?.getBooleanExtra("trigger_daily_email", false) == true
        val triggerDailyWhatsappFromNotif = intent?.getBooleanExtra("trigger_daily_whatsapp", false) == true

        setContent {
            val context = LocalContext.current
            val scope = rememberCoroutineScope()

            var authUser by remember { mutableStateOf(Firebase.auth.currentUser) }
            DisposableEffect(Unit) {
                val listener = FirebaseAuth.AuthStateListener { fbAuth ->
                    authUser = fbAuth.currentUser
                }
                Firebase.auth.addAuthStateListener(listener)
                onDispose { Firebase.auth.removeAuthStateListener(listener) }
            }

            LaunchedEffect(Unit) {
                GoogleAuthHelper.attemptAutoSignIn(context)
            }

            val authKey = authUser?.uid ?: "local_signed_out"
            key(authKey) {
                val viewModel: KiranaViewModel = viewModel(
                    key = authKey,
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY])
                            val db = KiranaDatabase.getInstance(app)
                            val prefs = StorePreferences(app)
                            val cloud = CloudStoreRepository(app)
                            val syncEngine = CloudSyncEngine(db.kiranaDao(), prefs, cloud)
                            val repo = KiranaRepository(db.kiranaDao(), prefs, cloud, syncEngine)
                            KiranaViewModel(repo)
                        }
                    }
                )
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()

                LaunchedEffect(authUser?.uid, uiState.isLoading, uiState.settings.loginRole) {
                    if (authUser != null && !uiState.isLoading && uiState.settings.loginRole != LoginRole.CUSTOMER.name) {
                        viewModel.onGoogleAccountConnected()
                    }
                }

                LaunchedEffect(uiState.isLoading, uiState.settings.auto11PmBackupEnabled) {
                    if (!uiState.isLoading) {
                        DailyBackupHelper.scheduleDaily11PmAlarm(context, uiState.settings.auto11PmBackupEnabled)
                    }
                }

                val onGoogleSignInClick: () -> Unit = {
                    scope.launch {
                        GoogleAuthHelper.signInInteractive(context)
                            .onSuccess {
                                viewModel.onGoogleAccountConnected()
                            }
                            .onFailure { err ->
                                viewModel.showSnackbar(err.localizedMessage ?: "Google Sign-In failed")
                            }
                    }
                }

                val onGoogleSignOutClick: () -> Unit = {
                    scope.launch {
                        GoogleAuthHelper.signOut(context) {
                            viewModel.prepareCloudSignOut()
                        }
                        viewModel.showSnackbar("Disconnected Google Cloud account")
                    }
                }

                val activeThemeStyle = AppThemeStyle.fromName(uiState.settings.themeStyle)
                var showGlobalThemePicker by remember { mutableStateOf(false) }

                KiranaTheme(
                    darkTheme = uiState.settings.isDarkMode,
                    themeStyle = activeThemeStyle
                ) {
                    val snackbarHostState = remember { SnackbarHostState() }
                    LaunchedEffect(uiState.snackbarMessage) {
                        uiState.snackbarMessage?.let { msg ->
                            snackbarHostState.showSnackbar(msg)
                            viewModel.clearSnackbar()
                        }
                    }

                    if (uiState.isLoading) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    } else if (!uiState.settings.isLoggedIn) {
                        LoginScreen(
                            isDarkMode = uiState.settings.isDarkMode,
                            isHindi = uiState.settings.isHindi,
                            activeSessions = uiState.deviceSessions,
                            limitReachedSessions = uiState.limitReachedSessions,
                            loginError = uiState.loginError,
                            googleEmail = authUser?.email,
                            cloudStatus = uiState.cloudStatus,
                            cloudMessage = uiState.cloudMessage,
                            onGoogleSignIn = onGoogleSignInClick,
                            onToggleDarkMode = viewModel::toggleDarkMode,
                            onToggleLanguage = viewModel::toggleLanguage,
                            onLogin = viewModel::login,
                            onCustomerLogin = viewModel::customerLogin,
                            onClearLoginError = viewModel::clearLoginError,
                            onRemoveDeviceSlot = viewModel::removeDeviceSlot,
                            onImportBackupJson = viewModel::importBackupJson
                        )
                    } else if (uiState.settings.loginRole == LoginRole.CUSTOMER.name && uiState.customerPortal != null) {
                        CustomerPortalScreen(
                            portal = uiState.customerPortal!!,
                            isHindi = uiState.settings.isHindi,
                            isDarkMode = uiState.settings.isDarkMode,
                            snackbarHostState = snackbarHostState,
                            onToggleLanguage = viewModel::toggleLanguage,
                            onToggleDarkMode = viewModel::toggleDarkMode,
                            onOpenThemePicker = { showGlobalThemePicker = true },
                            onPlaceOrder = viewModel::placeCustomerOrder,
                            onSubmitPayment = { cust, amt, ref, isOnline, cb ->
                                viewModel.submitCustomerPayment(cust, amt, ref, isOnline, cb)
                            },
                            onLogout = viewModel::logout
                        )
                    } else {
                        MainStoreApp(
                            viewModel = viewModel,
                            snackbarHostState = snackbarHostState,
                            openStickyInitially = openStickyFromNotif,
                            autoLaunchDailyEmail = triggerDailyEmailFromNotif,
                            autoLaunchDailyWhatsapp = triggerDailyWhatsappFromNotif,
                            googleEmail = authUser?.email,
                            onGoogleSignIn = onGoogleSignInClick,
                            onGoogleSignOut = onGoogleSignOutClick,
                            onOpenThemePicker = { showGlobalThemePicker = true }
                        )
                    }

                    if (showGlobalThemePicker) {
                        ThemePickerDialog(
                            selectedTheme = activeThemeStyle,
                            isDarkMode = uiState.settings.isDarkMode,
                            isHindi = uiState.settings.isHindi,
                            onSelectTheme = viewModel::setThemeStyle,
                            onToggleDarkMode = viewModel::toggleDarkMode,
                            onDismiss = { showGlobalThemePicker = false }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MainStoreApp(
    viewModel: KiranaViewModel,
    snackbarHostState: SnackbarHostState,
    openStickyInitially: Boolean,
    autoLaunchDailyEmail: Boolean,
    autoLaunchDailyWhatsapp: Boolean,
    googleEmail: String?,
    onGoogleSignIn: () -> Unit,
    onGoogleSignOut: () -> Unit,
    onOpenThemePicker: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val copy = AppCopy(uiState.settings.isHindi)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var currentTab by remember { mutableStateOf(MainTab.KHATA) }
    var openLowStockFilter by remember { mutableStateOf(false) }
    var showStickyNotes by remember { mutableStateOf(openStickyInitially) }
    var showCustomerUsageChart by remember { mutableStateOf(false) }
    var chartShareTargetCustomer by remember { mutableStateOf<PartyEntity?>(null) }
    var previewBill by remember { mutableStateOf<BillEntity?>(null) }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            if (!granted) notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (autoLaunchDailyEmail) {
            val payload = viewModel.buildDailyEmailPayload()
            val file = DailyBackupHelper.createBackupJsonFile(context, payload.jsonBackup)
            DailyBackupHelper.launchEmailWithBackup(
                context, payload.recipientEmail, payload.subject, payload.body, file
            )
            viewModel.markDailyEmailDispatched()
        }
        if (autoLaunchDailyWhatsapp) {
            val payload = viewModel.buildDailyEmailPayload()
            DailyBackupHelper.launchWhatsappBackupDirect(
                context, payload.backupWhatsapp, payload.whatsappSummary
            )
            viewModel.markDailyWhatsappDispatched()
        }
    }

    LaunchedEffect(uiState.lastGeneratedBill) {
        if (uiState.lastGeneratedBill != null) {
            previewBill = uiState.lastGeneratedBill
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            StoreTopBar(
                isHindi = uiState.settings.isHindi,
                isDarkMode = uiState.settings.isDarkMode,
                lastSyncTime = uiState.settings.lastSyncTime,
                pendingStickyCount = uiState.pendingStickyCount,
                cloudStatus = uiState.cloudStatus,
                onLogoClick = { showCustomerUsageChart = true },
                onToggleLanguage = viewModel::toggleLanguage,
                onToggleDarkMode = viewModel::toggleDarkMode,
                onOpenThemePicker = onOpenThemePicker,
                onOpenStickyNotes = { showStickyNotes = true },
                onManualSync = viewModel::triggerManualSync
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = currentTab == MainTab.KHATA,
                    onClick = { currentTab = MainTab.KHATA },
                    icon = {
                        Icon(
                            if (currentTab == MainTab.KHATA) Icons.Filled.MenuBook else Icons.Outlined.MenuBook,
                            contentDescription = copy.tabKhata
                        )
                    },
                    label = { Text(copy.tabKhata) },
                    modifier = Modifier.testTag("nav_tab_khata")
                )
                NavigationBarItem(
                    selected = currentTab == MainTab.STOCK,
                    onClick = { currentTab = MainTab.STOCK },
                    icon = {
                        BadgedBox(
                            badge = {
                                if (uiState.lowStockCount > 0) {
                                    Badge { Text("${uiState.lowStockCount}") }
                                }
                            }
                        ) {
                            Icon(
                                if (currentTab == MainTab.STOCK) Icons.Filled.Inventory2 else Icons.Outlined.Inventory2,
                                contentDescription = copy.tabStock
                            )
                        }
                    },
                    label = { Text(copy.tabStock) },
                    modifier = Modifier.testTag("nav_tab_stock")
                )
                NavigationBarItem(
                    selected = currentTab == MainTab.BILL,
                    onClick = { currentTab = MainTab.BILL },
                    icon = {
                        BadgedBox(
                            badge = {
                                if (uiState.cart.isNotEmpty()) {
                                    Badge { Text("${uiState.cart.size}") }
                                }
                            }
                        ) {
                            Icon(
                                if (currentTab == MainTab.BILL) Icons.Filled.ReceiptLong else Icons.Outlined.ReceiptLong,
                                contentDescription = copy.tabBill
                            )
                        }
                    },
                    label = { Text(copy.tabBill) },
                    modifier = Modifier.testTag("nav_tab_bill")
                )
                NavigationBarItem(
                    selected = currentTab == MainTab.PROFILE,
                    onClick = { currentTab = MainTab.PROFILE },
                    icon = {
                        Icon(
                            if (currentTab == MainTab.PROFILE) Icons.Filled.Storefront else Icons.Outlined.Storefront,
                            contentDescription = copy.tabProfile
                        )
                    },
                    label = { Text(copy.tabProfile) },
                    modifier = Modifier.testTag("nav_tab_profile")
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            uiState.ownerOrderAlertBanner?.let { alertMsg ->
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Text(alertMsg, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        TextButton(onClick = {
                            viewModel.dismissOwnerOrderAlert()
                            showStickyNotes = true
                        }) { Text("View") }
                    }
                }
            }

            if (uiState.pendingDailyEmailCatchUp) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.ScheduleSend, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("11:00 PM Daily Backup Ready", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                Text(
                                    "Email: ${uiState.settings.backupEmail} • WA: ${uiState.settings.backupWhatsappNumber}",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            TextButton(
                                onClick = { viewModel.dismissDailyCatchUp() },
                                modifier = Modifier.testTag("catchup_dismiss_button")
                            ) { Text("Later") }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    scope.launch {
                                        val payload = viewModel.buildDailyEmailPayload()
                                        val file = DailyBackupHelper.createBackupJsonFile(context, payload.jsonBackup)
                                        if (payload.emailWebhookUrl.isNotBlank()) {
                                            DailyBackupHelper.postBackupToWebhook(
                                                payload.emailWebhookUrl, payload.recipientEmail, payload.subject, payload.body, payload.jsonBackup
                                            )
                                        }
                                        DailyBackupHelper.launchEmailWithBackup(
                                            context, payload.recipientEmail, payload.subject, payload.body, file
                                        )
                                        viewModel.markDailyEmailDispatched()
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                modifier = Modifier.weight(1f).testTag("catchup_send_email_button")
                            ) {
                                Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Send Email")
                            }
                            FilledTonalButton(
                                onClick = {
                                    scope.launch {
                                        val payload = viewModel.buildDailyEmailPayload()
                                        if (payload.whatsappWebhookUrl.isNotBlank()) {
                                            DailyBackupHelper.postWhatsappToWebhook(
                                                payload.whatsappWebhookUrl, payload.backupWhatsapp, payload.whatsappSummary, payload.jsonBackup
                                            )
                                        }
                                        DailyBackupHelper.launchWhatsappBackupDirect(
                                            context, payload.backupWhatsapp, payload.whatsappSummary
                                        )
                                        viewModel.markDailyWhatsappDispatched()
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                modifier = Modifier.weight(1f).testTag("catchup_send_whatsapp_button")
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Send WhatsApp")
                            }
                        }
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (currentTab) {
                    MainTab.KHATA -> KhataScreen(
                        uiState = uiState,
                        onNavigateToStockLow = {
                            openLowStockFilter = true
                            currentTab = MainTab.STOCK
                        },
                        onOpenStickyNotes = { showStickyNotes = true },
                        onSaveParty = { name, phone, addr, type ->
                            viewModel.saveParty(0, name, phone, addr, type)
                        },
                        onDeleteParty = viewModel::deleteParty,
                        onAddTransaction = viewModel::addTransaction,
                        onDeleteTransaction = viewModel::deleteTransaction,
                        onOpenBill = { previewBill = it },
                        onShowSnackbar = viewModel::showSnackbar
                    )

                    MainTab.STOCK -> StockScreen(
                        uiState = uiState,
                        showLowStockOnlyInitially = openLowStockFilter,
                        onConsumeLowStockFlag = { openLowStockFilter = false },
                        onSaveProduct = viewModel::saveProduct,
                        onAdjustStock = viewModel::adjustStock,
                        onSetOutOfStock = viewModel::setOutOfStock,
                        onDeleteProduct = viewModel::deleteProduct,
                        onPinToOrderNote = viewModel::pinLowStockToStickyNote,
                        onLoadFullCatalog = viewModel::loadFullKiranaCatalog,
                        onShowSnackbar = viewModel::showSnackbar
                    )

                    MainTab.BILL -> BillingScreen(
                        uiState = uiState,
                        onAddProductToCart = viewModel::addProductToCart,
                        onAddCustomItem = viewModel::addCustomItemToCart,
                        onSaveAndAddBarcodeProduct = viewModel::saveAndAddBarcodeProduct,
                        onUpdateCartQty = viewModel::updateCartItemQty,
                        onClearCart = viewModel::clearCart,
                        onConsumePrefilledCustomer = viewModel::consumePrefilledCustomer,
                        onShowSnackbar = viewModel::showSnackbar,
                        onGenerateBill = viewModel::generateBill
                    )

                    MainTab.PROFILE -> ProfileReportsScreen(
                        uiState = uiState,
                        googleEmail = googleEmail,
                        onGoogleSignIn = onGoogleSignIn,
                        onGoogleSignOut = onGoogleSignOut,
                        onUpdateStaffEmails = viewModel::updateAuthorizedStaffEmails,
                        onToggleDarkMode = viewModel::toggleDarkMode,
                        onToggleLanguage = viewModel::toggleLanguage,
                        onSelectTheme = viewModel::setThemeStyle,
                        onManualSync = viewModel::triggerManualSync,
                        onAddDeviceSlot = viewModel::registerSecondOrThirdDevice,
                        onRemoveDeviceSlot = viewModel::removeDeviceSlot,
                        onLogout = viewModel::logout,
                        onOpenBill = { previewBill = it },
                        onExportBackupJson = viewModel::exportBackupJson,
                        onImportBackupJson = viewModel::importBackupJson,
                        onUpdateBackupSettings = viewModel::updateBackupSettings,
                        onBuildDailyEmailPayload = viewModel::buildDailyEmailPayload,
                        onMarkDailyEmailSent = viewModel::markDailyEmailDispatched,
                        onMarkDailyWhatsappSent = viewModel::markDailyWhatsappDispatched,
                        onOpenStickyNotes = { showStickyNotes = true },
                        onShowSnackbar = viewModel::showSnackbar
                    )
                }
            }
        }
    }

    if (showStickyNotes) {
        StickyNotesDialog(
            notes = uiState.stickyNotes,
            products = uiState.products,
            isHindi = uiState.settings.isHindi,
            onDismiss = { showStickyNotes = false },
            onSaveNote = viewModel::saveStickyNote,
            onCycleStatus = viewModel::cycleStickyStatus,
            onDeleteNote = viewModel::deleteStickyNote,
            onConvertToBill = { note ->
                viewModel.convertStickyNoteToBill(note)
                currentTab = MainTab.BILL
            }
        )
    }

    previewBill?.let { bill ->
        BillPreviewDialog(
            bill = bill,
            isHindi = uiState.settings.isHindi,
            onDismiss = {
                previewBill = null
                viewModel.dismissLastBill()
            }
        )
    }

    if (showCustomerUsageChart) {
        CustomerUsageChartDialog(
            parties = uiState.parties,
            stickyNotes = uiState.stickyNotes,
            isHindi = uiState.settings.isHindi,
            onDismiss = { showCustomerUsageChart = false },
            onShareApkToCustomer = { customer ->
                chartShareTargetCustomer = customer
            }
        )
    }

    chartShareTargetCustomer?.let { targetCustomer ->
        ShareCustomerApkDialog(
            customer = targetCustomer,
            isHindi = uiState.settings.isHindi,
            onDismiss = { chartShareTargetCustomer = null },
            onShowSnackbar = viewModel::showSnackbar
        )
    }
}
