package com.example

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.GamePreferencesRepository
import com.example.domain.BoardMask
import com.example.domain.CellPos
import com.example.domain.Direction
import com.example.domain.GameMode
import com.example.domain.SavedLevelSession
import com.example.domain.SavedMoveSnapshot
import com.example.domain.Tile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GamePreferencesRepositoryTest {

    private fun newTestRepo(): Pair<GamePreferencesRepository, androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences>> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val file = File(context.cacheDir, "test_prefs_${UUID.randomUUID()}.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(scope = scope) { file }
        return GamePreferencesRepository(context, dataStore) to dataStore
    }

    @Test
    fun corruptJsonIsBackedUpBeforeRecovering() = runBlocking {
        val (repo, dataStore) = newTestRepo()
        val brokenJson = "{corrupt_payload: [1, 2,"
        dataStore.edit { prefs ->
            prefs[repo.progressKey] = brokenJson
        }

        // Updating should back up the raw corrupt JSON before recovering cleanly.
        repo.update { it.copy(coins = 123) }

        val prefs = dataStore.data.first()
        assertEquals(brokenJson, prefs[repo.corruptBackupKey])
        val recovered = repo.progressFlow.first()
        assertEquals(123, recovered.coins)
    }

    @Test
    fun splitSessionPersistsScoreComboAndClearsCleanly() = runBlocking {
        val (repo, dataStore) = newTestRepo()
        val session = SavedLevelSession(
            mode = GameMode.CLASSIC,
            levelNumber = 7,
            displayNumber = 7,
            size = 4,
            mask = BoardMask.SQUARE,
            activeMaskCells = listOf(CellPos(0, 0)),
            portals = emptyList(),
            initialTiles = listOf(Tile(1, 0, 0, Direction.UP)),
            currentTiles = listOf(Tile(1, 0, 0, Direction.UP)),
            heartsRemaining = 0,
            shieldsRemaining = 0,
            mistakes = 3,
            elapsedSeconds = 42,
            undosLeft = 1,
            shufflesLeft = 1,
            revivedThisLevel = false,
            movesTaken = 5,
            score = 650,
            combo = 3
        )

        repo.saveSession(session)

        val prefsAfterSave = dataStore.data.first()
        assertNotNull(prefsAfterSave[repo.classicSessionKey])
        assertNull("Session should not be duplicated inside main progress key", prefsAfterSave[repo.progressKey])

        val loaded = repo.progressFlow.first().savedClassicSession
        assertNotNull(loaded)
        assertEquals(0, loaded!!.heartsRemaining)
        assertEquals(650, loaded.score)
        assertEquals(3, loaded.combo)

        repo.clearSession(GameMode.CLASSIC)
        assertNull(repo.progressFlow.first().savedClassicSession)
    }

    @Test
    fun savedMoveSnapshotPersistsPreMoveScore() = runBlocking {
        val (repo, _) = newTestRepo()
        val snapshot = SavedMoveSnapshot(
            tiles = listOf(Tile(1, 0, 0, Direction.RIGHT)),
            movesTaken = 2,
            score = 450
        )
        val session = SavedLevelSession(
            mode = GameMode.CLASSIC,
            levelNumber = 3,
            displayNumber = 3,
            size = 4,
            mask = BoardMask.SQUARE,
            activeMaskCells = listOf(CellPos(0, 0)),
            portals = emptyList(),
            initialTiles = listOf(Tile(1, 0, 0, Direction.RIGHT)),
            currentTiles = emptyList(),
            heartsRemaining = 3,
            shieldsRemaining = 0,
            mistakes = 0,
            elapsedSeconds = 12,
            undosLeft = 2,
            shufflesLeft = 1,
            revivedThisLevel = false,
            movesTaken = 3,
            score = 950,
            combo = 5,
            undoStack = listOf(snapshot)
        )

        repo.saveSession(session)
        val loaded = repo.progressFlow.first().savedClassicSession
        assertNotNull(loaded)
        assertEquals(1, loaded!!.undoStack.size)
        assertEquals(450, loaded.undoStack.first().score)
    }

    @Test
    fun recordDailyCompletionReportsNewBestAccurately() = runBlocking {
        val (repo, _) = newTestRepo()
        val day = LocalDate.of(2026, 12, 26)

        val first = repo.recordDailyCompletion(day, elapsedSeconds = 50, shareCard = "c1", coinsEarned = 40)
        assertTrue(first)

        val slower = repo.recordDailyCompletion(day.plusDays(1), elapsedSeconds = 60, shareCard = "c2", coinsEarned = 40)
        assertFalse(slower)

        val equal = repo.recordDailyCompletion(day.plusDays(2), elapsedSeconds = 50, shareCard = "c3", coinsEarned = 40)
        assertFalse(equal)

        val faster = repo.recordDailyCompletion(day.plusDays(3), elapsedSeconds = 38, shareCard = "c4", coinsEarned = 40)
        assertTrue(faster)
    }

    @Test
    fun recordDailyCompletion_tracksBestTimeByBoardSizeAndScoreAtomically() = runBlocking {
        val (repo, _) = newTestRepo()
        val day = LocalDate.of(2026, 12, 29)

        val first7 = repo.recordDailyCompletion(
            today = day, elapsedSeconds = 40, shareCard = "c7", coinsEarned = 50,
            scoreKey = "DAILY_20261229", score = 1800, boardSize = 7
        )
        assertTrue(first7)

        // Slower 8x8 day should still be a new personal best for 8x8!
        val first8 = repo.recordDailyCompletion(
            today = day.plusDays(1), elapsedSeconds = 62, shareCard = "c8", coinsEarned = 50,
            scoreKey = "DAILY_20261230", score = 2200, boardSize = 8
        )
        assertTrue(first8)

        val loaded = repo.progressFlow.first()
        assertEquals(40, loaded.dailyBestTimesBySize[7])
        assertEquals(62, loaded.dailyBestTimesBySize[8])
        assertEquals(1800, loaded.bestScores["DAILY_20261229"])
        assertEquals(2200, loaded.bestScores["DAILY_20261230"])
    }

    @Test
    fun tryConsumeHintAndShield_doNotGoBelowZero() = runBlocking {
        val (repo, _) = newTestRepo()
        repo.update { it.copy(hints = 1, shields = 1) }

        assertTrue(repo.tryConsumeHint())
        assertFalse(repo.tryConsumeHint())
        assertTrue(repo.tryConsumeShield())
        assertFalse(repo.tryConsumeShield())

        val loaded = repo.progressFlow.first()
        assertEquals(0, loaded.hints)
        assertEquals(0, loaded.shields)
    }

    @Test
    fun recordDailyCompletion_preservesLegacyEmbeddedClassicSession() = runBlocking {
        val (repo, dataStore) = newTestRepo()
        val legacyClassic = SavedLevelSession(
            mode = GameMode.CLASSIC,
            levelNumber = 5,
            displayNumber = 5,
            size = 4,
            mask = BoardMask.SQUARE,
            activeMaskCells = listOf(CellPos(0, 0)),
            portals = emptyList(),
            initialTiles = listOf(Tile(1, 0, 0, Direction.UP)),
            currentTiles = listOf(Tile(1, 0, 0, Direction.UP)),
            heartsRemaining = 2,
            shieldsRemaining = 0,
            mistakes = 1,
            elapsedSeconds = 25,
            undosLeft = 2,
            shufflesLeft = 1,
            revivedThisLevel = false,
            movesTaken = 3
        )
        val legacyProgress = com.example.domain.PlayerProgress(
            schemaVersion = 1,
            savedClassicSession = legacyClassic
        )
        val json = kotlinx.serialization.json.Json { encodeDefaults = true }
        dataStore.edit { prefs ->
            prefs[repo.progressKey] = json.encodeToString(
                com.example.domain.PlayerProgress.serializer(),
                legacyProgress
            )
        }

        repo.recordDailyCompletion(
            today = LocalDate.of(2026, 12, 30),
            elapsedSeconds = 48,
            shareCard = "daily",
            coinsEarned = 50,
            boardSize = 7
        )

        val prefs = dataStore.data.first()
        assertNotNull("Legacy classic session should be migrated to split key", prefs[repo.classicSessionKey])
        val loaded = repo.progressFlow.first()
        val session = loaded.savedClassicSession
        assertNotNull(session)
        assertEquals(5, session!!.levelNumber)
        assertEquals(25, session.elapsedSeconds)
    }
}
