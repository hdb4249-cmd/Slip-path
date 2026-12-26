package com.example

import android.app.Application
import com.example.ads.AdManager
import com.example.audio.MusicEngine
import com.example.audio.SoundEngine
import com.example.data.local.GamePreferencesRepository

class SlipPathApplication : Application() {

    lateinit var repository: GamePreferencesRepository
        private set

    lateinit var soundEngine: SoundEngine
        private set

    lateinit var musicEngine: MusicEngine
        private set

    lateinit var adManager: AdManager
        private set

    override fun onCreate() {
        super.onCreate()
        repository = GamePreferencesRepository(applicationContext)
        soundEngine = SoundEngine(applicationContext)
        musicEngine = MusicEngine(this)
        adManager = AdManager(this).apply {
            onFullScreenAdVisibilityChanged = { visible ->
                musicEngine.setPausedForAd(visible)
            }
        }
    }

    override fun onTerminate() {
        soundEngine.release()
        musicEngine.release()
        super.onTerminate()
    }
}
