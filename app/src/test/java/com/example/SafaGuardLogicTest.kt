package com.example

import com.example.ProtectedTargets.GuardDecision
import com.example.ProtectedTargets.LockReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafaGuardLogicTest {

    @Test
    fun pinHashing_verifiesCorrectPinAndRejectsWrongPin() {
        val hashed = PinSecurityManager.hashPin("4829")
        assertTrue(PinSecurityManager.verifyPin("4829", hashed.hashBase64, hashed.saltBase64))
        assertFalse(PinSecurityManager.verifyPin("4820", hashed.hashBase64, hashed.saltBase64))
        assertFalse(PinSecurityManager.verifyPin("", hashed.hashBase64, hashed.saltBase64))
    }

    @Test
    fun recoveryCode_normalizesCaseAndDashes() {
        val code = PinSecurityManager.generateRecoveryCode()
        assertTrue(code.startsWith("SAFA-"))
        val hashed = PinSecurityManager.hashRecoveryCode(code)
        val lowercaseNoDash = code.lowercase().replace("-", "")
        assertTrue(PinSecurityManager.verifyRecoveryCode(lowercaseNoDash, hashed.hashBase64, hashed.saltBase64))
        assertFalse(PinSecurityManager.verifyRecoveryCode("SAFA-0000-0000", hashed.hashBase64, hashed.saltBase64))
    }

    @Test
    fun defaultLock_blocksUnlistedAppAndAllowsAllowlistedApp() {
        val blocked = ProtectedTargets.evaluateAccess(
            targetPackage = "com.example.game",
            className = "MainActivity",
            windowTextSample = "",
            ownPackageName = "com.aistudio.safaallowlist.krmqvx",
            defaultLauncherPackages = setOf("com.google.android.apps.nexuslauncher"),
            allowedPackages = setOf("com.android.calculator2"),
            guardEnabled = true,
            isTemporarilyUnlocked = false,
            temporarilyApprovedPackage = null,
            allowBasicSettings = true,
            blockInstallersAndStore = true,
            allowEmergencyAndDialer = true
        )
        assertTrue(blocked is GuardDecision.Lock)
        assertEquals(LockReason.NOT_ALLOWLISTED, (blocked as GuardDecision.Lock).reason)

        val allowed = ProtectedTargets.evaluateAccess(
            targetPackage = "com.android.calculator2",
            className = "Calculator",
            windowTextSample = "",
            ownPackageName = "com.aistudio.safaallowlist.krmqvx",
            defaultLauncherPackages = setOf("com.google.android.apps.nexuslauncher"),
            allowedPackages = setOf("com.android.calculator2"),
            guardEnabled = true,
            isTemporarilyUnlocked = false,
            temporarilyApprovedPackage = null,
            allowBasicSettings = true,
            blockInstallersAndStore = true,
            allowEmergencyAndDialer = true
        )
        assertEquals(GuardDecision.Allow, allowed)
    }

    @Test
    fun installerAndPlayStore_areBlockedUnlessAdminPaused() {
        val installerDecision = ProtectedTargets.evaluateAccess(
            targetPackage = "com.google.android.packageinstaller",
            className = "InstallStart",
            windowTextSample = "Install",
            ownPackageName = "com.aistudio.safaallowlist.krmqvx",
            defaultLauncherPackages = emptySet(),
            allowedPackages = setOf("com.google.android.packageinstaller"),
            guardEnabled = true,
            isTemporarilyUnlocked = false,
            temporarilyApprovedPackage = null,
            allowBasicSettings = true,
            blockInstallersAndStore = true,
            allowEmergencyAndDialer = true
        )
        assertEquals(LockReason.INSTALLER_BLOCKED, (installerDecision as GuardDecision.Lock).reason)

        val storeDecision = ProtectedTargets.evaluateAccess(
            targetPackage = "com.android.vending",
            className = "AssetBrowserActivity",
            windowTextSample = "Play Store",
            ownPackageName = "com.aistudio.safaallowlist.krmqvx",
            defaultLauncherPackages = emptySet(),
            allowedPackages = setOf("com.android.vending"),
            guardEnabled = true,
            isTemporarilyUnlocked = false,
            temporarilyApprovedPackage = null,
            allowBasicSettings = true,
            blockInstallersAndStore = true,
            allowEmergencyAndDialer = true
        )
        assertEquals(LockReason.PLAY_STORE_BLOCKED, (storeDecision as GuardDecision.Lock).reason)
    }

    @Test
    fun settingsAntiTamper_blocksDangerousSubscreensButAllowsWifiWhenEnabled() {
        val dangerous = ProtectedTargets.evaluateAccess(
            targetPackage = "com.android.settings",
            className = "com.android.settings.applications.InstalledAppDetails",
            windowTextSample = "Safa Allowlist Guard Force Stop Uninstall",
            ownPackageName = "com.aistudio.safaallowlist.krmqvx",
            defaultLauncherPackages = emptySet(),
            allowedPackages = emptySet(),
            guardEnabled = true,
            isTemporarilyUnlocked = false,
            temporarilyApprovedPackage = null,
            allowBasicSettings = true,
            blockInstallersAndStore = true,
            allowEmergencyAndDialer = true
        )
        assertEquals(LockReason.SELF_TAMPER_PROTECTION, (dangerous as GuardDecision.Lock).reason)

        val wifiAllowed = ProtectedTargets.evaluateAccess(
            targetPackage = "com.android.settings",
            className = "com.android.settings.wifi.WifiSettings",
            windowTextSample = "Wi-Fi Connected",
            ownPackageName = "com.aistudio.safaallowlist.krmqvx",
            defaultLauncherPackages = emptySet(),
            allowedPackages = emptySet(),
            guardEnabled = true,
            isTemporarilyUnlocked = false,
            temporarilyApprovedPackage = null,
            allowBasicSettings = true,
            blockInstallersAndStore = true,
            allowEmergencyAndDialer = true
        )
        assertEquals(GuardDecision.Allow, wifiAllowed)
    }
}
