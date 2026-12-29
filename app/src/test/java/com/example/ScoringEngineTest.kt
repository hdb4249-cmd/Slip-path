package com.example

import com.example.domain.GameMode
import com.example.domain.ScoringEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScoringEngineTest {

    @Test
    fun comboScoring_escalatesWithinWindowAndResetsAfterExpiry() {
        val first = ScoringEngine.evaluateClear(
            previousCombo = 0,
            lastClearTimestampMs = 0L,
            nowMs = 1_000L,
            tilesClearedInMove = 1
        )
        assertEquals(1, first.nextCombo)
        assertEquals(100, first.pointsAdded)
        assertEquals(1.0f, first.soundPitchRate, 0.001f)

        val second = ScoringEngine.evaluateClear(
            previousCombo = first.nextCombo,
            lastClearTimestampMs = 1_000L,
            nowMs = 2_500L,
            tilesClearedInMove = 1
        )
        assertEquals(2, second.nextCombo)
        assertEquals(200, second.pointsAdded)
        assertTrue(second.soundPitchRate > first.soundPitchRate)

        val twinThird = ScoringEngine.evaluateClear(
            previousCombo = second.nextCombo,
            lastClearTimestampMs = 2_500L,
            nowMs = 4_000L,
            tilesClearedInMove = 2
        )
        assertEquals(3, twinThird.nextCombo)
        assertEquals(600, twinThird.pointsAdded)

        val expired = ScoringEngine.evaluateClear(
            previousCombo = twinThird.nextCombo,
            lastClearTimestampMs = 4_000L,
            nowMs = 4_000L + ScoringEngine.COMBO_WINDOW_MS + 1L,
            tilesClearedInMove = 1
        )
        assertEquals(1, expired.nextCombo)
        assertEquals(100, expired.pointsAdded)
    }

    @Test
    fun pitchRate_alwaysClampedInsideSoundPoolBounds() {
        var combo = 0
        var t = 0L
        repeat(20) {
            val res = ScoringEngine.evaluateClear(combo, t, t + 500L, 1)
            combo = res.nextCombo
            t += 500L
            assertTrue("Pitch ${res.soundPitchRate} must be in [0.5, 2.0]", res.soundPitchRate in 0.5f..2.0f)
        }
    }

    @Test
    fun starsRewardsAndShareCard_formatCorrectly() {
        assertEquals(3, ScoringEngine.calculateStars(GameMode.CLASSIC, 0))
        assertEquals(2, ScoringEngine.calculateStars(GameMode.CLASSIC, 1))
        assertEquals(1, ScoringEngine.calculateStars(GameMode.CLASSIC, 2))
        assertEquals(3, ScoringEngine.calculateStars(GameMode.ZEN, 5))

        assertEquals("00:42", ScoringEngine.formatDuration(42))
        assertEquals("02:05", ScoringEngine.formatDuration(125))

        val dailyCoins = ScoringEngine.calculateCoinReward(GameMode.DAILY, 7, 3)
        val classicCoins = ScoringEngine.calculateCoinReward(GameMode.CLASSIC, 7, 3)
        assertTrue(dailyCoins > classicCoins)

        val share = ScoringEngine.buildDailyShareCard(dailyNumber = 12, mistakes = 1, elapsedSeconds = 42, streak = 4)
        assertTrue(share.contains("SlipPath Daily #12"))
        assertTrue(share.contains("1 mistake"))
        assertTrue(share.contains("00:42"))
        assertTrue(share.contains("Streak: 4"))
    }

    @Test
    fun calculateClassicCompletionReward_awardsOnlyNewlyEarnedStarsOnReplay() {
        val full = ScoringEngine.calculateCoinReward(GameMode.CLASSIC, boardSize = 6, stars = 2)
        assertEquals(full, ScoringEngine.calculateClassicCompletionReward(boardSize = 6, previousStars = 0, earnedStars = 2))
        assertEquals(20, ScoringEngine.calculateClassicCompletionReward(boardSize = 6, previousStars = 1, earnedStars = 3))
        assertEquals(10, ScoringEngine.calculateClassicCompletionReward(boardSize = 6, previousStars = 2, earnedStars = 3))
        assertEquals(0, ScoringEngine.calculateClassicCompletionReward(boardSize = 6, previousStars = 3, earnedStars = 3))
        assertEquals(0, ScoringEngine.calculateClassicCompletionReward(boardSize = 6, previousStars = 2, earnedStars = 1))
    }

    @Test
    fun calculateParBonusCoins_awardsOnlyFirstClearOrDailyWithinPar() {
        assertEquals(
            ScoringEngine.PAR_TIME_BONUS_COINS,
            ScoringEngine.calculateParBonusCoins(GameMode.CLASSIC, elapsedSeconds = 40, parTimeSeconds = 45, isReplay = false, previousStars = 0)
        )
        assertEquals(
            0,
            ScoringEngine.calculateParBonusCoins(GameMode.CLASSIC, elapsedSeconds = 46, parTimeSeconds = 45, isReplay = false, previousStars = 0)
        )
        assertEquals(
            0,
            ScoringEngine.calculateParBonusCoins(GameMode.CLASSIC, elapsedSeconds = 30, parTimeSeconds = 45, isReplay = true, previousStars = 2)
        )
        assertEquals(
            0,
            ScoringEngine.calculateParBonusCoins(GameMode.ZEN, elapsedSeconds = 20, parTimeSeconds = 45, isReplay = false, previousStars = 0)
        )
        assertEquals(
            ScoringEngine.PAR_TIME_BONUS_COINS,
            ScoringEngine.calculateParBonusCoins(GameMode.DAILY, elapsedSeconds = 45, parTimeSeconds = 45, isReplay = false, previousStars = 0)
        )
    }

    @Test
    fun dailyShareCard_includesOptionalScoreAndParBadge() {
        val share = ScoringEngine.buildDailyShareCard(
            dailyNumber = 15,
            mistakes = 0,
            elapsedSeconds = 38,
            streak = 7,
            score = 4800,
            beatPar = true
        )
        assertTrue(share.contains("4800 pts"))
        assertTrue(share.contains("PAR"))
    }
}
