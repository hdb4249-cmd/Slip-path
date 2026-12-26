package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.GameMode
import com.example.domain.PlayerProgress
import com.example.domain.SavedLevelSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException
import java.time.LocalDate

private val Context.slipPathDataStore: DataStore<Preferences> by preferencesDataStore(name = "slippath_prefs")

class GamePreferencesRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val progressKey = stringPreferencesKey("player_progress_json")

    val progressFlow: Flow<PlayerProgress> = context.slipPathDataStore.data
        .catch { ex ->
            if (ex is IOException) emit(emptyPreferences())
            else throw ex
        }
        .map { prefs ->
            val raw = prefs[progressKey]
            if (raw.isNullOrBlank()) {
                PlayerProgress()
            } else {
                runCatching { json.decodeFromString<PlayerProgress>(raw) }
                    .getOrDefault(PlayerProgress())
            }
        }

    suspend fun update(transform: (PlayerProgress) -> PlayerProgress) {
        context.slipPathDataStore.edit { prefs ->
            val current = prefs[progressKey]?.let { raw ->
                runCatching { json.decodeFromString<PlayerProgress>(raw) }.getOrNull()
            } ?: PlayerProgress()
            val updated = transform(current)
            prefs[progressKey] = json.encodeToString(updated)
        }
    }

    suspend fun saveSession(session: SavedLevelSession) {
        update { progress ->
            when (session.mode) {
                GameMode.CLASSIC -> progress.copy(savedClassicSession = session)
                GameMode.DAILY -> progress.copy(savedDailySession = session)
                GameMode.ZEN -> progress
            }
        }
    }

    suspend fun recordDailyCompletion(
        today: LocalDate,
        elapsedSeconds: Int,
        shareCard: String,
        coinsEarned: Int
    ) {
        val todayIso = today.toString()
        val yesterdayIso = today.minusDays(1).toString()
        update { progress ->
            val alreadyDone = progress.lastDailyCompletedIso == todayIso
            val nextStreak = when {
                alreadyDone -> progress.dailyStreak.coerceAtLeast(1)
                progress.lastDailyCompletedIso == yesterdayIso -> progress.dailyStreak + 1
                else -> 1
            }
            val bestTime = progress.dailyBestTimeSeconds?.let { minOf(it, elapsedSeconds) } ?: elapsedSeconds
            progress.copy(
                coins = progress.coins + coinsEarned,
                dailyStreak = nextStreak,
                lastDailyCompletedIso = todayIso,
                dailyBestTimeSeconds = bestTime,
                dailyLastShareText = shareCard,
                savedDailySession = null
            )
        }
    }

    suspend fun unlockAndSelectTheme(themeId: String, cost: Int): Boolean {
        var success = false
        update { progress ->
            if (themeId in progress.unlockedThemeIds) {
                success = true
                progress.copy(selectedThemeId = themeId)
            } else if (progress.coins >= cost) {
                success = true
                progress.copy(
                    coins = progress.coins - cost,
                    unlockedThemeIds = progress.unlockedThemeIds + themeId,
                    selectedThemeId = themeId
                )
            } else {
                progress
            }
        }
        return success
    }
}
