package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.CoverArtManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

object PlaybackBridge {
    @Volatile var onPlayPause: (() -> Unit)? = null
    @Volatile var onNext: (() -> Unit)? = null
    @Volatile var onPrevious: (() -> Unit)? = null
    @Volatile var onSeekTo: ((Long) -> Unit)? = null
    @Volatile var onStop: (() -> Unit)? = null
}

class PlaybackActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            AudioPlaybackService.ACTION_CMD_PLAY_PAUSE -> PlaybackBridge.onPlayPause?.invoke()
            AudioPlaybackService.ACTION_CMD_PREVIOUS -> PlaybackBridge.onPrevious?.invoke()
            AudioPlaybackService.ACTION_CMD_NEXT -> PlaybackBridge.onNext?.invoke()
            AudioPlaybackService.ACTION_CMD_STOP -> {
                val callback = PlaybackBridge.onStop
                if (callback != null) {
                    callback.invoke()
                } else {
                    AudioPlaybackService.stop(context)
                    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    nm?.cancel(AudioPlaybackService.NOTIFICATION_ID)
                }
            }
        }
    }
}

class AudioPlaybackService : Service() {

    private lateinit var notificationManager: NotificationManager
    private lateinit var mediaSession: MediaSession
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var artworkJob: Job? = null
    private var lastArtKey: String? = null
    private var lastArtBitmap: Bitmap? = null

    @Volatile
    private var isForegroundPromoted = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        activeInstance = this
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        createChannel()

        mediaSession = MediaSession(this, "AuraExtractPlaybackSession").apply {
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
        activeInstance = this
        when (intent?.action) {
            ACTION_CMD_PLAY_PAUSE -> {
                ensureForegroundIfUnpromoted()
                PlaybackBridge.onPlayPause?.invoke()
            }
            ACTION_CMD_PREVIOUS -> {
                ensureForegroundIfUnpromoted()
                PlaybackBridge.onPrevious?.invoke()
            }
            ACTION_CMD_NEXT -> {
                ensureForegroundIfUnpromoted()
                PlaybackBridge.onNext?.invoke()
            }
            ACTION_CMD_STOP -> {
                ensureForegroundIfUnpromoted()
                PlaybackBridge.onStop?.invoke()
                stopForegroundAndSelf()
            }
            ACTION_UPDATE_STATE -> {
                val title = intent.getStringExtra(EXTRA_TITLE) ?: "Audio Track"
                val artist = intent.getStringExtra(EXTRA_ARTIST) ?: "AuraExtract Studio"
                val album = intent.getStringExtra(EXTRA_ALBUM) ?: ""
                val albumArtUri = intent.getStringExtra(EXTRA_ART_URI)
                val durationMs = intent.getLongExtra(EXTRA_DURATION_MS, 0L)
                val positionMs = intent.getLongExtra(EXTRA_POSITION_MS, 0L)
                val isPlaying = intent.getBooleanExtra(EXTRA_IS_PLAYING, false)
                val canPrev = intent.getBooleanExtra(EXTRA_CAN_PREV, false)
                val canNext = intent.getBooleanExtra(EXTRA_CAN_NEXT, false)
                val playbackSpeed = intent.getFloatExtra(EXTRA_SPEED, 1.0f).coerceIn(0.5f, 2.5f)

                applyPlaybackState(
                    title = title,
                    artist = artist,
                    album = album,
                    albumArtUri = albumArtUri,
                    durationMs = durationMs,
                    positionMs = positionMs,
                    isPlaying = isPlaying,
                    canPrev = canPrev,
                    canNext = canNext,
                    playbackSpeed = playbackSpeed
                )
            }
            else -> {
                ensureForegroundIfUnpromoted()
                stopForegroundAndSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun ensureForegroundIfUnpromoted() {
        if (isForegroundPromoted) return
        val fallbackNotification = buildMediaNotification(
            title = "Audio Track",
            artist = "AuraExtract Studio",
            isPlaying = false,
            canPrev = false,
            canNext = false
        )
        try {
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            } else 0
            ServiceCompat.startForeground(this, NOTIFICATION_ID, fallbackNotification, fgsType)
            isForegroundPromoted = true
        } catch (_: Throwable) {
            isForegroundPromoted = false
        }
    }

    internal fun applyPlaybackState(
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
        updateSessionMetadata(
            title = title,
            artist = artist,
            album = album,
            albumArtUri = albumArtUri,
            durationMs = durationMs,
            positionMs = positionMs,
            isPlaying = isPlaying,
            canPrev = canPrev,
            canNext = canNext,
            playbackSpeed = playbackSpeed
        )
        val notification = buildMediaNotification(title, artist, isPlaying, canPrev, canNext)

        if (isPlaying) {
            try {
                val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                } else 0
                ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
                isForegroundPromoted = true
            } catch (_: Throwable) {
                isForegroundPromoted = false
                runCatching { stopSelf() }
                if (AudioExtractionService.canPostNotifications(this)) {
                    runCatching { notificationManager.notify(NOTIFICATION_ID, notification) }
                }
            }
        } else {
            ensureForegroundIfUnpromoted()
            runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH) }
            isForegroundPromoted = false
            if (AudioExtractionService.canPostNotifications(this)) {
                runCatching { notificationManager.notify(NOTIFICATION_ID, notification) }
            }
        }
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
        val artKey = albumArtUri ?: "__default__"
        val cachedArtwork = if (artKey == lastArtKey && lastArtBitmap?.isRecycled == false) {
            lastArtBitmap
        } else {
            albumArtUri?.let { CoverArtManager.getCachedBitmap(it, NOTIFICATION_ART_DIM_PX) }
        }

        val initialMeta = buildMetadataObject(title, artist, album, durationMs, cachedArtwork)
        mediaSession.setMetadata(initialMeta)

        if (cachedArtwork == null || artKey != lastArtKey) {
            artworkJob?.cancel()
            artworkJob = serviceScope.launch {
                val loaded = CoverArtManager.loadBitmapForSession(this@AudioPlaybackService, albumArtUri, NOTIFICATION_ART_DIM_PX)
                    ?: CoverArtManager.decodeSampledResource(this@AudioPlaybackService, R.drawable.img_studio_cover, NOTIFICATION_ART_DIM_PX)
                if (loaded != null && !loaded.isRecycled) {
                    lastArtKey = artKey
                    lastArtBitmap = loaded
                    mainHandler.post {
                        if (activeInstance === this@AudioPlaybackService) {
                            runCatching {
                                mediaSession.setMetadata(
                                    buildMetadataObject(title, artist, album, durationMs, loaded)
                                )
                            }
                        }
                    }
                }
            }
        }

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

    private fun buildMetadataObject(
        title: String,
        artist: String,
        album: String,
        durationMs: Long,
        artwork: Bitmap?
    ): MediaMetadata {
        return MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, artist)
            .putString(MediaMetadata.METADATA_KEY_ALBUM, album)
            .putLong(MediaMetadata.METADATA_KEY_DURATION, durationMs)
            .apply {
                if (artwork != null && !artwork.isRecycled) {
                    putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, artwork)
                }
            }
            .build()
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

        val prevIntent = broadcastActionIntent(ACTION_CMD_PREVIOUS, 101)
        val playPauseIntent = broadcastActionIntent(ACTION_CMD_PLAY_PAUSE, 102)
        val nextIntent = broadcastActionIntent(ACTION_CMD_NEXT, 103)
        val stopIntent = broadcastActionIntent(ACTION_CMD_STOP, 104)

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

    private fun broadcastActionIntent(action: String, reqCode: Int): PendingIntent {
        val intent = Intent(this, PlaybackActionReceiver::class.java).apply { this.action = action }
        return PendingIntent.getBroadcast(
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
        activeInstance = null
        artworkJob?.cancel()
        runCatching { mediaSession.isActive = false }
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        isForegroundPromoted = false
        runCatching { stopSelf() }
    }

    override fun onDestroy() {
        if (activeInstance === this) activeInstance = null
        artworkJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
        runCatching {
            mediaSession.isActive = false
            mediaSession.release()
        }
    }

    companion object {
        private const val CHANNEL_ID = "video_to_audio_playback_channel"
        internal const val NOTIFICATION_ID = 2035
        private const val NOTIFICATION_ART_DIM_PX = 256

        private const val ACTION_UPDATE_STATE = "com.example.playback.UPDATE_STATE"
        internal const val ACTION_CMD_PLAY_PAUSE = "com.example.playback.CMD_PLAY_PAUSE"
        internal const val ACTION_CMD_PREVIOUS = "com.example.playback.CMD_PREVIOUS"
        internal const val ACTION_CMD_NEXT = "com.example.playback.CMD_NEXT"
        internal const val ACTION_CMD_STOP = "com.example.playback.CMD_STOP"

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

        @Volatile
        private var activeInstance: AudioPlaybackService? = null
        private val mainHandler = Handler(Looper.getMainLooper())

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
            val running = activeInstance
            if (running != null) {
                mainHandler.post {
                    if (activeInstance === running) {
                        running.applyPlaybackState(
                            title = title,
                            artist = artist,
                            album = album,
                            albumArtUri = albumArtUri,
                            durationMs = durationMs,
                            positionMs = positionMs,
                            isPlaying = isPlaying,
                            canPrev = canPrev,
                            canNext = canNext,
                            playbackSpeed = playbackSpeed.coerceIn(0.5f, 2.5f)
                        )
                    }
                }
                return
            }

            if (!isPlaying) {
                // Never call startService() for a non-playing state when backgrounded on Android 8+
                return
            }

            val intent = Intent(context, AudioPlaybackService::class.java).apply {
                action = ACTION_UPDATE_STATE
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_ARTIST, artist)
                putExtra(EXTRA_ALBUM, album)
                putExtra(EXTRA_ART_URI, albumArtUri)
                putExtra(EXTRA_DURATION_MS, durationMs)
                putExtra(EXTRA_POSITION_MS, positionMs)
                putExtra(EXTRA_IS_PLAYING, true)
                putExtra(EXTRA_CAN_PREV, canPrev)
                putExtra(EXTRA_CAN_NEXT, canNext)
                putExtra(EXTRA_SPEED, playbackSpeed)
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Exception) {}
        }

        fun stop(context: Context) {
            val running = activeInstance
            if (running != null) {
                mainHandler.post {
                    running.stopForegroundAndSelf()
                }
                return
            }
            try {
                context.stopService(Intent(context, AudioPlaybackService::class.java))
            } catch (_: Exception) {}
        }
    }
}
