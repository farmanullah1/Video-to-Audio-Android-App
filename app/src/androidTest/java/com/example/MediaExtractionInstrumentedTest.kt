package com.example

import android.media.MediaExtractor
import android.media.MediaFormat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.data.MediaProber
import com.example.domain.EngineEvent
import com.example.domain.JobSpec
import com.example.domain.OutputFormat
import com.example.engine.EngineRouter
import com.example.util.SampleVideoGenerator
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Device-only MediaCodec/MediaExtractor/MediaMuxer end-to-end verification suite.
 * Requires a real Android runtime or emulator (cannot execute under pure Robolectric).
 */
@RunWith(AndroidJUnit4::class)
class MediaExtractionInstrumentedTest {

    @Test
    fun sampleVideoGenerator_streamCopyAndWavTranscode_producePlayableContainers() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val sampleUri = SampleVideoGenerator.createSampleVideo(context)
        val probe = MediaProber.probe(context, sampleUri)
        assertTrue("Sample clip should be convertible: ${probe.probeError}", probe.isConvertible)

        val router = EngineRouter()
        val m4aTemp = File.createTempFile("inst_m4a_", ".m4a", context.cacheDir)
        val wavTemp = File.createTempFile("inst_wav_", ".wav", context.cacheDir)

        try {
            // 1. Stream-copy (ORIGINAL -> M4A)
            val copySpec = JobSpec(
                jobId = "inst-copy",
                sourceId = sampleUri.toString(),
                format = OutputFormat.ORIGINAL
            )
            val copyEngine = router.select(copySpec, probe)
            val copyDone = copyEngine.run(context, copySpec, probe, m4aTemp)
                .filterIsInstance<EngineEvent.Finished>()
                .first()
            assertTrue("M4A output must be non-empty", copyDone.tempFile.length() > 128L)

            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(copyDone.tempFile.absolutePath)
                var hasAudio = false
                for (i in 0 until extractor.trackCount) {
                    val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME).orEmpty()
                    if (mime.startsWith("audio/")) {
                        hasAudio = true
                        break
                    }
                }
                assertTrue("Extracted M4A must contain an audio track", hasAudio)
            } finally {
                extractor.release()
            }

            // 2. Transcode to uncompressed WAV
            val wavSpec = JobSpec(
                jobId = "inst-wav",
                sourceId = sampleUri.toString(),
                format = OutputFormat.WAV
            )
            val wavEngine = router.select(wavSpec, probe)
            val wavDone = wavEngine.run(context, wavSpec, probe, wavTemp)
                .filterIsInstance<EngineEvent.Finished>()
                .first()
            assertTrue("WAV output must exceed 44-byte RIFF header", wavDone.tempFile.length() > 44L)
            val wavHeader = wavDone.tempFile.inputStream().use { it.readNBytes(12) }
            assertEquals("RIFF", String(wavHeader, 0, 4, Charsets.US_ASCII))
            assertEquals("WAVE", String(wavHeader, 8, 4, Charsets.US_ASCII))
        } finally {
            m4aTemp.delete()
            wavTemp.delete()
        }
    }
}
