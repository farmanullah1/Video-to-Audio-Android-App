package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.BitmapFactory
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
import com.example.data.CoverArtManager

object PlaybackBridge {
    @Volatile var onPlayPause: (() -> Unit)? = null
    @Volatile var onNext: (() -> Unit)? = null
    @Volatile var onPrevious: (() -> Unit)? = null
    @Volatile var onSeekTo: ((Long) -> Unit)? = null
    @Volatile var onStop: (() -> Unit)? = null
}

class AudioPlaybackService : Service() {

    private lateinit var notificationManager: NotificationManager
    private lateinit var mediaSession: MediaSession

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        createChannel()

        mediaSession = MediaSession(this, "VideoToAudioPlaybackSession").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() {
                    PlaybackBridge.onPlayPause?.invoke()
                }

                override fun onPause() {
                    PlaybackBridge.onPlayPause?.invoke()
                }

                override fun onSkipToNext() {
                    PlaybackBridge.onNext?.invoke()
                }

                override fun onSkipToPrevious() {
                    PlaybackBridge.onPrevious?.invoke()
                }

                override fun onSeekTo(pos: Long) {
                    PlaybackBridge.onSeekTo?.invoke(pos)
                }

                override fun onStop() {
                    PlaybackBridge.onStop?.invoke()
                    stopForegroundAndSelf()
                }
            })
            isActive = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CMD_PLAY_PAUSE -> PlaybackBridge.onPlayPause?.invoke()
            ACTION_CMD_PREVIOUS -> PlaybackBridge.onPrevious?.invoke()
            ACTION_CMD_NEXT -> PlaybackBridge.onNext?.invoke()
            ACTION_CMD_STOP -> {
                PlaybackBridge.onStop?.invoke()
                stopForegroundAndSelf()
            }
            ACTION_UPDATE_STATE -> {
                val title = intent.getStringExtra(EXTRA_TITLE) ?: "Audio Track"
                val artist = intent.getStringExtra(EXTRA_ARTIST) ?: "Video to Audio Tool"
                val album = intent.getStringExtra(EXTRA_ALBUM) ?: ""
                val albumArtUri = intent.getStringExtra(EXTRA_ART_URI)
                val durationMs = intent.getLongExtra(EXTRA_DURATION_MS, 0L)
                val positionMs = intent.getLongExtra(EXTRA_POSITION_MS, 0L)
                val isPlaying = intent.getBooleanExtra(EXTRA_IS_PLAYING, false)
                val canPrev = intent.getBooleanExtra(EXTRA_CAN_PREV, false)
                val canNext = intent.getBooleanExtra(EXTRA_CAN_NEXT, false)
                val playbackSpeed = intent.getFloatExtra(EXTRA_SPEED, 1.0f).coerceIn(0.5f, 2.5f)

                updateSessionMetadata(title, artist, album, albumArtUri, durationMs, positionMs, isPlaying, canPrev, canNext, playbackSpeed)
                val notification = buildMediaNotification(title, artist, isPlaying, canPrev, canNext)

                if (isPlaying) {
                    try {
                        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                        } else 0
                        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
                    } catch (_: Exception) {
                        if (AudioExtractionService.canPostNotifications(this)) {
                            runCatching { notificationManager.notify(NOTIFICATION_ID, notification) }
                        }
                    }
                } else {
                    runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH) }
                    if (AudioExtractionService.canPostNotifications(this)) {
                        runCatching { notificationManager.notify(NOTIFICATION_ID, notification) }
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun updateSessionMetadata(
        title: String,
        artist: String,
        album: String,
        albumArtUri: String?,
        durationMs: Long,
        positionMs: Long,
        isPlaying: Boolean,
        canPrev: Boolean,
        canNext: Boolean,
        playbackSpeed: Float
    ) {
        val artwork = CoverArtManager.loadBitmapForSession(this, albumArtUri)
            ?: runCatching { BitmapFactory.decodeResource(resources, R.drawable.img_studio_cover) }.getOrNull()

        val metadata = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, artist)
            .putString(MediaMetadata.METADATA_KEY_ALBUM, album)
            .putLong(MediaMetadata.METADATA_KEY_DURATION, durationMs)
            .apply {
                if (artwork != null) {
                    putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, artwork)
                }
            }
            .build()
        mediaSession.setMetadata(metadata)

        var actions = PlaybackState.ACTION_PLAY_PAUSE or
            PlaybackState.ACTION_PLAY or
            PlaybackState.ACTION_PAUSE or
            PlaybackState.ACTION_SEEK_TO or
            PlaybackState.ACTION_STOP
        if (canPrev) actions = actions or PlaybackState.ACTION_SKIP_TO_PREVIOUS
        if (canNext) actions = actions or PlaybackState.ACTION_SKIP_TO_NEXT

        val state = PlaybackState.Builder()
            .setActions(actions)
            .setState(
                if (isPlaying) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                positionMs,
                if (isPlaying) playbackSpeed else 0.0f
            )
            .build()
        mediaSession.setPlaybackState(state)
    }

    private fun buildMediaNotification(
        title: String,
        artist: String,
        isPlaying: Boolean,
        canPrev: Boolean,
        canNext: Boolean
    ): Notification {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val prevIntent = serviceActionIntent(ACTION_CMD_PREVIOUS, 101)
        val playPauseIntent = serviceActionIntent(ACTION_CMD_PLAY_PAUSE, 102)
        val nextIntent = serviceActionIntent(ACTION_CMD_NEXT, 103)
        val stopIntent = serviceActionIntent(ACTION_CMD_STOP, 104)

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        builder
            .setContentTitle(title)
            .setContentText(artist)
            .setSmallIcon(if (isPlaying) android.R.drawable.ic_media_play else android.R.drawable.ic_media_pause)
            .setContentIntent(contentIntent)
            .setOnlyAlertOnce(true)
            .setOngoing(isPlaying)
            .setVisibility(Notification.VISIBILITY_PUBLIC)

        if (canPrev) {
            builder.addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, android.R.drawable.ic_media_previous),
                    "Previous",
                    prevIntent
                ).build()
            )
        }

        builder.addAction(
            Notification.Action.Builder(
                Icon.createWithResource(
                    this,
                    if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
                ),
                if (isPlaying) "Pause" else "Play",
                playPauseIntent
            ).build()
        )

        if (canNext) {
            builder.addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, android.R.drawable.ic_media_next),
                    "Next",
                    nextIntent
                ).build()
            )
        }

        builder.addAction(
            Notification.Action.Builder(
                Icon.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel),
                "Stop",
                stopIntent
            ).build()
        )

        val compactIndices = when {
            canPrev && canNext -> intArrayOf(0, 1, 2)
            canPrev || canNext -> intArrayOf(0, 1)
            else -> intArrayOf(0, 1)
        }
        builder.setStyle(
            Notification.MediaStyle()
                .setMediaSession(mediaSession.sessionToken)
                .setShowActionsInCompactView(*compactIndices)
        )

        return builder.build()
    }

    private fun serviceActionIntent(action: String, reqCode: Int): PendingIntent {
        val intent = Intent(this, AudioPlaybackService::class.java).apply { this.action = action }
        return PendingIntent.getService(
            this,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Audio Playback",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Lockscreen and notification playback controls"
                setShowBadge(false)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun stopForegroundAndSelf() {
        runCatching { mediaSession.isActive = false }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        super.onDestroy()
        runCatching {
            mediaSession.isActive = false
            mediaSession.release()
        }
    }

    companion object {
        private const val CHANNEL_ID = "video_to_audio_playback_channel"
        private const val NOTIFICATION_ID = 2035

        private const val ACTION_UPDATE_STATE = "com.example.playback.UPDATE_STATE"
        private const val ACTION_CMD_PLAY_PAUSE = "com.example.playback.CMD_PLAY_PAUSE"
        private const val ACTION_CMD_PREVIOUS = "com.example.playback.CMD_PREVIOUS"
        private const val ACTION_CMD_NEXT = "com.example.playback.CMD_NEXT"
        private const val ACTION_CMD_STOP = "com.example.playback.CMD_STOP"

        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_ARTIST = "extra_artist"
        private const val EXTRA_ALBUM = "extra_album"
        private const val EXTRA_ART_URI = "extra_art_uri"
        private const val EXTRA_DURATION_MS = "extra_duration_ms"
        private const val EXTRA_POSITION_MS = "extra_position_ms"
        private const val EXTRA_IS_PLAYING = "extra_is_playing"
        private const val EXTRA_CAN_PREV = "extra_can_prev"
        private const val EXTRA_CAN_NEXT = "extra_can_next"
        private const val EXTRA_SPEED = "extra_speed"

        fun updatePlayback(
            context: Context,
            title: String,
            artist: String,
            album: String,
            albumArtUri: String?,
            durationMs: Long,
            positionMs: Long,
            isPlaying: Boolean,
            canPrev: Boolean,
            canNext: Boolean,
            playbackSpeed: Float = 1.0f
        ) {
            val intent = Intent(context, AudioPlaybackService::class.java).apply {
                action = ACTION_UPDATE_STATE
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_ARTIST, artist)
                putExtra(EXTRA_ALBUM, album)
                putExtra(EXTRA_ART_URI, albumArtUri)
                putExtra(EXTRA_DURATION_MS, durationMs)
                putExtra(EXTRA_POSITION_MS, positionMs)
                putExtra(EXTRA_IS_PLAYING, isPlaying)
                putExtra(EXTRA_CAN_PREV, canPrev)
                putExtra(EXTRA_CAN_NEXT, canNext)
                putExtra(EXTRA_SPEED, playbackSpeed)
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && isPlaying) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (_: Exception) {}
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, AudioPlaybackService::class.java))
            } catch (_: Exception) {}
        }
    }
}
