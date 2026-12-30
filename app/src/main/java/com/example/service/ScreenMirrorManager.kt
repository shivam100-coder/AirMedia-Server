package com.example.service

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.util.DisplayMetrics
import android.view.WindowManager
import java.io.ByteArrayOutputStream
import java.util.concurrent.LinkedBlockingQueue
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

    /** One dashboard listener receiving live PCM audio chunks. */
    class AudioSubscriber {
        val queue = LinkedBlockingQueue<ByteArray>(96)
    }

    private val audioSubscribers = mutableSetOf<AudioSubscriber>()
    @Volatile var audioActive: Boolean = false
        private set
    private var audioRecord: AudioRecord? = null
    private var audioThread: Thread? = null
    @Volatile private var audioRunning: Boolean = false

    fun subscribeAudio(): AudioSubscriber {
        val subscriber = AudioSubscriber()
        synchronized(audioSubscribers) { audioSubscribers.add(subscriber) }
        return subscriber
    }

    fun unsubscribeAudio(subscriber: AudioSubscriber) {
        synchronized(audioSubscribers) { audioSubscribers.remove(subscriber) }
    }

    /**
     * Captures other apps' playback audio (Android 10+) so the laptop can
     * play the movie sound too. Apps may opt out of playback capture; in
     * that case the stream is silent and cannot be forced.
     */
    private fun startAudioCapture(mediaProjection: MediaProjection) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        try {
            val captureConfig = AudioPlaybackCaptureConfiguration.Builder(mediaProjection)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                .build()
            val format = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(48000)
                .setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
                .build()
            val minBuffer = AudioRecord.getMinBufferSize(
                48000,
                AudioFormat.CHANNEL_IN_STEREO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            val record = AudioRecord.Builder()
                .setAudioFormat(format)
                .setBufferSizeInBytes(maxOf(minBuffer, 16384))
                .setAudioPlaybackCaptureConfig(captureConfig)
                .build()
            if (record.state != AudioRecord.STATE_INITIALIZED) {
                record.release()
                return
            }
            audioRecord = record
            record.startRecording()
            audioRunning = true
            audioActive = true
            audioThread = Thread {
                val buffer = ByteArray(8192)
                while (audioRunning) {
                    val read = try {
                        record.read(buffer, 0, buffer.size)
                    } catch (_: Exception) {
                        -1
                    }
                    if (read <= 0) {
                        if (!audioRunning) break
                        continue
                    }
                    val chunk = buffer.copyOf(read)
                    synchronized(audioSubscribers) {
                        for (subscriber in audioSubscribers) {
                            if (!subscriber.queue.offer(chunk)) {
                                subscriber.queue.poll()
                                subscriber.queue.offer(chunk)
                            }
                        }
                    }
                }
            }.apply {
                name = "AirMediaScreenAudio"
                isDaemon = true
                start()
            }
        } catch (_: Exception) {
            audioActive = false
        }
    }

    private fun stopAudioCapture() {
        audioRunning = false
        audioActive = false
        try { audioRecord?.stop() } catch (_: Exception) {}
        try { audioRecord?.release() } catch (_: Exception) {}
        audioRecord = null
        audioThread = null
        synchronized(audioSubscribers) { audioSubscribers.clear() }
    }

    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var handlerThread: HandlerThread? = null
    @Volatile private var lastFrameAtMs: Long = 0L
    /** Mirror quality: "smooth" (lighter, faster) or "sharp" (clearer). */
    @Volatile var qualityMode: String = "smooth"
        private set

    fun setQualityMode(mode: String) {
        val normalized = if (mode.lowercase() == "sharp") "sharp" else "smooth"
        if (normalized == qualityMode) return
        qualityMode = normalized
        // Force a resize so the new size/quality applies immediately.
        currentWidth = 0
        currentHeight = 0
        mirrorHandler?.post { resizeMirrorIfNeeded() }
    }

    private var appContext: Context? = null
    private var mirrorHandler: Handler? = null
    private var currentWidth: Int = 0
    private var currentHeight: Int = 0
    private var densityDpi: Int = 0

    private fun scaledSize(metrics: DisplayMetrics): Pair<Int, Int> {
        val maxSide = if (qualityMode == "sharp") 1920 else 960
        val scale = minOf(1f, maxSide.toFloat() / maxOf(metrics.widthPixels, metrics.heightPixels))
        val width = (metrics.widthPixels * scale).toInt().coerceAtLeast(2) and 1.inv()
        val height = (metrics.heightPixels * scale).toInt().coerceAtLeast(2) and 1.inv()
        return width to height
    }

    private fun createReader(width: Int, height: Int, handler: Handler): ImageReader {
        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        reader.setOnImageAvailableListener({ r ->
            val image = try {
                r.acquireLatestImage()
            } catch (_: Exception) {
                null
            } ?: return@setOnImageAvailableListener
            try {
                val now = System.currentTimeMillis()
                val minFrameGapMs = if (qualityMode == "sharp") 66L else 40L
                if (now - lastFrameAtMs < minFrameGapMs) return@setOnImageAvailableListener
                lastFrameAtMs = now
                val imgWidth = image.width
                val imgHeight = image.height
                val plane = image.planes[0]
                val rowPadding = plane.rowStride - plane.pixelStride * imgWidth
                val bitmapWidth = imgWidth + rowPadding / plane.pixelStride
                val bitmap = Bitmap.createBitmap(bitmapWidth, imgHeight, Bitmap.Config.ARGB_8888)
                bitmap.copyPixelsFromBuffer(plane.buffer)
                val frameBitmap = if (bitmapWidth != imgWidth) {
                    Bitmap.createBitmap(bitmap, 0, 0, imgWidth, imgHeight).also { bitmap.recycle() }
                } else {
                    bitmap
                }
                val out = ByteArrayOutputStream()
                frameBitmap.compress(Bitmap.CompressFormat.JPEG, if (qualityMode == "sharp") 82 else 55, out)
                frameBitmap.recycle()
                synchronized(frameLock) {
                    latestFrame = out.toByteArray()
                    frameSequence++
                    frameLock.notifyAll()
                }
            } catch (_: Exception) {
            } finally {
                image.close()
            }
        }, handler)
        return reader
    }

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) {}
        override fun onDisplayRemoved(displayId: Int) {}
        override fun onDisplayChanged(displayId: Int) {
            resizeMirrorIfNeeded()
        }
    }

    private fun resizeMirrorIfNeeded() {
        val context = appContext ?: return
        val display = virtualDisplay ?: return
        val handler = mirrorHandler ?: return
        try {
            val windowManager =
                context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            @Suppress("DEPRECATION")
            val metrics = DisplayMetrics().also {
                windowManager.defaultDisplay.getRealMetrics(it)
            }
            val (width, height) = scaledSize(metrics)
            if (width == currentWidth && height == currentHeight) return
            val newReader = createReader(width, height, handler)
            val oldReader = imageReader
            display.resize(width, height, densityDpi)
            display.setSurface(newReader.surface)
            imageReader = newReader
            currentWidth = width
            currentHeight = height
            try { oldReader?.close() } catch (_: Exception) {}
        } catch (_: Exception) {
        }
    }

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

            appContext = context.applicationContext
            val windowManager =
                context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            @Suppress("DEPRECATION")
            val metrics = DisplayMetrics().also {
                windowManager.defaultDisplay.getRealMetrics(it)
            }
            val (width, height) = scaledSize(metrics)
            currentWidth = width
            currentHeight = height
            densityDpi = metrics.densityDpi

            val thread = HandlerThread("AirMediaScreenMirror").apply { start() }
            handlerThread = thread
            val handler = Handler(thread.looper)
            mirrorHandler = handler

            val reader = createReader(width, height, handler)
            imageReader = reader

            virtualDisplay = mediaProjection.createVirtualDisplay(
                "AirMediaScreenMirror",
                width,
                height,
                densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                handler
            )
            val displayManager =
                context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
            displayManager.registerDisplayListener(displayListener, handler)
            startAudioCapture(mediaProjection)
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
        stopAudioCapture()
        try {
            val displayManager = appContext
                ?.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
            displayManager?.unregisterDisplayListener(displayListener)
        } catch (_: Exception) {}
        appContext = null
        mirrorHandler = null
        currentWidth = 0
        currentHeight = 0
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
