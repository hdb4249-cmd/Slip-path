package com.example

import com.example.audio.ThemeMusicSynth
import com.example.ui.theme.SlipPathPalettes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

class MusicSynthTest {

    @Test
    fun tracksCoverAllVisualThemesUniquely() {
        val trackIds = ThemeMusicSynth.tracks.map { it.themeId }
        val themeIds = SlipPathPalettes.all.map { it.id }

        assertEquals("Expected 4 unique theme tracks", 4, trackIds.size)
        assertEquals("Theme track IDs must be unique", trackIds.size, trackIds.toSet().size)
        assertEquals("Every visual theme must have a matching track", themeIds.toSet(), trackIds.toSet())
    }

    @Test
    fun allGeneratedWavsHaveValidHeadersAndSafeLevels() {
        for (spec in ThemeMusicSynth.tracks) {
            val wav = ThemeMusicSynth.generateWav(spec.themeId)
            assertTrue("WAV too small for ${spec.themeId}", wav.size > 44)

            val buf = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
            val riff = String(wav, 0, 4, Charsets.US_ASCII)
            val chunkSize = buf.getInt(4)
            val wave = String(wav, 8, 4, Charsets.US_ASCII)
            val fmt = String(wav, 12, 4, Charsets.US_ASCII)
            val audioFormat = buf.getShort(20).toInt()
            val channels = buf.getShort(22).toInt()
            val sampleRate = buf.getInt(24)
            val bitsPerSample = buf.getShort(34).toInt()
            val dataTag = String(wav, 36, 4, Charsets.US_ASCII)
            val dataSize = buf.getInt(40)

            assertEquals("RIFF header for ${spec.themeId}", "RIFF", riff)
            assertEquals("WAVE header for ${spec.themeId}", "WAVE", wave)
            assertEquals("fmt header for ${spec.themeId}", "fmt ", fmt)
            assertEquals("data header for ${spec.themeId}", "data", dataTag)
            assertEquals("PCM format for ${spec.themeId}", 1, audioFormat)
            assertEquals("Mono channels for ${spec.themeId}", 1, channels)
            assertEquals("Sample rate for ${spec.themeId}", ThemeMusicSynth.SAMPLE_RATE, sampleRate)
            assertEquals("16-bit PCM for ${spec.themeId}", 16, bitsPerSample)
            assertEquals("Consistent RIFF size for ${spec.themeId}", wav.size - 8, chunkSize)
            assertEquals("Consistent data size for ${spec.themeId}", wav.size - 44, dataSize)

            val sampleCount = dataSize / 2
            val actualSeconds = sampleCount.toDouble() / sampleRate.toDouble()
            assertTrue(
                "Duration mismatch for ${spec.themeId}: expected ${spec.loopSeconds}, got $actualSeconds",
                abs(actualSeconds - spec.loopSeconds) < 0.05
            )

            var maxAmp = 0
            var firstSample = 0
            var lastSample = 0
            for (i in 0 until sampleCount) {
                val sample = buf.getShort(44 + i * 2).toInt()
                if (i == 0) firstSample = sample
                if (i == sampleCount - 1) lastSample = sample
                val absSample = abs(sample)
                if (absSample > maxAmp) maxAmp = absSample
            }

            assertTrue("Audio should not be silent for ${spec.themeId}: maxAmp=$maxAmp", maxAmp > 3277)
            assertTrue("Audio should not clip for ${spec.themeId}: maxAmp=$maxAmp", maxAmp <= 32767)
            assertTrue(
                "Loop boundary should not hard-click for ${spec.themeId}: jump=${abs(firstSample - lastSample)}",
                abs(firstSample - lastSample) < 1500
            )
            // Confirm wrap-around start/end samples stay well below full-scale peak (no +4.4 dB splice bump)
            assertTrue(
                "Loop boundary amplitude overshoot for ${spec.themeId}: start=${abs(firstSample)}, end=${abs(lastSample)}, max=$maxAmp",
                abs(firstSample) < (maxAmp * 0.65) && abs(lastSample) < (maxAmp * 0.65)
            )
        }
    }

    @Test
    fun unknownThemeIdFallsBackGracefully() {
        val fallback = ThemeMusicSynth.specFor("non_existent_theme")
        assertEquals(ThemeMusicSynth.tracks.first().themeId, fallback.themeId)
    }
}
