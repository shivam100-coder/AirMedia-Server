package com.example.model

enum class MediaCategory(val apiValue: String, val label: String) {
    VIDEO("video", "Videos"),
    IMAGE("image", "Photos"),
    AUDIO("audio", "Music"),
    DOCUMENT("document", "Docs");

    companion object {
        fun fromApi(value: String?): MediaCategory? = when (value?.lowercase()) {
            "video" -> VIDEO
            "image", "photo" -> IMAGE
            "audio", "music" -> AUDIO
            "document", "doc", "docs", "pdf" -> DOCUMENT
            else -> null
        }
    }
}

data class MediaItem(
    val id: Long,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val category: MediaCategory,
    val durationMs: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val dateAddedSec: Long = 0L,
    val artist: String? = null,
    val album: String? = null,
    val extension: String? = null
) {
    val apiUrl: String get() = "/api/media/$id"
    val thumbnailUrl: String get() = "/api/thumbnail/$id"
    val streamUrl: String get() = "/media/$id"
}

data class PaginationInfo(
    val page: Int,
    val limit: Int,
    val totalItems: Int,
    val totalPages: Int,
    val hasNext: Boolean,
    val hasPrev: Boolean
)

data class MediaPage(
    val items: List<MediaItem>,
    val pagination: PaginationInfo
)

data class MediaStats(
    val videoCount: Int = 0,
    val imageCount: Int = 0,
    val audioCount: Int = 0,
    val documentCount: Int = 0,
    val lastRefreshedMs: Long = 0L
) {
    val totalCount: Int get() = videoCount + imageCount + audioCount + documentCount
}

data class PairedClientInfo(
    val clientId: String,
    val deviceLabel: String,
    val remoteAddress: String,
    val pairedAtMs: Long,
    val lastSeenAtMs: Long,
    val expiresAtMs: Long?
)

enum class PermissionState {
    GRANTED,
    PARTIAL,
    DENIED
}

sealed class ServerRuntimeStatus {
    data object Stopped : ServerRuntimeStatus()
    data object Starting : ServerRuntimeStatus()
    data class Running(
        val ipAddress: String,
        val port: Int,
        val serverUrl: String,
        val pairingUrl: String,
        val pairingPin: String,
        val pairingToken: String,
        val startedAtMs: Long
    ) : ServerRuntimeStatus()
    data object WifiDisconnected : ServerRuntimeStatus()
    data object PermissionRequired : ServerRuntimeStatus()
    data class Error(val message: String) : ServerRuntimeStatus()
}

data class ServerConfig(
    val port: Int = DEFAULT_PORT,
    val autoStartOnLaunch: Boolean = false,
    val tokenExpiryHours: Int = 24,
    val allowedCorsOrigins: String = "",
    val allowGitHubPagesWildcard: Boolean = true,
    val documentFolderUris: Set<String> = emptySet()
) {
    companion object {
        const val DEFAULT_PORT = 8765
        const val MIN_PORT = 1024
        const val MAX_PORT = 65535
    }
}

enum class AppDestination {
    SERVER,
    MEDIA,
    SETTINGS
}
