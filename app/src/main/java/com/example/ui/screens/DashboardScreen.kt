package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Lan
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PermMedia
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.PairedClientInfo
import com.example.model.PermissionState
import com.example.model.ServerRuntimeStatus
import com.example.ui.AirMediaUiState
import com.example.ui.FormatUtils
import com.example.ui.components.AirMediaTopBrandHeader
import com.example.ui.components.MetricTile
import com.example.ui.components.QrPairingCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.ServerBeaconCanvas
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralError
import com.example.ui.theme.CyanBright
import com.example.ui.theme.CyanDeep
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.OnCyan

@Composable
fun DashboardScreen(
    uiState: AirMediaUiState,
    onStartServer: () -> Unit,
    onStopServer: () -> Unit,
    onCopyUrl: (String) -> Unit,
    onShareUrl: (String) -> Unit,
    onRegenerateCredentials: () -> Unit,
    onRequestPermissions: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onRevokeClient: (String) -> Unit,
    onRevokeAllClients: () -> Unit,
    onStartScreenMirror: () -> Unit = {},
    onStopScreenMirror: () -> Unit = {},
    onOpenBatterySettings: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val status = uiState.serverStatus
    val isRunning = status is ServerRuntimeStatus.Running
    val isStarting = status is ServerRuntimeStatus.Starting

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                AirMediaTopBrandHeader(status = status)
            }

            // Permission Banner when needed
            if (uiState.permissionState != PermissionState.GRANTED) {
                item {
                    PermissionCalloutCard(
                        permissionState = uiState.permissionState,
                        onGrant = onRequestPermissions,
                        onOpenSettings = onOpenAppSettings
                    )
                }
            }

            // Main Hero Control Card
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = ObsidianSurface,
                    border = BorderStroke(
                        1.dp,
                        if (isRunning) CyanPrimary.copy(alpha = 0.55f) else ObsidianBorder
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    colors = if (isRunning) {
                                        listOf(CyanDeep.copy(alpha = 0.55f), ObsidianSurface)
                                    } else {
                                        listOf(ObsidianSurfaceHigh.copy(alpha = 0.7f), ObsidianSurface)
                                    }
                                )
                            )
                            .padding(20.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.size(120.dp)
                            ) {
                                ServerBeaconCanvas(
                                    isRunning = isRunning,
                                    modifier = Modifier.size(120.dp)
                                )
                                when {
                                    isStarting -> CircularProgressIndicator(
                                        color = CyanPrimary,
                                        strokeWidth = 3.dp,
                                        modifier = Modifier.size(28.dp)
                                    )
                                    status is ServerRuntimeStatus.WifiDisconnected -> Icon(
                                        imageVector = Icons.Outlined.WifiOff,
                                        contentDescription = null,
                                        tint = AmberWarn,
                                        modifier = Modifier.size(28.dp)
                                    )
                                    status is ServerRuntimeStatus.Error -> Icon(
                                        imageVector = Icons.Outlined.PowerSettingsNew,
                                        contentDescription = null,
                                        tint = CoralError,
                                        modifier = Modifier.size(28.dp)
                                    )
                                    else -> Icon(
                                        imageVector = Icons.Outlined.PowerSettingsNew,
                                        contentDescription = null,
                                        tint = if (isRunning) CyanBright else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = when (status) {
                                        is ServerRuntimeStatus.Running -> stringResource(R.string.status_running)
                                        is ServerRuntimeStatus.Starting -> stringResource(R.string.status_starting)
                                        is ServerRuntimeStatus.WifiDisconnected -> stringResource(R.string.status_wifi_disconnected)
                                        is ServerRuntimeStatus.PermissionRequired -> stringResource(R.string.status_permission_required)
                                        is ServerRuntimeStatus.Error -> stringResource(R.string.status_error)
                                        is ServerRuntimeStatus.Stopped -> stringResource(R.string.status_stopped)
                                    },
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )

                                Text(
                                    text = when (status) {
                                        is ServerRuntimeStatus.Running ->
                                            "Streaming directly over local Wi-Fi. Keep both devices on the same network."
                                        is ServerRuntimeStatus.Starting ->
                                            "Initializing embedded HTTP server and pairing credentials…"
                                        is ServerRuntimeStatus.WifiDisconnected ->
                                            "Connect your phone to Wi-Fi or a local hotspot, then tap Start Server."
                                        is ServerRuntimeStatus.PermissionRequired ->
                                            "Grant media access so AirMedia can index and stream your videos, photos, and music."
                                        is ServerRuntimeStatus.Error ->
                                            status.message
                                        is ServerRuntimeStatus.Stopped ->
                                            "Tap Start Server to stream your phone's media directly to a laptop browser."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = when (status) {
                                        is ServerRuntimeStatus.Error -> CoralError
                                        is ServerRuntimeStatus.WifiDisconnected -> AmberWarn
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    textAlign = TextAlign.Center
                                )
                            }

                            if (isRunning) {
                                Button(
                                    onClick = onStopServer,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CoralContainer,
                                        contentColor = CoralError
                                    ),
                                    border = BorderStroke(1.dp, CoralError.copy(alpha = 0.5f)),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .testTag("stop_server_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Stop,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.btn_stop_server),
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            } else {
                                Button(
                                    onClick = onStartServer,
                                    enabled = !isStarting,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CyanPrimary,
                                        contentColor = OnCyan
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .testTag("start_server_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.btn_start_server),
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Phone Screen Mirror Card
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = ObsidianSurface,
                    border = BorderStroke(
                        1.dp,
                                                if (!uiState.batteryOptimizationIgnored) {
                            Text(
                                text = "Movie beech me rukti hai? Battery saving band karo, warna phone app ko peeche band kar deta hai.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                            OutlinedButton(
                                onClick = onOpenBatterySettings,
                                modifier = Modifier.fillMaxWidth().testTag("battery_fix_button")
                            ) { Text("Battery saving band karo (movie rukegi nahi)") }
                        }
                        if (uiState.screenMirrorActive) CyanPrimary.copy(alpha = 0.55f) else ObsidianBorder
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Phone Screen Mirror", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (uiState.screenMirrorActive) {
                                "Your phone screen is live on the laptop dashboard (Screen Mirror page). Open any app, like a movie app, and watch it there without downloading."
                            } else {
                                "Show this phone's screen live on the laptop dashboard, so you can watch any app there without downloading. Start the server first, then tap Start mirror and allow screen capture."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (uiState.screenMirrorActive) {
                            OutlinedButton(
                                onClick = onStopScreenMirror,
                                modifier = Modifier.fillMaxWidth().testTag("stop_screen_mirror_button")
                            ) { Text("Stop mirror") }
                        } else {
                            Button(
                                onClick = onStartScreenMirror,
                                enabled = isRunning,
                                modifier = Modifier.fillMaxWidth().testTag("start_screen_mirror_button")
                            ) { Text("Start mirror") }
                        }
                    }
                }
            }

            // QR & Manual PIN Pairing Card when Running
            item {
                AnimatedVisibility(
                    visible = status is ServerRuntimeStatus.Running,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    if (status is ServerRuntimeStatus.Running) {
                        QrPairingCard(
                            serverUrl = status.serverUrl,
                            pairingUrl = status.pairingUrl,
                            pairingPin = status.pairingPin,
                            onCopyUrl = { onCopyUrl(status.serverUrl) },
                            onShareUrl = { onShareUrl(status.serverUrl) },
                            onRegenerate = onRegenerateCredentials
                        )
                    }
                }
            }

            // Network & Server Stats Grid (2x2)
            item {
                val activeIp = when (status) {
                    is ServerRuntimeStatus.Running -> status.ipAddress
                    else -> uiState.networkInfo.ipv4Address ?: "Not connected"
                }
                val portText = when (status) {
                    is ServerRuntimeStatus.Running -> status.port.toString()
                    else -> uiState.config.port.toString()
                }
                val uptimeText = when (status) {
                    is ServerRuntimeStatus.Running -> FormatUtils.formatUptime(status.startedAtMs, uiState.uptimeTickMs)
                    else -> "00:00"
                }
                val mediaCountText = if (uiState.permissionState == PermissionState.DENIED) {
                    "Locked"
                } else {
                    uiState.mediaStats.totalCount.toString()
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MetricTile(
                            label = "Local IP Address",
                            value = activeIp,
                            icon = Icons.Outlined.Lan,
                            modifier = Modifier.weight(1f),
                            accentColor = if (uiState.networkInfo.isConnectedToLocalNetwork) CyanPrimary else AmberWarn
                        )
                        MetricTile(
                            label = "Server Port",
                            value = portText,
                            icon = Icons.Outlined.Router,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MetricTile(
                            label = "Server Uptime",
                            value = uptimeText,
                            icon = Icons.Outlined.Timer,
                            modifier = Modifier.weight(1f),
                            accentColor = if (isRunning) EmeraldLive else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        MetricTile(
                            label = "Available Media",
                            value = mediaCountText,
                            icon = Icons.Outlined.FolderOpen,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Status Badges Row (Storage + Notifications + Local Security)
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = ObsidianSurface,
                    border = BorderStroke(1.dp, ObsidianBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        StatusDetailRow(
                            icon = Icons.Outlined.PermMedia,
                            title = "Media Access",
                            status = when (uiState.permissionState) {
                                PermissionState.GRANTED -> "Granted"
                                PermissionState.PARTIAL -> "Partial"
                                PermissionState.DENIED -> "Required"
                            },
                            color = when (uiState.permissionState) {
                                PermissionState.GRANTED -> EmeraldLive
                                PermissionState.PARTIAL -> AmberWarn
                                PermissionState.DENIED -> CoralError
                            }
                        )
                        StatusDetailRow(
                            icon = Icons.Outlined.NotificationsActive,
                            title = "Background Notification",
                            status = if (uiState.notificationPermissionGranted) "Allowed" else "Optional",
                            color = if (uiState.notificationPermissionGranted) EmeraldLive else AmberWarn
                        )
                        StatusDetailRow(
                            icon = Icons.Outlined.Lock,
                            title = "Network Scope",
                            status = "Local Wi-Fi (HTTP)",
                            color = CyanPrimary
                        )
                    }
                }
            }

            // Connected Clients Section
            item {
                SectionHeader(
                    title = "Connected Clients",
                    subtitle = if (uiState.activeClients.isEmpty()) {
                        "No paired browsers right now"
                    } else {
                        "${uiState.activeClients.size} active browser session(s)"
                    },
                    trailing = {
                        if (uiState.activeClients.isNotEmpty()) {
                            TextButton(
                                onClick = onRevokeAllClients,
                                modifier = Modifier.testTag("revoke_all_clients_button")
                            ) {
                                Text("Revoke All", color = CoralError)
                            }
                        }
                    }
                )
            }

            if (uiState.activeClients.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = ObsidianSurface,
                        border = BorderStroke(1.dp, ObsidianBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = ObsidianSurfaceHigh,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Outlined.Devices,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Text(
                                text = "Start the server and pair a laptop browser to monitor active sessions and revoke access anytime.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(uiState.activeClients, key = { it.clientId }) { client ->
                    PairedClientRow(
                        client = client,
                        onRevoke = { onRevokeClient(client.clientId) }
                    )
                }
            }

            // Honest Local HTTP Reminder
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ObsidianSurfaceHigh.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, ObsidianBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = CyanPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Local HTTP streams are not encrypted in transit. Use AirMedia Server only on trusted private Wi-Fi networks, and avoid exposing port ${uiState.config.port} to the public internet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun PermissionCalloutCard(
    permissionState: PermissionState,
    onGrant: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = AmberContainer.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, AmberWarn.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = if (permissionState == PermissionState.PARTIAL) {
                    "Partial Media Access"
                } else {
                    "Media Permissions Required"
                },
                style = MaterialTheme.typography.titleMedium,
                color = AmberWarn
            )
            Text(
                text = if (permissionState == PermissionState.PARTIAL) {
                    "Only selected photos/videos are visible right now. Grant full Photos, Videos, and Audio access to stream your whole library."
                } else {
                    "AirMedia Server uses Android MediaStore to discover your videos, photos, and music locally. Files never leave your Wi-Fi network."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledTonalButton(
                    onClick = onGrant,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = AmberWarn,
                        contentColor = Color(0xFF1F1300)
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("grant_permissions_button")
                ) {
                    Text(stringResource(R.string.btn_grant_permissions))
                }
                OutlinedButton(
                    onClick = onOpenSettings,
                    border = BorderStroke(1.dp, AmberWarn.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(stringResource(R.string.btn_open_settings), color = AmberWarn)
                }
            }
        }
    }
}

@Composable
private fun StatusDetailRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    status: String,
    color: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Text(
            text = status,
            style = MaterialTheme.typography.labelMedium,
            color = color
        )
    }
}

@Composable
private fun PairedClientRow(
    client: PairedClientInfo,
    onRevoke: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, ObsidianBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(CyanDeep),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Devices,
                        contentDescription = null,
                        tint = CyanPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = client.deviceLabel,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${client.remoteAddress} • Paired ${FormatUtils.formatTimestamp(client.pairedAtMs)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            TextButton(
                onClick = onRevoke,
                modifier = Modifier.testTag("revoke_client_${client.clientId}")
            ) {
                Text(
                    text = stringResource(R.string.btn_revoke),
                    color = CoralError,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
