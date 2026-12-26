package com.example.audio

import android.app.Application
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Manages seamless theme-matched looping ambient music with smooth cross-fades,
 * lifecycle auto-pause/resume, and ducking during full-screen ads.
 */
class MusicEngine(private val application: Application) : DefaultLifecycleObserver {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val trackFiles = ConcurrentHashMap<String, File>()

    private var activePlayer: MediaPlayer? = null
    private var fadingOutPlayer: MediaPlayer? = null
    private var fadeRunnable: Runnable? = null

    private var currentThemeId: String = "obsidian_pulse"
    private var musicEnabled: Boolean = true
    private var targetVolume: Float = 0.45f
    private var isAppInForeground: Boolean = true
    private var isPausedForAd: Boolean = false

    init {
        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
    }

    fun applySettings(themeId: String, enabled: Boolean, volume: Float) {
        val clampedVol = volume.coerceIn(0f, 1f)
        val themeChanged = themeId != currentThemeId
        val enableChanged = enabled != musicEnabled

        currentThemeId = themeId
        musicEnabled = enabled
        targetVolume = clampedVol

        mainHandler.post {
            when {
                !musicEnabled || !isAppInForeground || isPausedForAd -> pausePlaybackSoftly()
                themeChanged || activePlayer == null -> startOrCrossFadeTo(themeId)
                enableChanged -> resumeOrStart()
                else -> {
                    runCatching { activePlayer?.setVolume(targetVolume, targetVolume) }
                }
            }
        }
    }

    fun setPausedForAd(paused: Boolean) {
        isPausedForAd = paused
        mainHandler.post {
            if (paused) {
                pausePlaybackSoftly()
            } else if (musicEnabled && isAppInForeground) {
                resumeOrStart()
            }
        }
    }

    override fun onStart(owner: LifecycleOwner) {
        isAppInForeground = true
        if (musicEnabled && !isPausedForAd) {
            mainHandler.post { resumeOrStart() }
        }
    }

    override fun onStop(owner: LifecycleOwner) {
        isAppInForeground = false
        mainHandler.post { pausePlaybackSoftly() }
    }

    private fun resumeOrStart() {
        val player = activePlayer
        if (player != null) {
            runCatching {
                player.setVolume(0f, 0f)
                if (!player.isPlaying) player.start()
                animateVolume(fromPlayer = null, toPlayer = player, toVol = targetVolume)
            }.onFailure {
                startOrCrossFadeTo(currentThemeId)
            }
        } else {
            startOrCrossFadeTo(currentThemeId)
        }
    }

    private fun pausePlaybackSoftly() {
        cancelFade()
        runCatching {
            activePlayer?.let { p ->
                if (p.isPlaying) p.pause()
            }
        }
        runCatching {
            fadingOutPlayer?.release()
            fadingOutPlayer = null
        }
    }

    private fun startOrCrossFadeTo(themeId: String) {
        scope.launch {
            val file = ensureTrackFile(themeId) ?: return@launch
            mainHandler.post {
                if (themeId != currentThemeId || !musicEnabled || !isAppInForeground || isPausedForAd) {
                    return@post
                }
                val newPlayer = runCatching {
                    MediaPlayer().apply {
                        setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_GAME)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                .build()
                        )
                        setDataSource(file.absolutePath)
                        isLooping = true
                        prepare()
                        setVolume(0f, 0f)
                        start()
                    }
                }.getOrNull() ?: return@post

                val previous = activePlayer
                activePlayer = newPlayer
                animateVolume(fromPlayer = previous, toPlayer = newPlayer, toVol = targetVolume)
            }
        }
    }

    private fun ensureTrackFile(themeId: String): File? {
        trackFiles[themeId]?.let { existing ->
            if (existing.exists() && existing.length() > 44L) return existing
        }
        return runCatching {
            val dir = File(application.cacheDir, "slippath_music").apply { mkdirs() }
            val file = File(dir, "theme_${themeId}_v1.wav")
            if (!file.exists() || file.length() <= 44L) {
                file.writeBytes(ThemeMusicSynth.generateWav(themeId))
            }
            trackFiles[themeId] = file
            file
        }.getOrNull()
    }

    private fun animateVolume(fromPlayer: MediaPlayer?, toPlayer: MediaPlayer, toVol: Float) {
        cancelFade()
        if (fromPlayer != null && fromPlayer !== toPlayer) {
            fadingOutPlayer?.let { runCatching { it.release() } }
            fadingOutPlayer = fromPlayer
        }

        val steps = 16
        val intervalMs = 45L // ~720ms silky cross-fade
        var step = 0

        val runnable = object : Runnable {
            override fun run() {
                step++
                val progress = (step.toFloat() / steps).coerceIn(0f, 1f)
                val outVol = toVol * (1f - progress)
                val inVol = toVol * progress

                runCatching {
                    fadingOutPlayer?.setVolume(outVol, outVol)
                }
                runCatching {
                    toPlayer.setVolume(inVol, inVol)
                }

                if (step < steps) {
                    mainHandler.postDelayed(this, intervalMs)
                } else {
                    fadingOutPlayer?.let { p ->
                        runCatching {
                            if (p.isPlaying) p.stop()
                            p.release()
                        }
                    }
                    fadingOutPlayer = null
                    fadeRunnable = null
                }
            }
        }
        fadeRunnable = runnable
        mainHandler.post(runnable)
    }

    private fun cancelFade() {
        fadeRunnable?.let { mainHandler.removeCallbacks(it) }
        fadeRunnable = null
    }

    fun release() {
        ProcessLifecycleOwner.get().lifecycle.removeObserver(this)
        mainHandler.post {
            cancelFade()
            runCatching { activePlayer?.release() }
            runCatching { fadingOutPlayer?.release() }
            activePlayer = null
            fadingOutPlayer = null
        }
    }
}
