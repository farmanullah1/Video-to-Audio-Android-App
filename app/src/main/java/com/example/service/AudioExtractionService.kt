package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Binder
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

class AudioExtractionService : Service() {

    private val binder = LocalBinder()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var notificationManager: NotificationManager

    @Volatile
    private var isForegroundPromoted = false

    inner class LocalBinder : Binder() {
        fun getService(): AudioExtractionService = this@AudioExtractionService
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onCreate() {
        super.onCreate()
        activeInstance = this
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        activeInstance = this
        val title = intent?.getStringExtra(EXTRA_ITEM_TITLE) ?: "Preparing extraction..."
        val progress = intent?.getIntExtra(EXTRA_PROGRESS, 0)?.coerceIn(0, 100) ?: 0
        promoteForegroundIfNeeded(title, progress)

        when (intent?.action) {
            ACTION_STOP -> {
                finishProcessing()
                return START_NOT_STICKY
            }
            ACTION_UPDATE -> {
                if (pendingStop) {
                    finishProcessing()
                    return START_NOT_STICKY
                }
                val updateTitle = intent.getStringExtra(EXTRA_ITEM_TITLE) ?: "Processing audio..."
                if (canPostNotifications(this)) {
                    runCatching { notificationManager.notify(NOTIFICATION_ID, buildNotification(updateTitle, progress)) }
                }
                return START_NOT_STICKY
            }
            else -> {
                if (pendingStop || intent == null) {
                    finishProcessing()
                }
                return START_NOT_STICKY
            }
        }
    }

    private fun promoteForegroundIfNeeded(title: String, progress: Int) {
        if (isForegroundPromoted) return
        val notification = buildNotification(title, progress)
        try {
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
            isForegroundPromoted = true
        } catch (_: Throwable) {
            isForegroundPromoted = false
            runCatching { stopSelf() }
        }
    }

    fun updateProgress(itemTitle: String, progressPercent: Int) {
        if (!canPostNotifications(this)) return
        val notification = buildNotification(itemTitle, progressPercent.coerceIn(0, 100))
        runCatching { notificationManager.notify(NOTIFICATION_ID, notification) }
    }

    fun finishProcessing() {
        pendingStop = false
        isForegroundPromoted = false
        activeInstance = null
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        runCatching { stopSelf() }
    }

    private fun buildNotification(title: String, progress: Int): Notification {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val progressText = if (progress in 1..99) "$progress% complete" else "Converting audio on-device..."

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("AuraExtract Studio")
            .setContentText("$title • $progressText")
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pendingIntent)
            .setProgress(100, progress, progress == 0)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Audio Conversion Progress",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Displays background progress for video-to-audio extraction"
                setShowBadge(false)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        if (activeInstance === this) activeInstance = null
        isForegroundPromoted = false
        super.onDestroy()
        serviceScope.cancel()
    }

    companion object {
        const val CHANNEL_ID = "video_to_audio_foreground_channel"
        const val NOTIFICATION_ID = 2027
        const val ACTION_START = "com.example.action.START_EXTRACTION"
        const val ACTION_UPDATE = "com.example.action.UPDATE_EXTRACTION"
        const val ACTION_STOP = "com.example.action.STOP_EXTRACTION"
        const val EXTRA_ITEM_TITLE = "extra_item_title"
        const val EXTRA_PROGRESS = "extra_progress"

        @Volatile
        private var activeInstance: AudioExtractionService? = null
        @Volatile
        private var pendingStop: Boolean = false

        fun canPostNotifications(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        }

        fun start(context: Context, itemTitle: String) {
            pendingStop = false
            val existing = activeInstance
            if (existing != null) {
                existing.updateProgress(itemTitle, 0)
                return
            }
            val intent = Intent(context, AudioExtractionService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_ITEM_TITLE, itemTitle)
                putExtra(EXTRA_PROGRESS, 0)
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Throwable) {}
        }

        fun update(context: Context, itemTitle: String, progressPercent: Int) {
            if (!canPostNotifications(context)) return
            activeInstance?.updateProgress(itemTitle, progressPercent)
        }

        fun stop(context: Context) {
            pendingStop = true
            val existing = activeInstance
            if (existing != null) {
                existing.finishProcessing()
                return
            }
            try {
                context.stopService(Intent(context, AudioExtractionService::class.java))
            } catch (_: Throwable) {}
        }
    }
}
