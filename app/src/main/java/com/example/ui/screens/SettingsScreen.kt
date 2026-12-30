package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryAlert
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.model.ServerConfig
import com.example.model.ServerRuntimeStatus
import com.example.ui.AirMediaUiState
import com.example.ui.FormatUtils
import com.example.ui.components.SectionHeader
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CoralError
import com.example.ui.theme.CyanBright
import com.example.ui.theme.CyanDeep
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.OnCyan

@Composable
fun SettingsScreen(
    uiState: AirMediaUiState,
    onUpdatePort: (Int) -> Unit,
    onUpdateAutoStart: (Boolean) -> Unit,
    onUpdateTokenExpiry: (Int) -> Unit,
    onUpdateCorsOrigins: (String) -> Unit,
    onUpdateAllowGitHubPages: (Boolean) -> Unit,
    onRevokeAllClients: () -> Unit,
    onClearThumbCache: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onShowMessage: (String) -> Unit,
    onCheckForUpdate: () -> Unit = {},
    onDownloadUpdate: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showPortDialog by remember { mutableStateOf(false) }
    var showCorsDialog by remember { mutableStateOf(false) }
    val isRunning = uiState.serverStatus is ServerRuntimeStatus.Running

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
                SectionHeader(
                    title = "Settings",
                    subtitle = "Server port, pairing security, CORS, and background behavior"
                )
            }

            // Server Configuration Card
            item {
                SettingsGroupCard(title = "Server Configuration") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.Router, contentDescription = null, tint = CyanPrimary, modifier = Modifier.size(20.dp))
                            Column {
                                Text("Server Port", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Current: ${uiState.config.port}${if (isRunning) " (restart to apply changes)" else ""}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = { showPortDialog = true },
                            border = BorderStroke(1.dp, ObsidianBorder),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("edit_port_button")
                        ) {
                            Text("Change", color = CyanBright)
                        }
                    }

                    HorizontalDivider(color = ObsidianBorder)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.PowerSettingsNew, contentDescription = null, tint = CyanPrimary, modifier = Modifier.size(20.dp))
                            Column {
                                Text("Auto-start on App Open", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Starts the local server automatically when opening AirMedia Server on Wi-Fi.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = uiState.config.autoStartOnLaunch,
                            onCheckedChange = onUpdateAutoStart,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = OnCyan,
                                checkedTrackColor = CyanPrimary
                            ),
                            modifier = Modifier.testTag("auto_start_switch")
                        )
                    }

                    HorizontalDivider(color = ObsidianBorder)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.CleaningServices, contentDescription = null, tint = CyanPrimary, modifier = Modifier.size(20.dp))
                            Column {
                                Text("Thumbnail Cache", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Clear cached JPEG previews held in memory.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        TextButton(
                            onClick = {
                                onClearThumbCache()
                                onShowMessage("Thumbnail cache cleared")
                            },
                            modifier = Modifier.testTag("clear_cache_button")
                        ) {
                            Text("Clear", color = CyanBright)
                        }
                    }
                }
            }

            // Pairing & Access Control Card
            item {
                SettingsGroupCard(title = "Pairing & Security") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Outlined.Timer, contentDescription = null, tint = CyanPrimary, modifier = Modifier.size(20.dp))
                            Text("Client Session Expiry", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            text = "How long a paired laptop stays authorized before needing a new QR scan or PIN.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val options = listOf(6, 24, 168, 0)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            options.forEach { hrs ->
                                val selected = uiState.config.tokenExpiryHours == hrs
                                FilterChip(
                                    selected = selected,
                                    onClick = { onUpdateTokenExpiry(hrs) },
                                    label = {
                                        Text(
                                            text = when (hrs) {
                                                0 -> "Manual"
                                                168 -> "7d"
                                                else -> "${hrs}h"
                                            },
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = CyanDeep,
                                        selectedLabelColor = CyanBright
                                    ),
                                    modifier = Modifier.height(48.dp)
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = ObsidianBorder)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Paired Clients", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${uiState.activeClients.size} active session(s) • Current expiry: ${FormatUtils.formatExpiryHours(uiState.config.tokenExpiryHours)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                onRevokeAllClients()
                                onShowMessage("All paired clients revoked")
                            },
                            enabled = uiState.activeClients.isNotEmpty(),
                            border = BorderStroke(1.dp, CoralError.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("settings_revoke_all_button")
                        ) {
                            Text("Revoke All", color = CoralError)
                        }
                    }
                }
            }

            // GitHub Pages & CORS Card
            item {
                SettingsGroupCard(title = "Web App & GitHub Pages CORS") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.Language, contentDescription = null, tint = CyanPrimary, modifier = Modifier.size(20.dp))
                            Column {
                                Text("Allow *.github.io Origins", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Permits the standalone GitHub Pages frontend to call your phone's API with pairing auth.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = uiState.config.allowGitHubPagesWildcard,
                            onCheckedChange = onUpdateAllowGitHubPages,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = OnCyan,
                                checkedTrackColor = CyanPrimary
                            ),
                            modifier = Modifier.testTag("allow_github_pages_switch")
                        )
                    }

                    HorizontalDivider(color = ObsidianBorder)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Custom Allowed Origins", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = uiState.config.allowedCorsOrigins.ifBlank { "None configured (localhost & phone origin always allowed)" },
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2
                            )
                        }
                        OutlinedButton(
                            onClick = { showCorsDialog = true },
                            border = BorderStroke(1.dp, ObsidianBorder),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("edit_cors_button")
                        ) {
                            Text("Edit", color = CyanBright)
                        }
                    }

                    Text(
                        text = "Tip: Some browsers block HTTPS pages (GitHub Pages) from fetching plain HTTP local IPs due to mixed-content rules. When that happens, open the embedded web app directly at your phone's http://IP:port URL.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Battery & Background Guidance Card (honest limitations)
            item {
                SettingsGroupCard(title = "Background & Battery Optimization") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.BatteryAlert,
                            contentDescription = null,
                            tint = if (uiState.batteryOptimizationIgnored) EmeraldLive else AmberWarn,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = if (uiState.batteryOptimizationIgnored) {
                                "Battery optimization: Unrestricted"
                            } else {
                                "Battery optimization: Standard (may throttle)"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = if (uiState.batteryOptimizationIgnored) EmeraldLive else AmberWarn
                        )
                    }
                    Text(
                        text = "AirMedia uses a foreground service with a partial WakeLock while running so streams continue when you lock your screen or switch apps. Some phone makers still stop background services aggressively, and Android 15+ may limit continuous data-sync foreground services to roughly 6 hours per session. Uninterrupted background streaming cannot be guaranteed on every device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = onOpenBatterySettings,
                        border = BorderStroke(1.dp, ObsidianBorder),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("battery_settings_button")
                    ) {
                        Text("Open Battery Optimization Settings", color = CyanBright)
                    }
                }
            }

            // App Update Card
            item {
                SettingsGroupCard(title = "App Update") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Outlined.Info, contentDescription = null, tint = CyanPrimary, modifier = Modifier.size(20.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Current version ${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = uiState.updateMessage
                                    ?: "Tap check to see if a new version is available.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (uiState.updateInfo != null && uiState.updateInfo.notes.isNotBlank()) {
                                Text(
                                    text = uiState.updateInfo.notes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    if (uiState.updateInfo != null) {
                        Button(
                            onClick = onDownloadUpdate,
                            modifier = Modifier.fillMaxWidth().testTag("download_update_button")
                        ) {
                            Text("Download update ${uiState.updateInfo.versionName}")
                        }
                    } else {
                        OutlinedButton(
                            onClick = onCheckForUpdate,
                            enabled = !uiState.updateChecking,
                            modifier = Modifier.fillMaxWidth().testTag("check_update_button")
                        ) {
                            Text(if (uiState.updateChecking) "Checking…" else "Check for update")
                        }
                    }
                }
            }

            // Privacy & About Card
            item {
                SettingsGroupCard(title = "Privacy & About") {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Outlined.Security, contentDescription = null, tint = CyanPrimary, modifier = Modifier.size(20.dp))
                        Text(
                            text = "No cloud storage, analytics, or external uploads. Media streams directly over your local Wi-Fi using HTTP byte-range requests. Local HTTP traffic is unencrypted, so only run AirMedia on trusted private networks.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    HorizontalDivider(color = ObsidianBorder)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Outlined.Lock, contentDescription = null, tint = CyanPrimary, modifier = Modifier.size(20.dp))
                        Text(
                            text = "Every pairing generates a fresh cryptographic token and 6-digit PIN with rate limiting against brute-force attempts.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    HorizontalDivider(color = ObsidianBorder)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Outlined.Info, contentDescription = null, tint = CyanPrimary, modifier = Modifier.size(20.dp))
                        Text(
                            text = "AirMedia Server v${BuildConfig.VERSION_NAME} • Embedded HTTP/1.1 Range Server + MediaStore",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }

    if (showPortDialog) {
        PortEditorDialog(
            initialPort = uiState.config.port,
            onDismiss = { showPortDialog = false },
            onSave = { newPort ->
                onUpdatePort(newPort)
                showPortDialog = false
                onShowMessage(
                    if (isRunning) "Port saved ($newPort). Stop and start the server to apply."
                    else "Server port updated to $newPort"
                )
            }
        )
    }

    if (showCorsDialog) {
        CorsEditorDialog(
            initialOrigins = uiState.config.allowedCorsOrigins,
            onDismiss = { showCorsDialog = false },
            onSave = { origins ->
                onUpdateCorsOrigins(origins)
                showCorsDialog = false
                onShowMessage("Allowed CORS origins saved")
            }
        )
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, ObsidianBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = CyanPrimary
            )
            content()
        }
    }
}

@Composable
private fun PortEditorDialog(
    initialPort: Int,
    onDismiss: () -> Unit,
    onSave: (Int) -> Unit
) {
    var text by remember { mutableStateOf(initialPort.toString()) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        title = { Text("Server Port") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Choose an available port between ${ServerConfig.MIN_PORT} and ${ServerConfig.MAX_PORT}. Default is ${ServerConfig.DEFAULT_PORT}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it.filter { ch -> ch.isDigit() }.take(5)
                        error = null
                    },
                    singleLine = true,
                    isError = error != null,
                    supportingText = error?.let { msg -> { Text(msg) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    label = { Text("Port") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsed = text.toIntOrNull()
                    if (parsed == null || parsed !in ServerConfig.MIN_PORT..ServerConfig.MAX_PORT) {
                        error = "Enter a valid port (${ServerConfig.MIN_PORT}–${ServerConfig.MAX_PORT})"
                    } else {
                        onSave(parsed)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = CyanPrimary, contentColor = OnCyan)
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun CorsEditorDialog(
    initialOrigins: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var text by remember { mutableStateOf(initialOrigins) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        title = { Text("Custom Allowed Origins") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Comma- or newline-separated origins allowed to connect from external web hosts (e.g., https://yourname.github.io).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    minLines = 3,
                    maxLines = 5,
                    placeholder = { Text("https://username.github.io") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(text) },
                colors = ButtonDefaults.buttonColors(containerColor = CyanPrimary, contentColor = OnCyan)
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
