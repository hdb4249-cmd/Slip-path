package com.example.audio

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Pure-Kotlin procedural ambient soundtrack synthesizer (100% offline, zero external assets).
 * Generates seamless, softly normalized 16-bit mono PCM WAV loops tailored to each visual theme.
 *
 * Uses integer modulo sample indexing and equal-power circular cross-fade splicing
 * so every loop wraps continuously with zero clicks or pops.
 */
object ThemeMusicSynth {

    const val SAMPLE_RATE = 22050 // Warm, soft ambient bandwidth with tiny cache/memory footprint

    data class ThemeTrackSpec(
        val themeId: String,
        val title: String,
        val mood: String,
        val bpm: Int,
        val loopSeconds: Double
    )

    val tracks: List<ThemeTrackSpec> = listOf(
        ThemeTrackSpec(
            themeId = "obsidian_pulse",
            title = "Nocturnal Glass",
            mood = "Warm ambient pads & glassy echoes",
            bpm = 72,
            loopSeconds = 13.3333333 // 4 bars of 4/4 at 72 BPM
        ),
        ThemeTrackSpec(
            themeId = "warm_alabaster",
            title = "Morning Courtyard",
            mood = "Airy kalimba plucks & soft keys",
            bpm = 80,
            loopSeconds = 12.0 // 4 bars of 4/4 at 80 BPM
        ),
        ThemeTrackSpec(
            themeId = "midnight_synth",
            title = "Neon Horizon",
            mood = "Dreamy synth arpeggios & analog swell",
            bpm = 88,
            loopSeconds = 10.9090909 // 4 bars of 4/4 at 88 BPM
        ),
        ThemeTrackSpec(
            themeId = "matcha_paper",
            title = "Bamboo Rain",
            mood = "Serene koto harmonics & breath pad",
            bpm = 64,
            loopSeconds = 15.0 // 4 bars of 4/4 at 64 BPM
        )
    )

    fun specFor(themeId: String): ThemeTrackSpec =
        tracks.firstOrNull { it.themeId == themeId } ?: tracks.first()

    fun generateWav(themeId: String): ByteArray {
        val pcm = generatePcmSamples(themeId)
        return wrapWav(pcm, SAMPLE_RATE)
    }

    fun generatePcmSamples(themeId: String): ShortArray {
        val spec = specFor(themeId)
        val totalSamples = (SAMPLE_RATE * spec.loopSeconds).toInt().coerceAtLeast(SAMPLE_RATE)
        val fadeSamples = minOf((SAMPLE_RATE * 0.06).toInt(), totalSamples / 10)
        // Extra tail holds the exact natural continuation past totalSamples for equal-power splice
        val rawBuffer = DoubleArray(totalSamples + fadeSamples)

        when (spec.themeId) {
            "warm_alabaster" -> renderMorningCourtyard(rawBuffer, totalSamples, fadeSamples, spec.loopSeconds)
            "midnight_synth" -> renderNeonHorizon(rawBuffer, totalSamples, fadeSamples, spec.loopSeconds)
            "matcha_paper" -> renderBambooRain(rawBuffer, totalSamples, fadeSamples, spec.loopSeconds)
            else -> renderNocturnalGlass(rawBuffer, totalSamples, fadeSamples, spec.loopSeconds)
        }

        // Equal-power circular cross-fade: out[0] equals rawBuffer[totalSamples],
        // the exact sample immediately after rawBuffer[totalSamples - 1].
        val buffer = DoubleArray(totalSamples)
        System.arraycopy(rawBuffer, 0, buffer, 0, totalSamples)
        for (i in 0 until fadeSamples) {
            val t = i.toDouble() / fadeSamples.toDouble()
            val fadeIn = sin(t * PI * 0.5)
            val fadeOut = cos(t * PI * 0.5)
            buffer[i] = rawBuffer[i] * fadeIn + rawBuffer[totalSamples + i] * fadeOut
        }

        // Soft analog limiter + peak normalization to -4.5 dBFS (~0.60 peak) so music sits calmly under SFX
        var peak = 0.0001
        for (i in buffer.indices) {
            val v = tanh(buffer[i] * 0.92)
            buffer[i] = v
            val a = abs(v)
            if (a > peak) peak = a
        }
        val gain = (0.60 / peak) * 32767.0
        val pcm = ShortArray(totalSamples)
        for (i in buffer.indices) {
            val s = (buffer[i] * gain).toInt().coerceIn(-32767, 32767)
            pcm[i] = s.toShort()
        }
        return pcm
    }

    private fun writeSample(
        rawBuf: DoubleArray,
        totalSamples: Int,
        fadeSamples: Int,
        rawIdx: Int,
        sample: Double
    ) {
        val wrapped = rawIdx % totalSamples
        rawBuf[wrapped] += sample
        if (rawIdx in totalSamples until (totalSamples + fadeSamples)) {
            rawBuf[rawIdx] += sample
        }
    }

    /**
     * Obsidian Pulse — Nocturnal Glass (D minor -> Bb major -> F major -> C major)
     * Lush detuned sine/triangle pads with slow breath swell + sparse glassy bell echoes.
     */
    private fun renderNocturnalGlass(buf: DoubleArray, totalSamples: Int, fadeSamples: Int, loopSec: Double) {
        val barSec = loopSec / 4.0
        val chords = arrayOf(
            doubleArrayOf(146.83, 220.00, 261.63, 329.63), // Dm7
            doubleArrayOf(116.54, 174.61, 220.00, 293.66), // Bbmaj7
            doubleArrayOf(174.61, 220.00, 261.63, 329.63), // Fmaj7
            doubleArrayOf(130.81, 196.00, 246.94, 293.66)  // C9sus-ish
        )
        addPadChords(buf, totalSamples, fadeSamples, barSec, chords, warmth = 0.18, amp = 0.20, detuneHz = 0.55)

        val bellNotes = listOf(
            0.00 to 587.33, 1.50 to 659.25, 2.50 to 523.25,
            4.00 to 440.00, 5.75 to 587.33, 6.75 to 698.46,
            8.00 to 523.25, 9.50 to 659.25, 11.00 to 880.00,
            12.25 to 659.25, 13.75 to 587.33
        )
        val beatSec = barSec / 4.0
        for ((beat, freq) in bellNotes) {
            addGlassBell(buf, totalSamples, fadeSamples, beat * beatSec, freq, duration = 2.6, amp = 0.16)
            addGlassBell(buf, totalSamples, fadeSamples, (beat + 0.75) * beatSec, freq, duration = 1.9, amp = 0.06)
        }
    }

    /**
     * Warm Alabaster — Morning Courtyard (G major -> D/F# -> Em7 -> Cadd9)
     * Airy kalimba/marimba plucks over a gentle warm electric-piano bed.
     */
    private fun renderMorningCourtyard(buf: DoubleArray, totalSamples: Int, fadeSamples: Int, loopSec: Double) {
        val barSec = loopSec / 4.0
        val chords = arrayOf(
            doubleArrayOf(196.00, 246.94, 293.66, 369.99), // Gmaj7
            doubleArrayOf(185.00, 220.00, 293.66, 369.99), // D/F#
            doubleArrayOf(164.81, 246.94, 293.66, 392.00), // Em7
            doubleArrayOf(130.81, 196.00, 293.66, 329.63)  // Cadd9
        )
        addPadChords(buf, totalSamples, fadeSamples, barSec, chords, warmth = 0.24, amp = 0.16, detuneHz = 0.35)

        val pattern = listOf(
            0.0 to 392.00, 0.5 to 493.88, 1.0 to 587.33, 2.0 to 739.99, 3.0 to 587.33,
            4.0 to 369.99, 4.5 to 440.00, 5.0 to 587.33, 6.0 to 659.25, 7.0 to 587.33,
            8.0 to 329.63, 8.5 to 493.88, 9.0 to 587.33, 10.0 to 783.99, 11.0 to 587.33,
            12.0 to 392.00, 12.5 to 493.88, 13.0 to 659.25, 14.0 to 587.33, 15.0 to 493.88
        )
        val beatSec = barSec / 4.0
        for ((beat, freq) in pattern) {
            addKalimbaPluck(buf, totalSamples, fadeSamples, beat * beatSec, freq, duration = 0.85, amp = 0.21)
        }
    }

    /**
     * Midnight Synth — Neon Horizon (Cm9 -> Abmaj7 -> Fm9 -> G7sus4)
     * Retro analog pad swells + dreamy eighth-note synth arpeggio + gentle warm sub pulse.
     */
    private fun renderNeonHorizon(buf: DoubleArray, totalSamples: Int, fadeSamples: Int, loopSec: Double) {
        val barSec = loopSec / 4.0
        val chords = arrayOf(
            doubleArrayOf(130.81, 155.56, 196.00, 233.08, 293.66), // Cm9
            doubleArrayOf(103.83, 155.56, 196.00, 261.63),         // Abmaj7
            doubleArrayOf(87.31, 130.81, 155.56, 207.65, 261.63),  // Fm9
            doubleArrayOf(98.00, 146.83, 196.00, 261.63)           // G7sus4
        )
        addPadChords(buf, totalSamples, fadeSamples, barSec, chords, warmth = 0.30, amp = 0.17, detuneHz = 0.90)

        val beatSec = barSec / 4.0
        val stepSec = beatSec / 2.0
        val arpPools = arrayOf(
            doubleArrayOf(261.63, 311.13, 392.00, 466.16, 587.33, 466.16, 392.00, 311.13),
            doubleArrayOf(207.65, 261.63, 311.13, 392.00, 523.25, 392.00, 311.13, 261.63),
            doubleArrayOf(261.63, 311.13, 349.23, 415.30, 523.25, 415.30, 349.23, 311.13),
            doubleArrayOf(196.00, 261.63, 293.66, 392.00, 466.16, 392.00, 293.66, 261.63)
        )
        for (bar in 0 until 4) {
            val pool = arpPools[bar]
            for (step in 0 until 8) {
                val startSec = bar * barSec + step * stepSec
                val freq = pool[step]
                addSoftSynthNote(buf, totalSamples, fadeSamples, startSec, freq, duration = stepSec * 1.6, amp = 0.095)
            }
            val root = chords[bar][0] * 0.5
            addSubPulse(buf, totalSamples, fadeSamples, bar * barSec, root, duration = beatSec * 1.8, amp = 0.22)
            addSubPulse(buf, totalSamples, fadeSamples, bar * barSec + beatSec * 2.0, root, duration = beatSec * 1.8, amp = 0.14)
        }
    }

    /**
     * Matcha Paper — Bamboo Rain (D major pentatonic: D, E, F#, A, B)
     * Serene plucked koto harmonics + slow breathing wind-flute/pad bed.
     */
    private fun renderBambooRain(buf: DoubleArray, totalSamples: Int, fadeSamples: Int, loopSec: Double) {
        val barSec = loopSec / 4.0
        val chords = arrayOf(
            doubleArrayOf(146.83, 220.00, 293.66, 369.99), // D5add3 open
            doubleArrayOf(123.47, 185.00, 246.94, 329.63), // Bm11 open
            doubleArrayOf(164.81, 220.00, 293.66, 369.99), // Em9/A airy
            doubleArrayOf(110.00, 164.81, 220.00, 293.66)  // Asus4
        )
        addPadChords(buf, totalSamples, fadeSamples, barSec, chords, warmth = 0.12, amp = 0.17, detuneHz = 0.25)

        val beatSec = barSec / 4.0
        val koto = listOf(
            0.0 to 587.33, 1.25 to 659.25, 2.5 to 739.99,
            4.0 to 493.88, 5.5 to 587.33, 6.75 to 440.00,
            8.0 to 587.33, 9.25 to 880.00, 10.75 to 739.99,
            12.0 to 659.25, 13.5 to 587.33, 14.75 to 440.00
        )
        for ((beat, freq) in koto) {
            addKotoPluck(buf, totalSamples, fadeSamples, beat * beatSec, freq, duration = 2.0, amp = 0.18)
        }
        addGlassBell(buf, totalSamples, fadeSamples, 0.5 * beatSec, 1174.66, duration = 3.2, amp = 0.05)
        addGlassBell(buf, totalSamples, fadeSamples, 8.5 * beatSec, 987.77, duration = 3.2, amp = 0.05)
    }

    private fun addPadChords(
        buf: DoubleArray,
        totalSamples: Int,
        fadeSamples: Int,
        barSec: Double,
        chords: Array<DoubleArray>,
        warmth: Double,
        amp: Double,
        detuneHz: Double
    ) {
        val overlapSec = barSec * 0.45
        val chordDur = barSec + overlapSec
        for (idx in chords.indices) {
            val startSample = (idx * barSec * SAMPLE_RATE).toInt()
            val chord = chords[idx]
            val noteCount = chord.size.toDouble()
            val numSamples = (chordDur * SAMPLE_RATE).toInt()
            for (s in 0 until numSamples) {
                val t = s.toDouble() / SAMPLE_RATE
                val p = t / chordDur
                val env = sin(PI * p) * sin(PI * p) // Ultra-smooth cosine-bell swell
                val lfo = 0.86 + 0.14 * sin(2.0 * PI * 0.28 * t + idx)
                var mix = 0.0
                for (n in chord.indices) {
                    val f = chord[n]
                    val d = if (n % 2 == 0) detuneHz else -detuneHz
                    mix += sin(2.0 * PI * f * t) * 0.55 +
                        sin(2.0 * PI * (f + d) * t) * 0.30 +
                        sin(2.0 * PI * (f * 2.0) * t) * warmth * 0.25
                }
                writeSample(buf, totalSamples, fadeSamples, startSample + s, (mix / noteCount) * env * lfo * amp)
            }
        }
    }

    private fun addGlassBell(
        buf: DoubleArray,
        totalSamples: Int,
        fadeSamples: Int,
        startSec: Double,
        freq: Double,
        duration: Double,
        amp: Double
    ) {
        val startSample = (startSec * SAMPLE_RATE).toInt()
        val numSamples = (duration * SAMPLE_RATE).toInt()
        for (s in 0 until numSamples) {
            val t = s.toDouble() / SAMPLE_RATE
            val env = (1.0 - exp(-t * 95.0)) * exp(-t * 1.9)
            val tone = 0.72 * sin(2.0 * PI * freq * t) +
                0.22 * sin(2.0 * PI * freq * 2.002 * t) * exp(-t * 3.8) +
                0.08 * sin(2.0 * PI * freq * 3.0 * t) * exp(-t * 6.0)
            writeSample(buf, totalSamples, fadeSamples, startSample + s, tone * env * amp)
        }
    }

    private fun addKalimbaPluck(
        buf: DoubleArray,
        totalSamples: Int,
        fadeSamples: Int,
        startSec: Double,
        freq: Double,
        duration: Double,
        amp: Double
    ) {
        val startSample = (startSec * SAMPLE_RATE).toInt()
        val numSamples = (duration * SAMPLE_RATE).toInt()
        for (s in 0 until numSamples) {
            val t = s.toDouble() / SAMPLE_RATE
            val env = (1.0 - exp(-t * 210.0)) * exp(-t * 4.8)
            val tone = 0.80 * sin(2.0 * PI * freq * t) +
                0.18 * sin(2.0 * PI * freq * 2.0 * t) * exp(-t * 14.0) +
                0.06 * sin(2.0 * PI * freq * 4.0 * t) * exp(-t * 28.0)
            writeSample(buf, totalSamples, fadeSamples, startSample + s, tone * env * amp)
        }
    }

    private fun addKotoPluck(
        buf: DoubleArray,
        totalSamples: Int,
        fadeSamples: Int,
        startSec: Double,
        freq: Double,
        duration: Double,
        amp: Double
    ) {
        val startSample = (startSec * SAMPLE_RATE).toInt()
        val numSamples = (duration * SAMPLE_RATE).toInt()
        var phase = 0.0
        for (s in 0 until numSamples) {
            val t = s.toDouble() / SAMPLE_RATE
            val bend = 1.0 + 0.008 * exp(-t * 22.0)
            phase += 2.0 * PI * freq * bend / SAMPLE_RATE
            val env = (1.0 - exp(-t * 260.0)) * exp(-t * 2.6)
            val tone = 0.65 * sin(phase) +
                0.24 * sin(phase * 2.0) * exp(-t * 5.2) +
                0.11 * sin(phase * 3.0) * exp(-t * 9.5)
            writeSample(buf, totalSamples, fadeSamples, startSample + s, tone * env * amp)
        }
    }

    private fun addSoftSynthNote(
        buf: DoubleArray,
        totalSamples: Int,
        fadeSamples: Int,
        startSec: Double,
        freq: Double,
        duration: Double,
        amp: Double
    ) {
        val startSample = (startSec * SAMPLE_RATE).toInt()
        val numSamples = (duration * SAMPLE_RATE).toInt()
        for (s in 0 until numSamples) {
            val t = s.toDouble() / SAMPLE_RATE
            val env = (1.0 - exp(-t * 60.0)) * exp(-t * 4.4)
            val tone = 0.62 * sin(2.0 * PI * freq * t) +
                0.26 * sin(2.0 * PI * (freq * 1.003) * t) +
                0.12 * sin(2.0 * PI * (freq * 2.0) * t) * exp(-t * 9.0)
            writeSample(buf, totalSamples, fadeSamples, startSample + s, tone * env * amp)
        }
    }

    private fun addSubPulse(
        buf: DoubleArray,
        totalSamples: Int,
        fadeSamples: Int,
        startSec: Double,
        freq: Double,
        duration: Double,
        amp: Double
    ) {
        val startSample = (startSec * SAMPLE_RATE).toInt()
        val numSamples = (duration * SAMPLE_RATE).toInt()
        for (s in 0 until numSamples) {
            val t = s.toDouble() / SAMPLE_RATE
            val env = (1.0 - exp(-t * 42.0)) * exp(-t * 3.2)
            val tone = sin(2.0 * PI * freq * t)
            writeSample(buf, totalSamples, fadeSamples, startSample + s, tone * env * amp)
        }
    }

    private fun wrapWav(pcm: ShortArray, sampleRate: Int): ByteArray {
        val dataSize = pcm.size * 2
        val out = ByteArrayOutputStream(44 + dataSize)
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(36 + dataSize)
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16)
        header.putShort(1) // PCM
        header.putShort(1) // Mono
        header.putInt(sampleRate)
        header.putInt(sampleRate * 2)
        header.putShort(2) // Block align
        header.putShort(16) // Bits per sample
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(dataSize)
        out.write(header.array())

        val dataBuf = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
        for (s in pcm) dataBuf.putShort(s)
        out.write(dataBuf.array())
        return out.toByteArray()
    }
}
