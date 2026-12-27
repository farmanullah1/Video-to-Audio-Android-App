package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.core.content.edit
import com.example.MainActivity
import com.example.R
import com.example.service.PlaybackBridge

class StudioWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateSingleWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_WIDGET_PLAY_PAUSE -> {
                val callback = PlaybackBridge.onPlayPause
                if (callback != null) {
                    callback.invoke()
                } else {
                    launchMainApp(context, openRecorder = false, widgetAction = WIDGET_ACTION_PLAY_PAUSE)
                }
            }
            ACTION_WIDGET_PREV -> {
                val callback = PlaybackBridge.onPrevious
                if (callback != null) {
                    callback.invoke()
                } else {
                    launchMainApp(context, openRecorder = false, widgetAction = WIDGET_ACTION_PREV)
                }
            }
            ACTION_WIDGET_NEXT -> {
                val callback = PlaybackBridge.onNext
                if (callback != null) {
                    callback.invoke()
                } else {
                    launchMainApp(context, openRecorder = false, widgetAction = WIDGET_ACTION_NEXT)
                }
            }
        }
    }

    private fun launchMainApp(
        context: Context,
        openRecorder: Boolean,
        widgetAction: String? = null
    ) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (openRecorder) {
                putExtra(EXTRA_OPEN_RECORDER, true)
            }
            if (!widgetAction.isNullOrBlank()) {
                putExtra(EXTRA_WIDGET_ACTION, widgetAction)
            }
        }
        runCatching { context.startActivity(intent) }
    }

    companion object {
        const val EXTRA_OPEN_RECORDER = "com.example.widget.EXTRA_OPEN_RECORDER"
        const val EXTRA_WIDGET_ACTION = "com.example.widget.EXTRA_WIDGET_ACTION"
        const val WIDGET_ACTION_PLAY_PAUSE = "play_pause"
        const val WIDGET_ACTION_PREV = "previous"
        const val WIDGET_ACTION_NEXT = "next"
        private const val ACTION_WIDGET_PLAY_PAUSE = "com.example.widget.ACTION_PLAY_PAUSE"
        private const val ACTION_WIDGET_PREV = "com.example.widget.ACTION_PREV"
        private const val ACTION_WIDGET_NEXT = "com.example.widget.ACTION_NEXT"

        private const val PREFS_NAME = "studio_widget_prefs"
        private const val KEY_TITLE = "title"
        private const val KEY_SUBTITLE = "subtitle"
        private const val KEY_IS_PLAYING = "is_playing"
        private const val KEY_TRACK_COUNT = "track_count"
        private const val KEY_PROGRESS_PCT = "progress_pct"
        private const val KEY_COVER_URI = "cover_uri"

        fun updateWidgetState(
            context: Context,
            title: String?,
            subtitle: String?,
            isPlaying: Boolean,
            trackCount: Int,
            progressPercent: Int = 0,
            coverArtUri: String? = null
        ) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit {
                putString(KEY_TITLE, title?.takeIf { it.isNotBlank() } ?: context.getString(R.string.app_name))
                putString(
                    KEY_SUBTITLE,
                    subtitle?.takeIf { it.isNotBlank() }
                        ?: if (trackCount > 0) "$trackCount audio track${if (trackCount == 1) "" else "s"} ready" else context.getString(R.string.widget_idle_subtitle)
                )
                putBoolean(KEY_IS_PLAYING, isPlaying)
                putInt(KEY_TRACK_COUNT, trackCount)
                putInt(KEY_PROGRESS_PCT, progressPercent.coerceIn(0, 100))
                if (coverArtUri != null) {
                    putString(KEY_COVER_URI, coverArtUri)
                } else {
                    remove(KEY_COVER_URI)
                }
            }

            refreshAllWidgets(context)
        }

        fun refreshAllWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, StudioWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return
            for (id in ids) {
                updateSingleWidget(context, manager, id)
            }
        }

        private fun updateSingleWidget(
            context: Context,
            manager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val title = prefs.getString(KEY_TITLE, null) ?: context.getString(R.string.app_name)
            val trackCount = prefs.getInt(KEY_TRACK_COUNT, 0)
            val defaultSub = if (trackCount > 0) {
                "$trackCount audio track${if (trackCount == 1) "" else "s"} ready"
            } else {
                context.getString(R.string.widget_idle_subtitle)
            }
            val subtitle = prefs.getString(KEY_SUBTITLE, null) ?: defaultSub
            val isPlaying = prefs.getBoolean(KEY_IS_PLAYING, false)

            val progressPct = prefs.getInt(KEY_PROGRESS_PCT, 0).coerceIn(0, 100)
            val coverUri = prefs.getString(KEY_COVER_URI, null)
            val views = RemoteViews(context.packageName, R.layout.widget_studio_player)
            views.setTextViewText(R.id.widget_title, title)
            views.setTextViewText(R.id.widget_subtitle, subtitle)
            views.setProgressBar(R.id.widget_progress, 100, progressPct, false)
            val coverBmp = runCatching {
                com.example.data.CoverArtManager.loadBitmapForSession(context, coverUri)
            }.getOrNull()
            if (coverBmp != null && !coverBmp.isRecycled) {
                views.setImageViewBitmap(R.id.widget_cover, coverBmp)
            } else {
                views.setImageViewResource(R.id.widget_cover, R.drawable.img_studio_cover)
            }
            views.setImageViewResource(
                R.id.widget_play_pause_btn,
                if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
            )

            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openAppPending = PendingIntent.getActivity(
                context,
                401,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_info_container, openAppPending)
            views.setOnClickPendingIntent(R.id.widget_cover, openAppPending)

            val playPausePending = PendingIntent.getBroadcast(
                context,
                402,
                Intent(context, StudioWidgetProvider::class.java).apply { action = ACTION_WIDGET_PLAY_PAUSE },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_play_pause_btn, playPausePending)

            val prevPending = PendingIntent.getBroadcast(
                context,
                405,
                Intent(context, StudioWidgetProvider::class.java).apply { action = ACTION_WIDGET_PREV },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_prev_btn, prevPending)

            val nextPending = PendingIntent.getBroadcast(
                context,
                403,
                Intent(context, StudioWidgetProvider::class.java).apply { action = ACTION_WIDGET_NEXT },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_next_btn, nextPending)

            val recordIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_RECORDER, true)
            }
            val recordPending = PendingIntent.getActivity(
                context,
                404,
                recordIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_record_btn, recordPending)

            manager.updateAppWidget(appWidgetId, views)
        }
    }
}
