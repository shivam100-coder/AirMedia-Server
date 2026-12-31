package com.example.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.net.wifi.WifiManager
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.example.model.ServerConfig
import com.example.model.ServerRuntimeStatus
import com.example.server.CorsPolicy
import com.example.server.LocalMediaHttpServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.IOException
import java.net.URLEncoder

class MediaServerService : Service() {

    companion object {
        const val ACTION_START = "com.example.action.START_SERVER"
        const val ACTION_STOP = "com.example.action.STOP_SERVER"
        const val ACTION_REGENERATE_CREDENTIALS = "com.example.action.REGENERATE_CREDENTIALS"

        fun start(context: Context) {
            val intent = Intent(context, MediaServerService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, MediaServerService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }

        fun regenerateCredentials(context: Context) {
            val intent = Intent(context, MediaServerService::class.java).apply {
                action = ACTION_REGENERATE_CREDENTIALS
            }
            context.startService(intent)
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var networkWatchJob: Job? = null
    private var httpServer: LocalMediaHttpServer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var currentPort: Int = ServerConfig.DEFAULT_PORT
    private var startedAtMs: Long = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Keep streaming in the background even if the app is swiped away
        // or the screen is off. Only the Stop button/notification stops it.
        if (httpServer?.isRunning == true) {
            acquireWakeLock()
            updateNotification("Streaming over local Wi-Fi", null)
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopServerAndSelf()
                return START_NOT_STICKY
            }
            ACTION_REGENERATE_CREDENTIALS -> {
                val (token, pin) = ServerRuntimeHolder.pairingManager.regenerateCredentials()
                val current = ServerRuntimeHolder.status.value
                if (current is ServerRuntimeStatus.Running) {
                    ServerRuntimeHolder.updateStatus(
                        current.copy(
                            pairingToken = token,
                            pairingPin = pin,
                            pairingUrl = buildPairingUrl(current.serverUrl, token)
                        )
                    )
                }
                return START_STICKY
            }
            ACTION_START, null -> {
                enterForeground("Starting server…", null)
                startServer()
                return START_STICKY
            }
            else -> return START_NOT_STICKY
        }
    }

    private fun startServer() {
        val currentServer = httpServer
        if (currentServer != null && currentServer.isRunning) {
            refreshRunningStatus()
            return
        }

        ServerRuntimeHolder.updateStatus(ServerRuntimeStatus.Starting)

        serviceScope.launch {
            val prefs = ServerRuntimeHolder.getPreferences(this@MediaServerService)
            val config = prefs.configFlow.first()
            ServerRuntimeHolder.latestConfig = config
            currentPort = config.port

            val mediaRepo = ServerRuntimeHolder.getMediaRepository(this@MediaServerService)
            if (!mediaRepo.hasAnyMediaAccess()) {
                ServerRuntimeHolder.updateStatus(ServerRuntimeStatus.PermissionRequired)
                stopSelfCleanly()
                return@launch
            }

            val networkMonitor = ServerRuntimeHolder.getNetworkMonitor(this@MediaServerService)
            networkMonitor.startMonitoring()
            val netInfo = networkMonitor.refresh()
            val ip = netInfo.ipv4Address
            if (ip.isNullOrBlank()) {
                ServerRuntimeHolder.updateStatus(ServerRuntimeStatus.WifiDisconnected)
                stopSelfCleanly()
                return@launch
            }

            val pairingManager = ServerRuntimeHolder.pairingManager
            val token = pairingManager.pairingToken
            val pin = pairingManager.pairingPin
            startedAtMs = System.currentTimeMillis()

            val corsPolicy = CorsPolicy(
                customOriginsProvider = { ServerRuntimeHolder.latestConfig.allowedCorsOrigins },
                allowGitHubPagesProvider = { ServerRuntimeHolder.latestConfig.allowGitHubPagesWildcard },
                serverPortProvider = { currentPort }
            )

            val server = LocalMediaHttpServer(
                context = applicationContext,
                port = currentPort,
                mediaRepository = mediaRepo,
                pairingManager = pairingManager,
                tokenExpiryHoursProvider = { ServerRuntimeHolder.latestConfig.tokenExpiryHours },
                corsPolicy = corsPolicy,
                startedAtMs = startedAtMs
            )

            try {
                server.start()
                httpServer = server
                acquireWakeLock()

                val serverUrl = "http://$ip:$currentPort"
                val pairingUrl = buildPairingUrl(serverUrl, token)
                ServerRuntimeHolder.updateStatus(
                    ServerRuntimeStatus.Running(
                        ipAddress = ip,
                        port = currentPort,
                        serverUrl = serverUrl,
                        pairingUrl = pairingUrl,
                        pairingPin = pin,
                        pairingToken = token,
                        startedAtMs = startedAtMs
                    )
                )
                updateNotification("Streaming over local Wi-Fi", serverUrl)
                observeNetworkChanges()
            } catch (e: IOException) {
                releaseWakeLock()
                val msg = if (e.message?.contains("in use", ignoreCase = true) == true) {
                    "Port $currentPort is already in use. Choose another port in Settings."
                } else {
                    "Could not start server on port $currentPort: ${e.message ?: "unknown error"}"
                }
                ServerRuntimeHolder.updateStatus(ServerRuntimeStatus.Error(msg))
                stopSelfCleanly()
            } catch (e: Exception) {
                releaseWakeLock()
                ServerRuntimeHolder.updateStatus(
                    ServerRuntimeStatus.Error("Unexpected server error: ${e.message ?: "unknown"}")
                )
                stopSelfCleanly()
            }
        }
    }

    private fun observeNetworkChanges() {
        networkWatchJob?.cancel()
        val networkMonitor = ServerRuntimeHolder.getNetworkMonitor(this)
        networkWatchJob = serviceScope.launch {
            networkMonitor.networkInfo.collect { info ->
                val activeServer = httpServer ?: return@collect
                if (!activeServer.isRunning) return@collect

                val ip = info.ipv4Address
                if (ip.isNullOrBlank()) {
                    ServerRuntimeHolder.updateStatus(ServerRuntimeStatus.WifiDisconnected)
                    updateNotification("Wi-Fi disconnected — waiting to reconnect", null)
                } else {
                    val serverUrl = "http://$ip:$currentPort"
                    val pm = ServerRuntimeHolder.pairingManager
                    val token = pm.pairingToken
                    val pin = pm.pairingPin
                    ServerRuntimeHolder.updateStatus(
                        ServerRuntimeStatus.Running(
                            ipAddress = ip,
                            port = currentPort,
                            serverUrl = serverUrl,
                            pairingUrl = buildPairingUrl(serverUrl, token),
                            pairingPin = pin,
                            pairingToken = token,
                            startedAtMs = startedAtMs
                        )
                    )
                    updateNotification("Streaming over local Wi-Fi", serverUrl)
                }
            }
        }
    }

    private fun refreshRunningStatus() {
        val networkMonitor = ServerRuntimeHolder.getNetworkMonitor(this)
        val ip = networkMonitor.refresh().ipv4Address ?: return
        val serverUrl = "http://$ip:$currentPort"
        val pm = ServerRuntimeHolder.pairingManager
        ServerRuntimeHolder.updateStatus(
            ServerRuntimeStatus.Running(
                ipAddress = ip,
                port = currentPort,
                serverUrl = serverUrl,
                pairingUrl = buildPairingUrl(serverUrl, pm.pairingToken),
                pairingPin = pm.pairingPin,
                pairingToken = pm.pairingToken,
                startedAtMs = startedAtMs
            )
        )
    }

    private fun enterForeground(statusText: String, serverUrl: String?) {
        val notification = NotificationHelper.buildRunningNotification(this, statusText, serverUrl)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NotificationHelper.NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NotificationHelper.NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(statusText: String, serverUrl: String?) {
        val notification = NotificationHelper.buildRunningNotification(this, statusText, serverUrl)
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        manager.notify(NotificationHelper.NOTIFICATION_ID, notification)
    }

    private fun acquireWakeLock() {
        acquireWifiLock()
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "AirMediaServer::HttpWakeLock").apply {
            setReferenceCounted(false)
            // Bounded to 6 hours to align with modern Android foreground service guidelines
            acquire(6 * 60 * 60 * 1000L)
        }
    }

    private fun acquireWifiLock() {
        if (wifiLock?.isHeld == true) return
        try {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            @Suppress("DEPRECATION")
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }
            wifiLock = wm.createWifiLock(mode, "AirMediaServer::WifiLock").apply {
                setReferenceCounted(false)
                acquire()
            }
        } catch (_: Exception) {
        }
    }

    private fun releaseWifiLock() {
        try {
            if (wifiLock?.isHeld == true) wifiLock?.release()
        } catch (_: Exception) {
        } finally {
            wifiLock = null
        }
    }

    private fun releaseWakeLock() {
        releaseWifiLock()
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (_: Exception) {
        } finally {
            wakeLock = null
        }
    }

    private fun stopServerAndSelf() {
        networkWatchJob?.cancel()
        networkWatchJob = null
        httpServer?.stop()
        httpServer = null
        releaseWakeLock()
        ServerRuntimeHolder.updateStatus(ServerRuntimeStatus.Stopped)
        stopSelfCleanly()
    }

    private fun stopSelfCleanly() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    override fun onDestroy() {
        networkWatchJob?.cancel()
        httpServer?.stop()
        httpServer = null
        releaseWakeLock()
        serviceScope.cancel()
        val status = ServerRuntimeHolder.status.value
        if (status is ServerRuntimeStatus.Running || status is ServerRuntimeStatus.Starting) {
            ServerRuntimeHolder.updateStatus(ServerRuntimeStatus.Stopped)
        }
        super.onDestroy()
    }

    private fun buildPairingUrl(serverUrl: String, token: String): String {
        val encoded = try {
            URLEncoder.encode(token, "UTF-8")
        } catch (_: Exception) {
            token
        }
        // Use URL hash fragment (#pair=...) so token is never sent in HTTP request logs or Referer headers
        return "$serverUrl/#pair=$encoded"
    }
}
