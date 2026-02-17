package com.watchyou.app.service

import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.watchyou.app.MainActivity
import com.watchyou.app.R
import com.watchyou.app.core.AppContainer

class ScreenShareService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        AppContainer.initialize(applicationContext)
        when (intent?.action) {
            ACTION_START -> startHostSession(intent)
            ACTION_STOP -> stopHostSession()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        if (AppContainer.hostWebRtcManager.isRunning()) {
            AppContainer.hostWebRtcManager.stop("Service destroyed")
        }
        super.onDestroy()
    }

    private fun startHostSession(intent: Intent) {
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification("Starting host server..."))

        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
        val projectionData = intent.permissionData()
        if (resultCode != Activity.RESULT_OK || projectionData == null) {
            AppContainer.hostSessionRepository.setError("Screen capture permission denied")
            stopSelf()
            return
        }

        val result = AppContainer.hostWebRtcManager.start(
            context = applicationContext,
            mediaProjectionResultCode = resultCode,
            mediaProjectionData = projectionData
        )

        if (result.isSuccess) {
            val roomCode = result.getOrNull().orEmpty()
            val status = if (roomCode.isBlank()) {
                getString(R.string.notification_text)
            } else {
                "Room code: $roomCode"
            }
            notifyForegroundUpdate(status)
        } else {
            notifyForegroundUpdate("Failed to start. Check app log.")
            stopSelf()
        }
    }

    private fun stopHostSession() {
        AppContainer.hostWebRtcManager.stop("Host stopped server")
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_desc)
        }
        manager.createNotificationChannel(channel)
    }

    private fun notifyForegroundUpdate(text: String) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(text))
    }

    private fun buildNotification(contentText: String): android.app.Notification {
        val launchIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.presence_video_online)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(contentText)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()
    }

    private fun Intent.permissionData(): Intent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getParcelableExtra(EXTRA_PROJECTION_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            getParcelableExtra(EXTRA_PROJECTION_DATA)
        }
    }

    companion object {
        private const val CHANNEL_ID = "watchyou_foreground"
        private const val NOTIFICATION_ID = 1001

        private const val ACTION_START = "com.watchyou.app.action.START_HOST"
        private const val ACTION_STOP = "com.watchyou.app.action.STOP_HOST"
        private const val EXTRA_RESULT_CODE = "extra_result_code"
        private const val EXTRA_PROJECTION_DATA = "extra_projection_data"

        fun start(context: Context, resultCode: Int, projectionData: Intent) {
            val startIntent = Intent(context, ScreenShareService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_PROJECTION_DATA, projectionData)
            }
            ContextCompat.startForegroundService(context, startIntent)
        }

        fun stop(context: Context) {
            val stopIntent = Intent(context, ScreenShareService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(stopIntent)
        }
    }
}
