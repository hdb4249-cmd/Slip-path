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

class GamePreferencesRepository(
    context: Context,
    private val dataStore: DataStore<Preferences> = context.slipPathDataStore
) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    internal val progressKey = stringPreferencesKey("player_progress_json")
    internal val classicSessionKey = stringPreferencesKey("saved_classic_session_json")
    internal val dailySessionKey = stringPreferencesKey("saved_daily_session_json")
    internal val corruptBackupKey = stringPreferencesKey("corrupt_backup_json")

    val progressFlow: Flow<PlayerProgress> = dataStore.data
        .catch { ex ->
            if (ex is IOException) emit(emptyPreferences())
            else throw ex
        }
        .map { prefs ->
            decodeCombinedProgress(prefs)
        }

    private fun decodeCombinedProgress(prefs: Preferences): PlayerProgress {
        val raw = prefs[progressKey]
        val base = if (raw.isNullOrBlank()) {
            PlayerProgress()
        } else {
            runCatching { migrateProgress(json.decodeFromString<PlayerProgress>(raw)) }
                .getOrDefault(PlayerProgress())
        }

        val splitClassic = prefs[classicSessionKey]?.let { rawSession ->
            runCatching { json.decodeFromString<SavedLevelSession>(rawSession) }.getOrNull()
        }
        val splitDaily = prefs[dailySessionKey]?.let { rawSession ->
            runCatching { json.decodeFromString<SavedLevelSession>(rawSession) }.getOrNull()
        }

        return base.copy(
            savedClassicSession = splitClassic ?: base.savedClassicSession,
            savedDailySession = splitDaily ?: base.savedDailySession
        )
    }

    private fun migrateProgress(progress: PlayerProgress): PlayerProgress {
        return if (progress.schemaVersion < PlayerProgress.CURRENT_SCHEMA_VERSION) {
            progress.copy(schemaVersion = PlayerProgress.CURRENT_SCHEMA_VERSION)
        } else {
            progress
        }
    }

    private fun sessionKeyFor(mode: GameMode): Preferences.Key<String>? = when (mode) {
        GameMode.CLASSIC -> classicSessionKey
        GameMode.DAILY -> dailySessionKey
        GameMode.ZEN -> null
    }

    suspend fun update(transform: (PlayerProgress) -> PlayerProgress) {
        dataStore.edit { prefs ->
            val raw = prefs[progressKey]
            val parsed = if (raw.isNullOrBlank()) {
                PlayerProgress()
            } else {
                val decoded = runCatching { json.decodeFromString<PlayerProgress>(raw) }
                if (decoded.isFailure) {
                    // Preserve unparseable raw JSON before recovering so player data is never silently lost.
                    prefs[corruptBackupKey] = raw
                    PlayerProgress()
                } else {
                    migrateProgress(decoded.getOrThrow())
                }
            }

            // One-time migration of any legacy embedded sessions into split keys.
            if (parsed.savedClassicSession != null && prefs[classicSessionKey] == null) {
                prefs[classicSessionKey] = json.encodeToString(parsed.savedClassicSession)
            }
            if (parsed.savedDailySession != null && prefs[dailySessionKey] == null) {
                prefs[dailySessionKey] = json.encodeToString(parsed.savedDailySession)
            }

            val updated = transform(
                parsed.copy(
                    savedClassicSession = null,
                    savedDailySession = null
                )
            )
            // Keep split session keys authoritative; avoid writing large undo stacks into progressKey.
            val sanitized = updated.copy(
                schemaVersion = PlayerProgress.CURRENT_SCHEMA_VERSION,
                savedClassicSession = null,
                savedDailySession = null
            )
            prefs[progressKey] = json.encodeToString(sanitized)
        }
    }

    suspend fun saveSession(session: SavedLevelSession) {
        val key = sessionKeyFor(session.mode) ?: return
        dataStore.edit { prefs ->
            prefs[key] = json.encodeToString(session)
        }
    }

    suspend fun clearSession(mode: GameMode) {
        val key = sessionKeyFor(mode) ?: return
        dataStore.edit { prefs ->
            prefs.remove(key)
            // Also clear any legacy embedded session in progressKey if present.
            val raw = prefs[progressKey]
            if (!raw.isNullOrBlank()) {
                val decoded = runCatching { json.decodeFromString<PlayerProgress>(raw) }.getOrNull()
                if (decoded != null) {
                    val hasLegacy = when (mode) {
                        GameMode.CLASSIC -> decoded.savedClassicSession != null
                        GameMode.DAILY -> decoded.savedDailySession != null
                        GameMode.ZEN -> false
                    }
                    if (hasLegacy) {
                        val cleaned = when (mode) {
                            GameMode.CLASSIC -> decoded.copy(savedClassicSession = null)
                            GameMode.DAILY -> decoded.copy(savedDailySession = null)
                            GameMode.ZEN -> decoded
                        }
                        prefs[progressKey] = json.encodeToString(cleaned)
                    }
                }
            }
        }
    }

    suspend fun tryConsumeHint(): Boolean {
        var consumed = false
        update { progress ->
            consumed = false
            if (progress.hints > 0) {
                consumed = true
                progress.copy(hints = progress.hints - 1)
            } else {
                progress
            }
        }
        return consumed
    }

    suspend fun tryConsumeShield(): Boolean {
        var consumed = false
        update { progress ->
            consumed = false
            if (progress.shields > 0) {
                consumed = true
                progress.copy(shields = progress.shields - 1)
            } else {
                progress
            }
        }
        return consumed
    }

    suspend fun recordDailyCompletion(
        today: LocalDate,
        elapsedSeconds: Int,
        shareCard: String,
        coinsEarned: Int,
        scoreKey: String? = null,
        score: Int = 0,
        boardSize: Int? = null
    ): Boolean {
        val todayIso = today.toString()
        val yesterdayIso = today.minusDays(1).toString()
        var isNewBest = false
        dataStore.edit { prefs ->
            isNewBest = false
            val raw = prefs[progressKey]
            val parsed = if (raw.isNullOrBlank()) {
                PlayerProgress()
            } else {
                val decoded = runCatching { json.decodeFromString<PlayerProgress>(raw) }
                if (decoded.isFailure) {
                    prefs[corruptBackupKey] = raw
                    PlayerProgress()
                } else {
                    migrateProgress(decoded.getOrThrow())
                }
            }

            // Preserve any legacy embedded classic session inside its split key before clearing embedded fields.
            if (parsed.savedClassicSession != null && prefs[classicSessionKey] == null) {
                prefs[classicSessionKey] = json.encodeToString(parsed.savedClassicSession)
            }

            val alreadyDone = parsed.lastDailyCompletedIso == todayIso
            val nextStreak = when {
                alreadyDone -> parsed.dailyStreak.coerceAtLeast(1)
                parsed.lastDailyCompletedIso == yesterdayIso -> parsed.dailyStreak + 1
                else -> 1
            }

            val prevGlobalBest = parsed.dailyBestTimeSeconds
            val globalBest = prevGlobalBest?.let { minOf(it, elapsedSeconds) } ?: elapsedSeconds
            val nextBestBySize = if (boardSize != null) {
                val prevForSize = parsed.dailyBestTimesBySize[boardSize]
                isNewBest = prevForSize == null || elapsedSeconds < prevForSize
                val bestForSize = prevForSize?.let { minOf(it, elapsedSeconds) } ?: elapsedSeconds
                parsed.dailyBestTimesBySize + (boardSize to bestForSize)
            } else {
                isNewBest = prevGlobalBest == null || elapsedSeconds < prevGlobalBest
                parsed.dailyBestTimesBySize
            }

            val updatedScores = if (scoreKey != null && score > (parsed.bestScores[scoreKey] ?: 0)) {
                parsed.bestScores + (scoreKey to score)
            } else {
                parsed.bestScores
            }

            val updated = parsed.copy(
                schemaVersion = PlayerProgress.CURRENT_SCHEMA_VERSION,
                coins = parsed.coins + coinsEarned,
                dailyStreak = nextStreak,
                lastDailyCompletedIso = todayIso,
                dailyBestTimeSeconds = globalBest,
                dailyBestTimesBySize = nextBestBySize,
                bestScores = updatedScores,
                dailyLastShareText = shareCard,
                savedClassicSession = null,
                savedDailySession = null
            )
            prefs[progressKey] = json.encodeToString(updated)
            prefs.remove(dailySessionKey)
        }
        return isNewBest
    }

    suspend fun unlockAndSelectTheme(themeId: String, cost: Int): Boolean {
        var success = false
        update { progress ->
            success = false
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
