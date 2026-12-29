package com.example.domain

import java.util.Locale

object ScoringEngine {

    const val COMBO_WINDOW_MS = 3_200L
    const val MAX_COMBO_MULTIPLIER = 8
    const val BASE_POINTS_PER_TILE = 100

    // Ascending major pentatonic ratios, strictly inside SoundPool's [0.5f, 2.0f] range
    private val PENTATONIC_RATIOS = floatArrayOf(
        1.000f, // C
        1.122f, // D
        1.260f, // E
        1.498f, // G
        1.682f, // A
        1.888f, // B
        2.000f  // C (octave)
    )

    data class ClearScoreResult(
        val nextCombo: Int,
        val pointsAdded: Int,
        val soundPitchRate: Float
    )

    fun evaluateClear(
        previousCombo: Int,
        lastClearTimestampMs: Long,
        nowMs: Long,
        tilesClearedInMove: Int
    ): ClearScoreResult {
        val withinWindow = lastClearTimestampMs > 0L && (nowMs - lastClearTimestampMs) <= COMBO_WINDOW_MS
        val nextCombo = if (withinWindow) previousCombo + 1 else 1
        val multiplier = nextCombo.coerceAtMost(MAX_COMBO_MULTIPLIER)
        val pointsAdded = BASE_POINTS_PER_TILE * tilesClearedInMove.coerceAtLeast(1) * multiplier
        val pitchIndex = (nextCombo - 1).coerceIn(0, PENTATONIC_RATIOS.lastIndex)
        return ClearScoreResult(
            nextCombo = nextCombo,
            pointsAdded = pointsAdded,
            soundPitchRate = PENTATONIC_RATIOS[pitchIndex]
        )
    }

    fun calculateStars(mode: GameMode, mistakes: Int): Int {
        if (mode == GameMode.ZEN) return 3
        return when {
            mistakes <= 0 -> 3
            mistakes == 1 -> 2
            else -> 1
        }
    }

    fun calculateCoinReward(mode: GameMode, boardSize: Int, stars: Int): Int {
        val base = 15 + boardSize * 2
        val starBonus = stars.coerceIn(1, 3) * 10
        val modeBonus = when (mode) {
            GameMode.DAILY -> 25
            GameMode.CLASSIC -> 0
            GameMode.ZEN -> 5
        }
        return base + starBonus + modeBonus
    }

    const val PAR_TIME_BONUS_COINS = 10

    /**
     * Awards full coins on first clear, and only +10 per newly earned star on Classic replays.
     */
    fun calculateClassicCompletionReward(boardSize: Int, previousStars: Int, earnedStars: Int): Int {
        if (previousStars <= 0) {
            return calculateCoinReward(GameMode.CLASSIC, boardSize, earnedStars)
        }
        val deltaStars = (earnedStars.coerceIn(1, 3) - previousStars.coerceIn(0, 3)).coerceAtLeast(0)
        return deltaStars * 10
    }

    fun calculateParBonusCoins(
        mode: GameMode,
        elapsedSeconds: Int,
        parTimeSeconds: Int,
        isReplay: Boolean,
        previousStars: Int
    ): Int {
        if (mode == GameMode.ZEN || parTimeSeconds <= 0) return 0
        if (elapsedSeconds > parTimeSeconds) return 0
        return if (!isReplay || previousStars == 0) PAR_TIME_BONUS_COINS else 0
    }

    fun formatDuration(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(0)
        val minutes = safe / 60
        val seconds = safe % 60
        return String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }

    fun buildDailyShareCard(
        dailyNumber: Int,
        mistakes: Int,
        elapsedSeconds: Int,
        streak: Int,
        score: Int = 0,
        beatPar: Boolean = false
    ): String {
        val stars = calculateStars(GameMode.DAILY, mistakes)
        val starRow = "★".repeat(stars) + "☆".repeat(3 - stars)
        val statusBar = when {
            mistakes == 0 -> "🟩🟩🟩🟩"
            mistakes == 1 -> "🟩🟩🟩🟨"
            else -> "🟩🟩🟨🟥"
        }
        val mistakeWord = if (mistakes == 1) "mistake" else "mistakes"
        val parTag = if (beatPar) " • ⚡PAR" else ""
        val scoreTag = if (score > 0) " • $score pts" else ""
        return buildString {
            appendLine("SlipPath Daily #$dailyNumber • $mistakes $mistakeWord • ${formatDuration(elapsedSeconds)}$parTag")
            appendLine("$statusBar  $starRow$scoreTag")
            append("🔥 Streak: $streak • #SlipPath")
        }
    }
}
