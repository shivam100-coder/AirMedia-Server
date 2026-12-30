package com.example.server

import android.content.Context
import android.os.Build
import com.example.data.MediaRepository
import com.example.model.MediaCategory
import com.example.model.MediaItem
import com.example.model.PaginationInfo
import com.example.security.PairingManager
import com.example.service.ControlAccessibilityService
import com.example.service.ScreenMirrorManager
import com.example.security.PairingResult
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.FileInputStream
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class LocalMediaHttpServer(
    private val context: Context,
    private val port: Int,
    private val mediaRepository: MediaRepository,
    private val pairingManager: PairingManager,
    private val tokenExpiryHoursProvider: () -> Int,
    private val corsPolicy: CorsPolicy,
    private val startedAtMs: Long,
    private val serverVersion: String = "1.0.0"
) {
    companion object {
        private const val MAX_REQUEST_LINE_LEN = 4096
        private const val MAX_HEADER_LINE_LEN = 8192
        private const val MAX_HEADERS = 64
        private const val MAX_BODY_BYTES = 16 * 1024
        private const val STREAM_BUFFER_BYTES = 64 * 1024
        private const val SOCKET_READ_TIMEOUT_MS = 15_000
        private const val ACCEPT_TIMEOUT_MS = 800
        private const val MAX_WORKERS = 16
    }

    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null
    private var workerPool: ExecutorService? = null

    val isRunning: Boolean get() = running.get()

    @Throws(IOException::class)
    fun start() {
        if (!running.compareAndSet(false, true)) return

        val socket = ServerSocket()
        try {
            socket.reuseAddress = true
            socket.soTimeout = ACCEPT_TIMEOUT_MS
            socket.bind(InetSocketAddress(InetAddress.getByName("0.0.0.0"), port), 32)
            serverSocket = socket
        } catch (e: IOException) {
            running.set(false)
            try { socket.close() } catch (_: Exception) {}
            throw e
        }

        val pool = Executors.newFixedThreadPool(MAX_WORKERS)
        workerPool = pool

        acceptThread = Thread({
            while (running.get()) {
                val clientSocket = try {
                    socket.accept()
                } catch (_: SocketTimeoutException) {
                    continue
                } catch (_: IOException) {
                    if (!running.get()) break
                    continue
                }

                try {
                    clientSocket.soTimeout = SOCKET_READ_TIMEOUT_MS
                    clientSocket.tcpNoDelay = true
                    pool.execute { handleClient(clientSocket) }
                } catch (_: Exception) {
                    try { clientSocket.close() } catch (_: Exception) {}
                }
            }
        }, "AirMedia-Accept-$port").apply {
            isDaemon = true
            start()
        }
    }

    fun stop() {
        if (!running.compareAndSet(true, false)) return
        try { serverSocket?.close() } catch (_: Exception) {}
        serverSocket = null
        try { acceptThread?.interrupt() } catch (_: Exception) {}
        acceptThread = null
        workerPool?.shutdownNow()
        workerPool = null
    }

    private fun handleClient(socket: Socket) {
        socket.use { s ->
            val input = BufferedInputStream(s.getInputStream(), 8192)
            val output = BufferedOutputStream(s.getOutputStream(), STREAM_BUFFER_BYTES)
            val remoteIp = s.inetAddress?.hostAddress ?: "unknown"

            val request = try {
                readRequest(input, remoteIp)
            } catch (_: IllegalArgumentException) {
                writeJson(output, 400, "Bad Request", errorJson("BAD_REQUEST", "Malformed HTTP request."), null, false)
                return
            } catch (_: IOException) {
                return
            } ?: return

            val allowedOrigin = corsPolicy.allowedOriginFor(request.header("origin"))

            if (request.method == "OPTIONS") {
                writePreflight(output, request, allowedOrigin)
                return
            }

            try {
                routeRequest(request, output, allowedOrigin)
            } catch (_: IOException) {
                // Client disconnected mid-stream; ignore cleanly
            } catch (_: Exception) {
                try {
                    writeJson(
                        output, 500, "Internal Server Error",
                        errorJson("INTERNAL_ERROR", "Unable to process request."),
                        allowedOrigin, request.method == "HEAD"
                    )
                } catch (_: IOException) {}
            }
        }
    }

    private fun routeRequest(req: HttpRequest, out: BufferedOutputStream, origin: String?) {
        val isHead = req.method == "HEAD"
        val path = req.path

        when {
            path == "/api/status" && (req.method == "GET" || isHead) -> {
                handleStatus(out, origin, isHead)
            }
            path == "/api/pair" && req.method == "POST" -> {
                handlePair(req, out, origin)
            }
            path == "/api/revoke" && req.method == "POST" -> {
                handleRevoke(req, out, origin)
            }
            path == "/api/refresh-ticket" && req.method == "POST" -> {
                handleRefreshTicket(req, out, origin)
            }
            path == "/api/stats" && (req.method == "GET" || isHead) -> {
                if (!isAuthorized(req, allowTicket = true)) {
                    writeUnauthorized(out, origin, isHead)
                    return
                }
                handleStats(out, origin, isHead)
            }
            path == "/api/media" && (req.method == "GET" || isHead) -> {
                if (!isAuthorized(req, allowTicket = true)) {
                    writeUnauthorized(out, origin, isHead)
                    return
                }
                handleMediaList(req, out, origin, isHead)
            }
            path.startsWith("/api/media/") && req.method == "DELETE" -> {
                // Destructive action: full session token only, never a media ticket.
                if (!isAuthorized(req, allowTicket = false)) {
                    writeUnauthorized(out, origin, false)
                    return
                }
                val id = MediaIdValidator.parsePositiveId(path.removePrefix("/api/media/"))
                if (id == null) {
                    writeJson(out, 400, "Bad Request", errorJson("INVALID_ID", "Invalid media identifier."), origin, false)
                    return
                }
                handleDeleteMedia(id, out, origin)
            }
            path.startsWith("/api/media/") && (req.method == "GET" || isHead) -> {
                if (!isAuthorized(req, allowTicket = true)) {
                    writeUnauthorized(out, origin, isHead)
                    return
                }
                val id = MediaIdValidator.parsePositiveId(path.removePrefix("/api/media/"))
                if (id == null) {
                    writeJson(out, 400, "Bad Request", errorJson("INVALID_ID", "Invalid media identifier."), origin, isHead)
                    return
                }
                handleMediaDetail(id, out, origin, isHead)
            }
            path.startsWith("/api/thumbnail/") && (req.method == "GET" || isHead) -> {
                if (!isAuthorized(req, allowTicket = true)) {
                    writeUnauthorized(out, origin, isHead)
                    return
                }
                val id = MediaIdValidator.parsePositiveId(path.removePrefix("/api/thumbnail/"))
                if (id == null) {
                    writeJson(out, 400, "Bad Request", errorJson("INVALID_ID", "Invalid media identifier."), origin, isHead)
                    return
                }
                handleThumbnail(id, out, origin, isHead)
            }
            path.startsWith("/media/") && (req.method == "GET" || isHead) -> {
                if (!isAuthorized(req, allowTicket = true)) {
                    writeUnauthorized(out, origin, isHead)
                    return
                }
                val id = MediaIdValidator.parsePositiveId(path.removePrefix("/media/"))
                if (id == null) {
                    writeJson(out, 400, "Bad Request", errorJson("INVALID_ID", "Invalid media identifier."), origin, isHead)
                    return
                }
                handleMediaStream(id, req, out, origin, isHead)
            }
            path == "/api/screen/status" && (req.method == "GET" || isHead) -> {
                if (!isAuthorized(req, allowTicket = true)) {
                    writeUnauthorized(out, origin, isHead)
                    return
                }
                val data = JSONObject()
                    .put("active", ScreenMirrorManager.active.value)
                    .put("audio", ScreenMirrorManager.audioActive)
                    .put("quality", ScreenMirrorManager.qualityMode)
                    .put("control", ControlAccessibilityService.isEnabled)
                writeJson(out, 200, "OK", successJson(data, "Screen mirror status."), origin, isHead)
            }
            path == "/api/screen/stream" && req.method == "GET" -> {
                if (!isAuthorized(req, allowTicket = true)) {
                    writeUnauthorized(out, origin, false)
                    return
                }
                handleScreenStream(out, origin)
            }
            path == "/api/screen/audio" && req.method == "GET" -> {
                if (!isAuthorized(req, allowTicket = true)) {
                    writeUnauthorized(out, origin, false)
                    return
                }
                handleScreenAudio(out, origin)
            }
            path == "/api/screen/quality" && req.method == "POST" -> {
                if (!isAuthorized(req, allowTicket = false)) {
                    writeUnauthorized(out, origin, false)
                    return
                }
                val json = try {
                    if (req.body.isBlank()) JSONObject() else JSONObject(req.body)
                } catch (_: Exception) {
                    JSONObject()
                }
                ScreenMirrorManager.setQualityMode(json.optString("mode", "smooth"))
                val data = JSONObject().put("quality", ScreenMirrorManager.qualityMode)
                writeJson(out, 200, "OK", successJson(data, "Mirror quality updated."), origin, false)
            }
            path.startsWith("/api/control/") && req.method == "POST" -> {
                // Phone control: full session token only, never a media ticket.
                if (!isAuthorized(req, allowTicket = false)) {
                    writeUnauthorized(out, origin, false)
                    return
                }
                handleControl(path.removePrefix("/api/control/"), req, out, origin)
            }
            path.startsWith("/api/") || path.startsWith("/media/") -> {
                writeJson(out, 404, "Not Found", errorJson("NOT_FOUND", "Endpoint not found."), origin, isHead)
            }
            req.method == "GET" || isHead -> {
                handleStaticAsset(path, out, origin, isHead)
            }
            else -> {
                writeJson(out, 405, "Method Not Allowed", errorJson("METHOD_NOT_ALLOWED", "HTTP method not supported."), origin, isHead)
            }
        }
    }

    private fun isAuthorized(req: HttpRequest, allowTicket: Boolean): Boolean {
        if (pairingManager.validateSessionToken(req.bearerToken()) != null) return true
        if (allowTicket && pairingManager.validateMediaTicket(req.mediaTicket()) != null) return true
        return false
    }

    private fun handleStatus(out: BufferedOutputStream, origin: String?, isHead: Boolean) {
        val uptimeSec = ((System.currentTimeMillis() - startedAtMs) / 1000L).coerceAtLeast(0L)
        val data = JSONObject().apply {
            put("serverName", "AirMedia Server")
            put("version", serverVersion)
            put("deviceModel", "${Build.MANUFACTURER} ${Build.MODEL}".trim())
            put("status", "running")
            put("authRequired", true)
            put("pairingMethods", JSONArray().put("qr_token").put("pin"))
            put("uptimeSeconds", uptimeSec)
            put("activeClients", pairingManager.getActiveClients().size)
            put("permissionsGranted", mediaRepository.hasAnyMediaAccess())
        }
        writeJson(out, 200, "OK", successJson(data, "Server is running."), origin, isHead)
    }

    private fun handlePair(req: HttpRequest, out: BufferedOutputStream, origin: String?) {
        val json = try {
            if (req.body.isBlank()) JSONObject() else JSONObject(req.body)
        } catch (_: Exception) {
            writeJson(out, 400, "Bad Request", errorJson("INVALID_JSON", "Request body must be valid JSON."), origin, false)
            return
        }

        val token = json.optString("token", "").takeIf { it.isNotBlank() }
        val pin = json.optString("pin", "").takeIf { it.isNotBlank() }
        val explicitLabel = json.optString("deviceName", "").takeIf { it.isNotBlank() }
        val uaLabel = summarizeUserAgent(req.header("user-agent"))
        val deviceLabel = explicitLabel ?: uaLabel

        if (token == null && pin == null) {
            writeJson(
                out, 400, "Bad Request",
                errorJson("MISSING_CREDENTIALS", "Provide a pairing token or 6-digit PIN."),
                origin, false
            )
            return
        }

        when (val result = pairingManager.pairClient(
            tokenInput = token,
            pinInput = pin,
            remoteAddress = req.remoteAddress,
            deviceLabel = deviceLabel,
            tokenExpiryHours = tokenExpiryHoursProvider()
        )) {
            is PairingResult.Success -> {
                val data = JSONObject().apply {
                    put("clientId", result.clientId)
                    put("sessionToken", result.sessionToken)
                    put("mediaTicket", result.mediaTicket)
                    put("sessionExpiresAtMs", result.sessionExpiresAtMs ?: JSONObject.NULL)
                    put("ticketExpiresAtMs", result.ticketExpiresAtMs)
                    put("deviceLabel", deviceLabel)
                }
                writeJson(out, 200, "OK", successJson(data, "Paired successfully."), origin, false)
            }
            is PairingResult.InvalidCredentials -> {
                val data = JSONObject().put("remainingAttempts", result.remainingAttempts)
                val envelope = JSONObject().apply {
                    put("success", false)
                    put("data", data)
                    put("error", "INVALID_CREDENTIALS")
                    put("message", "Invalid pairing PIN or token. ${result.remainingAttempts} attempt(s) left.")
                    put("pagination", JSONObject.NULL)
                }
                writeJson(out, 401, "Unauthorized", envelope.toString(), origin, false)
            }
            is PairingResult.RateLimited -> {
                val data = JSONObject().put("retryAfterSeconds", result.retryAfterSeconds)
                val envelope = JSONObject().apply {
                    put("success", false)
                    put("data", data)
                    put("error", "RATE_LIMITED")
                    put("message", "Too many failed pairing attempts. Try again in ${result.retryAfterSeconds}s.")
                    put("pagination", JSONObject.NULL)
                }
                writeJson(out, 429, "Too Many Requests", envelope.toString(), origin, false)
            }
        }
    }

    private fun handleRevoke(req: HttpRequest, out: BufferedOutputStream, origin: String?) {
        val callerSession = pairingManager.validateSessionToken(req.bearerToken())
        if (callerSession == null) {
            writeUnauthorized(out, origin, false)
            return
        }

        val json = try {
            if (req.body.isBlank()) JSONObject() else JSONObject(req.body)
        } catch (_: Exception) {
            JSONObject()
        }

        val targetId = json.optString("clientId", "").takeIf { it.isNotBlank() }
        val revoked = if (targetId != null && targetId == callerSession.clientId) {
            pairingManager.revokeClient(targetId)
        } else {
            pairingManager.revokeClient(callerSession.clientId)
        }

        val data = JSONObject().put("revoked", revoked).put("clientId", callerSession.clientId)
        writeJson(out, 200, "OK", successJson(data, if (revoked) "Session revoked." else "Session not found."), origin, false)
    }

    private fun handleRefreshTicket(req: HttpRequest, out: BufferedOutputStream, origin: String?) {
        val refreshed = pairingManager.refreshMediaTicket(req.bearerToken())
        if (refreshed == null) {
            writeUnauthorized(out, origin, false)
            return
        }
        val data = JSONObject().apply {
            put("mediaTicket", refreshed.first)
            put("ticketExpiresAtMs", refreshed.second)
        }
        writeJson(out, 200, "OK", successJson(data, "Media ticket refreshed."), origin, false)
    }

    private fun handleStats(out: BufferedOutputStream, origin: String?, isHead: Boolean) {
        val stats = mediaRepository.getMediaStats()
        val data = JSONObject().apply {
            put("totalVideos", stats.videoCount)
            put("totalImages", stats.imageCount)
            put("totalAudio", stats.audioCount)
            put("totalDocuments", stats.documentCount)
            put("totalMedia", stats.totalCount)
            put("lastRefreshedMs", stats.lastRefreshedMs)
        }
        writeJson(out, 200, "OK", successJson(data, "Media library stats retrieved."), origin, isHead)
    }

    private fun handleMediaList(req: HttpRequest, out: BufferedOutputStream, origin: String?, isHead: Boolean) {
        val typeParam = req.queryParams["type"]
        val category = if (typeParam.isNullOrBlank() || typeParam.equals("all", ignoreCase = true)) {
            null
        } else {
            MediaCategory.fromApi(typeParam) ?: run {
                writeJson(
                    out, 400, "Bad Request",
                    errorJson("INVALID_TYPE", "Supported types are video, image, audio, document, or all."),
                    origin, isHead
                )
                return
            }
        }

        val searchQuery = req.queryParams["q"]?.take(120)
        val sort = req.queryParams["sort"] ?: "date"
        val order = req.queryParams["order"] ?: "desc"
        val page = req.queryParams["page"]?.toIntOrNull() ?: 1
        val limit = req.queryParams["limit"]?.toIntOrNull() ?: 40

        val mediaPage = mediaRepository.queryMedia(
            typeFilter = category,
            searchQuery = searchQuery,
            sort = sort,
            order = order,
            page = page,
            limit = limit
        )

        val array = JSONArray()
        mediaPage.items.forEach { array.put(mediaItemToJson(it)) }

        writeJson(
            out, 200, "OK",
            successJson(array, "Media items retrieved.", mediaPage.pagination),
            origin, isHead
        )
    }

    private fun handleMediaDetail(id: Long, out: BufferedOutputStream, origin: String?, isHead: Boolean) {
        val item = mediaRepository.getMediaItemById(id)
        if (item == null) {
            writeJson(out, 404, "Not Found", errorJson("MEDIA_NOT_FOUND", "Media item not found or removed."), origin, isHead)
            return
        }
        writeJson(out, 200, "OK", successJson(mediaItemToJson(item), "Media details retrieved."), origin, isHead)
    }

    private fun handleDeleteMedia(id: Long, out: BufferedOutputStream, origin: String?) {
        when (val result = mediaRepository.deleteMedia(id)) {
            is com.example.data.DeleteResult.Deleted -> {
                val data = JSONObject().apply {
                    put("id", id)
                    put("status", "deleted")
                }
                writeJson(out, 200, "OK", successJson(data, "Deleted from phone."), origin, false)
            }
            is com.example.data.DeleteResult.NeedsPhoneConfirmation -> {
                val data = JSONObject().apply {
                    put("id", id)
                    put("status", "needs_phone_confirmation")
                    put("name", result.item.displayName)
                }
                writeJson(
                    out, 202, "Accepted",
                    successJson(data, "Confirm delete inside the AirMedia app on the phone."),
                    origin, false
                )
            }
            is com.example.data.DeleteResult.NotFound -> {
                writeJson(out, 404, "Not Found", errorJson("MEDIA_NOT_FOUND", "Media item not found or removed."), origin, false)
            }
            is com.example.data.DeleteResult.Failed -> {
                writeJson(out, 403, "Forbidden", errorJson("DELETE_FAILED", result.message), origin, false)
            }
        }
    }

    private fun handleThumbnail(id: Long, out: BufferedOutputStream, origin: String?, isHead: Boolean) {
        val bytes = mediaRepository.getThumbnailBytes(id)
        if (bytes == null || bytes.isEmpty()) {
            writeJson(out, 404, "Not Found", errorJson("THUMBNAIL_NOT_FOUND", "Thumbnail unavailable."), origin, isHead)
            return
        }

        val headers = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: image/jpeg\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("Cache-Control: private, max-age=3600\r\n")
            append("X-Content-Type-Options: nosniff\r\n")
            appendCorsHeaders(origin)
            append("Connection: close\r\n\r\n")
        }
        out.write(headers.toByteArray(Charsets.ISO_8859_1))
        if (!isHead) {
            out.write(bytes)
        }
        out.flush()
    }

    private fun handleMediaStream(
        id: Long,
        req: HttpRequest,
        out: BufferedOutputStream,
        origin: String?,
        isHead: Boolean
    ) {
        val opened = mediaRepository.openMediaStream(id)
        if (opened == null) {
            writeJson(out, 404, "Not Found", errorJson("MEDIA_NOT_FOUND", "Media file unavailable or deleted."), origin, isHead)
            return
        }

        opened.pfd.use { pfd ->
            val totalLength = opened.length
            val rangeHeader = req.header("range")
            val parsedRange = RangeParser.parse(rangeHeader, totalLength)

            if (parsedRange is RangeParseResult.Unsatisfiable) {
                val headers = buildString {
                    append("HTTP/1.1 416 Range Not Satisfiable\r\n")
                    append("Content-Range: bytes */$totalLength\r\n")
                    append("Accept-Ranges: bytes\r\n")
                    append("Content-Length: 0\r\n")
                    appendCorsHeaders(origin)
                    append("Connection: close\r\n\r\n")
                }
                out.write(headers.toByteArray(Charsets.ISO_8859_1))
                out.flush()
                return
            }

            val startByte: Long
            val endByte: Long
            val statusCode: Int
            val reason: String

            if (parsedRange is RangeParseResult.Single) {
                startByte = parsedRange.start
                endByte = parsedRange.end
                statusCode = 206
                reason = "Partial Content"
            } else {
                startByte = 0L
                endByte = (totalLength - 1L).coerceAtLeast(0L)
                statusCode = 200
                reason = "OK"
            }

            val contentLength = if (totalLength == 0L) 0L else (endByte - startByte + 1L)
            val forceDownload = req.queryParams["download"] == "1" ||
                req.queryParams["download"].equals("true", ignoreCase = true)
            val isInlineSafeDoc = opened.mimeType == "application/pdf" ||
                opened.mimeType.startsWith("text/plain")
            val headers = buildString {
                append("HTTP/1.1 $statusCode $reason\r\n")
                append("Content-Type: ${sanitizeHeaderValue(opened.mimeType)}\r\n")
                append("Accept-Ranges: bytes\r\n")
                append("Content-Length: $contentLength\r\n")
                if (statusCode == 206) {
                    append("Content-Range: bytes $startByte-$endByte/$totalLength\r\n")
                }
                if (forceDownload || (opened.isDocument && !isInlineSafeDoc)) {
                    append("Content-Disposition: attachment; filename=\"${sanitizeFilename(opened.displayName)}\"\r\n")
                } else if (opened.isDocument && isInlineSafeDoc) {
                    append("Content-Disposition: inline; filename=\"${sanitizeFilename(opened.displayName)}\"\r\n")
                }
                append("Cache-Control: private, no-transform\r\n")
                append("X-Content-Type-Options: nosniff\r\n")
                appendCorsHeaders(origin)
                append("Connection: close\r\n\r\n")
            }

            out.write(headers.toByteArray(Charsets.ISO_8859_1))
            if (isHead || contentLength == 0L) {
                out.flush()
                return
            }

            FileInputStream(pfd.fileDescriptor).channel.use { channel ->
                channel.position(startByte)
                val bufferArray = ByteArray(STREAM_BUFFER_BYTES)
                val buffer = ByteBuffer.wrap(bufferArray)
                var remaining = contentLength

                while (remaining > 0L) {
                    buffer.clear()
                    val toRead = remaining.coerceAtMost(bufferArray.size.toLong()).toInt()
                    buffer.limit(toRead)
                    val read = channel.read(buffer)
                    if (read <= 0) break
                    out.write(bufferArray, 0, read)
                    remaining -= read
                }
            }
            out.flush()
        }
    }

    /** Live phone-screen MJPEG stream for the dashboard Screen Mirror page. */
    private fun handleScreenStream(out: BufferedOutputStream, origin: String?) {
        val boundary = "airmediaframe"
        val headers = StringBuilder()
        headers.append("HTTP/1.1 200 OK\r\n")
        headers.append("Content-Type: multipart/x-mixed-replace; boundary=$boundary\r\n")
        headers.append("Cache-Control: no-store, no-cache, must-revalidate\r\n")
        headers.append("Pragma: no-cache\r\n")
        headers.append("Connection: close\r\n")
        headers.appendCorsHeaders(origin)
        headers.append("\r\n")
        out.write(headers.toString().toByteArray(Charsets.US_ASCII))
        out.flush()

        var sequence = 0L
        while (ScreenMirrorManager.active.value) {
            val next = ScreenMirrorManager.awaitFrame(sequence, 5000L) ?: break
            val (frame, frameSequence) = next
            sequence = frameSequence
            val partHeader = "--$boundary\r\n" +
                "Content-Type: image/jpeg\r\n" +
                "Content-Length: ${frame.size}\r\n\r\n"
            out.write(partHeader.toByteArray(Charsets.US_ASCII))
            out.write(frame)
            out.write("\r\n".toByteArray(Charsets.US_ASCII))
            out.flush()
        }
    }

    /** Live phone playback audio as raw PCM (48 kHz, stereo, 16-bit LE). */
    private fun handleScreenAudio(out: BufferedOutputStream, origin: String?) {
        val headers = StringBuilder()
        headers.append("HTTP/1.1 200 OK\r\n")
        headers.append("Content-Type: audio/L16;rate=48000;channels=2\r\n")
        headers.append("Cache-Control: no-store, no-cache, must-revalidate\r\n")
        headers.append("Connection: close\r\n")
        headers.appendCorsHeaders(origin)
        headers.append("\r\n")
        out.write(headers.toString().toByteArray(Charsets.US_ASCII))
        out.flush()

        val subscriber = ScreenMirrorManager.subscribeAudio()
        try {
            while (ScreenMirrorManager.active.value) {
                val chunk = subscriber.queue.poll(5, java.util.concurrent.TimeUnit.SECONDS)
                    ?: continue
                out.write(chunk)
                out.flush()
            }
        } finally {
            ScreenMirrorManager.unsubscribeAudio(subscriber)
        }
    }

    private fun handleControl(
        action: String,
        req: HttpRequest,
        out: BufferedOutputStream,
        origin: String?
    ) {
        val service = ControlAccessibilityService.instance
        if (service == null) {
            writeJson(
                out, 409, "Conflict",
                errorJson(
                    "CONTROL_NOT_ENABLED",
                    "Phone control is off. On the phone, open AirMedia and tap Enable phone control, then switch on AirMedia Phone Control in Accessibility settings."
                ),
                origin, false
            )
            return
        }
        val json = try {
            if (req.body.isBlank()) JSONObject() else JSONObject(req.body)
        } catch (_: Exception) {
            JSONObject()
        }
        val ok = when (action) {
            "tap" -> service.tap(
                json.optDouble("x", 0.5).toFloat(),
                json.optDouble("y", 0.5).toFloat()
            )
            "swipe" -> service.swipe(
                json.optDouble("fromX", 0.5).toFloat(),
                json.optDouble("fromY", 0.5).toFloat(),
                json.optDouble("toX", 0.5).toFloat(),
                json.optDouble("toY", 0.5).toFloat(),
                json.optLong("durationMs", 250)
            )
            "global" -> service.globalAction(json.optString("action", ""))
            "text" -> service.typeText(json.optString("text", ""))
            else -> false
        }
        val data = JSONObject().put("done", ok)
        writeJson(
            out, if (ok) 200 else 400, if (ok) "OK" else "Bad Request",
            if (ok) successJson(data, "Done.")
            else errorJson("CONTROL_FAILED", "Phone could not do that action."),
            origin, false
        )
    }

    private fun handleStaticAsset(rawPath: String, out: BufferedOutputStream, origin: String?, isHead: Boolean) {
        val safeRelative = MediaIdValidator.sanitizeAssetPath(rawPath)
        if (safeRelative == null) {
            writeJson(out, 400, "Bad Request", errorJson("INVALID_PATH", "Invalid asset path."), origin, isHead)
            return
        }

        val assetPath = "web/$safeRelative"
        val bytes = try {
            context.assets.open(assetPath).use { it.readBytes() }
        } catch (_: IOException) {
            // Fallback SPA index for clean client-side routes without extensions
            if (!safeRelative.contains('.')) {
                try {
                    context.assets.open("web/index.html").use { it.readBytes() }
                } catch (_: IOException) {
                    null
                }
            } else {
                null
            }
        }

        if (bytes == null) {
            writeJson(out, 404, "Not Found", errorJson("NOT_FOUND", "Resource not found."), origin, isHead)
            return
        }

        val mime = staticMimeType(if (safeRelative.contains('.')) safeRelative else "index.html")
        val headers = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: $mime\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("X-Content-Type-Options: nosniff\r\n")
            append("Referrer-Policy: no-referrer\r\n")
            append("Cache-Control: no-cache\r\n")
            appendCorsHeaders(origin)
            append("Connection: close\r\n\r\n")
        }
        out.write(headers.toByteArray(Charsets.ISO_8859_1))
        if (!isHead) {
            out.write(bytes)
        }
        out.flush()
    }

    private fun writeUnauthorized(out: BufferedOutputStream, origin: String?, isHead: Boolean) {
        writeJson(
            out, 401, "Unauthorized",
            errorJson("UNAUTHORIZED", "Pairing required or session expired. Reconnect using the QR code or 6-digit PIN."),
            origin, isHead
        )
    }

    private fun writePreflight(out: BufferedOutputStream, req: HttpRequest, origin: String?) {
        val headers = buildString {
            append("HTTP/1.1 204 No Content\r\n")
            appendCorsHeaders(origin)
            if (origin != null) {
                append("Access-Control-Allow-Methods: GET, HEAD, POST, DELETE, OPTIONS\r\n")
                append("Access-Control-Allow-Headers: Content-Type, Authorization, Range\r\n")
                append("Access-Control-Max-Age: 86400\r\n")
                if (req.header("access-control-request-private-network").equals("true", ignoreCase = true)) {
                    append("Access-Control-Allow-Private-Network: true\r\n")
                }
            }
            append("Content-Length: 0\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(headers.toByteArray(Charsets.ISO_8859_1))
        out.flush()
    }

    private fun writeJson(
        out: BufferedOutputStream,
        statusCode: Int,
        reason: String,
        body: String,
        origin: String?,
        isHead: Boolean
    ) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 $statusCode $reason\r\n")
            append("Content-Type: application/json; charset=utf-8\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("X-Content-Type-Options: nosniff\r\n")
            append("Cache-Control: no-store\r\n")
            appendCorsHeaders(origin)
            append("Connection: close\r\n\r\n")
        }
        out.write(headers.toByteArray(Charsets.ISO_8859_1))
        if (!isHead) {
            out.write(bytes)
        }
        out.flush()
    }

    private fun StringBuilder.appendCorsHeaders(origin: String?) {
        if (origin != null) {
            append("Access-Control-Allow-Origin: $origin\r\n")
            append("Vary: Origin\r\n")
            append("Access-Control-Expose-Headers: Content-Range, Accept-Ranges, Content-Length\r\n")
        }
    }

    private fun readRequest(input: BufferedInputStream, remoteAddress: String): HttpRequest? {
        val requestLine = readAsciiLine(input, MAX_REQUEST_LINE_LEN) ?: return null
        if (requestLine.isEmpty()) return null

        val parts = requestLine.split(" ")
        if (parts.size < 3) throw IllegalArgumentException("Invalid request line")
        val method = parts[0].uppercase()
        val rawTarget = parts[1]

        val pathPart = rawTarget.substringBefore('?').substringBefore('#')
        val queryPart = if (rawTarget.contains('?')) {
            rawTarget.substringAfter('?').substringBefore('#')
        } else {
            null
        }

        val headers = linkedMapOf<String, String>()
        var headerCount = 0
        while (true) {
            val line = readAsciiLine(input, MAX_HEADER_LINE_LEN) ?: break
            if (line.isEmpty()) break
            headerCount++
            if (headerCount > MAX_HEADERS) throw IllegalArgumentException("Too many headers")
            val colon = line.indexOf(':')
            if (colon <= 0) continue
            val name = line.substring(0, colon).trim().lowercase()
            val value = line.substring(colon + 1).trim()
            headers[name] = value
        }

        val contentLength = headers["content-length"]?.toIntOrNull() ?: 0
        if (contentLength < 0 || contentLength > MAX_BODY_BYTES) {
            throw IllegalArgumentException("Body too large")
        }

        val body = if (contentLength > 0) {
            val buf = ByteArray(contentLength)
            var offset = 0
            while (offset < contentLength) {
                val read = input.read(buf, offset, contentLength - offset)
                if (read <= 0) break
                offset += read
            }
            String(buf, 0, offset, Charsets.UTF_8)
        } else {
            ""
        }

        return HttpRequest(
            method = method,
            rawTarget = rawTarget,
            path = pathPart,
            queryParams = HttpRequest.parseQueryString(queryPart),
            headers = headers,
            body = body,
            remoteAddress = remoteAddress
        )
    }

    private fun readAsciiLine(input: BufferedInputStream, maxLen: Int): String? {
        val out = ByteArrayOutputStream()
        var sawAny = false
        while (true) {
            val b = input.read()
            if (b == -1) {
                return if (sawAny) out.toString("ISO_8859_1") else null
            }
            sawAny = true
            if (b == '\n'.code) break
            if (b != '\r'.code) {
                if (out.size() >= maxLen) throw IllegalArgumentException("Line too long")
                out.write(b)
            }
        }
        return out.toString("ISO_8859_1")
    }

    private fun mediaItemToJson(item: MediaItem): JSONObject = JSONObject().apply {
        put("id", item.id)
        put("name", item.displayName)
        put("mimeType", item.mimeType)
        put("size", item.sizeBytes)
        put("category", item.category.apiValue)
        put("durationMs", item.durationMs)
        put("width", item.width)
        put("height", item.height)
        put("dateAdded", item.dateAddedSec)
        put("artist", item.artist ?: JSONObject.NULL)
        put("album", item.album ?: JSONObject.NULL)
        put("extension", item.extension ?: JSONObject.NULL)
        put("detailUrl", item.apiUrl)
        put("thumbnailUrl", item.thumbnailUrl)
        put("streamUrl", item.streamUrl)
    }

    private fun successJson(data: Any, message: String, pagination: PaginationInfo? = null): String {
        val json = JSONObject().apply {
            put("success", true)
            put("data", data)
            put("error", JSONObject.NULL)
            put("message", message)
            if (pagination != null) {
                put("pagination", JSONObject().apply {
                    put("page", pagination.page)
                    put("limit", pagination.limit)
                    put("totalItems", pagination.totalItems)
                    put("totalPages", pagination.totalPages)
                    put("hasNext", pagination.hasNext)
                    put("hasPrev", pagination.hasPrev)
                })
            } else {
                put("pagination", JSONObject.NULL)
            }
        }
        return json.toString()
    }

    private fun errorJson(code: String, message: String): String {
        val json = JSONObject().apply {
            put("success", false)
            put("data", JSONObject.NULL)
            put("error", code)
            put("message", message)
            put("pagination", JSONObject.NULL)
        }
        return json.toString()
    }

    private fun sanitizeHeaderValue(value: String): String =
        value.replace("\r", "").replace("\n", "").trim()

    private fun sanitizeFilename(name: String): String =
        name.replace(Regex("[^A-Za-z0-9._()\\- ]"), "_")
            .trim()
            .take(120)
            .ifBlank { "file" }

    private fun staticMimeType(fileName: String): String = when {
        fileName.endsWith(".html", ignoreCase = true) -> "text/html; charset=utf-8"
        fileName.endsWith(".css", ignoreCase = true) -> "text/css; charset=utf-8"
        fileName.endsWith(".js", ignoreCase = true) -> "application/javascript; charset=utf-8"
        fileName.endsWith(".json", ignoreCase = true) -> "application/json; charset=utf-8"
        fileName.endsWith(".svg", ignoreCase = true) -> "image/svg+xml"
        fileName.endsWith(".png", ignoreCase = true) -> "image/png"
        fileName.endsWith(".jpg", ignoreCase = true) || fileName.endsWith(".jpeg", ignoreCase = true) -> "image/jpeg"
        fileName.endsWith(".webp", ignoreCase = true) -> "image/webp"
        fileName.endsWith(".ico", ignoreCase = true) -> "image/x-icon"
        else -> "application/octet-stream"
    }

    private fun summarizeUserAgent(ua: String?): String {
        if (ua.isNullOrBlank()) return "Web Browser"
        val browser = when {
            ua.contains("Edg/", ignoreCase = true) -> "Edge"
            ua.contains("Chrome/", ignoreCase = true) -> "Chrome"
            ua.contains("Firefox/", ignoreCase = true) -> "Firefox"
            ua.contains("Safari/", ignoreCase = true) -> "Safari"
            else -> "Browser"
        }
        val os = when {
            ua.contains("Windows", ignoreCase = true) -> "Windows"
            ua.contains("Macintosh", ignoreCase = true) || ua.contains("Mac OS", ignoreCase = true) -> "macOS"
            ua.contains("Linux", ignoreCase = true) -> "Linux"
            ua.contains("CrOS", ignoreCase = true) -> "ChromeOS"
            ua.contains("iPad", ignoreCase = true) -> "iPad"
            ua.contains("iPhone", ignoreCase = true) -> "iPhone"
            ua.contains("Android", ignoreCase = true) -> "Android"
            else -> ""
        }
        return if (os.isNotEmpty()) "$browser on $os" else browser
    }
}
