package com.example.data

import android.Manifest
import android.app.RecoverableSecurityException
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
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
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class OpenMediaStream(
    val pfd: ParcelFileDescriptor,
    val length: Long,
    val mimeType: String,
    val displayName: String,
    val isDocument: Boolean = false
)

data class PendingDeleteRequest(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    val category: MediaCategory,
    val requestedAtMs: Long
)

sealed interface DeleteResult {
    data object Deleted : DeleteResult
    data class NeedsPhoneConfirmation(val item: MediaItem) : DeleteResult
    data object NotFound : DeleteResult
    data class Failed(val message: String) : DeleteResult
}

private data class DocumentEntry(
    val id: Long,
    val uri: Uri,
    val item: MediaItem
)

class MediaRepository(
    private val context: Context,
    private val documentFoldersProvider: () -> Set<String> = { emptySet() }
) {
    companion object {
        // High offset keeps synthetic document IDs distinct from MediaStore IDs
        // while staying strictly inside JavaScript's safe integer range (2^53 - 1).
        private const val DOCUMENT_ID_BASE = 1_000_000_000_000_000L
        private const val MAX_DOCUMENT_DEPTH = 4
        private const val MAX_DOCUMENTS = 2000
    }

    private val resolver: ContentResolver = context.contentResolver

    // Keep thumbnails bounded in memory (max 12 MB cache)
    private val thumbnailCache = object : LruCache<Long, ByteArray>(12 * 1024 * 1024) {
        override fun sizeOf(key: Long, value: ByteArray): Int = value.size
    }

    // Track known item categories for fast single-item lookup
    @Volatile
    private var lastCategoryMap: Map<Long, MediaCategory> = emptyMap()

    // Maps synthetic document ID -> SAF document URI + metadata (never exposed to browser)
    private val documentEntries = ConcurrentHashMap<Long, DocumentEntry>()

    // Deletes waiting for the phone owner's confirmation inside the app.
    // Android does not let an app silently delete photos/videos it did not
    // create; the owner confirms once and the file is removed from the phone.
    private val _pendingDeletes = MutableStateFlow<List<PendingDeleteRequest>>(emptyList())
    val pendingDeletes: StateFlow<List<PendingDeleteRequest>> = _pendingDeletes.asStateFlow()

    fun deleteMedia(id: Long): DeleteResult {
        if (id <= 0L) return DeleteResult.NotFound

        if (id >= DOCUMENT_ID_BASE) {
            val entry = documentEntries[id] ?: run {
                scanDocuments()
                documentEntries[id]
            } ?: return DeleteResult.NotFound
            return try {
                if (DocumentsContract.deleteDocument(resolver, entry.uri)) {
                    documentEntries.remove(id)
                    thumbnailCache.remove(id)
                    DeleteResult.Deleted
                } else {
                    DeleteResult.Failed(
                        "Could not delete this document. In the phone app, remove the Documents folder and select it again to allow deleting."
                    )
                }
            } catch (_: SecurityException) {
                DeleteResult.Failed(
                    "Documents folder is read-only. In the phone app, remove the Documents folder and select it again to allow deleting."
                )
            } catch (e: Exception) {
                DeleteResult.Failed("Delete failed: ${e.message ?: "unknown error"}")
            }
        }

        val item = getMediaItemById(id) ?: return DeleteResult.NotFound
        val uri = contentUriFor(item.id, item.category)
        return try {
            val rows = resolver.delete(uri, null, null)
            if (rows > 0) {
                thumbnailCache.remove(id)
                lastCategoryMap = lastCategoryMap - id
                DeleteResult.Deleted
            } else if (getMediaItemById(id) == null) {
                DeleteResult.NotFound
            } else {
                queuePendingDelete(item, uri)
            }
        } catch (_: RecoverableSecurityException) {
            queuePendingDelete(item, uri)
        } catch (_: SecurityException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                queuePendingDelete(item, uri)
            } else {
                DeleteResult.Failed("Android did not allow deleting this file.")
            }
        } catch (e: Exception) {
            DeleteResult.Failed("Delete failed: ${e.message ?: "unknown error"}")
        }
    }

    private fun queuePendingDelete(item: MediaItem, uri: Uri): DeleteResult {
        val request = PendingDeleteRequest(
            id = item.id,
            uri = uri,
            displayName = item.displayName,
            category = item.category,
            requestedAtMs = System.currentTimeMillis()
        )
        _pendingDeletes.value = _pendingDeletes.value.filter { it.id != item.id } + request
        return DeleteResult.NeedsPhoneConfirmation(item)
    }

    fun dismissPendingDelete(id: Long) {
        _pendingDeletes.value = _pendingDeletes.value.filter { it.id != id }
    }

    fun onPendingDeleteConfirmed(id: Long) {
        dismissPendingDelete(id)
        thumbnailCache.remove(id)
        lastCategoryMap = lastCategoryMap - id
    }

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
        val hasMedia = hasAnyMediaAccess()
        val docs = scanDocuments()
        return MediaStats(
            videoCount = if (hasMedia) countCollection(MediaStore.Video.Media.EXTERNAL_CONTENT_URI) else 0,
            imageCount = if (hasMedia) countCollection(MediaStore.Images.Media.EXTERNAL_CONTENT_URI) else 0,
            audioCount = if (hasMedia) countCollection(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI) else 0,
            documentCount = docs.size,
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

        val hasMedia = hasAnyMediaAccess()
        val hasDocs = documentFoldersProvider().isNotEmpty()
        if (!hasMedia && !hasDocs) {
            return MediaPage(
                items = emptyList(),
                pagination = PaginationInfo(safePage, safeLimit, 0, 0, false, false)
            )
        }

        val collected = mutableListOf<MediaItem>()
        val categoriesToQuery = if (typeFilter != null) {
            listOf(typeFilter)
        } else {
            listOf(MediaCategory.VIDEO, MediaCategory.IMAGE, MediaCategory.AUDIO, MediaCategory.DOCUMENT)
        }

        val queryLower = searchQuery?.trim()?.lowercase().orEmpty()

        for (category in categoriesToQuery) {
            val items = when {
                category == MediaCategory.DOCUMENT -> scanDocuments()
                hasMedia -> queryCategory(category)
                else -> emptyList()
            }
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
                    (item.extension?.lowercase()?.contains(queryLower) == true) ||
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
        if (id <= 0L) return null

        if (id >= DOCUMENT_ID_BASE) {
            documentEntries[id]?.let { return it.item }
            scanDocuments()
            return documentEntries[id]?.item
        }

        if (!hasAnyMediaAccess()) return null

        val cachedCategory = lastCategoryMap[id]
        if (cachedCategory != null && cachedCategory != MediaCategory.DOCUMENT) {
            querySingleById(id, cachedCategory)?.let { return it }
        }

        for (category in listOf(MediaCategory.VIDEO, MediaCategory.IMAGE, MediaCategory.AUDIO)) {
            if (category == cachedCategory) continue
            querySingleById(id, category)?.let {
                lastCategoryMap = lastCategoryMap + (id to category)
                return it
            }
        }
        return null
    }

    fun openMediaStream(id: Long): OpenMediaStream? {
        if (id >= DOCUMENT_ID_BASE) {
            val entry = documentEntries[id] ?: run {
                scanDocuments()
                documentEntries[id]
            } ?: return null
            return try {
                val pfd = resolver.openFileDescriptor(entry.uri, "r") ?: return null
                val actualSize = pfd.statSize.takeIf { it >= 0L } ?: entry.item.sizeBytes
                OpenMediaStream(
                    pfd = pfd,
                    length = actualSize.coerceAtLeast(0L),
                    mimeType = safeServedMimeType(entry.item.mimeType, entry.item.extension),
                    displayName = entry.item.displayName,
                    isDocument = true
                )
            } catch (_: Exception) {
                null
            }
        }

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
                displayName = item.displayName,
                isDocument = false
            )
        } catch (_: Exception) {
            null
        }
    }

    fun getThumbnailBytes(id: Long): ByteArray? {
        if (id <= 0L) return null
        thumbnailCache.get(id)?.let { return it }

        if (id >= DOCUMENT_ID_BASE) {
            val entry = documentEntries[id] ?: run {
                scanDocuments()
                documentEntries[id]
            } ?: return null
            if (!isPdfItem(entry.item)) return null
            val pdfThumb = renderPdfThumbnail(entry.uri) ?: return null
            return compressBitmapToCache(id, pdfThumb)
        }

        if (!hasAnyMediaAccess()) return null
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
        return compressBitmapToCache(id, bitmap)
    }

    private fun compressBitmapToCache(id: Long, bitmap: Bitmap): ByteArray? {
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

    private fun renderPdfThumbnail(uri: Uri): Bitmap? {
        return try {
            resolver.openFileDescriptor(uri, "r")?.use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    if (renderer.pageCount <= 0) return null
                    renderer.openPage(0).use { page ->
                        val maxWidth = 420
                        val scale = (maxWidth.toFloat() / page.width.coerceAtLeast(1)).coerceIn(0.2f, 2.0f)
                        val w = (page.width * scale).toInt().coerceIn(64, 600)
                        val h = (page.height * scale).toInt().coerceIn(64, 800)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bmp
                    }
                }
            }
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
                MediaCategory.DOCUMENT -> null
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
                MediaCategory.DOCUMENT -> null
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

    private fun scanDocuments(): List<MediaItem> {
        val folders = documentFoldersProvider()
        if (folders.isEmpty()) {
            documentEntries.clear()
            return emptyList()
        }

        val collected = mutableListOf<DocumentEntry>()
        for (folderStr in folders) {
            if (collected.size >= MAX_DOCUMENTS) break
            val treeUri = try {
                Uri.parse(folderStr)
            } catch (_: Exception) {
                continue
            }
            val rootDocId = try {
                DocumentsContract.getTreeDocumentId(treeUri)
            } catch (_: Exception) {
                continue
            }
            walkDocumentTree(treeUri, rootDocId, depth = 0, out = collected)
        }

        documentEntries.clear()
        collected.forEach { documentEntries[it.id] = it }
        return collected.map { it.item }
    }

    private fun walkDocumentTree(
        treeUri: Uri,
        parentDocId: String,
        depth: Int,
        out: MutableList<DocumentEntry>
    ) {
        if (depth > MAX_DOCUMENT_DEPTH || out.size >= MAX_DOCUMENTS) return

        val childrenUri = try {
            DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        } catch (_: Exception) {
            return
        }

        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )

        try {
            resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                while (cursor.moveToNext() && out.size < MAX_DOCUMENTS) {
                    if (idIdx == -1) continue
                    val docId = cursor.getString(idIdx) ?: continue
                    val displayName = if (nameIdx != -1) cursor.getString(nameIdx) else null
                    val name = displayName?.takeIf { it.isNotBlank() } ?: continue
                    if (name.startsWith(".")) continue

                    val rawMime = if (mimeIdx != -1) cursor.getString(mimeIdx).orEmpty() else ""
                    if (rawMime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        walkDocumentTree(treeUri, docId, depth + 1, out)
                        continue
                    }

                    // Skip pure photo/video/audio files so they remain organized in media tabs
                    val lowerMime = rawMime.lowercase()
                    if (lowerMime.startsWith("image/") ||
                        lowerMime.startsWith("video/") ||
                        lowerMime.startsWith("audio/")
                    ) {
                        continue
                    }

                    val ext = name.substringAfterLast('.', "").lowercase().takeIf { it.isNotEmpty() && it.length <= 10 }
                    val resolvedMime = rawMime.takeIf { it.isNotBlank() && it != "application/octet-stream" }
                        ?: guessDocumentMimeType(ext)
                    val size = if (sizeIdx != -1 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx).coerceAtLeast(0L) else 0L
                    val modifiedSec = if (modIdx != -1 && !cursor.isNull(modIdx)) {
                        (cursor.getLong(modIdx) / 1000L).coerceAtLeast(0L)
                    } else 0L

                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    val syntheticId = computeDocumentId(docUri.toString())
                    val item = MediaItem(
                        id = syntheticId,
                        displayName = name,
                        mimeType = resolvedMime,
                        sizeBytes = size,
                        category = MediaCategory.DOCUMENT,
                        dateAddedSec = modifiedSec,
                        extension = ext
                    )
                    out.add(DocumentEntry(syntheticId, docUri, item))
                }
            }
        } catch (_: SecurityException) {
            return
        } catch (_: Exception) {
            return
        }
    }

    private fun computeDocumentId(uriKey: String): Long {
        val digest = MessageDigest.getInstance("SHA-256").digest(uriKey.toByteArray(Charsets.UTF_8))
        var value = 0L
        for (i in 0 until 6) {
            value = (value shl 8) or (digest[i].toLong() and 0xFFL)
        }
        return DOCUMENT_ID_BASE + (value and 0x0000_FFFF_FFFF_FFFFL)
    }

    private fun isPdfItem(item: MediaItem): Boolean =
        item.mimeType.equals("application/pdf", ignoreCase = true) ||
            item.extension.equals("pdf", ignoreCase = true)

    private fun safeServedMimeType(rawMime: String, ext: String?): String {
        val lowerExt = ext?.lowercase().orEmpty()
        val lowerMime = rawMime.lowercase()
        // Prevent stored HTML/SVG/JS/XML documents from executing scripts on the server origin
        if (lowerExt in setOf("html", "htm", "xhtml", "svg", "js", "mjs", "xml") ||
            lowerMime.contains("html") || lowerMime.contains("svg") || lowerMime.contains("javascript")
        ) {
            return "application/octet-stream"
        }
        if (lowerExt == "pdf" || lowerMime == "application/pdf") return "application/pdf"
        if (lowerExt in setOf("txt", "md", "csv", "log", "json") || lowerMime.startsWith("text/plain")) {
            return "text/plain; charset=utf-8"
        }
        return rawMime.ifBlank { guessDocumentMimeType(ext) }
    }

    private fun guessDocumentMimeType(ext: String?): String = when (ext?.lowercase()) {
        "pdf" -> "application/pdf"
        "doc" -> "application/msword"
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "xls" -> "application/vnd.ms-excel"
        "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        "ppt" -> "application/vnd.ms-powerpoint"
        "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
        "txt", "log", "md" -> "text/plain; charset=utf-8"
        "csv" -> "text/csv; charset=utf-8"
        "json" -> "application/json"
        "epub" -> "application/epub+zip"
        "rtf" -> "application/rtf"
        "zip" -> "application/zip"
        "rar" -> "application/x-rar-compressed"
        "7z" -> "application/x-7z-compressed"
        "apk" -> "application/vnd.android.package-archive"
        else -> "application/octet-stream"
    }

    private fun collectionUriFor(category: MediaCategory): Uri = when (category) {
        MediaCategory.VIDEO -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        MediaCategory.IMAGE -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        MediaCategory.AUDIO -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        MediaCategory.DOCUMENT -> MediaStore.Files.getContentUri("external")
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
        MediaCategory.DOCUMENT -> arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_ADDED
        )
    }

    private fun fallbackMimeType(category: MediaCategory): String = when (category) {
        MediaCategory.VIDEO -> "video/mp4"
        MediaCategory.IMAGE -> "image/jpeg"
        MediaCategory.AUDIO -> "audio/mpeg"
        MediaCategory.DOCUMENT -> "application/octet-stream"
    }
}
