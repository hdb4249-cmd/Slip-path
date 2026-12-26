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
import com.example.domain.Tile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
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
}
