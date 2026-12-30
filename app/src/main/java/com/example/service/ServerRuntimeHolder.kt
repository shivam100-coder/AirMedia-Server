package com.example.service

import android.content.Context
import com.example.data.MediaRepository
import com.example.data.NetworkMonitor
import com.example.data.ServerPreferences
import com.example.model.ServerConfig
import com.example.model.ServerRuntimeStatus
import com.example.security.PairingManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object ServerRuntimeHolder {
    private val _status = MutableStateFlow<ServerRuntimeStatus>(ServerRuntimeStatus.Stopped)
    val status: StateFlow<ServerRuntimeStatus> = _status.asStateFlow()

    val pairingManager = PairingManager()

    @Volatile
    private var mediaRepository: MediaRepository? = null

    @Volatile
    private var serverPreferences: ServerPreferences? = null

    @Volatile
    private var networkMonitor: NetworkMonitor? = null

    @Volatile
    var latestConfig: ServerConfig = ServerConfig()

    fun getMediaRepository(context: Context): MediaRepository {
        return mediaRepository ?: synchronized(this) {
            mediaRepository ?: MediaRepository(
                context = context.applicationContext,
                documentFoldersProvider = { latestConfig.documentFolderUris }
            ).also { mediaRepository = it }
        }
    }

    fun getPreferences(context: Context): ServerPreferences {
        return serverPreferences ?: synchronized(this) {
            serverPreferences ?: ServerPreferences(context.applicationContext).also { serverPreferences = it }
        }
    }

    fun getNetworkMonitor(context: Context): NetworkMonitor {
        return networkMonitor ?: synchronized(this) {
            networkMonitor ?: NetworkMonitor(context.applicationContext).also { networkMonitor = it }
        }
    }

    fun updateStatus(newStatus: ServerRuntimeStatus) {
        _status.value = newStatus
    }
}
