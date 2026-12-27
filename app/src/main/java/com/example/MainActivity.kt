package com.example

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.firebase.configureAppCheck
import com.example.ui.ExtractionViewModel
import com.example.ui.StudioApp
import com.example.widget.StudioWidgetProvider

class MainActivity : ComponentActivity() {

    private val viewModel: ExtractionViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        if (savedInstanceState == null) {
            handleIncomingShareIntent(intent)
        }

        setContent {
            StudioApp(viewModel = viewModel)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingShareIntent(intent)
    }

    private fun handleIncomingShareIntent(intent: Intent?) {
        if (intent == null) return
        val openRecorder = runCatching {
            intent.getBooleanExtra(StudioWidgetProvider.EXTRA_OPEN_RECORDER, false)
        }.getOrDefault(false)
        if (openRecorder) {
            intent.removeExtra(StudioWidgetProvider.EXTRA_OPEN_RECORDER)
            viewModel.requestOpenRecorderFromShortcut()
        }
        val widgetAction = runCatching {
            intent.getStringExtra(StudioWidgetProvider.EXTRA_WIDGET_ACTION)
        }.getOrNull()
        if (!widgetAction.isNullOrBlank()) {
            intent.removeExtra(StudioWidgetProvider.EXTRA_WIDGET_ACTION)
            when (widgetAction) {
                StudioWidgetProvider.WIDGET_ACTION_PLAY_PAUSE -> viewModel.requestWidgetPlaybackAction(advanceNext = false)
                StudioWidgetProvider.WIDGET_ACTION_PREV -> viewModel.requestWidgetPreviousAction()
                StudioWidgetProvider.WIDGET_ACTION_NEXT -> viewModel.requestWidgetPlaybackAction(advanceNext = true)
            }
        }
        val action = intent.action
        val declaredType = intent.type
        if (!ShareIntentHelper.isSupportedShareActionAndType(action, declaredType)) return

        val uris = extractStreamUris(intent, action)
        if (uris.isNotEmpty()) {
            val firstResolvedMime = runCatching {
                contentResolver.getType(uris.first())
            }.getOrNull()
            val resolvedMime = ShareIntentHelper.resolveMimeType(
                declaredType = declaredType,
                firstResolvedMime = firstResolvedMime
            )
            if (resolvedMime.startsWith("video/") || resolvedMime.startsWith("audio/")) {
                intent.action = null
                viewModel.handleSharedMedia(uris, resolvedMime)
            }
        }
    }

    private fun extractStreamUris(intent: Intent, action: String?): List<Uri> {
        val fromExtra = runCatching {
            when (action) {
                Intent.ACTION_SEND -> {
                    val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                    }
                    listOfNotNull(uri)
                }
                Intent.ACTION_SEND_MULTIPLE -> {
                    val list = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
                    }
                    list.orEmpty()
                }
                else -> emptyList()
            }
        }.getOrDefault(emptyList())
        if (fromExtra.isNotEmpty()) return fromExtra.distinct()

        val clipData = runCatching { intent.clipData }.getOrNull() ?: return emptyList()
        val fromClip = ArrayList<Uri>(clipData.itemCount)
        for (i in 0 until clipData.itemCount) {
            runCatching { clipData.getItemAt(i)?.uri }.getOrNull()?.let { fromClip.add(it) }
        }
        return fromClip.distinct()
    }
}

object ShareIntentHelper {
    fun isSupportedShareActionAndType(action: String?, mimeType: String?): Boolean {
        if (action != Intent.ACTION_SEND && action != Intent.ACTION_SEND_MULTIPLE) return false
        val normalized = mimeType?.lowercase().orEmpty()
        return normalized.startsWith("video/") ||
            normalized.startsWith("audio/") ||
            normalized == "*/*" ||
            normalized.isBlank()
    }

    fun resolveMimeType(declaredType: String?, firstResolvedMime: String?): String {
        val declared = declaredType?.lowercase().orEmpty()
        if (declared.startsWith("video/") || declared.startsWith("audio/")) return declared
        val resolved = firstResolvedMime?.lowercase().orEmpty()
        return if (resolved.startsWith("video/") || resolved.startsWith("audio/")) resolved else "video/*"
    }
}
