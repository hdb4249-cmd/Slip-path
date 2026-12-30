package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

class SoundEngine(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val loadedIds: MutableSet<Int> = ConcurrentHashMap.newKeySet()

    private val soundPool: SoundPool = SoundPool.Builder()
        .setMaxStreams(8)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()
        .apply {
            setOnLoadCompleteListener { _, sampleId, status ->
                if (status == 0) loadedIds.add(sampleId)
            }
        }

    @Volatile private var clearId = 0
    @Volatile private var blockedId = 0
    @Volatile private var iceId = 0
    @Volatile private var warpId = 0
    @Volatile private var deflectId = 0
    @Volatile private var unlockId = 0
    @Volatile private var spinId = 0
    @Volatile private var victoryId = 0
    @Volatile private var tapId = 0

    @Volatile var soundEnabled: Boolean = true
    @Volatile var hapticsEnabled: Boolean = true

    init {
        scope.launch { generateAndLoadSounds() }
    }

    private fun generateAndLoadSounds() {
        runCatching {
            val cacheFolder = File(appContext.cacheDir, "slippath_sfx").apply { mkdirs() }
            val keepNames = setOf(
                "clear_pop_v2.wav",
                "blocked_thud.wav",
                "ice_melt.wav",
                "warp_chime.wav",
                "mirror_ping.wav",
                "lock_unlock.wav",
                "spin_tick.wav",
                "victory.wav",
                "ui_tap.wav"
            )
            cacheFolder.listFiles()?.forEach { old ->
                if (old.isFile && old.name !in keepNames) {
                    runCatching { old.delete() }
                }
            }
            clearId = loadWav(cacheFolder, "clear_pop_v2.wav", synthesizeClearPop())
            blockedId = loadWav(cacheFolder, "blocked_thud.wav", synthesizeBlockedThud())
            iceId = loadWav(cacheFolder, "ice_melt.wav", synthesizeIceMelt())
            warpId = loadWav(cacheFolder, "warp_chime.wav", synthesizeWarpChime())
            deflectId = loadWav(cacheFolder, "mirror_ping.wav", synthesizeMirrorPing())
            unlockId = loadWav(cacheFolder, "lock_unlock.wav", synthesizeUnlockChime())
            spinId = loadWav(cacheFolder, "spin_tick.wav", synthesizeSpinTick())
            victoryId = loadWav(cacheFolder, "victory.wav", synthesizeVictoryChord())
            tapId = loadWav(cacheFolder, "ui_tap.wav", synthesizeTap())
        }
    }

    private fun loadWav(dir: File, name: String, pcmBytes: ByteArray): Int {
        val file = File(dir, name)
        if (!file.exists() || file.length() != pcmBytes.size.toLong()) {
            file.writeBytes(pcmBytes)
        }
        return soundPool.load(file.absolutePath, 1)
    }

    private fun playIfLoaded(id: Int, vol: Float, priority: Int, rate: Float = 1.0f) {
        if (soundEnabled && id != 0 && id in loadedIds) {
            soundPool.play(id, vol, vol, priority, 0, rate.coerceIn(0.5f, 2.0f))
        }
    }

    fun playClear(pitchRate: Float, view: View? = null) {
        playIfLoaded(clearId, 0.85f, 1, pitchRate)
        performLightHaptic(view)
    }

    fun playWarp(view: View? = null) {
        playIfLoaded(warpId, 0.72f, 1, 1.0f)
        performLightHaptic(view)
    }

    fun playDeflect(view: View? = null) {
        playIfLoaded(deflectId, 0.68f, 1, 1.0f)
        performLightHaptic(view)
    }

    fun playUnlock() {
        playIfLoaded(unlockId, 0.74f, 1, 1.0f)
    }

    fun playSpin() {
        playIfLoaded(spinId, 0.48f, 0, 1.0f)
    }

    fun playIceMelt() {
        playIfLoaded(iceId, 0.65f, 1, 1.05f)
    }

    fun playBlocked(view: View? = null) {
        playIfLoaded(blockedId, 0.80f, 1, 1.0f)
        if (hapticsEnabled && view != null) {
            val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.REJECT
            } else {
                HapticFeedbackConstants.LONG_PRESS
            }
            view.performHapticFeedback(constant)
        }
    }

    fun playVictory(view: View? = null) {
        playIfLoaded(victoryId, 0.90f, 2, 1.0f)
        if (hapticsEnabled && view != null) {
            val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.CONFIRM
            } else {
                HapticFeedbackConstants.VIRTUAL_KEY
            }
            view.performHapticFeedback(constant)
        }
    }

    fun playTap(view: View? = null) {
        playIfLoaded(tapId, 0.40f, 0, 1.0f)
        performLightHaptic(view)
    }

    fun playHoldTick(view: View? = null) {
        playIfLoaded(tapId, 0.14f, 0, 1.18f)
        performLightHaptic(view)
    }

    private fun performLightHaptic(view: View?) {
        if (!hapticsEnabled || view == null) return
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    fun release() {
        scope.cancel()
        loadedIds.clear()
        soundPool.release()
    }

    private val sampleRate = 44100

    private fun synthesizeClearPop(): ByteArray {
        val duration = 0.16
        val samples = ShortArray((sampleRate * duration).toInt())
        var phase = 0.0
        for (i in samples.indices) {
            val t = i.toDouble() / sampleRate
            val env = (1.0 - exp(-t * 180.0)) * exp(-t * 18.0)
            val freq = 523.25 + 65.0 * (1.0 - exp(-t * 35.0)) // C5 subtle upward marimba lift
            phase += 2.0 * PI * freq / sampleRate
            val tone = 0.72 * sin(phase) +
                0.22 * sin(phase * 2.0) * exp(-t * 28.0)
            samples[i] = (tone * env * 22000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return wrapWav(samples)
    }

    private fun synthesizeBlockedThud(): ByteArray {
        val duration = 0.14
        val samples = ShortArray((sampleRate * duration).toInt())
        var phase = 0.0
        for (i in samples.indices) {
            val t = i.toDouble() / sampleRate
            val env = exp(-t * 24.0)
            val freq = 148.0 - 65.0 * (t / duration)
            phase += 2.0 * PI * freq / sampleRate
            val tone = 0.85 * sin(phase) + 0.15 * sin(phase * 2.0)
            samples[i] = (tone * env * 24000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return wrapWav(samples)
    }

    private fun synthesizeIceMelt(): ByteArray {
        val duration = 0.24
        val samples = ShortArray((sampleRate * duration).toInt())
        val freqs = doubleArrayOf(1318.5, 1760.0, 2093.0)
        for (i in samples.indices) {
            val t = i.toDouble() / sampleRate
            var mix = 0.0
            for (k in freqs.indices) {
                val start = k * 0.032
                if (t >= start) {
                    val lt = t - start
                    mix += sin(2.0 * PI * freqs[k] * lt) * exp(-lt * 19.0) * 0.34
                }
            }
            samples[i] = (mix * 20000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return wrapWav(samples)
    }

    private fun synthesizeWarpChime(): ByteArray {
        val duration = 0.28
        val samples = ShortArray((sampleRate * duration).toInt())
        var phase = 0.0
        for (i in samples.indices) {
            val t = i.toDouble() / sampleRate
            val env = sin(PI * (t / duration)) * exp(-t * 3.0)
            val freq = 392.0 + 520.0 * (t / duration)
            phase += 2.0 * PI * freq / sampleRate
            val tone = 0.7 * sin(phase) + 0.3 * sin(phase * 1.5)
            samples[i] = (tone * env * 18000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return wrapWav(samples)
    }

    private fun synthesizeMirrorPing(): ByteArray {
        val duration = 0.14
        val samples = ShortArray((sampleRate * duration).toInt())
        for (i in samples.indices) {
            val t = i.toDouble() / sampleRate
            val env = (1.0 - exp(-t * 240.0)) * exp(-t * 24.0)
            val tone = 0.65 * sin(2.0 * PI * 1046.50 * t) +
                0.28 * sin(2.0 * PI * 1567.98 * t) * exp(-t * 18.0) +
                0.12 * sin(2.0 * PI * 2093.00 * t) * exp(-t * 30.0)
            samples[i] = (tone * env * 20000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return wrapWav(samples)
    }

    private fun synthesizeUnlockChime(): ByteArray {
        val duration = 0.20
        val samples = ShortArray((sampleRate * duration).toInt())
        val notes = doubleArrayOf(587.33, 880.00) // D5 -> A5 bright latch release
        for (i in samples.indices) {
            val t = i.toDouble() / sampleRate
            var mix = 0.0
            for (k in notes.indices) {
                val start = k * 0.055
                if (t >= start) {
                    val lt = t - start
                    val env = (1.0 - exp(-lt * 200.0)) * exp(-lt * 16.0)
                    mix += (0.72 * sin(2.0 * PI * notes[k] * lt) +
                        0.22 * sin(2.0 * PI * notes[k] * 2.0 * lt) * exp(-lt * 24.0)) * env * 0.52
                }
            }
            samples[i] = (mix * 21000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return wrapWav(samples)
    }

    private fun synthesizeSpinTick(): ByteArray {
        val duration = 0.09
        val samples = ShortArray((sampleRate * duration).toInt())
        var phase = 0.0
        for (i in samples.indices) {
            val t = i.toDouble() / sampleRate
            val env = (1.0 - exp(-t * 260.0)) * exp(-t * 38.0)
            val freq = 340.0 + 360.0 * (t / duration)
            phase += 2.0 * PI * freq / sampleRate
            val tone = 0.80 * sin(phase) + 0.20 * sin(phase * 2.0)
            samples[i] = (tone * env * 17000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return wrapWav(samples)
    }

    private fun synthesizeVictoryChord(): ByteArray {
        val duration = 0.68
        val samples = ShortArray((sampleRate * duration).toInt())
        // C major 9 warm arpeggio: C5, E5, G5, D6
        val notes = doubleArrayOf(523.25, 659.25, 783.99, 1174.66)
        for (i in samples.indices) {
            val t = i.toDouble() / sampleRate
            var mix = 0.0
            for (k in notes.indices) {
                val start = k * 0.07
                if (t >= start) {
                    val lt = t - start
                    val env = (1.0 - exp(-lt * 140.0)) * exp(-lt * 4.8)
                    mix += (0.7 * sin(2.0 * PI * notes[k] * lt) +
                        0.2 * sin(2.0 * PI * notes[k] * 2.0 * lt)) * env * 0.30
                }
            }
            samples[i] = (mix * 22000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return wrapWav(samples)
    }

    private fun synthesizeTap(): ByteArray {
        val duration = 0.032
        val samples = ShortArray((sampleRate * duration).toInt())
        for (i in samples.indices) {
            val t = i.toDouble() / sampleRate
            val env = exp(-t * 140.0)
            val tone = sin(2.0 * PI * 680.0 * t)
            samples[i] = (tone * env * 12000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return wrapWav(samples)
    }

    private fun wrapWav(pcm: ShortArray): ByteArray {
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
