package com.agentshelf.app.install

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import com.agentshelf.app.model.DownloadedApk

class InstallPermissionRequiredException :
    SecurityException("Install permission is required")

class ApkInstaller(private val context: Context) {
    fun install(apk: DownloadedApk): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            throw InstallPermissionRequiredException()
        }
        val installer = context.packageManager.packageInstaller
        val parameters = PackageInstaller.SessionParams(
            PackageInstaller.SessionParams.MODE_FULL_INSTALL,
        ).apply {
            setAppPackageName(apk.packageName)
        }
        val sessionId = installer.createSession(parameters)
        try {
            installer.openSession(sessionId).use { session ->
                session.openWrite("agentshelf.apk", 0, apk.bytes.size.toLong()).use { output ->
                    output.write(apk.bytes)
                    session.fsync(output)
                }
                val statusIntent = Intent(context, InstallResultReceiver::class.java)
                    .setAction(InstallResultReceiver.ACTION_INSTALL_STATUS)
                val mutability = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                val pendingIntent = PendingIntent.getBroadcast(
                    context,
                    sessionId,
                    statusIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or mutability,
                )
                session.commit(pendingIntent.intentSender)
            }
        } catch (error: Exception) {
            abandon(sessionId)
            throw error
        }
        return sessionId
    }

    fun abandon(sessionId: Int) {
        runCatching { context.packageManager.packageInstaller.abandonSession(sessionId) }
    }
}
