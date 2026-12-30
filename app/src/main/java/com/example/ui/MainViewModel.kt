package com.example.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.NetworkInfo
import com.example.data.PendingDeleteRequest
import com.example.data.UpdateChecker
import com.example.data.UpdateInfo
import com.example.model.MediaCategory
import com.example.model.MediaItem
import com.example.model.MediaStats
import com.example.model.PairedClientInfo
import com.example.model.PermissionState
import com.example.model.ServerConfig
import com.example.model.ServerRuntimeStatus
import com.example.service.MediaServerService
import com.example.service.ScreenMirrorManager
import com.example.service.ServerRuntimeHolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class AirMediaUiState(
    val serverStatus: ServerRuntimeStatus = ServerRuntimeStatus.Stopped,
    val config: ServerConfig = ServerConfig(),
    val networkInfo: NetworkInfo = NetworkInfo(),
    val mediaStats: MediaStats = MediaStats(),
    val permissionState: PermissionState = PermissionState.DENIED,
    val notificationPermissionGranted: Boolean = true,
    val batteryOptimizationIgnored: Boolean = false,
    val activeClients: List<PairedClientInfo> = emptyList(),
    val uptimeTickMs: Long = System.currentTimeMillis(),
    val mediaPreviewItems: List<MediaItem> = emptyList(),
    val selectedMediaCategory: MediaCategory? = null,
    val isLoadingMedia: Boolean = false,
    val hasAttemptedAutoStart: Boolean = false,
    val pendingDeletes: List<PendingDeleteRequest> = emptyList(),
    val updateInfo: UpdateInfo? = null,
    val updateChecking: Boolean = false,
    val updateMessage: String? = null,
    val updateDismissed: Boolean = false,
    val screenMirrorActive: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val mediaRepo = ServerRuntimeHolder.getMediaRepository(appContext)
    private val prefs = ServerRuntimeHolder.getPreferences(appContext)
    private val networkMonitor = ServerRuntimeHolder.getNetworkMonitor(appContext)
    private val pairingManager = ServerRuntimeHolder.pairingManager

    private val _uiState = MutableStateFlow(AirMediaUiState())
    val uiState: StateFlow<AirMediaUiState> = _uiState.asStateFlow()

    init {
        networkMonitor.startMonitoring()
        refreshSystemSnapshot()
        checkForUpdate(manual = false)
        viewModelScope.launch {
            ScreenMirrorManager.active.collect { active ->
                _uiState.update { it.copy(screenMirrorActive = active) }
            }
        }

        viewModelScope.launch {
            ServerRuntimeHolder.status.collect { status ->
                _uiState.update { it.copy(serverStatus = status) }
            }
        }

        viewModelScope.launch {
            mediaRepo.pendingDeletes.collect { pending ->
                _uiState.update { it.copy(pendingDeletes = pending) }
            }
        }

        viewModelScope.launch {
            pairingManager.clientsFlow.collect { clients ->
                _uiState.update { it.copy(activeClients = clients) }
            }
        }

        viewModelScope.launch {
            networkMonitor.networkInfo.collect { info ->
                _uiState.update { it.copy(networkInfo = info) }
            }
        }

        viewModelScope.launch {
            prefs.configFlow.collect { config ->
                val foldersChanged = ServerRuntimeHolder.latestConfig.documentFolderUris != config.documentFolderUris
                ServerRuntimeHolder.latestConfig = config
                val shouldAutoStart = config.autoStartOnLaunch && !_uiState.value.hasAttemptedAutoStart
                _uiState.update { it.copy(config = config, hasAttemptedAutoStart = true) }
                if (foldersChanged) {
                    refreshMediaLibrary()
                }
                if (shouldAutoStart &&
                    _uiState.value.serverStatus is ServerRuntimeStatus.Stopped &&
                    (mediaRepo.hasAnyMediaAccess() || config.documentFolderUris.isNotEmpty()) &&
                    networkMonitor.refresh().ipv4Address != null
                ) {
                    MediaServerService.start(appContext)
                }
            }
        }

        // Uptime ticker while server is active
        viewModelScope.launch {
            while (true) {
                delay(1000L)
                if (_uiState.value.serverStatus is ServerRuntimeStatus.Running) {
                    _uiState.update { it.copy(uptimeTickMs = System.currentTimeMillis()) }
                }
            }
        }
    }

    fun refreshSystemSnapshot() {
        val permState = mediaRepo.checkMediaPermissionState()
        val notifGranted = mediaRepo.hasNotificationPermission()
        val netInfo = networkMonitor.refresh()
        val batteryIgnored = isIgnoringBatteryOptimizations()

        _uiState.update {
            it.copy(
                permissionState = permState,
                notificationPermissionGranted = notifGranted,
                networkInfo = netInfo,
                batteryOptimizationIgnored = batteryIgnored,
                activeClients = pairingManager.getActiveClients()
            )
        }

        if (permState != PermissionState.DENIED || ServerRuntimeHolder.latestConfig.documentFolderUris.isNotEmpty()) {
            refreshMediaLibrary()
        }
    }

    fun refreshMediaLibrary(category: MediaCategory? = _uiState.value.selectedMediaCategory) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMedia = true, selectedMediaCategory = category) }
            val (stats, preview) = withContext(Dispatchers.IO) {
                val st = mediaRepo.getMediaStats()
                val page = mediaRepo.queryMedia(
                    typeFilter = category,
                    sort = "date",
                    order = "desc",
                    page = 1,
                    limit = 50
                )
                st to page.items
            }
            _uiState.update {
                it.copy(
                    mediaStats = stats,
                    mediaPreviewItems = preview,
                    isLoadingMedia = false
                )
            }
        }
    }

    fun selectMediaCategory(category: MediaCategory?) {
        refreshMediaLibrary(category)
    }

    fun requiredMediaPermissions(): Array<String> = mediaRepo.requiredMediaPermissions()

    fun startServer() {
        refreshSystemSnapshot()
        if (!mediaRepo.hasAnyMediaAccess() && ServerRuntimeHolder.latestConfig.documentFolderUris.isEmpty()) {
            ServerRuntimeHolder.updateStatus(ServerRuntimeStatus.PermissionRequired)
            return
        }
        val netInfo = networkMonitor.refresh()
        if (netInfo.ipv4Address.isNullOrBlank()) {
            ServerRuntimeHolder.updateStatus(ServerRuntimeStatus.WifiDisconnected)
            return
        }
        MediaServerService.start(appContext)
    }

    fun stopServer() {
        MediaServerService.stop(appContext)
    }

    fun regenerateCredentials() {
        val status = _uiState.value.serverStatus
        if (status is ServerRuntimeStatus.Running) {
            MediaServerService.regenerateCredentials(appContext)
        } else {
            pairingManager.regenerateCredentials()
        }
    }

    fun revokeClient(clientId: String) {
        pairingManager.revokeClient(clientId)
    }

    fun revokeAllClients() {
        pairingManager.revokeAllClients()
    }

    fun updatePort(port: Int) {
        viewModelScope.launch {
            prefs.updatePort(port)
        }
    }

    fun updateAutoStart(enabled: Boolean) {
        viewModelScope.launch {
            prefs.updateAutoStart(enabled)
        }
    }

    fun updateTokenExpiryHours(hours: Int) {
        viewModelScope.launch {
            prefs.updateTokenExpiryHours(hours)
        }
    }

    fun updateAllowedCorsOrigins(origins: String) {
        viewModelScope.launch {
            prefs.updateAllowedCorsOrigins(origins)
        }
    }

    fun updateAllowGitHubPages(allowed: Boolean) {
        viewModelScope.launch {
            prefs.updateAllowGitHubPages(allowed)
        }
    }

    fun checkForUpdate(manual: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(updateChecking = true) }
            val info = UpdateChecker.checkForUpdate()
            _uiState.update {
                it.copy(
                    updateChecking = false,
                    updateInfo = info,
                    updateDismissed = if (info != null && manual) false else it.updateDismissed,
                    updateMessage = when {
                        info != null -> "New version ${info.versionName} is available."
                        manual -> "You already have the latest version."
                        else -> it.updateMessage
                    }
                )
            }
        }
    }

    fun dismissUpdate() {
        _uiState.update { it.copy(updateDismissed = true) }
    }

    fun dismissPendingDelete(id: Long) {
        mediaRepo.dismissPendingDelete(id)
    }

    fun onPendingDeleteResult(id: Long, confirmed: Boolean) {
        if (confirmed) {
            mediaRepo.onPendingDeleteConfirmed(id)
        } else {
            mediaRepo.dismissPendingDelete(id)
        }
        refreshMediaLibrary()
    }

    fun addDocumentFolder(treeUri: Uri) {
        try {
            // Read + write, so PDFs/documents can also be deleted from the dashboard.
            appContext.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        } catch (_: SecurityException) {
            // Some providers may not support persistable flags; still store for current access if readable
        }
        viewModelScope.launch {
            prefs.addDocumentFolderUri(treeUri.toString())
        }
    }

    fun removeDocumentFolder(uriString: String) {
        try {
            appContext.contentResolver.releasePersistableUriPermission(
                Uri.parse(uriString),
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        } catch (_: Exception) {
            // Ignore if permission was already revoked externally
        }
        viewModelScope.launch {
            prefs.removeDocumentFolderUri(uriString)
        }
    }

    fun clearThumbnailCache() {
        mediaRepo.clearThumbnailCache()
    }

    private fun isIgnoringBatteryOptimizations(): Boolean {
        return try {
            val pm = appContext.getSystemService(Context.POWER_SERVICE) as PowerManager
            pm.isIgnoringBatteryOptimizations(appContext.packageName)
        } catch (_: Exception) {
            false
        }
    }

    override fun onCleared() {
        super.onCleared()
        if (_uiState.value.serverStatus !is ServerRuntimeStatus.Running) {
            networkMonitor.stopMonitoring()
        }
    }
}
