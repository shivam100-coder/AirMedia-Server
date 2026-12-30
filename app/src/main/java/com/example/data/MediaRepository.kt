package com.example.data

import android.Manifest
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import androidx.core.content.ContextCompat
import com.example.model.MediaCategory
import com.example.model.MediaItem
import com.example.model.MediaPage
import com.example.model.MediaStats
import com.example.model.PaginationInfo
import com.example.model.PermissionState
import java.io.ByteArrayOutputStream

data class OpenMediaStream(
    val pfd: ParcelFileDescriptor,
    val length: Long,
    val mimeType: String,
    val displayName: String
)

class MediaRepository(private val context: Context) {

    private val resolver: ContentResolver = context.contentResolver

    // Keep thumbnails bounded in memory (max 12 MB cache)
    private val thumbnailCache = object : LruCache<Long, ByteArray>(12 * 1024 * 1024) {
        override fun sizeOf(key: Long, value: ByteArray): Int = value.size
    }

    // Track known item categories for fast single-item lookup
    @Volatile
    private var lastCategoryMap: Map<Long, MediaCategory> = emptyMap()

    fun checkMediaPermissionState(): PermissionState {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> {
                val images = isGranted(Manifest.permission.READ_MEDIA_IMAGES)
                val video = isGranted(Manifest.permission.READ_MEDIA_VIDEO)
                val audio = isGranted(Manifest.permission.READ_MEDIA_AUDIO)
                val partial = isGranted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
                when {
                    images && video && audio -> PermissionState.GRANTED
                    partial || images || video || audio -> PermissionState.PARTIAL
                    else -> PermissionState.DENIED
                }
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                val images = isGranted(Manifest.permission.READ_MEDIA_IMAGES)
                val video = isGranted(Manifest.permission.READ_MEDIA_VIDEO)
                val audio = isGranted(Manifest.permission.READ_MEDIA_AUDIO)
                when {
                    images && video && audio -> PermissionState.GRANTED
                    images || video || audio -> PermissionState.PARTIAL
                    else -> PermissionState.DENIED
                }
            }
            else -> {
                if (isGranted(Manifest.permission.READ_EXTERNAL_STORAGE)) {
                    PermissionState.GRANTED
                } else {
                    PermissionState.DENIED
                }
            }
        }
    }

    fun requiredMediaPermissions(): Array<String> {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_AUDIO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_AUDIO
            )
            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            isGranted(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            true
        }
    }

    fun hasAnyMediaAccess(): Boolean = checkMediaPermissionState() != PermissionState.DENIED

    private fun isGranted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun getMediaStats(): MediaStats {
        if (!hasAnyMediaAccess()) return MediaStats()
        return MediaStats(
            videoCount = countCollection(MediaStore.Video.Media.EXTERNAL_CONTENT_URI),
            imageCount = countCollection(MediaStore.Images.Media.EXTERNAL_CONTENT_URI),
            audioCount = countCollection(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI),
            lastRefreshedMs = System.currentTimeMillis()
        )
    }

    fun queryMedia(
        typeFilter: MediaCategory? = null,
        searchQuery: String? = null,
        sort: String = "date",
        order: String = "desc",
        page: Int = 1,
        limit: Int = 40
    ): MediaPage {
        val safePage = page.coerceAtLeast(1)
        val safeLimit = limit.coerceIn(1, 200)

        if (!hasAnyMediaAccess()) {
            return MediaPage(
                items = emptyList(),
                pagination = PaginationInfo(safePage, safeLimit, 0, 0, false, false)
            )
        }

        val collected = mutableListOf<MediaItem>()
        val categoriesToQuery = if (typeFilter != null) {
            listOf(typeFilter)
        } else {
            listOf(MediaCategory.VIDEO, MediaCategory.IMAGE, MediaCategory.AUDIO)
        }

        val queryLower = searchQuery?.trim()?.lowercase().orEmpty()

        for (category in categoriesToQuery) {
            val items = queryCategory(category)
            collected.addAll(items)
        }

        val updatedMap = HashMap<Long, MediaCategory>(collected.size)
        collected.forEach { updatedMap[it.id] = it.category }
        if (typeFilter == null) {
            lastCategoryMap = updatedMap
        } else {
            lastCategoryMap = lastCategoryMap + updatedMap
        }

        val filtered = if (queryLower.isBlank()) {
            collected
        } else {
            collected.filter { item ->
                item.displayName.lowercase().contains(queryLower) ||
                    (item.artist?.lowercase()?.contains(queryLower) == true) ||
                    (item.album?.lowercase()?.contains(queryLower) == true) ||
                    item.mimeType.lowercase().contains(queryLower) ||
                    item.category.apiValue.contains(queryLower)
            }
        }

        val ascending = order.equals("asc", ignoreCase = true)
        val comparator: Comparator<MediaItem> = when (sort.lowercase()) {
            "name" -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.displayName }
            "size" -> compareBy { it.sizeBytes }
            "type" -> compareBy<MediaItem> { it.category.apiValue }.thenBy { it.displayName.lowercase() }
            else -> compareBy { it.dateAddedSec }
        }
        val sorted = if (ascending) filtered.sortedWith(comparator) else filtered.sortedWith(comparator.reversed())

        val totalItems = sorted.size
        val totalPages = if (totalItems == 0) 0 else (totalItems + safeLimit - 1) / safeLimit
        val fromIndex = ((safePage - 1) * safeLimit).coerceAtMost(totalItems)
        val toIndex = (fromIndex + safeLimit).coerceAtMost(totalItems)
        val slice = if (fromIndex < toIndex) sorted.subList(fromIndex, toIndex) else emptyList()

        return MediaPage(
            items = slice,
            pagination = PaginationInfo(
                page = safePage,
                limit = safeLimit,
                totalItems = totalItems,
                totalPages = totalPages,
                hasNext = safePage < totalPages,
                hasPrev = safePage > 1 && totalPages > 0
            )
        )
    }

    fun getMediaItemById(id: Long): MediaItem? {
        if (id <= 0L || !hasAnyMediaAccess()) return null

        val cachedCategory = lastCategoryMap[id]
        if (cachedCategory != null) {
            querySingleById(id, cachedCategory)?.let { return it }
        }

        for (category in MediaCategory.entries) {
            if (category == cachedCategory) continue
            querySingleById(id, category)?.let {
                lastCategoryMap = lastCategoryMap + (id to category)
                return it
            }
        }
        return null
    }

    fun openMediaStream(id: Long): OpenMediaStream? {
        val item = getMediaItemById(id) ?: return null
        val uri = contentUriFor(item.id, item.category)
        return try {
            val pfd = resolver.openFileDescriptor(uri, "r") ?: return null
            val actualSize = pfd.statSize.takeIf { it > 0L } ?: item.sizeBytes
            if (actualSize < 0L) {
                pfd.close()
                return null
            }
            OpenMediaStream(
                pfd = pfd,
                length = actualSize,
                mimeType = item.mimeType.ifBlank { fallbackMimeType(item.category) },
                displayName = item.displayName
            )
        } catch (_: Exception) {
            null
        }
    }

    fun getThumbnailBytes(id: Long): ByteArray? {
        if (id <= 0L || !hasAnyMediaAccess()) return null
        thumbnailCache.get(id)?.let { return it }

        val item = getMediaItemById(id) ?: return null
        val uri = contentUriFor(item.id, item.category)

        val bitmap: Bitmap? = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                resolver.loadThumbnail(uri, Size(480, 480), null)
            } else {
                loadLegacyThumbnail(item, uri)
            }
        } catch (_: Exception) {
            loadFallbackThumbnail(item, uri)
        }

        bitmap ?: return null
        return try {
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 78, out)
            val bytes = out.toByteArray()
            bitmap.recycle()
            if (bytes.isNotEmpty() && bytes.size <= 2 * 1024 * 1024) {
                thumbnailCache.put(id, bytes)
            }
            bytes
        } catch (_: Exception) {
            null
        }
    }

    fun clearThumbnailCache() {
        thumbnailCache.evictAll()
    }

    private fun loadFallbackThumbnail(item: MediaItem, uri: Uri): Bitmap? {
        return try {
            when (item.category) {
                MediaCategory.VIDEO -> {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(context, uri)
                        retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    } finally {
                        retriever.release()
                    }
                }
                MediaCategory.AUDIO -> {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(context, uri)
                        val art = retriever.embeddedPicture ?: return null
                        BitmapFactory.decodeByteArray(art, 0, art.size)
                    } finally {
                        retriever.release()
                    }
                }
                MediaCategory.IMAGE -> {
                    resolver.openInputStream(uri)?.use { stream ->
                        val options = BitmapFactory.Options().apply { inSampleSize = 4 }
                        BitmapFactory.decodeStream(stream, null, options)
                    }
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    @Suppress("DEPRECATION")
    private fun loadLegacyThumbnail(item: MediaItem, uri: Uri): Bitmap? {
        return try {
            when (item.category) {
                MediaCategory.IMAGE -> MediaStore.Images.Thumbnails.getThumbnail(
                    resolver, item.id, MediaStore.Images.Thumbnails.MINI_KIND, null
                )
                MediaCategory.VIDEO -> MediaStore.Video.Thumbnails.getThumbnail(
                    resolver, item.id, MediaStore.Video.Thumbnails.MINI_KIND, null
                )
                MediaCategory.AUDIO -> loadFallbackThumbnail(item, uri)
            }
        } catch (_: Exception) {
            loadFallbackThumbnail(item, uri)
        }
    }

    private fun countCollection(collectionUri: Uri): Int {
        return try {
            resolver.query(
                collectionUri,
                arrayOf(MediaStore.MediaColumns._ID),
                null,
                null,
                null
            )?.use { cursor -> cursor.count } ?: 0
        } catch (_: SecurityException) {
            0
        } catch (_: Exception) {
            0
        }
    }

    private fun queryCategory(category: MediaCategory): List<MediaItem> {
        val collection = collectionUriFor(category)
        val projection = projectionFor(category)
        val selection = if (category == MediaCategory.AUDIO) {
            "${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.SIZE} > 0"
        } else {
            "${MediaStore.MediaColumns.SIZE} > 0"
        }
        val items = mutableListOf<MediaItem>()
        try {
            resolver.query(
                collection,
                projection,
                selection,
                null,
                "${MediaStore.MediaColumns.DATE_ADDED} DESC"
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    parseCursorRow(cursor, category)?.let { items.add(it) }
                }
            }
        } catch (_: SecurityException) {
            return emptyList()
        } catch (_: Exception) {
            return emptyList()
        }
        return items
    }

    private fun querySingleById(id: Long, category: MediaCategory): MediaItem? {
        val uri = contentUriFor(id, category)
        return try {
            resolver.query(
                uri,
                projectionFor(category),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) parseCursorRow(cursor, category) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun parseCursorRow(cursor: Cursor, category: MediaCategory): MediaItem? {
        val idCol = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
        if (idCol == -1) return null
        val id = cursor.getLong(idCol)
        if (id <= 0L) return null

        val nameCol = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
        val mimeCol = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
        val sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
        val dateCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
        val widthCol = cursor.getColumnIndex(MediaStore.MediaColumns.WIDTH)
        val heightCol = cursor.getColumnIndex(MediaStore.MediaColumns.HEIGHT)
        val durationCol = cursor.getColumnIndex(MediaStore.MediaColumns.DURATION)
        val artistCol = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST)
        val albumCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM)

        val name = if (nameCol != -1) cursor.getString(nameCol) else null
        val mime = if (mimeCol != -1) cursor.getString(mimeCol) else null
        val size = if (sizeCol != -1) cursor.getLong(sizeCol) else 0L
        val dateAdded = if (dateCol != -1) cursor.getLong(dateCol) else 0L
        val width = if (widthCol != -1 && !cursor.isNull(widthCol)) cursor.getInt(widthCol) else 0
        val height = if (heightCol != -1 && !cursor.isNull(heightCol)) cursor.getInt(heightCol) else 0
        val duration = if (durationCol != -1 && !cursor.isNull(durationCol)) cursor.getLong(durationCol) else 0L
        val artist = if (artistCol != -1 && !cursor.isNull(artistCol)) {
            cursor.getString(artistCol)?.takeIf { it.isNotBlank() && it != "<unknown>" }
        } else null
        val album = if (albumCol != -1 && !cursor.isNull(albumCol)) {
            cursor.getString(albumCol)?.takeIf { it.isNotBlank() && it != "<unknown>" }
        } else null

        if (size <= 0L) return null

        return MediaItem(
            id = id,
            displayName = name?.takeIf { it.isNotBlank() } ?: "media_$id",
            mimeType = mime?.takeIf { it.isNotBlank() } ?: fallbackMimeType(category),
            sizeBytes = size,
            category = category,
            durationMs = duration.coerceAtLeast(0L),
            width = width.coerceAtLeast(0),
            height = height.coerceAtLeast(0),
            dateAddedSec = dateAdded.coerceAtLeast(0L),
            artist = artist,
            album = album
        )
    }

    private fun collectionUriFor(category: MediaCategory): Uri = when (category) {
        MediaCategory.VIDEO -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        MediaCategory.IMAGE -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        MediaCategory.AUDIO -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
    }

    private fun contentUriFor(id: Long, category: MediaCategory): Uri =
        ContentUris.withAppendedId(collectionUriFor(category), id)

    private fun projectionFor(category: MediaCategory): Array<String> = when (category) {
        MediaCategory.VIDEO -> arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_ADDED,
            MediaStore.MediaColumns.WIDTH,
            MediaStore.MediaColumns.HEIGHT,
            MediaStore.MediaColumns.DURATION
        )
        MediaCategory.IMAGE -> arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_ADDED,
            MediaStore.MediaColumns.WIDTH,
            MediaStore.MediaColumns.HEIGHT
        )
        MediaCategory.AUDIO -> arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_ADDED,
            MediaStore.MediaColumns.DURATION,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM
        )
    }

    private fun fallbackMimeType(category: MediaCategory): String = when (category) {
        MediaCategory.VIDEO -> "video/mp4"
        MediaCategory.IMAGE -> "image/jpeg"
        MediaCategory.AUDIO -> "audio/mpeg"
    }
}
