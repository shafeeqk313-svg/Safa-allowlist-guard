package com.example

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Real-time AccessibilityService monitoring foreground window changes offline.
 * Immediately launches LockOverlayActivity whenever a non-allowlisted app,
 * package installer, Play Store, or protected Settings screen comes to the foreground.
 */
class AllowlistAccessibilityService : AccessibilityService() {

    private lateinit var repository: AllowlistRepository
    private var lastLockedPackage: String = ""
    private var lastLockTriggerTimeMs: Long = 0L
    private var lastContentScanTimeMs: Long = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        repository = AllowlistRepository.getInstance(applicationContext)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (!::repository.isInitialized) {
            repository = AllowlistRepository.getInstance(applicationContext)
        }

        val eventPkg = event.packageName?.toString() ?: return
        val eventType = event.eventType

        // Throttle heavy content scans to Settings screens only
        if (eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            if (eventPkg !in ProtectedTargets.SETTINGS_PACKAGES) return
            val now = System.currentTimeMillis()
            if (now - lastContentScanTimeMs < CONTENT_SCAN_THROTTLE_MS) return
            lastContentScanTimeMs = now
        } else if (eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            return
        }

        val state = repository.state.value
        if (!state.isPinConfigured) return

        val className = event.className?.toString().orEmpty()
        val textSample = collectWindowTextSample(event, eventPkg)

        val decision = ProtectedTargets.evaluateAccess(
            targetPackage = eventPkg,
            className = className,
            windowTextSample = textSample,
            ownPackageName = packageName,
            defaultLauncherPackages = repository.getDefaultLauncherPackages(),
            allowedPackages = state.allowedPackages,
            guardEnabled = state.guardEnabled,
            isTemporarilyUnlocked = state.isTemporarilyUnlocked(),
            temporarilyApprovedPackage = repository.getActiveTemporaryPackagePass(),
            allowBasicSettings = state.allowBasicSettings,
            blockInstallersAndStore = state.blockInstallersAndStore,
            allowEmergencyAndDialer = state.allowEmergencyAndDialer
        )

        if (decision is ProtectedTargets.GuardDecision.Lock) {
            val now = System.currentTimeMillis()
            val isDuplicateBounce = decision.targetPackage == lastLockedPackage &&
                (now - lastLockTriggerTimeMs) < LOCK_DEBOUNCE_MS
            if (isDuplicateBounce) return

            lastLockedPackage = decision.targetPackage
            lastLockTriggerTimeMs = now

            repository.logBlockedAttempt(decision.targetPackage, decision.reason.name)

            // Push high-risk tamper/installer screens back to Home first so students cannot peek behind overlay
            if (decision.reason == ProtectedTargets.LockReason.SELF_TAMPER_PROTECTION ||
                decision.reason == ProtectedTargets.LockReason.INSTALLER_BLOCKED ||
                decision.reason == ProtectedTargets.LockReason.PROTECTED_SETTINGS
            ) {
                performGlobalAction(GLOBAL_ACTION_HOME)
            }

            launchLockOverlay(decision)
        } else if (eventPkg in repository.getDefaultLauncherPackages()) {
            // Reset debounce once user cleanly reaches launcher home
            lastLockedPackage = ""
        }
    }

    private fun launchLockOverlay(decision: ProtectedTargets.GuardDecision.Lock) {
        val label = if (decision.reason == ProtectedTargets.LockReason.NOT_ALLOWLISTED) {
            repository.resolveAppLabel(decision.targetPackage)
        } else {
            decision.detailLabel
        }
        val intent = Intent(this, LockOverlayActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
            )
            putExtra(LockOverlayActivity.EXTRA_TARGET_PACKAGE, decision.targetPackage)
            putExtra(LockOverlayActivity.EXTRA_TARGET_LABEL, label)
            putExtra(LockOverlayActivity.EXTRA_LOCK_REASON, decision.reason.name)
        }
        runCatching { startActivity(intent) }
    }

    private fun collectWindowTextSample(event: AccessibilityEvent, eventPkg: String): String {
        val builder = StringBuilder()
        event.text.forEach { cs ->
            if (!cs.isNullOrBlank()) builder.append(cs).append(' ')
        }
        if (eventPkg in ProtectedTargets.SETTINGS_PACKAGES) {
            val root = rootInActiveWindow
            if (root != null) {
                appendNodeTextLimited(root, builder, depth = 0, remaining = intArrayOf(32))
            }
        }
        return builder.toString()
    }

    private fun appendNodeTextLimited(
        node: AccessibilityNodeInfo?,
        builder: StringBuilder,
        depth: Int,
        remaining: IntArray
    ) {
        if (node == null || depth > 5 || remaining[0] <= 0) return
        val text = node.text
        if (!text.isNullOrBlank()) {
            builder.append(text).append(' ')
            remaining[0]--
        }
        val desc = node.contentDescription
        if (!desc.isNullOrBlank()) {
            builder.append(desc).append(' ')
            remaining[0]--
        }
        for (i in 0 until node.childCount) {
            if (remaining[0] <= 0) break
            appendNodeTextLimited(node.getChild(i), builder, depth + 1, remaining)
        }
    }

    override fun onInterrupt() {
        // No continuous audio or speech resources to clean up
    }

    companion object {
        private const val LOCK_DEBOUNCE_MS = 650L
        private const val CONTENT_SCAN_THROTTLE_MS = 280L
    }
}
