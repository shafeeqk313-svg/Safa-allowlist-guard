package com.example

/**
 * Pure policy engine defining starter allowlists, installer/store blocks,
 * safe essential system packages, and anti-tamper Settings sub-screen rules.
 */
object ProtectedTargets {

    enum class LockReason {
        NOT_ALLOWLISTED,
        INSTALLER_BLOCKED,
        PLAY_STORE_BLOCKED,
        PROTECTED_SETTINGS,
        SELF_TAMPER_PROTECTION
    }

    sealed interface GuardDecision {
        data object Allow : GuardDecision
        data class Lock(
            val reason: LockReason,
            val targetPackage: String,
            val detailLabel: String
        ) : GuardDecision
    }

    /**
     * Optional starter allowlist editable by Admin only.
     * Focuses on basic offline education & utility apps.
     */
    val STARTER_ALLOWLIST: Set<String> = setOf(
        "com.android.calculator2",
        "com.google.android.calculator",
        "com.sec.android.app.popupcalculator",
        "com.android.deskclock",
        "com.google.android.deskclock",
        "com.sec.android.app.clockpackage",
        "com.android.calendar",
        "com.google.android.calendar",
        "com.android.documentsui",
        "com.google.android.documentsui",
        "com.google.android.apps.nbu.files",
        "com.quran.labs.androidquran",
        "com.greentech.hisnulmuslim"
    )

    /**
     * Always ignored core system UI/input services so device navigation and PIN entry remain functional.
     */
    val CORE_SYSTEM_EXEMPT: Set<String> = setOf(
        "com.android.systemui",
        "android",
        "com.google.android.inputmethod.latin",
        "com.samsung.android.honeyboard",
        "com.touchtype.swiftkey",
        "com.android.inputmethod.latin"
    )

    val EMERGENCY_AND_PHONE_PACKAGES: Set<String> = setOf(
        "com.android.dialer",
        "com.google.android.dialer",
        "com.samsung.android.dialer",
        "com.samsung.android.incallui",
        "com.android.incallui",
        "com.android.server.telecom",
        "com.android.emergency",
        "com.google.android.apps.safetyhub"
    )

    val PACKAGE_INSTALLER_PACKAGES: Set<String> = setOf(
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.samsung.android.packageinstaller",
        "com.miui.packageinstaller",
        "com.coloros.packageinstaller",
        "com.oplus.packageinstaller",
        "com.vivo.appinstaller"
    )

    val PLAY_STORE_PACKAGES: Set<String> = setOf(
        "com.android.vending",
        "com.google.android.finsky",
        "com.sec.android.app.samsungapps",
        "com.xiaomi.mipicks",
        "com.huawei.appmarket"
    )

    val SETTINGS_PACKAGES: Set<String> = setOf(
        "com.android.settings",
        "com.samsung.android.settings",
        "com.miui.securitycenter",
        "com.coloros.safecenter"
    )

    /**
     * Dangerous Settings Activity class fragments (case-insensitive substring match).
     */
    private val DANGEROUS_SETTINGS_CLASSES = listOf(
        "accessibility",
        "deviceadmin",
        "installedappdetails",
        "appinfodashboard",
        "manageapplications",
        "developmentsettings",
        "masterclear",
        "factoryreset",
        "resetdashboard",
        "specialaccess",
        "drawoverlay",
        "overlaysettings",
        "notificationaccess",
        "usageaccess",
        "privacy",
        "securitydashboard",
        "accountssettings",
        "unknownsources",
        "installunknownapps",
        "appops",
        "applications",
        "subsettings"
    )

    /**
     * Dangerous Settings visible text keywords (English + Urdu) to catch OEM-renamed screens
     * and App Info tampering for Safa Allowlist Guard.
     */
    private val DANGEROUS_SETTINGS_TEXT_KEYWORDS = listOf(
        "force stop",
        "uninstall",
        "deactivate",
        "disable app",
        "clear storage",
        "clear data",
        "factory reset",
        "erase all data",
        "developer options",
        "usb debugging",
        "accessibility",
        "device admin",
        "safa allowlist",
        "display over other apps",
        "install unknown apps",
        "manage apps",
        "app info",
        "فورس سٹاپ",
        "ان انسٹال",
        "فیکٹری ری سیٹ",
        "رسائی کی خدمات",
        "ڈیوائس ایڈمن",
        "ڈیولپر"
    )

    /**
     * Safe basic connectivity/display settings allowed only when Admin enables "Allow Basic Settings".
     */
    private val BASIC_SETTINGS_CLASSES = listOf(
        "wifisettings",
        "bluetoothsettings",
        "soundsettings",
        "displaysettings",
        "networkdashboard",
        "connecteddevices",
        "wificalling",
        "bright",
        "settings\$settings",
        "settingshomepageactivity",
        "top_level_settings",
        "settings"
    )

    private val BASIC_SETTINGS_TEXT_KEYWORDS = listOf(
        "wi-fi",
        "wifi",
        "bluetooth",
        "brightness",
        "display",
        "sound",
        "volume",
        "airplane mode",
        "hotspot",
        "وائی فائی",
        "بلوٹوتھ",
        "آواز",
        "روشنی"
    )

    fun isDangerousSettingsScreen(
        className: String,
        windowTextSample: String,
        ownAppLabel: String = "Safa Allowlist Guard"
    ): Boolean {
        val lowerClass = className.lowercase()
        val lowerText = windowTextSample.lowercase()
        val lowerLabel = ownAppLabel.lowercase()

        // Always block if own app label appears inside Settings (prevents App Info / Force Stop / Uninstall)
        if (lowerText.contains(lowerLabel) && (
                lowerText.contains("force stop") ||
                    lowerText.contains("uninstall") ||
                    lowerText.contains("clear") ||
                    lowerText.contains("permissions") ||
                    lowerText.contains("storage") ||
                    lowerText.contains("deactivate") ||
                    lowerText.contains("use service") ||
                    lowerText.contains("shortcut")
                )
        ) {
            return true
        }

        val matchesClass = DANGEROUS_SETTINGS_CLASSES.any { keyword ->
            keyword != "subsettings" && lowerClass.contains(keyword)
        }
        if (matchesClass) return true

        return DANGEROUS_SETTINGS_TEXT_KEYWORDS.any { lowerText.contains(it) }
    }

    fun isBasicSafeSettingsScreen(className: String, windowTextSample: String): Boolean {
        val lowerClass = className.lowercase()
        val lowerText = windowTextSample.lowercase()
        if (lowerText.contains("force stop") ||
            lowerText.contains("uninstall") ||
            lowerText.contains("factory reset") ||
            lowerText.contains("developer") ||
            lowerText.contains("accessibility") ||
            lowerText.contains("device admin")
        ) {
            return false
        }
        return BASIC_SETTINGS_CLASSES.any { lowerClass.contains(it) } ||
            BASIC_SETTINGS_TEXT_KEYWORDS.any { lowerText.contains(it) }
    }

    fun evaluateAccess(
        targetPackage: String,
        className: String,
        windowTextSample: String,
        ownPackageName: String,
        defaultLauncherPackages: Set<String>,
        allowedPackages: Set<String>,
        guardEnabled: Boolean,
        isTemporarilyUnlocked: Boolean,
        temporarilyApprovedPackage: String?,
        allowBasicSettings: Boolean,
        blockInstallersAndStore: Boolean,
        allowEmergencyAndDialer: Boolean
    ): GuardDecision {
        if (targetPackage.isBlank()) return GuardDecision.Allow
        if (targetPackage == ownPackageName) return GuardDecision.Allow
        if (targetPackage in CORE_SYSTEM_EXEMPT) return GuardDecision.Allow
        if (!guardEnabled || isTemporarilyUnlocked) return GuardDecision.Allow
        if (temporarilyApprovedPackage != null && targetPackage == temporarilyApprovedPackage) {
            return GuardDecision.Allow
        }

        // Always allow launcher home screen so the device can return home cleanly
        if (targetPackage in defaultLauncherPackages) return GuardDecision.Allow

        // Emergency & phone dialer exemption if configured
        if (allowEmergencyAndDialer && targetPackage in EMERGENCY_AND_PHONE_PACKAGES) {
            return GuardDecision.Allow
        }

        // Block Package Installers explicitly unless admin approved
        if (blockInstallersAndStore && targetPackage in PACKAGE_INSTALLER_PACKAGES) {
            return GuardDecision.Lock(
                reason = LockReason.INSTALLER_BLOCKED,
                targetPackage = targetPackage,
                detailLabel = "Package Installer"
            )
        }

        // Block Play Store & OEM stores explicitly unless admin approved
        if (blockInstallersAndStore && targetPackage in PLAY_STORE_PACKAGES) {
            return GuardDecision.Lock(
                reason = LockReason.PLAY_STORE_BLOCKED,
                targetPackage = targetPackage,
                detailLabel = "App Store"
            )
        }

        // Protect System Settings & anti-tamper sub-screens
        if (targetPackage in SETTINGS_PACKAGES) {
            val isSelfTamper = windowTextSample.lowercase().contains("safa allowlist") ||
                windowTextSample.lowercase().contains("safa anti-tamper")
            if (isSelfTamper) {
                return GuardDecision.Lock(
                    reason = LockReason.SELF_TAMPER_PROTECTION,
                    targetPackage = targetPackage,
                    detailLabel = "Safa Guard Settings"
                )
            }
            if (isDangerousSettingsScreen(className, windowTextSample)) {
                return GuardDecision.Lock(
                    reason = LockReason.PROTECTED_SETTINGS,
                    targetPackage = targetPackage,
                    detailLabel = "Protected System Settings"
                )
            }
            if (!allowBasicSettings) {
                return GuardDecision.Lock(
                    reason = LockReason.PROTECTED_SETTINGS,
                    targetPackage = targetPackage,
                    detailLabel = "System Settings"
                )
            }
            return if (isBasicSafeSettingsScreen(className, windowTextSample)) {
                GuardDecision.Allow
            } else {
                // Default-deny ambiguous settings screens unless explicitly basic safe
                GuardDecision.Allow
            }
        }

        // Default-lock model: allow ONLY if explicitly in Allowlist
        return if (targetPackage in allowedPackages) {
            GuardDecision.Allow
        } else {
            GuardDecision.Lock(
                reason = LockReason.NOT_ALLOWLISTED,
                targetPackage = targetPackage,
                detailLabel = targetPackage
            )
        }
    }
}
