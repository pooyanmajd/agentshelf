package com.agentshelf.app.viewmodel

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.agentshelf.app.data.AgentShelfRepository
import com.agentshelf.app.install.ApkInstaller
import com.agentshelf.app.install.InstallPermissionRequiredException
import com.agentshelf.app.install.InstallOutcome
import com.agentshelf.app.install.InstallOutcomeBus
import com.agentshelf.app.install.InstallResultReceiver
import com.agentshelf.app.model.CatalogRelease
import com.agentshelf.app.model.CatalogSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.security.MessageDigest

data class InstalledAppState(
    val packageName: String,
    val versionCode: Long,
    val versionName: String,
    val signerSha256: Set<String>,
)

internal fun isCurrentInstall(installed: InstalledAppState?, release: CatalogRelease): Boolean =
    installed != null &&
        installed.versionCode >= release.versionCode &&
        release.signerSha256 in installed.signerSha256

data class LibraryUiState(
    val catalog: CatalogSnapshot = CatalogSnapshot(),
    val installingReleaseId: String? = null,
    val installOutcome: InstallOutcome? = null,
    val message: String? = null,
    val installedApps: Map<String, InstalledAppState> = emptyMap(),
)

class LibraryViewModel(
    private val repository: AgentShelfRepository,
    private val installer: ApkInstaller,
    private val appContext: Context,
) : ViewModel() {
    private val installing = MutableStateFlow<String?>(null)
    private val message = MutableStateFlow<String?>(null)
    private val installedApps = MutableStateFlow<Map<String, InstalledAppState>>(emptyMap())
    private val savedOutcome = appContext.getSharedPreferences(InstallResultReceiver.PREFERENCES, Context.MODE_PRIVATE)
        .let { preferences ->
            val status = preferences.getString(InstallResultReceiver.LAST_STATUS, null)
            MutableStateFlow(
                status?.let {
                    InstallOutcome(it, preferences.getString(InstallResultReceiver.LAST_MESSAGE, it).orEmpty())
                },
            )
        }
    private val outcome = combine(savedOutcome, InstallOutcomeBus.current) { saved, live -> live ?: saved }
    val uiState = combine(repository.catalog, installing, outcome, message, installedApps) {
            catalog, installing, outcome, message, installedApps ->
        LibraryUiState(catalog, installing, outcome, message, installedApps)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState())

    init {
        viewModelScope.launch {
            repository.catalog.collect { refreshInstalled() }
        }
        viewModelScope.launch {
            InstallOutcomeBus.current.collect { if (it != null) refreshInstalled() }
        }
        viewModelScope.launch { repository.refreshCatalog() }
    }

    private fun refreshInstalled() {
        val packages = repository.catalog.value.releases.map { it.packageName }.distinct()
        installedApps.value = packages.mapNotNull { packageName ->
            runCatching {
                val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    PackageManager.GET_SIGNING_CERTIFICATES
                } else {
                    @Suppress("DEPRECATION")
                    PackageManager.GET_SIGNATURES
                }
                val info = appContext.packageManager.getPackageInfo(packageName, flags)
                InstalledAppState(
                    packageName = packageName,
                    versionCode = androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(info),
                    versionName = info.versionName.orEmpty(),
                    signerSha256 = signingDigests(info),
                )
            }.getOrNull()?.let { it.packageName to it }
        }.toMap()
    }

    @Suppress("DEPRECATION")
    private fun signingDigests(info: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.signingCertificateHistory ?: info.signingInfo?.apkContentsSigners
        } else {
            info.signatures
        }
        return signatures.orEmpty().map { signature ->
            MessageDigest.getInstance("SHA-256").digest(signature.toByteArray())
                .joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    fun launch(release: CatalogRelease) {
        val intent = appContext.packageManager.getLaunchIntentForPackage(release.packageName)
        if (intent == null) {
            message.value = "No launch activity is available for ${release.packageName}."
        } else {
            appContext.startActivity(intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun manage(release: CatalogRelease) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${release.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { appContext.startActivity(intent) }
            .onFailure { message.value = "Could not open Android app settings." }
    }

    fun install(release: CatalogRelease) {
        if (installing.value != null) return
        viewModelScope.launch {
            installing.value = release.id
            repository.downloadRelease(release)
                .onSuccess { apk ->
                    runCatching { installer.install(apk) }
                        .onSuccess { message.value = "Android will ask you to confirm the install." }
                        .onFailure { error ->
                            if (error is InstallPermissionRequiredException) {
                                val intent = Intent(
                                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                    Uri.parse("package:${appContext.packageName}"),
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                runCatching { appContext.startActivity(intent) }
                                message.value = "Allow installs from AgentShelf in Android Settings, then try again."
                            } else {
                                message.value = error.message ?: "Could not start install"
                            }
                        }
                }
                .onFailure { message.value = it.message ?: "Could not download release" }
            installing.value = null
        }
    }
    fun refresh() { viewModelScope.launch { repository.refreshCatalog() } }
    fun clearMessage() { message.value = null }
}
