package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.AllowlistRepository
import com.example.AppLanguage
import com.example.GuardPreferencesState
import com.example.InstalledAppItem
import com.example.PinSecurityManager
import com.example.SystemPermissionStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class GuardTab {
    DASHBOARD,
    ALLOWLIST,
    PROTECTIONS,
    ADMIN
}

enum class AppFilterMode {
    ALL,
    ALLOWED,
    LOCKED,
    NEW
}

data class GuardUiState(
    val prefs: GuardPreferencesState = GuardPreferencesState(),
    val permissionStatus: SystemPermissionStatus = SystemPermissionStatus(
        isPinSet = false,
        isAccessibilityEnabled = false,
        isOverlayGranted = false,
        isDeviceAdminActive = false,
        allowlistCount = 0
    ),
    val currentTab: GuardTab = GuardTab.DASHBOARD,
    val isAdminSessionUnlocked: Boolean = false,
    val freshlyGeneratedRecoveryCode: String? = null,
    val installedApps: List<InstalledAppItem> = emptyList(),
    val isLoadingApps: Boolean = false,
    val searchQuery: String = "",
    val filterMode: AppFilterMode = AppFilterMode.ALL,
    val statusBannerMessage: String? = null,
    val nowTickMillis: Long = System.currentTimeMillis()
)

class GuardViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = AllowlistRepository.getInstance(application)

    private val _uiState = MutableStateFlow(GuardUiState())
    val uiState: StateFlow<GuardUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.state.collect { prefs ->
                val perms = repository.getSystemPermissionStatus(prefs)
                _uiState.value = _uiState.value.copy(
                    prefs = prefs,
                    permissionStatus = perms
                )
                refreshInstalledApps(prefs)
            }
        }
        // Lightweight 15-second tick so timed unlock countdown stays live
        viewModelScope.launch {
            while (true) {
                delay(15_000L)
                _uiState.value = _uiState.value.copy(nowTickMillis = System.currentTimeMillis())
            }
        }
    }

    fun refreshPermissionStatus() {
        val prefs = _uiState.value.prefs
        _uiState.value = _uiState.value.copy(
            permissionStatus = repository.getSystemPermissionStatus(prefs),
            nowTickMillis = System.currentTimeMillis()
        )
    }

    fun refreshInstalledApps(prefs: GuardPreferencesState = _uiState.value.prefs) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoadingApps = true)
            val apps = repository.loadInstalledApps(
                allowedPackages = prefs.allowedPackages,
                recentLocked = prefs.recentlyLockedPackages
            )
            _uiState.value = _uiState.value.copy(
                installedApps = apps,
                isLoadingApps = false
            )
        }
    }

    fun selectTab(tab: GuardTab) {
        _uiState.value = _uiState.value.copy(currentTab = tab)
    }

    fun setSearchQuery(query: String) {
        _uiState.value = _uiState.value.copy(searchQuery = query)
    }

    fun setFilterMode(mode: AppFilterMode) {
        _uiState.value = _uiState.value.copy(filterMode = mode)
    }

    fun lockAdminSession() {
        _uiState.value = _uiState.value.copy(isAdminSessionUnlocked = false)
    }

    fun completeInitialSetup(pin: String, applyStarterAllowlist: Boolean) {
        viewModelScope.launch {
            val recoveryCode = repository.setupAdminPin(pin, applyStarterAllowlist)
            _uiState.value = _uiState.value.copy(
                isAdminSessionUnlocked = true,
                freshlyGeneratedRecoveryCode = recoveryCode
            )
        }
    }

    fun acknowledgeRecoveryCode() {
        _uiState.value = _uiState.value.copy(freshlyGeneratedRecoveryCode = null)
    }

    suspend fun verifyAdminPin(pin: String): Boolean {
        val ok = repository.verifyAdminPin(pin)
        if (ok) {
            _uiState.value = _uiState.value.copy(isAdminSessionUnlocked = true)
        }
        return ok
    }

    suspend fun resetPinWithRecovery(code: String, newPin: String): Boolean {
        if (!PinSecurityManager.isValidPinFormat(newPin)) return false
        val ok = repository.resetPinWithRecoveryCode(code, newPin)
        if (ok) {
            _uiState.value = _uiState.value.copy(isAdminSessionUnlocked = true)
            showBanner("Admin PIN reset successfully")
        }
        return ok
    }

    suspend fun changePin(oldPin: String, newPin: String): Boolean {
        val ok = repository.changePin(oldPin, newPin)
        if (ok) showBanner("Admin PIN updated")
        return ok
    }

    fun rotateRecoveryCode() {
        viewModelScope.launch {
            val code = repository.regenerateRecoveryCode()
            _uiState.value = _uiState.value.copy(freshlyGeneratedRecoveryCode = code)
        }
    }

    fun toggleAppAllowed(packageName: String, allowed: Boolean) {
        viewModelScope.launch {
            repository.setPackageAllowed(packageName, allowed)
        }
    }

    fun applyStarterAllowlist() {
        viewModelScope.launch {
            repository.applyStarterAllowlist()
            showBanner("Starter allowlist loaded")
        }
    }

    fun lockAllApps() {
        viewModelScope.launch {
            repository.lockAllApps()
            showBanner("All apps locked")
        }
    }

    fun setGuardEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setGuardEnabled(enabled)
        }
    }

    fun setTimedUnlock(minutes: Int) {
        viewModelScope.launch {
            repository.setTimedUnlock(minutes)
            _uiState.value = _uiState.value.copy(nowTickMillis = System.currentTimeMillis())
        }
    }

    fun setAutoLockNewApps(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAutoLockNewApps(enabled)
        }
    }

    fun setAllowBasicSettings(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAllowBasicSettings(enabled)
        }
    }

    fun setBlockInstallersAndStore(enabled: Boolean) {
        viewModelScope.launch {
            repository.setBlockInstallersAndStore(enabled)
        }
    }

    fun setAllowEmergencyAndDialer(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAllowEmergencyAndDialer(enabled)
        }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            repository.setLanguage(language)
        }
    }

    fun dismissBanner() {
        _uiState.value = _uiState.value.copy(statusBannerMessage = null)
    }

    private fun showBanner(message: String) {
        _uiState.value = _uiState.value.copy(statusBannerMessage = message)
    }
}
