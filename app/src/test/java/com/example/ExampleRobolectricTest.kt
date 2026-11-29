package com.example

import com.example.data.CaptureWorkflowMode
import com.example.data.ShareWorkflowMode
import com.example.domain.Effects
import com.example.dsp.PlaybackSpectrumFeed
import com.example.dsp.RecorderState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleRobolectricTest {

    @Test
    fun workflowModes_exposeExpectedOptionsAndLabels() {
        assertEquals(3, CaptureWorkflowMode.entries.size)
        assertEquals(3, ShareWorkflowMode.entries.size)
        assertTrue(CaptureWorkflowMode.OPEN_EDITOR.label.isNotBlank())
        assertTrue(ShareWorkflowMode.AUTO_OPEN_AUDIO.subtitle.isNotBlank())
    }

    @Test
    fun effectsModel_tracksMasteringFxAndAnyState() {
        val dry = Effects()
        assertFalse(dry.hasMasteringFx())
        assertFalse(dry.any())

        val compressed = Effects(compressDynamics = true)
        assertTrue(compressed.hasMasteringFx())
        assertTrue(compressed.any())

        val karaoke = Effects(vocalRemover = true)
        assertTrue(karaoke.hasMasteringFx())
        assertTrue(karaoke.any())
    }

    @Test
    fun recorderStateAndFftMapping_produceExpectedBandsAndDefaults() {
        val initial = RecorderState()
        assertFalse(initial.isRecording)
        assertFalse(initial.isPaused)
        assertEquals(32, initial.amplitudeBars.size)

        val fft = ByteArray(128) { idx -> if (idx in 4..20) 40 else 0 }
        val bands = PlaybackSpectrumFeed.fftBytesToBands(fft, bandCount = 28)
        assertEquals(28, bands.size)
        assertTrue(bands.all { it in 0.06f..1.0f })
        assertTrue(bands.any { it > 0.2f })
    }

    @Test
    fun shareIntentHelper_validatesMediaSharesAndResolvesWildcardMime() {
        assertTrue(ShareIntentHelper.isSupportedShareActionAndType("android.intent.action.SEND", "video/mp4"))
        assertTrue(ShareIntentHelper.isSupportedShareActionAndType("android.intent.action.SEND_MULTIPLE", "audio/mpeg"))
        assertTrue(ShareIntentHelper.isSupportedShareActionAndType("android.intent.action.SEND", "*/*"))
        assertFalse(ShareIntentHelper.isSupportedShareActionAndType("android.intent.action.VIEW", "video/mp4"))
        assertFalse(ShareIntentHelper.isSupportedShareActionAndType("android.intent.action.SEND", "text/plain"))

        assertEquals("audio/m4a", ShareIntentHelper.resolveMimeType("audio/m4a", "video/mp4"))
        assertEquals("audio/ogg", ShareIntentHelper.resolveMimeType("*/*", "audio/ogg"))
        assertEquals("video/*", ShareIntentHelper.resolveMimeType("*/*", null))
    }
}
