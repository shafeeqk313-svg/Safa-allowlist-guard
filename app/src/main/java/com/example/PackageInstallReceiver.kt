package com.example

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * BroadcastReceiver ensuring newly installed or updated apps immediately enter the locked state
 * when "Auto-Lock Newly Installed Apps" is enabled (default).
 */
class PackageInstallReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_PACKAGE_ADDED && action != Intent.ACTION_PACKAGE_REPLACED) {
            return
        }

        val packageName = intent.data?.schemeSpecificPart ?: return
        val isReplacing = intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)
        val pendingResult = goAsync()
        val repository = AllowlistRepository.getInstance(context.applicationContext)

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                repository.handlePackageInstalledOrReplaced(
                    packageName = packageName,
                    isReplaced = action == Intent.ACTION_PACKAGE_REPLACED || isReplacing
                )
            } finally {
                pendingResult.finish()
            }
        }
    }
}
