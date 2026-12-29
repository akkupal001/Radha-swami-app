package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.dataStore by preferencesDataStore(name = "kirana_prefs")

data class AppSettings(
    val isDarkMode: Boolean = false,
    val isHindi: Boolean = false,
    val isLoggedIn: Boolean = false,
    val loginRole: String = LoginRole.OWNER.name,
    val loggedInCustomerId: Long = 0L,
    val currentDeviceId: String = "",
    val currentMemberName: String = "Arjun Singh",
    val isSeeded: Boolean = false,
    val lastSyncTime: Long = 0L,
    val backupEmail: String = "eng.akashpal@gmail.com",
    val backupWhatsappNumber: String = "9927652086",
    val auto11PmBackupEnabled: Boolean = true,
    val lastDailyEmailDate: String = "",
    val lastDailyWhatsappDate: String = "",
    val emailWebhookUrl: String = "",
    val whatsappWebhookUrl: String = "",
    val lastAutoBackupNote: String = "",
    val cloudGoogleEmail: String = "",
    val cloudCustomerPhone10: String = "",
    val themeStyle: String = "EMERALD"
)

class StorePreferences(private val context: Context) {
    private object Keys {
        val DARK_MODE = booleanPreferencesKey("dark_mode")
        val HINDI = booleanPreferencesKey("hindi")
        val LOGGED_IN = booleanPreferencesKey("logged_in")
        val LOGIN_ROLE = stringPreferencesKey("login_role")
        val LOGGED_IN_CUSTOMER_ID = longPreferencesKey("logged_in_customer_id")
        val DEVICE_ID = stringPreferencesKey("device_id")
        val MEMBER_NAME = stringPreferencesKey("member_name")
        val SEEDED = booleanPreferencesKey("seeded")
        val LAST_SYNC = longPreferencesKey("last_sync")
        val BACKUP_EMAIL = stringPreferencesKey("backup_email")
        val BACKUP_WHATSAPP = stringPreferencesKey("backup_whatsapp")
        val AUTO_11PM_BACKUP = booleanPreferencesKey("auto_11pm_backup")
        val LAST_DAILY_EMAIL_DATE = stringPreferencesKey("last_daily_email_date")
        val LAST_DAILY_WHATSAPP_DATE = stringPreferencesKey("last_daily_whatsapp_date")
        val EMAIL_WEBHOOK_URL = stringPreferencesKey("email_webhook_url")
        val WHATSAPP_WEBHOOK_URL = stringPreferencesKey("whatsapp_webhook_url")
        val LAST_AUTO_BACKUP_NOTE = stringPreferencesKey("last_auto_backup_note")
        val CLOUD_GOOGLE_EMAIL = stringPreferencesKey("cloud_google_email")
        val CLOUD_CUSTOMER_PHONE10 = stringPreferencesKey("cloud_customer_phone10")
        val THEME_STYLE = stringPreferencesKey("theme_style")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            isDarkMode = prefs[Keys.DARK_MODE] ?: false,
            isHindi = prefs[Keys.HINDI] ?: false,
            isLoggedIn = prefs[Keys.LOGGED_IN] ?: false,
            loginRole = prefs[Keys.LOGIN_ROLE] ?: LoginRole.OWNER.name,
            loggedInCustomerId = prefs[Keys.LOGGED_IN_CUSTOMER_ID] ?: 0L,
            currentDeviceId = prefs[Keys.DEVICE_ID] ?: "",
            currentMemberName = prefs[Keys.MEMBER_NAME] ?: "Arjun Singh",
            isSeeded = prefs[Keys.SEEDED] ?: false,
            lastSyncTime = prefs[Keys.LAST_SYNC] ?: 0L,
            backupEmail = prefs[Keys.BACKUP_EMAIL] ?: "eng.akashpal@gmail.com",
            backupWhatsappNumber = prefs[Keys.BACKUP_WHATSAPP] ?: "9927652086",
            auto11PmBackupEnabled = prefs[Keys.AUTO_11PM_BACKUP] ?: true,
            lastDailyEmailDate = prefs[Keys.LAST_DAILY_EMAIL_DATE] ?: "",
            lastDailyWhatsappDate = prefs[Keys.LAST_DAILY_WHATSAPP_DATE] ?: "",
            emailWebhookUrl = prefs[Keys.EMAIL_WEBHOOK_URL] ?: "",
            whatsappWebhookUrl = prefs[Keys.WHATSAPP_WEBHOOK_URL] ?: "",
            lastAutoBackupNote = prefs[Keys.LAST_AUTO_BACKUP_NOTE] ?: "",
            cloudGoogleEmail = prefs[Keys.CLOUD_GOOGLE_EMAIL] ?: "",
            cloudCustomerPhone10 = prefs[Keys.CLOUD_CUSTOMER_PHONE10] ?: "",
            themeStyle = prefs[Keys.THEME_STYLE] ?: "EMERALD"
        )
    }

    suspend fun getOrCreateDeviceId(): String {
        var resolved = ""
        context.dataStore.edit { prefs ->
            val existing = prefs[Keys.DEVICE_ID]
            if (existing.isNullOrBlank()) {
                resolved = "DEV-${UUID.randomUUID().toString().take(8).uppercase()}"
                prefs[Keys.DEVICE_ID] = resolved
            } else {
                resolved = existing
            }
        }
        return resolved
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DARK_MODE] = enabled }
    }

    suspend fun setHindi(enabled: Boolean) {
        context.dataStore.edit { it[Keys.HINDI] = enabled }
    }

    suspend fun setThemeStyle(styleName: String) {
        context.dataStore.edit { it[Keys.THEME_STYLE] = styleName }
    }

    suspend fun setSessionLoggedIn(loggedIn: Boolean, memberName: String, deviceId: String) {
        context.dataStore.edit {
            it[Keys.LOGGED_IN] = loggedIn
            it[Keys.LOGIN_ROLE] = LoginRole.OWNER.name
            it[Keys.LOGGED_IN_CUSTOMER_ID] = 0L
            it[Keys.CLOUD_CUSTOMER_PHONE10] = ""
            it[Keys.MEMBER_NAME] = memberName
            it[Keys.DEVICE_ID] = deviceId
            it[Keys.LAST_SYNC] = System.currentTimeMillis()
        }
    }

    suspend fun setCustomerLoggedIn(customerId: Long, customerName: String, phone10: String = "") {
        context.dataStore.edit {
            it[Keys.LOGGED_IN] = true
            it[Keys.LOGIN_ROLE] = LoginRole.CUSTOMER.name
            it[Keys.LOGGED_IN_CUSTOMER_ID] = customerId
            it[Keys.CLOUD_CUSTOMER_PHONE10] = phone10
            it[Keys.MEMBER_NAME] = customerName
            it[Keys.LAST_SYNC] = System.currentTimeMillis()
        }
    }

    suspend fun setCloudGoogleEmail(email: String) {
        context.dataStore.edit { it[Keys.CLOUD_GOOGLE_EMAIL] = email.trim() }
    }

    suspend fun markSeeded() {
        context.dataStore.edit { it[Keys.SEEDED] = true }
    }

    suspend fun updateSyncTime(time: Long) {
        context.dataStore.edit { it[Keys.LAST_SYNC] = time }
    }

    suspend fun updateBackupSettings(
        email: String,
        whatsappNumber: String,
        auto11Pm: Boolean,
        emailWebhookUrl: String,
        whatsappWebhookUrl: String
    ) {
        val cleanPhone = whatsappNumber.filter { it.isDigit() }.takeLast(10)
        context.dataStore.edit {
            it[Keys.BACKUP_EMAIL] = email.trim().ifBlank { "eng.akashpal@gmail.com" }
            it[Keys.BACKUP_WHATSAPP] = cleanPhone.ifBlank { "9927652086" }
            it[Keys.AUTO_11PM_BACKUP] = auto11Pm
            it[Keys.EMAIL_WEBHOOK_URL] = emailWebhookUrl.trim()
            it[Keys.WHATSAPP_WEBHOOK_URL] = whatsappWebhookUrl.trim()
        }
    }

    suspend fun markDailyEmailSent(dateKey: String) {
        context.dataStore.edit { it[Keys.LAST_DAILY_EMAIL_DATE] = dateKey }
    }

    suspend fun markDailyWhatsappSent(dateKey: String) {
        context.dataStore.edit { it[Keys.LAST_DAILY_WHATSAPP_DATE] = dateKey }
    }

    suspend fun updateAutoBackupNote(note: String) {
        context.dataStore.edit { it[Keys.LAST_AUTO_BACKUP_NOTE] = note }
    }
}
