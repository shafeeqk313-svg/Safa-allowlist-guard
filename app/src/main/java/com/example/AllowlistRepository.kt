package com.example

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Context.safaGuardDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "safa_allowlist_guard_prefs"
)

enum class AppLanguage(val code: String) {
    ENGLISH("en"),
    URDU("ur")
}

data class InstalledAppItem(
    val packageName: String,
    val label: String,
    val isSystemApp: Boolean,
    val isAllowed: Boolean,
    val isRecentlyAdded: Boolean,
    val isProtectedTarget: Boolean,
    val icon: Drawable? = null
)

data class AuditLogEntry(
    val timestampMillis: Long,
    val packageName: String,
    val eventType: String
)

data class GuardPreferencesState(
    val isLoaded: Boolean = false,
    val isPinConfigured: Boolean = false,
    val pinHashEncrypted: String = "",
    val pinSaltEncrypted: String = "",
    val recoveryHashEncrypted: String = "",
    val recoverySaltEncrypted: String = "",
    val guardEnabled: Boolean = true,
    val autoLockNewApps: Boolean = true,
    val allowBasicSettings: Boolean = true,
    val blockInstallersAndStore: Boolean = true,
    val allowEmergencyAndDialer: Boolean = true,
    val allowedPackages: Set<String> = emptySet(),
    val recentlyLockedPackages: Set<String> = emptySet(),
    val tempUnlockUntilMillis: Long = 0L,
    val language: AppLanguage = AppLanguage.ENGLISH,
    val failedPinAttempts: Int = 0,
    val pinLockoutUntilMillis: Long = 0L,
    val auditLogs: List<AuditLogEntry> = emptyList()
) {
    fun isTemporarilyUnlocked(nowMillis: Long = System.currentTimeMillis()): Boolean {
        return tempUnlockUntilMillis > nowMillis
    }

    fun remainingUnlockMinutes(nowMillis: Long = System.currentTimeMillis()): Int {
        val diff = tempUnlockUntilMillis - nowMillis
        if (diff <= 0L) return 0
        return ((diff + 59_999L) / 60_000L).toInt()
    }
}

data class SystemPermissionStatus(
    val isPinSet: Boolean,
    val isAccessibilityEnabled: Boolean,
    val isOverlayGranted: Boolean,
    val isDeviceAdminActive: Boolean,
    val allowlistCount: Int
)

/**
 * Singleton repository managing offline allowlist policies, salted Admin PIN & recovery code,
 * timed unlock sessions, audit events, and installed package discovery.
 */
class AllowlistRepository private constructor(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private object Keys {
        val PIN_CONFIGURED = booleanPreferencesKey("pin_configured")
        val PIN_HASH = stringPreferencesKey("pin_hash_enc")
        val PIN_SALT = stringPreferencesKey("pin_salt_enc")
        val RECOVERY_HASH = stringPreferencesKey("recovery_hash_enc")
        val RECOVERY_SALT = stringPreferencesKey("recovery_salt_enc")
        val GUARD_ENABLED = booleanPreferencesKey("guard_enabled")
        val AUTO_LOCK_NEW_APPS = booleanPreferencesKey("auto_lock_new_apps")
        val ALLOW_BASIC_SETTINGS = booleanPreferencesKey("allow_basic_settings")
        val BLOCK_INSTALLERS_STORE = booleanPreferencesKey("block_installers_store")
        val ALLOW_EMERGENCY_DIALER = booleanPreferencesKey("allow_emergency_dialer")
        val ALLOWED_PACKAGES = stringSetPreferencesKey("allowed_packages")
        val RECENTLY_LOCKED_PACKAGES = stringSetPreferencesKey("recently_locked_packages")
        val TEMP_UNLOCK_UNTIL = longPreferencesKey("temp_unlock_until")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val FAILED_PIN_ATTEMPTS = intPreferencesKey("failed_pin_attempts")
        val PIN_LOCKOUT_UNTIL = longPreferencesKey("pin_lockout_until")
        val AUDIT_LOG_RAW = stringPreferencesKey("audit_log_raw")
        val STARTER_INITIALIZED = booleanPreferencesKey("starter_initialized")
    }

    private val _state = MutableStateFlow(GuardPreferencesState())
    val state: StateFlow<GuardPreferencesState> = _state.asStateFlow()

    @Volatile
    private var approvedOneTimePackage: String? = null

    @Volatile
    private var approvedOneTimeUntilMillis: Long = 0L

    init {
        scope.launch {
            observePreferences().collect { newState ->
                _state.value = newState
            }
        }
    }

    private fun observePreferences(): Flow<GuardPreferencesState> {
        return appContext.safaGuardDataStore.data.map { prefs ->
            GuardPreferencesState(
                isLoaded = true,
                isPinConfigured = prefs[Keys.PIN_CONFIGURED] ?: false,
                pinHashEncrypted = prefs[Keys.PIN_HASH] ?: "",
                pinSaltEncrypted = prefs[Keys.PIN_SALT] ?: "",
                recoveryHashEncrypted = prefs[Keys.RECOVERY_HASH] ?: "",
                recoverySaltEncrypted = prefs[Keys.RECOVERY_SALT] ?: "",
                guardEnabled = prefs[Keys.GUARD_ENABLED] ?: true,
                autoLockNewApps = prefs[Keys.AUTO_LOCK_NEW_APPS] ?: true,
                allowBasicSettings = prefs[Keys.ALLOW_BASIC_SETTINGS] ?: true,
                blockInstallersAndStore = prefs[Keys.BLOCK_INSTALLERS_STORE] ?: true,
                allowEmergencyAndDialer = prefs[Keys.ALLOW_EMERGENCY_DIALER] ?: true,
                allowedPackages = prefs[Keys.ALLOWED_PACKAGES] ?: emptySet(),
                recentlyLockedPackages = prefs[Keys.RECENTLY_LOCKED_PACKAGES] ?: emptySet(),
                tempUnlockUntilMillis = prefs[Keys.TEMP_UNLOCK_UNTIL] ?: 0L,
                language = AppLanguage.entries.firstOrNull { it.code == prefs[Keys.APP_LANGUAGE] }
                    ?: AppLanguage.ENGLISH,
                failedPinAttempts = prefs[Keys.FAILED_PIN_ATTEMPTS] ?: 0,
                pinLockoutUntilMillis = prefs[Keys.PIN_LOCKOUT_UNTIL] ?: 0L,
                auditLogs = decodeAuditLogs(prefs[Keys.AUDIT_LOG_RAW] ?: "")
            )
        }
    }

    suspend fun getCurrentState(): GuardPreferencesState {
        return observePreferences().first()
    }

    /**
     * Completes initial Admin PIN setup, pre-populates optional starter allowlist (only installed matches),
     * and returns the freshly generated offline Recovery Code once so Admin can save it safely.
     */
    suspend fun setupAdminPin(pin: String, applyStarterAllowlist: Boolean): String {
        val pinHashed = PinSecurityManager.hashPin(pin)
        val recoveryCode = PinSecurityManager.generateRecoveryCode()
        val recoveryHashed = PinSecurityManager.hashRecoveryCode(recoveryCode)

        val starterMatches = if (applyStarterAllowlist) {
            findInstalledStarterPackages()
        } else {
            emptySet()
        }

        appContext.safaGuardDataStore.edit { prefs ->
            prefs[Keys.PIN_CONFIGURED] = true
            prefs[Keys.PIN_HASH] = PinSecurityManager.encryptForStorage(pinHashed.hashBase64)
            prefs[Keys.PIN_SALT] = PinSecurityManager.encryptForStorage(pinHashed.saltBase64)
            prefs[Keys.RECOVERY_HASH] = PinSecurityManager.encryptForStorage(recoveryHashed.hashBase64)
            prefs[Keys.RECOVERY_SALT] = PinSecurityManager.encryptForStorage(recoveryHashed.saltBase64)
            prefs[Keys.GUARD_ENABLED] = true
            prefs[Keys.AUTO_LOCK_NEW_APPS] = true
            prefs[Keys.FAILED_PIN_ATTEMPTS] = 0
            prefs[Keys.PIN_LOCKOUT_UNTIL] = 0L
            if (!(prefs[Keys.STARTER_INITIALIZED] ?: false)) {
                prefs[Keys.ALLOWED_PACKAGES] = starterMatches
                prefs[Keys.STARTER_INITIALIZED] = true
            }
            prefs[Keys.AUDIT_LOG_RAW] = appendAuditLog(
                prefs[Keys.AUDIT_LOG_RAW] ?: "",
                appContext.packageName,
                "ADMIN_PIN_CREATED"
            )
        }
        return recoveryCode
    }

    suspend fun verifyAdminPin(pin: String): Boolean {
        val current = getCurrentState()
        val now = System.currentTimeMillis()
        if (current.pinLockoutUntilMillis > now) return false
        if (!current.isPinConfigured) return false

        val storedHash = PinSecurityManager.decryptFromStorage(current.pinHashEncrypted)
        val storedSalt = PinSecurityManager.decryptFromStorage(current.pinSaltEncrypted)
        val isMatch = PinSecurityManager.verifyPin(pin, storedHash, storedSalt)

        appContext.safaGuardDataStore.edit { prefs ->
            if (isMatch) {
                prefs[Keys.FAILED_PIN_ATTEMPTS] = 0
                prefs[Keys.PIN_LOCKOUT_UNTIL] = 0L
            } else {
                val attempts = (prefs[Keys.FAILED_PIN_ATTEMPTS] ?: 0) + 1
                prefs[Keys.FAILED_PIN_ATTEMPTS] = attempts
                if (attempts >= 5) {
                    prefs[Keys.PIN_LOCKOUT_UNTIL] = now + 30_000L
                    prefs[Keys.AUDIT_LOG_RAW] = appendAuditLog(
                        prefs[Keys.AUDIT_LOG_RAW] ?: "",
                        appContext.packageName,
                        "PIN_LOCKOUT_30S"
                    )
                }
            }
        }
        return isMatch
    }

    suspend fun verifyRecoveryCode(code: String): Boolean {
        val current = getCurrentState()
        if (!current.isPinConfigured) return false
        val storedHash = PinSecurityManager.decryptFromStorage(current.recoveryHashEncrypted)
        val storedSalt = PinSecurityManager.decryptFromStorage(current.recoverySaltEncrypted)
        return PinSecurityManager.verifyRecoveryCode(code, storedHash, storedSalt)
    }

    suspend fun resetPinWithRecoveryCode(recoveryCode: String, newPin: String): Boolean {
        if (!verifyRecoveryCode(recoveryCode)) return false
        val newHashed = PinSecurityManager.hashPin(newPin)
        appContext.safaGuardDataStore.edit { prefs ->
            prefs[Keys.PIN_HASH] = PinSecurityManager.encryptForStorage(newHashed.hashBase64)
            prefs[Keys.PIN_SALT] = PinSecurityManager.encryptForStorage(newHashed.saltBase64)
            prefs[Keys.FAILED_PIN_ATTEMPTS] = 0
            prefs[Keys.PIN_LOCKOUT_UNTIL] = 0L
            prefs[Keys.AUDIT_LOG_RAW] = appendAuditLog(
                prefs[Keys.AUDIT_LOG_RAW] ?: "",
                appContext.packageName,
                "PIN_RESET_RECOVERY"
            )
        }
        return true
    }

    suspend fun changePin(oldPin: String, newPin: String): Boolean {
        if (!verifyAdminPin(oldPin)) return false
        val newHashed = PinSecurityManager.hashPin(newPin)
        appContext.safaGuardDataStore.edit { prefs ->
            prefs[Keys.PIN_HASH] = PinSecurityManager.encryptForStorage(newHashed.hashBase64)
            prefs[Keys.PIN_SALT] = PinSecurityManager.encryptForStorage(newHashed.saltBase64)
            prefs[Keys.AUDIT_LOG_RAW] = appendAuditLog(
                prefs[Keys.AUDIT_LOG_RAW] ?: "",
                appContext.packageName,
                "PIN_CHANGED"
            )
        }
        return true
    }

    suspend fun regenerateRecoveryCode(): String {
        val newCode = PinSecurityManager.generateRecoveryCode()
        val hashed = PinSecurityManager.hashRecoveryCode(newCode)
        appContext.safaGuardDataStore.edit { prefs ->
            prefs[Keys.RECOVERY_HASH] = PinSecurityManager.encryptForStorage(hashed.hashBase64)
            prefs[Keys.RECOVERY_SALT] = PinSecurityManager.encryptForStorage(hashed.saltBase64)
            prefs[Keys.AUDIT_LOG_RAW] = appendAuditLog(
                prefs[Keys.AUDIT_LOG_RAW] ?: "",
                appContext.packageName,
                "RECOVERY_CODE_ROTATED"
            )
        }
        return newCode
    }

    suspend fun setPackageAllowed(packageName: String, allowed: Boolean) {
        appContext.safaGuardDataStore.edit { prefs ->
            val current = (prefs[Keys.ALLOWED_PACKAGES] ?: emptySet()).toMutableSet()
            val recent = (prefs[Keys.RECENTLY_LOCKED_PACKAGES] ?: emptySet()).toMutableSet()
            if (allowed) {
                current.add(packageName)
                recent.remove(packageName)
            } else {
                current.remove(packageName)
            }
            prefs[Keys.ALLOWED_PACKAGES] = current
            prefs[Keys.RECENTLY_LOCKED_PACKAGES] = recent
            prefs[Keys.AUDIT_LOG_RAW] = appendAuditLog(
                prefs[Keys.AUDIT_LOG_RAW] ?: "",
                packageName,
                if (allowed) "APP_ALLOWED" else "APP_LOCKED"
            )
        }
    }

    suspend fun applyStarterAllowlist() {
        val starterMatches = findInstalledStarterPackages()
        appContext.safaGuardDataStore.edit { prefs ->
            val merged = (prefs[Keys.ALLOWED_PACKAGES] ?: emptySet()) + starterMatches
            prefs[Keys.ALLOWED_PACKAGES] = merged
            prefs[Keys.AUDIT_LOG_RAW] = appendAuditLog(
                prefs[Keys.AUDIT_LOG_RAW] ?: "",
                appContext.packageName,
                "STARTER_ALLOWLIST_APPLIED"
            )
        }
    }

    suspend fun lockAllApps() {
        appContext.safaGuardDataStore.edit { prefs ->
            prefs[Keys.ALLOWED_PACKAGES] = emptySet()
            prefs[Keys.AUDIT_LOG_RAW] = appendAuditLog(
                prefs[Keys.AUDIT_LOG_RAW] ?: "",
                appContext.packageName,
                "ALL_APPS_LOCKED"
            )
        }
    }

    suspend fun handlePackageInstalledOrReplaced(packageName: String, isReplaced: Boolean) {
        if (packageName.isBlank() || packageName == appContext.packageName) return
        val current = getCurrentState()
        if (!current.autoLockNewApps) return

        clearTemporaryPackageGrant(packageName)
        appContext.safaGuardDataStore.edit { prefs ->
            val allowed = (prefs[Keys.ALLOWED_PACKAGES] ?: emptySet()).toMutableSet()
            val recent = (prefs[Keys.RECENTLY_LOCKED_PACKAGES] ?: emptySet()).toMutableSet()
            if (!isReplaced || packageName !in allowed) {
                allowed.remove(packageName)
                recent.add(packageName)
                prefs[Keys.ALLOWED_PACKAGES] = allowed
                prefs[Keys.RECENTLY_LOCKED_PACKAGES] = recent
                prefs[Keys.AUDIT_LOG_RAW] = appendAuditLog(
                    prefs[Keys.AUDIT_LOG_RAW] ?: "",
                    packageName,
                    if (isReplaced) "REPLACED_AUTO_LOCKED" else "NEW_APP_AUTO_LOCKED"
                )
            }
        }
    }

    suspend fun setGuardEnabled(enabled: Boolean) {
        appContext.safaGuardDataStore.edit { prefs ->
            prefs[Keys.GUARD_ENABLED] = enabled
            if (enabled) prefs[Keys.TEMP_UNLOCK_UNTIL] = 0L
            prefs[Keys.AUDIT_LOG_RAW] = appendAuditLog(
                prefs[Keys.AUDIT_LOG_RAW] ?: "",
                appContext.packageName,
                if (enabled) "GUARD_ENABLED" else "GUARD_DISABLED"
            )
        }
    }

    suspend fun setTimedUnlock(minutes: Int) {
        val until = if (minutes <= 0) 0L else System.currentTimeMillis() + minutes * 60_000L
        appContext.safaGuardDataStore.edit { prefs ->
            prefs[Keys.TEMP_UNLOCK_UNTIL] = until
            prefs[Keys.GUARD_ENABLED] = true
            prefs[Keys.AUDIT_LOG_RAW] = appendAuditLog(
                prefs[Keys.AUDIT_LOG_RAW] ?: "",
                appContext.packageName,
                if (minutes > 0) "TIMED_UNLOCK_${minutes}M" else "TIMED_UNLOCK_ENDED"
            )
        }
    }

    suspend fun setAutoLockNewApps(enabled: Boolean) {
        appContext.safaGuardDataStore.edit { prefs ->
            prefs[Keys.AUTO_LOCK_NEW_APPS] = enabled
        }
    }

    suspend fun setAllowBasicSettings(enabled: Boolean) {
        appContext.safaGuardDataStore.edit { prefs ->
            prefs[Keys.ALLOW_BASIC_SETTINGS] = enabled
        }
    }

    suspend fun setBlockInstallersAndStore(enabled: Boolean) {
        appContext.safaGuardDataStore.edit { prefs ->
            prefs[Keys.BLOCK_INSTALLERS_STORE] = enabled
        }
    }

    suspend fun setAllowEmergencyAndDialer(enabled: Boolean) {
        appContext.safaGuardDataStore.edit { prefs ->
            prefs[Keys.ALLOW_EMERGENCY_DIALER] = enabled
        }
    }

    suspend fun setLanguage(language: AppLanguage) {
        appContext.safaGuardDataStore.edit { prefs ->
            prefs[Keys.APP_LANGUAGE] = language.code
        }
    }

    fun grantTemporaryPackagePass(packageName: String, durationMillis: Long = 3 * 60_000L) {
        approvedOneTimePackage = packageName
        approvedOneTimeUntilMillis = System.currentTimeMillis() + durationMillis
    }

    fun getActiveTemporaryPackagePass(): String? {
        return if (approvedOneTimePackage != null && System.currentTimeMillis() < approvedOneTimeUntilMillis) {
            approvedOneTimePackage
        } else {
            approvedOneTimePackage = null
            null
        }
    }

    fun clearTemporaryPackageGrant(packageName: String? = null) {
        if (packageName == null || approvedOneTimePackage == packageName) {
            approvedOneTimePackage = null
            approvedOneTimeUntilMillis = 0L
        }
    }

    fun logBlockedAttempt(packageName: String, reason: String) {
        scope.launch {
            appContext.safaGuardDataStore.edit { prefs ->
                prefs[Keys.AUDIT_LOG_RAW] = appendAuditLog(
                    prefs[Keys.AUDIT_LOG_RAW] ?: "",
                    packageName,
                    "BLOCKED_$reason"
                )
            }
        }
    }

    fun getDefaultLauncherPackages(): Set<String> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolvers = appContext.packageManager.queryIntentActivities(intent, 0)
        return resolvers.mapNotNull { it.activityInfo?.packageName }.toSet()
    }

    suspend fun loadInstalledApps(allowedPackages: Set<String>, recentLocked: Set<String>): List<InstalledAppItem> =
        withContext(Dispatchers.IO) {
            val pm = appContext.packageManager
            val launchers = getDefaultLauncherPackages()
            val allApps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
            allApps.mapNotNull { info ->
                val pkg = info.packageName
                if (pkg == appContext.packageName || pkg in launchers || pkg in ProtectedTargets.CORE_SYSTEM_EXEMPT) {
                    return@mapNotNull null
                }
                val isLaunchable = pm.getLaunchIntentForPackage(pkg) != null
                val isProtected = pkg in ProtectedTargets.PACKAGE_INSTALLER_PACKAGES ||
                    pkg in ProtectedTargets.PLAY_STORE_PACKAGES ||
                    pkg in ProtectedTargets.SETTINGS_PACKAGES
                if (!isLaunchable && !isProtected && pkg !in allowedPackages && pkg !in recentLocked) {
                    return@mapNotNull null
                }
                val label = runCatching { pm.getApplicationLabel(info).toString() }.getOrDefault(pkg)
                val icon = runCatching { pm.getApplicationIcon(info) }.getOrNull()
                val isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                InstalledAppItem(
                    packageName = pkg,
                    label = label,
                    isSystemApp = isSystem,
                    isAllowed = pkg in allowedPackages,
                    isRecentlyAdded = pkg in recentLocked,
                    isProtectedTarget = isProtected,
                    icon = icon
                )
            }.sortedWith(
                compareByDescending<InstalledAppItem> { it.isRecentlyAdded }
                    .thenByDescending { it.isAllowed }
                    .thenBy { it.label.lowercase() }
            )
        }

    fun resolveAppLabel(packageName: String): String {
        return runCatching {
            val pm = appContext.packageManager
            val info = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(info).toString()
        }.getOrDefault(packageName)
    }

    fun getSystemPermissionStatus(current: GuardPreferencesState): SystemPermissionStatus {
        return SystemPermissionStatus(
            isPinSet = current.isPinConfigured,
            isAccessibilityEnabled = isAccessibilityServiceEnabled(),
            isOverlayGranted = Settings.canDrawOverlays(appContext),
            isDeviceAdminActive = isDeviceAdminActive(),
            allowlistCount = current.allowedPackages.size
        )
    }

    fun isAccessibilityServiceEnabled(): Boolean {
        val manager = appContext.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            ?: return false
        val enabledServices = manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        val expectedPackage = appContext.packageName
        val expectedClass = AllowlistAccessibilityService::class.java.name
        return enabledServices.any { info ->
            val serviceInfo = info.resolveInfo.serviceInfo
            serviceInfo.packageName == expectedPackage &&
                (serviceInfo.name == expectedClass || serviceInfo.name.endsWith("AllowlistAccessibilityService"))
        }
    }

    fun isDeviceAdminActive(): Boolean {
        val dpm = appContext.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
            ?: return false
        val adminComponent = ComponentName(appContext, LockerDeviceAdminReceiver::class.java)
        return dpm.isAdminActive(adminComponent)
    }

    private fun findInstalledStarterPackages(): Set<String> {
        val pm = appContext.packageManager
        return ProtectedTargets.STARTER_ALLOWLIST.filter { pkg ->
            runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess
        }.toSet()
    }

    private fun appendAuditLog(existing: String, pkg: String, event: String): String {
        val entry = "${System.currentTimeMillis()}|${pkg.replace("|", "")}|${event.replace("|", "")}"
        val lines = existing.split("\n").filter { it.isNotBlank() }.toMutableList()
        lines.add(0, entry)
        return lines.take(25).joinToString("\n")
    }

    private fun decodeAuditLogs(raw: String): List<AuditLogEntry> {
        if (raw.isBlank()) return emptyList()
        return raw.split("\n").mapNotNull { line ->
            val parts = line.split("|")
            if (parts.size != 3) null else {
                AuditLogEntry(
                    timestampMillis = parts[0].toLongOrNull() ?: 0L,
                    packageName = parts[1],
                    eventType = parts[2]
                )
            }
        }
    }

    companion object {
        @Volatile
        private var instance: AllowlistRepository? = null

        fun getInstance(context: Context): AllowlistRepository {
            return instance ?: synchronized(this) {
                instance ?: AllowlistRepository(context.applicationContext).also { instance = it }
            }
        }
    }
}
