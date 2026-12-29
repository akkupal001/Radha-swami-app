package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.DeviceSessionEntity
import com.example.data.local.LoginRole
import com.example.data.remote.CloudSyncStatus
import com.example.data.repository.KiranaRepository
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalLedgerColors
import com.example.util.AppCopy
import com.example.util.StoreInfo
import com.example.util.formatDateTime
import java.io.BufferedReader
import java.io.InputStreamReader

@Composable
fun LoginScreen(
    isDarkMode: Boolean,
    isHindi: Boolean,
    activeSessions: List<DeviceSessionEntity>,
    limitReachedSessions: List<DeviceSessionEntity>,
    loginError: String?,
    googleEmail: String? = null,
    cloudStatus: CloudSyncStatus = CloudSyncStatus.SIGNED_OUT,
    cloudMessage: String = "",
    onGoogleSignIn: () -> Unit = {},
    onToggleDarkMode: (Boolean) -> Unit,
    onToggleLanguage: (Boolean) -> Unit,
    onLogin: (loginId: String, password: String, memberName: String, role: String) -> Unit,
    onCustomerLogin: (mobile: String, password: String) -> Unit,
    onClearLoginError: () -> Unit,
    onRemoveDeviceSlot: (String) -> Unit,
    onImportBackupJson: (String) -> Unit
) {
    val context = LocalContext.current
    val copy = AppCopy(isHindi)
    val ledgerColors = LocalLedgerColors.current

    var selectedLoginMode by remember { mutableStateOf(LoginRole.OWNER) }
    var loginId by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var customerPhone by remember { mutableStateOf("") }
    var customerPass by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var selectedRoleIndex by remember { mutableIntStateOf(0) }
    var memberName by remember { mutableStateOf("Arjun Singh") }

    val roleOptions = listOf(
        "Owner" to "Arjun Singh",
        "Counter 2" to "Staff Counter 2",
        "Mobile 3" to "Mobile Handheld 3"
    )

    val restoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val content = context.contentResolver.openInputStream(uri)?.use { input ->
                BufferedReader(InputStreamReader(input)).readText()
            }
            if (!content.isNullOrBlank()) {
                onImportBackupJson(content)
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary,
                                Color(0xFF063B32)
                            )
                        ),
                        shape = RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp)
                    )
                    .padding(horizontal = 20.dp, vertical = 18.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledTonalButton(
                            onClick = { onToggleLanguage(!isHindi) },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("login_lang_toggle"),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = Color.White.copy(alpha = 0.16f),
                                contentColor = Color.White
                            )
                        ) {
                            Icon(Icons.Default.Translate, contentDescription = "Language", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isHindi) "EN" else "हिं", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(8.dp))
                        IconButton(
                            onClick = { onToggleDarkMode(!isDarkMode) },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.16f))
                                .testTag("login_theme_toggle")
                        ) {
                            Icon(
                                imageVector = if (isDarkMode) Icons.Default.LightMode else Icons.Default.DarkMode,
                                contentDescription = "Toggle Dark Mode",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .size(92.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .border(2.5.dp, Color(0xFFF6C775), RoundedCornerShape(24.dp))
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.store_logo),
                            contentDescription = "Radha Swami General and Kirana Store Logo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = StoreInfo.NAME_EN,
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = StoreInfo.NAME_HI,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color(0xFFFFDF9B),
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(8.dp))
                    Surface(color = Color.White.copy(alpha = 0.14f), shape = RoundedCornerShape(50)) {
                        Text(
                            text = "Prop: ${StoreInfo.OWNER_EN} • ${StoreInfo.ADDRESS_EN}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Live Cloud Database Connection Card (Shared across all devices)
                Surface(
                    color = when (cloudStatus) {
                        CloudSyncStatus.SYNCED -> ledgerColors.jamaBg
                        CloudSyncStatus.ACCESS_REQUIRED -> ledgerColors.lowStockBg
                        CloudSyncStatus.ERROR -> ledgerColors.udharBg
                        else -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (googleEmail != null) Icons.Default.CloudDone else Icons.Default.CloudSync,
                            contentDescription = "Cloud Sync Status",
                            tint = when (cloudStatus) {
                                CloudSyncStatus.SYNCED -> ledgerColors.jama
                                CloudSyncStatus.ACCESS_REQUIRED -> ledgerColors.lowStock
                                CloudSyncStatus.ERROR -> ledgerColors.udhar
                                else -> MaterialTheme.colorScheme.primary
                            }
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (googleEmail != null) "Cloud Connected: $googleEmail" else "Connect Shared Cloud Database",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (cloudMessage.isNotBlank()) cloudMessage else "Sign in with Google so all 4 devices & customers share live updates.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (googleEmail == null) {
                            Spacer(Modifier.width(6.dp))
                            FilledTonalButton(
                                onClick = onGoogleSignIn,
                                modifier = Modifier.heightIn(min = 48.dp).testTag("login_google_signin_button")
                            ) {
                                Text("Google")
                            }
                        }
                    }
                }

                // Role Switch: Owner / Store vs Customer
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterChip(
                        selected = selectedLoginMode == LoginRole.OWNER,
                        onClick = {
                            selectedLoginMode = LoginRole.OWNER
                            onClearLoginError()
                        },
                        label = { Text(if (isHindi) "स्टोर / मालिक" else "Store Owner / Staff") },
                        leadingIcon = { Icon(Icons.Default.Storefront, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier.weight(1f).testTag("login_mode_owner")
                    )
                    FilterChip(
                        selected = selectedLoginMode == LoginRole.CUSTOMER,
                        onClick = {
                            selectedLoginMode = LoginRole.CUSTOMER
                            onClearLoginError()
                        },
                        label = { Text(if (isHindi) "ग्राहक (Customer)" else "Customer Login") },
                        leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier.weight(1f).testTag("login_mode_customer")
                    )
                }

                if (selectedLoginMode == LoginRole.OWNER) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(copy.loginTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text(copy.loginSubtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Surface(
                            color = if (activeSessions.size >= KiranaRepository.MAX_ACTIVE_DEVICES) ledgerColors.lowStockBg else ledgerColors.jamaBg,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Devices, contentDescription = null, modifier = Modifier.size(16.dp),
                                    tint = if (activeSessions.size >= KiranaRepository.MAX_ACTIVE_DEVICES) ledgerColors.lowStock else ledgerColors.jama
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "${activeSessions.size}/${KiranaRepository.MAX_ACTIVE_DEVICES}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontFamily = JetBrainsMono,
                                    fontWeight = FontWeight.Bold,
                                    color = if (activeSessions.size >= KiranaRepository.MAX_ACTIVE_DEVICES) ledgerColors.lowStock else ledgerColors.jama
                                )
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        roleOptions.forEachIndexed { index, (role, defaultName) ->
                            FilterChip(
                                selected = selectedRoleIndex == index,
                                onClick = {
                                    selectedRoleIndex = index
                                    memberName = defaultName
                                },
                                label = { Text(role, style = MaterialTheme.typography.labelMedium) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = memberName,
                        onValueChange = { memberName = it },
                        label = { Text(if (isHindi) "आपका नाम / काउंटर" else "Member / Device Name") },
                        leadingIcon = { Icon(Icons.Default.Badge, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("login_member_input")
                    )

                    OutlinedTextField(
                        value = loginId,
                        onValueChange = { loginId = it },
                        label = { Text(if (isHindi) "लॉगिन आईडी (मोबाइल या ईमेल)" else "Login ID (Mobile or Backup Email)") },
                        placeholder = { Text("6397717298 / eng.akashpal@gmail.com") },
                        leadingIcon = { Icon(Icons.Default.PhoneAndroid, contentDescription = null) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("login_id_input")
                    )

                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(if (isHindi) "पासवर्ड" else "Password") },
                        placeholder = { Text(if (isHindi) "स्टोर पासवर्ड दर्ज करें" else "Enter store password") },
                        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("login_password_input")
                    )

                    Text(
                        text = "Store ID: 6397717298 • ${KiranaRepository.DEFAULT_OWNER_EMAIL}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (limitReachedSessions.isNotEmpty()) {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant), shape = RoundedCornerShape(16.dp)) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Active Devices (Max 4 Allowed):", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                limitReachedSessions.forEach { session ->
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("${session.memberName} (${session.role})", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                            Text("ID: ${session.deviceId} • ${formatDateTime(session.lastSyncAt)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        TextButton(onClick = { onRemoveDeviceSlot(session.deviceId) }) {
                                            Text("Remove", color = ledgerColors.udhar)
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Text(
                        text = if (isHindi) "ग्राहक लॉगिन (अपना खाता, बिल और ऑर्डर)" else "Customer Login (My Bills & Orders)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isHindi)
                                "अपना रजिस्टर्ड मोबाइल नंबर दर्ज करें। पासवर्ड आपके मोबाइल नंबर के शुरुआती 4 अंक हैं (जैसे 9837412560 के लिए 9837)।"
                            else
                                "Enter your registered mobile number. Your password is the first 4 digits of your mobile number (e.g., 9837 for 9837412560).",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    OutlinedTextField(
                        value = customerPhone,
                        onValueChange = { customerPhone = it },
                        label = { Text(if (isHindi) "मोबाइल नंबर" else "Registered Mobile Number") },
                        placeholder = { Text("9837412560") },
                        leadingIcon = { Icon(Icons.Default.PhoneAndroid, contentDescription = null) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("customer_login_phone_input")
                    )
                    OutlinedTextField(
                        value = customerPass,
                        onValueChange = { customerPass = it },
                        label = { Text(if (isHindi) "पासवर्ड (शुरुआती 4 अंक)" else "Password (First 4 digits of Mobile)") },
                        placeholder = { Text("9837") },
                        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility, contentDescription = "Toggle Password")
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("customer_login_password_input")
                    )
                }

                if (loginError != null) {
                    Surface(color = ledgerColors.udharBg, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = ledgerColors.udhar)
                            Spacer(Modifier.width(8.dp))
                            Text(loginError, style = MaterialTheme.typography.bodySmall, color = ledgerColors.udhar)
                        }
                    }
                }

                Button(
                    onClick = {
                        if (selectedLoginMode == LoginRole.OWNER) {
                            onLogin(loginId, password, memberName, roleOptions[selectedRoleIndex].first)
                        } else {
                            onCustomerLogin(customerPhone, customerPass)
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag(if (selectedLoginMode == LoginRole.OWNER) "login_submit_button" else "customer_login_submit_button")
                ) {
                    Icon(Icons.Default.Login, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (selectedLoginMode == LoginRole.OWNER) {
                            if (isHindi) "स्टोर खोलें (Login)" else "Login to Store Khata"
                        } else {
                            if (isHindi) "ग्राहक खाता खोलें" else "Open Customer Account"
                        },
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                if (selectedLoginMode == LoginRole.OWNER) {
                    OutlinedButton(
                        onClick = { restoreLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("login_restore_backup_button")
                    ) {
                        Icon(Icons.Default.RestorePage, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Import / Restore Backup (.json)")
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}
