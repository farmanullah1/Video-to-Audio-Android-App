package com.example

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.data.SettingsRepository
import com.example.service.PlaybackBridge
import com.example.widget.StudioWidgetProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AudioTaggerAndWidgetTest {

    @After
    fun tearDown() {
        PlaybackBridge.onPlayPause = null
        PlaybackBridge.onNext = null
    }

    @Test
    fun settingsRepository_persistsLastPlayedTrackIdForWidgetResume() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = SettingsRepository(context)
        repo.setLastPlayedTrackId(42L)
        assertEquals(42L, repo.lastPlayedTrackId.first())
    }

    @Test
    fun widgetProvider_onReceive_invokesActivePlaybackBridgeCallbacks() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val provider = StudioWidgetProvider()
        var playPauseCalled = false
        var nextCalled = false
        PlaybackBridge.onPlayPause = { playPauseCalled = true }
        PlaybackBridge.onNext = { nextCalled = true }

        provider.onReceive(context, Intent("com.example.widget.ACTION_PLAY_PAUSE"))
        provider.onReceive(context, Intent("com.example.widget.ACTION_NEXT"))

        assertTrue(playPauseCalled)
        assertTrue(nextCalled)
        assertNull(Shadows.shadowOf(context).nextStartedActivity)
    }

    @Test
    fun widgetProvider_onReceive_coldStartLaunchesMainActivityWithWidgetActionExtra() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val provider = StudioWidgetProvider()
        PlaybackBridge.onPlayPause = null
        PlaybackBridge.onNext = null

        provider.onReceive(context, Intent("com.example.widget.ACTION_PLAY_PAUSE"))
        val playIntent = Shadows.shadowOf(context).nextStartedActivity
        assertNotNull(playIntent)
        assertEquals(
            StudioWidgetProvider.WIDGET_ACTION_PLAY_PAUSE,
            playIntent.getStringExtra(StudioWidgetProvider.EXTRA_WIDGET_ACTION)
        )

        provider.onReceive(context, Intent("com.example.widget.ACTION_NEXT"))
        val nextIntent = Shadows.shadowOf(context).nextStartedActivity
        assertNotNull(nextIntent)
        assertEquals(
            StudioWidgetProvider.WIDGET_ACTION_NEXT,
            nextIntent.getStringExtra(StudioWidgetProvider.EXTRA_WIDGET_ACTION)
        )
    }
}
