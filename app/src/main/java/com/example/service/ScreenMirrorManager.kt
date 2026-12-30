package com.example.service

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.HandlerThread
import android.util.DisplayMetrics
import android.view.WindowManager
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Live phone-screen mirroring for the web dashboard.
 *
 * Captures the screen with MediaProjection, keeps the newest frame as JPEG,
 * and the HTTP server streams those frames to the laptop browser as MJPEG.
 * This lets the user watch any app (for example a movie app) on the laptop
 * without downloading anything. Some apps block capture and will appear
 * black; that is an Android/app restriction and cannot be bypassed.
 */
object ScreenMirrorManager {
    private val _active = MutableStateFlow(false)
    val active: StateFlow<Boolean> = _active.asStateFlow()

    private val frameLock = Object()
    @Volatile private var latestFrame: ByteArray? = null
    @Volatile private var frameSequence: Long = 0L

    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var handlerThread: HandlerThread? = null
    @Volatile private var lastFrameAtMs: Long = 0L

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            stopInternal()
        }
    }

    fun start(context: Context, resultCode: Int, data: Intent): Boolean {
        stopInternal()
        return try {
            val manager =
                context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val mediaProjection = manager.getMediaProjection(resultCode, data)
                ?: return false
            projection = mediaProjection
            mediaProjection.registerCallback(projectionCallback, null)

            val windowManager =
                context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            @Suppress("DEPRECATION")
            val metrics = DisplayMetrics().also {
                windowManager.defaultDisplay.getRealMetrics(it)
            }
            // Cap the long side at 1280px: sharp enough for a laptop window,
            // light enough for local Wi-Fi MJPEG at ~12 fps.
            val maxSide = 1280
            val scale = minOf(1f, maxSide.toFloat() / maxOf(metrics.widthPixels, metrics.heightPixels))
            val width = (metrics.widthPixels * scale).toInt().coerceAtLeast(2) and 1.inv()
            val height = (metrics.heightPixels * scale).toInt().coerceAtLeast(2) and 1.inv()
            val density = metrics.densityDpi

            val thread = HandlerThread("AirMediaScreenMirror").apply { start() }
            handlerThread = thread
            val handler = Handler(thread.looper)

            val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
            imageReader = reader
            reader.setOnImageAvailableListener({ r ->
                val image = try {
                    r.acquireLatestImage()
                } catch (_: Exception) {
                    null
                } ?: return@setOnImageAvailableListener
                try {
                    val now = System.currentTimeMillis()
                    if (now - lastFrameAtMs < 80L) return@setOnImageAvailableListener
                    lastFrameAtMs = now
                    val plane = image.planes[0]
                    val rowPadding = plane.rowStride - plane.pixelStride * width
                    val bitmapWidth = width + rowPadding / plane.pixelStride
                    val bitmap = Bitmap.createBitmap(bitmapWidth, height, Bitmap.Config.ARGB_8888)
                    bitmap.copyPixelsFromBuffer(plane.buffer)
                    val frameBitmap = if (bitmapWidth != width) {
                        Bitmap.createBitmap(bitmap, 0, 0, width, height).also { bitmap.recycle() }
                    } else {
                        bitmap
                    }
                    val out = ByteArrayOutputStream()
                    frameBitmap.compress(Bitmap.CompressFormat.JPEG, 72, out)
                    frameBitmap.recycle()
                    synchronized(frameLock) {
                        latestFrame = out.toByteArray()
                        frameSequence++
                        frameLock.notifyAll()
                    }
                } catch (_: Exception) {
                    // A dropped frame is fine; the next one replaces it.
                } finally {
                    image.close()
                }
            }, handler)

            virtualDisplay = mediaProjection.createVirtualDisplay(
                "AirMediaScreenMirror",
                width,
                height,
                density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                handler
            )
            _active.value = true
            true
        } catch (_: Exception) {
            stopInternal()
            false
        }
    }

    fun stop() {
        try {
            projection?.stop()
        } catch (_: Exception) {
        }
        stopInternal()
    }

    private fun stopInternal() {
        _active.value = false
        try { virtualDisplay?.release() } catch (_: Exception) {}
        virtualDisplay = null
        try { imageReader?.close() } catch (_: Exception) {}
        imageReader = null
        try { projection?.unregisterCallback(projectionCallback) } catch (_: Exception) {}
        projection = null
        handlerThread?.quitSafely()
        handlerThread = null
        synchronized(frameLock) {
            latestFrame = null
            frameLock.notifyAll()
        }
    }

    /**
     * Blocks until a frame newer than [afterSequence] exists or mirroring
     * stops / the timeout passes. Returns the frame and its sequence.
     */
    fun awaitFrame(afterSequence: Long, timeoutMs: Long): Pair<ByteArray, Long>? {
        val deadline = System.currentTimeMillis() + timeoutMs
        synchronized(frameLock) {
            while (true) {
                val frame = latestFrame
                if (frame != null && frameSequence > afterSequence) {
                    return frame to frameSequence
                }
                if (!_active.value) return null
                val remaining = deadline - System.currentTimeMillis()
                if (remaining <= 0) return null
                try {
                    frameLock.wait(remaining)
                } catch (_: InterruptedException) {
                    return null
                }
            }
        }
    }
}
