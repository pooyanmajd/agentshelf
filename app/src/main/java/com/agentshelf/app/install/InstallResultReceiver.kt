package com.agentshelf.app.install

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build

class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_INSTALL_STATUS) return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
        val packageName = intent.getStringExtra(PackageInstaller.EXTRA_PACKAGE_NAME)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            @Suppress("DEPRECATION")
            val confirmation = if (Build.VERSION.SDK_INT >= 33) {
                intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
            } else {
                intent.getParcelableExtra(Intent.EXTRA_INTENT) as? Intent
            }
            if (confirmation != null) {
                context.startActivity(confirmation.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            InstallOutcomeBus.publish(
                InstallOutcome("USER_CONFIRMATION", "Android is asking you to confirm this install.", packageName),
            )
            return
        }
        val label = when (status) {
            PackageInstaller.STATUS_SUCCESS -> "INSTALLED"
            PackageInstaller.STATUS_FAILURE_ABORTED -> "ABORTED"
            PackageInstaller.STATUS_FAILURE_BLOCKED -> "BLOCKED"
            PackageInstaller.STATUS_FAILURE_CONFLICT -> "CONFLICT"
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "INCOMPATIBLE"
            PackageInstaller.STATUS_FAILURE_INVALID -> "INVALID_APK"
            PackageInstaller.STATUS_FAILURE_STORAGE -> "STORAGE_ERROR"
            else -> "FAILED"
        }
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .edit()
            .putString(LAST_STATUS, label)
            .putString(LAST_MESSAGE, message)
            .apply()
        InstallOutcomeBus.publish(InstallOutcome(label, message.ifBlank { label }, packageName))
    }

    companion object {
        const val ACTION_INSTALL_STATUS = "com.agentshelf.app.INSTALL_STATUS"
        const val PREFERENCES = "install-results"
        const val LAST_STATUS = "last-status"
        const val LAST_MESSAGE = "last-message"
    }
}
