package com.example.audio

import android.app.Application
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Manages seamless theme-matched looping ambient music with:
 * - Cooperative Audio Focus (auto-pauses when Spotify, podcasts, or other media play)
 * - Non-blocking async MediaPlayer preparation (jank-free on API 24–28)
 * - Live target-volume tracking during cross-fades (slider drag never fights fades)
 * - Thread-safe state management and automatic lifecycle / ad pause-resume
 */
class MusicEngine(private val application: Application) : DefaultLifecycleObserver {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val trackFiles = ConcurrentHashMap<String, File>()
    private val audioManager: AudioManager? =
        application.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private var activePlayer: MediaPlayer? = null
    private var preparingPlayer: MediaPlayer? = null
    private var fadingOutPlayer: MediaPlayer? = null
    private var fadeRunnable: Runnable? = null

    @Volatile private var currentThemeId: String = "obsidian_pulse"
    @Volatile private var musicEnabled: Boolean = true
    @Volatile private var targetVolume: Float = 0.45f
    @Volatile private var isAppInForeground: Boolean = true
    @Volatile private var isPausedForAd: Boolean = false
    @Volatile private var wasPlayingBeforeAd: Boolean = false
    @Volatile private var hasAudioFocus: Boolean = false
    @Volatile private var pausedByAudioFocusLoss: Boolean = false

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { change ->
        mainHandler.post {
            when (change) {
                AudioManager.AUDIOFOCUS_GAIN -> {
                    hasAudioFocus = true
                    if (pausedByAudioFocusLoss) {
                        pausedByAudioFocusLoss = false
                        if (musicEnabled && isAppInForeground && !isPausedForAd) {
                            resumeOrStart()
                        }
                    }
                }
                AudioManager.AUDIOFOCUS_LOSS -> {
                    hasAudioFocus = false
                    pausedByAudioFocusLoss = true
                    pausePlaybackSoftly(abandonFocus = false)
                }
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                    hasAudioFocus = false
                    pausedByAudioFocusLoss = true
                    pausePlaybackSoftly(abandonFocus = false)
                }
            }
        }
    }

    private var focusRequest: AudioFocusRequest? = null

    init {
        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
    }

    fun applySettings(themeId: String, enabled: Boolean, volume: Float) {
        val clampedVol = volume.coerceIn(0f, 1f)
        mainHandler.post {
            val themeChanged = themeId != currentThemeId
            val enableChanged = enabled != musicEnabled

            currentThemeId = themeId
            musicEnabled = enabled
            targetVolume = clampedVol

            // An explicit user toggle ON clears any prior focus-loss lockout before evaluating playback.
            if (enableChanged && musicEnabled) {
                pausedByAudioFocusLoss = false
            }

            when {
                !musicEnabled || !isAppInForeground || isPausedForAd -> {
                    pausedByAudioFocusLoss = false
                    pausePlaybackSoftly(abandonFocus = true)
                }
                pausedByAudioFocusLoss -> Unit
                themeChanged || (activePlayer == null && preparingPlayer == null) -> {
                    val respectExternal = !enableChanged && !themeChanged
                    if (ensureAudioFocus(respectExternalMusic = respectExternal)) {
                        startOrCrossFadeTo(themeId)
                    }
                }
                enableChanged -> {
                    if (ensureAudioFocus(respectExternalMusic = false)) {
                        resumeOrStart()
                    }
                }
                fadeRunnable == null -> {
                    runCatching { activePlayer?.setVolume(targetVolume, targetVolume) }
                }
            }
        }
    }

    fun setPausedForAd(paused: Boolean) {
        mainHandler.post {
            if (paused) {
                wasPlayingBeforeAd = musicEnabled &&
                    isAppInForeground &&
                    !pausedByAudioFocusLoss &&
                    (hasAudioFocus || runCatching { activePlayer?.isPlaying == true }.getOrDefault(false) || preparingPlayer != null)
                isPausedForAd = true
                pausePlaybackSoftly(abandonFocus = true)
            } else {
                val shouldRestore = wasPlayingBeforeAd
                wasPlayingBeforeAd = false
                isPausedForAd = false
                if (musicEnabled && isAppInForeground && !pausedByAudioFocusLoss) {
                    // Bypass transient isMusicActive check from the closing ad WebView if we held focus before the ad.
                    if (ensureAudioFocus(respectExternalMusic = !shouldRestore)) {
                        resumeOrStart()
                    }
                }
            }
        }
    }

    override fun onStart(owner: LifecycleOwner) {
        mainHandler.post {
            isAppInForeground = true
            pausedByAudioFocusLoss = false
            if (musicEnabled && !isPausedForAd) {
                if (ensureAudioFocus(respectExternalMusic = true)) {
                    resumeOrStart()
                }
            }
        }
    }

    override fun onStop(owner: LifecycleOwner) {
        mainHandler.post {
            isAppInForeground = false
            pausePlaybackSoftly(abandonFocus = true)
        }
    }

    private fun ensureAudioFocus(respectExternalMusic: Boolean): Boolean {
        val am = audioManager ?: return true
        if (hasAudioFocus) return true

        // Respect already-playing music/podcasts from another app on auto-start without interrupting them.
        if (respectExternalMusic && am.isMusicActive) {
            pausedByAudioFocusLoss = true
            return false
        }

        val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(buildAudioAttributes())
                .setAcceptsDelayedFocusGain(false)
                .setWillPauseWhenDucked(true)
                .setOnAudioFocusChangeListener(focusChangeListener, mainHandler)
                .build()
                .also { focusRequest = it }
            am.requestAudioFocus(req)
        } else {
            @Suppress("DEPRECATION")
            am.requestAudioFocus(
                focusChangeListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN
            )
        }
        hasAudioFocus = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        if (!hasAudioFocus) {
            pausedByAudioFocusLoss = true
        }
        return hasAudioFocus
    }

    private fun abandonAudioFocus() {
        val am = audioManager ?: return
        if (!hasAudioFocus) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { am.abandonAudioFocusRequest(it) }
        } else {
            @Suppress("DEPRECATION")
            am.abandonAudioFocus(focusChangeListener)
        }
        hasAudioFocus = false
    }

    private fun buildAudioAttributes(): AudioAttributes =
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

    private fun resumeOrStart() {
        val player = activePlayer
        if (player != null) {
            runCatching {
                player.setVolume(0f, 0f)
                if (!player.isPlaying) player.start()
                animateVolume(fromPlayer = null, toPlayer = player)
            }.onFailure {
                activePlayer = null
                runCatching { player.release() }
                startOrCrossFadeTo(currentThemeId)
            }
        } else {
            startOrCrossFadeTo(currentThemeId)
        }
    }

    private fun pausePlaybackSoftly(abandonFocus: Boolean) {
        cancelFade()
        preparingPlayer?.let { p ->
            runCatching { p.release() }
            preparingPlayer = null
        }
        runCatching {
            activePlayer?.let { p ->
                if (p.isPlaying) p.pause()
            }
        }
        runCatching {
            fadingOutPlayer?.release()
            fadingOutPlayer = null
        }
        if (abandonFocus) {
            abandonAudioFocus()
        }
    }

    private fun startOrCrossFadeTo(themeId: String) {
        scope.launch {
            val file = ensureTrackFile(themeId) ?: return@launch
            mainHandler.post {
                if (!shouldPlayTheme(themeId)) return@post

                // Release any superseded async preparation
                preparingPlayer?.let { p ->
                    runCatching { p.release() }
                    preparingPlayer = null
                }

                val player = MediaPlayer()
                preparingPlayer = player
                runCatching {
                    player.setAudioAttributes(buildAudioAttributes())
                    player.setDataSource(file.absolutePath)
                    player.isLooping = true
                    player.setOnPreparedListener { readyPlayer ->
                        if (preparingPlayer === readyPlayer) {
                            preparingPlayer = null
                        }
                        if (!shouldPlayTheme(themeId)) {
                            runCatching { readyPlayer.release() }
                            return@setOnPreparedListener
                        }
                        runCatching {
                            readyPlayer.setVolume(0f, 0f)
                            readyPlayer.start()
                            val previous = activePlayer
                            activePlayer = readyPlayer
                            animateVolume(fromPlayer = previous, toPlayer = readyPlayer)
                        }.onFailure {
                            runCatching { readyPlayer.release() }
                            if (activePlayer === readyPlayer) activePlayer = null
                        }
                    }
                    player.setOnErrorListener { failedPlayer, _, _ ->
                        if (preparingPlayer === failedPlayer) preparingPlayer = null
                        if (activePlayer === failedPlayer) activePlayer = null
                        runCatching { failedPlayer.release() }
                        true
                    }
                    player.prepareAsync()
                }.onFailure {
                    if (preparingPlayer === player) preparingPlayer = null
                    runCatching { player.release() }
                }
            }
        }
    }

    private fun shouldPlayTheme(themeId: String): Boolean =
        themeId == currentThemeId &&
            musicEnabled &&
            isAppInForeground &&
            !isPausedForAd &&
            !pausedByAudioFocusLoss &&
            hasAudioFocus

    @Volatile private var cacheCleaned = false

    private fun ensureTrackFile(themeId: String): File? {
        trackFiles[themeId]?.let { existing ->
            if (existing.exists() && existing.length() > 44L) return existing
        }
        return runCatching {
            val dir = File(application.cacheDir, "slippath_music").apply { mkdirs() }
            if (!cacheCleaned) {
                cacheCleaned = true
                // Purge orphaned v1/v2 music loops after upgrading to zero-overshoot v3 synthesis.
                dir.listFiles()?.forEach { old ->
                    if (old.isFile && !old.name.endsWith("_v3.wav")) {
                        runCatching { old.delete() }
                    }
                }
            }
            val file = File(dir, "theme_${themeId}_v3.wav")
            if (!file.exists() || file.length() <= 44L) {
                file.writeBytes(ThemeMusicSynth.generateWav(themeId))
            }
            trackFiles[themeId] = file
            file
        }.getOrNull()
    }

    private fun animateVolume(fromPlayer: MediaPlayer?, toPlayer: MediaPlayer) {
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
                val liveTarget = targetVolume
                val progress = (step.toFloat() / steps).coerceIn(0f, 1f)
                val outVol = liveTarget * (1f - progress)
                val inVol = liveTarget * progress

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
        scope.cancel()
        mainHandler.post {
            cancelFade()
            abandonAudioFocus()
            runCatching { preparingPlayer?.release() }
            runCatching { activePlayer?.release() }
            runCatching { fadingOutPlayer?.release() }
            preparingPlayer = null
            activePlayer = null
            fadingOutPlayer = null
        }
    }
}
