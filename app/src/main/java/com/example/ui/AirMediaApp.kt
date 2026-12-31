package com.example.ui

import android.Manifest
import android.app.Activity
import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Environment
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.PermMedia
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.model.AppDestination
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.MediaLibraryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.CyanBright
import com.example.ui.theme.CyanDeep
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import kotlinx.coroutines.launch

private data class NavTab(
    val destination: AppDestination,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
)

private val NAV_TABS = listOf(
    NavTab(AppDestination.SERVER, R.string.nav_server, Icons.Filled.Router, Icons.Outlined.Router, "nav_server"),
    NavTab(AppDestination.MEDIA, R.string.nav_media, Icons.Filled.PermMedia, Icons.Outlined.PermMedia, "nav_media"),
    NavTab(AppDestination.SETTINGS, R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
)

@Composable
fun AirMediaApp(
    viewModel: MainViewModel = viewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var currentDestination by remember { mutableStateOf(AppDestination.SERVER) }

    // Return to Server tab on Back from secondary tabs
    BackHandler(enabled = currentDestination != AppDestination.SERVER) {
        currentDestination = AppDestination.SERVER
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshSystemSnapshot()
    }

    val mediaPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshSystemSnapshot()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !uiState.notificationPermissionGranted) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    var pendingDeleteId by remember { mutableStateOf<Long?>(null) }
    val deleteConfirmLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        pendingDeleteId?.let { id ->
            viewModel.onPendingDeleteResult(id, result.resultCode == Activity.RESULT_OK)
            if (result.resultCode == Activity.RESULT_OK) {
                scope.launch { snackbarHostState.showSnackbar("Deleted from phone") }
            }
        }
        pendingDeleteId = null
    }

    val screenMirrorLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            com.example.service.ScreenMirrorService.start(context, result.resultCode, data)
            scope.launch { snackbarHostState.showSnackbar("Screen mirror starting. Open the Screen Mirror page on your laptop.") }
        } else {
            scope.launch { snackbarHostState.showSnackbar("Screen mirror permission was not allowed") }
        }
    }

    val mirrorAudioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        // Continue to screen capture whether audio was allowed or not;
        // without it the mirror simply has no laptop sound.
        val projectionManager = context.getSystemService(
            Context.MEDIA_PROJECTION_SERVICE
        ) as MediaProjectionManager
        screenMirrorLauncher.launch(projectionManager.createScreenCaptureIntent())
    }

    val documentFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            viewModel.addDocumentFolder(treeUri)
            scope.launch { snackbarHostState.showSnackbar("Document folder added") }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshSystemSnapshot()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun showMessage(msg: String) {
        scope.launch { snackbarHostState.showSnackbar(msg) }
    }

    fun copyUrl(url: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("AirMedia Server URL", url))
        showMessage("Connection URL copied")
    }

    fun shareUrl(url: String) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "Connect to AirMedia Server on the same Wi-Fi: $url")
        }
        context.startActivity(
            Intent.createChooser(shareIntent, context.getString(R.string.share_chooser_title))
        )
    }

    fun downloadUpdate() {
        val info = uiState.updateInfo ?: return
        try {
            val request = DownloadManager.Request(Uri.parse(info.apkUrl)).apply {
                setTitle("AirMedia Server ${info.versionName}")
                setDescription("Downloading update…")
                setMimeType("application/vnd.android.package-archive")
                setNotificationVisibility(
                    DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
                )
                setDestinationInExternalPublicDir(
                    Environment.DIRECTORY_DOWNLOADS,
                    "AirMedia-Server-${info.versionName}.apk"
                )
            }
            val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            manager.enqueue(request)
            viewModel.dismissUpdate()
            showMessage("Update download started. Tap the notification to install.")
        } catch (_: Exception) {
            // Fallback: open the APK link in the browser.
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.apkUrl)))
            } catch (_: Exception) {
                showMessage("Could not start update download")
            }
        }
    }

    fun openAppSettings() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }
        context.startActivity(intent)
    }

    fun openBatterySettings() {
        val intent = try {
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        } catch (_: Exception) {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
            }
        }
        context.startActivity(intent)
    }

    fun requestPermissionsFlow() {
        mediaPermissionLauncher.launch(viewModel.requiredMediaPermissions())
    }

    // Dashboard delete requests for photos/videos/audio land here; Android
    // asks the phone owner once, then the file is removed from the phone.
    uiState.pendingDeletes.firstOrNull()?.let { request ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissPendingDelete(request.id) },
            title = { Text("Delete from phone?") },
            text = {
                Text(
                    "The dashboard asked to delete \"${request.displayName}\" from this phone permanently."
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        pendingDeleteId = request.id
                        val pendingIntent = MediaStore.createDeleteRequest(
                            context.contentResolver,
                            listOf(request.uri)
                        )
                        deleteConfirmLauncher.launch(
                            IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                        )
                    } else {
                        viewModel.dismissPendingDelete(request.id)
                    }
                }) { Text("Allow delete") }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissPendingDelete(request.id) }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (!uiState.updateDismissed) uiState.updateInfo?.let { info ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissUpdate() },
            title = { Text("Update available") },
            text = {
                Text(
                    "AirMedia Server ${info.versionName} is available." +
                        if (info.notes.isNotBlank()) "\n\n${info.notes}" else ""
                )
            },
            confirmButton = {
                Button(onClick = { downloadUpdate() }) { Text("Download update") }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissUpdate() }) { Text("Later") }
            }
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = ObsidianBg,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = ObsidianSurface,
                        tonalElevation = 0.dp
                    ) {
                        NAV_TABS.forEach { tab ->
                            val selected = currentDestination == tab.destination
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentDestination = tab.destination },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = CyanBright,
                                    selectedTextColor = CyanBright,
                                    indicatorColor = CyanDeep,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = ObsidianSurface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        NAV_TABS.forEach { tab ->
                            val selected = currentDestination == tab.destination
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentDestination = tab.destination },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = CyanBright,
                                    selectedTextColor = CyanBright,
                                    indicatorColor = CyanDeep,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    Crossfade(
                        targetState = currentDestination,
                        label = "main_tab_crossfade"
                    ) { dest ->
                        when (dest) {
                            AppDestination.SERVER -> DashboardScreen(
                                uiState = uiState,
                                onStartServer = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        !uiState.notificationPermissionGranted
                                    ) {
                                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                    viewModel.startServer()
                                },
                                onStopServer = { viewModel.stopServer() },
                                onCopyUrl = ::copyUrl,
                                onShareUrl = ::shareUrl,
                                onRegenerateCredentials = {
                                    viewModel.regenerateCredentials()
                                    showMessage("New QR code & pairing PIN generated")
                                },
                                onRequestPermissions = ::requestPermissionsFlow,
                                onOpenAppSettings = ::openAppSettings,
                                onStartScreenMirror = {
                                    val audioGranted = androidx.core.content.ContextCompat
                                        .checkSelfPermission(
                                            context,
                                            Manifest.permission.RECORD_AUDIO
                                        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                                    if (audioGranted) {
                                        val projectionManager = context.getSystemService(
                                            Context.MEDIA_PROJECTION_SERVICE
                                        ) as MediaProjectionManager
                                        screenMirrorLauncher.launch(
                                            projectionManager.createScreenCaptureIntent()
                                        )
                                    } else {
                                        mirrorAudioPermissionLauncher.launch(
                                            Manifest.permission.RECORD_AUDIO
                                        )
                                    }
                                },
                                onOpenBatterySettings = {
                                    try {
                                        try {
                                            context.startActivity(
                                                Intent(
                                                    android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                                    android.net.Uri.parse("package:" + context.packageName)
                                                )
                                            )
                                        } catch (_: Exception) {
                                            context.startActivity(
                                                Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                            )
                                        }
                                    } catch (_: Exception) {
                                        showMessage("Battery settings could not open")
                                    }
                                },
                                onStopScreenMirror = {
                                    com.example.service.ScreenMirrorService.stop(context)
                                    showMessage("Screen mirror stopped")
                                },
                                onRevokeClient = { clientId ->
                                    viewModel.revokeClient(clientId)
                                    showMessage("Client disconnected")
                                },
                                onRevokeAllClients = {
                                    viewModel.revokeAllClients()
                                    showMessage("All paired clients disconnected")
                                }
                            )
                            AppDestination.MEDIA -> MediaLibraryScreen(
                                uiState = uiState,
                                onSelectCategory = { viewModel.selectMediaCategory(it) },
                                onRefresh = { viewModel.refreshMediaLibrary() },
                                onRequestPermissions = ::requestPermissionsFlow,
                                onAddDocumentFolder = { documentFolderLauncher.launch(null) },
                                onRemoveDocumentFolder = { uriStr ->
                                    viewModel.removeDocumentFolder(uriStr)
                                    showMessage("Document folder removed")
                                }
                            )
                            AppDestination.SETTINGS -> SettingsScreen(
                                uiState = uiState,
                                onUpdatePort = { viewModel.updatePort(it) },
                                onUpdateAutoStart = { viewModel.updateAutoStart(it) },
                                onUpdateTokenExpiry = { viewModel.updateTokenExpiryHours(it) },
                                onUpdateCorsOrigins = { viewModel.updateAllowedCorsOrigins(it) },
                                onUpdateAllowGitHubPages = { viewModel.updateAllowGitHubPages(it) },
                                onRevokeAllClients = { viewModel.revokeAllClients() },
                                onClearThumbCache = { viewModel.clearThumbnailCache() },
                                onOpenBatterySettings = ::openBatterySettings,
                                onShowMessage = ::showMessage,
                                onCheckForUpdate = { viewModel.checkForUpdate(manual = true) },
                                onDownloadUpdate = { downloadUpdate() }
                            )
                        }
                    }
                }
            }
        }
    }
}
