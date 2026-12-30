package com.example.service

import android.app.Activity
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat

/**
 * Foreground service that owns the MediaProjection session.
 * Android 14+ requires a running foreground service of type
 * mediaProjection before the virtual display can be created.
 */
class ScreenMirrorService : Service() {

    companion object {
        const val ACTION_START = "com.example.action.START_SCREEN_MIRROR"
        const val ACTION_STOP = "com.example.action.STOP_SCREEN_MIRROR"
        private const val EXTRA_RESULT_CODE = "result_code"
        private const val EXTRA_DATA = "projection_data"

        fun start(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, ScreenMirrorService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_DATA, data)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, ScreenMirrorService::class.java).apply {
                action = ACTION_STOP
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
                ScreenMirrorManager.stop()
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                ScreenMirrorManager.stop()
                stopForegroundCleanly()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val notification = NotificationHelper.buildRunningNotification(
                    this,
                    "Phone screen is mirroring to your laptop",
                    null
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(
                        NotificationHelper.SCREEN_MIRROR_NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                    )
                } else {
                    startForeground(
                        NotificationHelper.SCREEN_MIRROR_NOTIFICATION_ID,
                        notification
                    )
                }
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                @Suppress("DEPRECATION")
                val data: Intent? = intent.getParcelableExtra(EXTRA_DATA)
                val started = data != null &&
                    ScreenMirrorManager.start(applicationContext, resultCode, data)
                if (!started) {
                    stopForegroundCleanly()
                    stopSelf()
                    return START_NOT_STICKY
                }
                return START_STICKY
            }
            else -> return START_NOT_STICKY
        }
    }

    override fun onDestroy() {
        ScreenMirrorManager.stop()
        super.onDestroy()
    }

    private fun stopForegroundCleanly() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
    }
}
