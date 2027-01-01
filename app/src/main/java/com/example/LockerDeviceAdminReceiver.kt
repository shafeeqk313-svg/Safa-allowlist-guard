package com.example

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent

/**
 * DeviceAdminReceiver to resist casual uninstallation of Safa Allowlist Guard.
 */
class LockerDeviceAdminReceiver : DeviceAdminReceiver() {

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        return "Administrator PIN required. Deactivating Safa Allowlist Guard weakens student device protection."
    }

    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
        AllowlistRepository.getInstance(context)
            .logBlockedAttempt(context.packageName, "DEVICE_ADMIN_ENABLED")
    }

    override fun onDisabled(context: Context, intent: Intent) {
        super.onDisabled(context, intent)
        AllowlistRepository.getInstance(context)
            .logBlockedAttempt(context.packageName, "DEVICE_ADMIN_DISABLED")
    }
}
