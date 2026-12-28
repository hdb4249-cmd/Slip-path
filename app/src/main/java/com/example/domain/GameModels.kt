package com.example.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

@Serializable
enum class Direction(val dr: Int, val dc: Int) {
    UP(-1, 0),
    DOWN(1, 0),
    LEFT(0, -1),
    RIGHT(0, 1);

    fun opposite(): Direction = when (this) {
        UP -> DOWN
        DOWN -> UP
        LEFT -> RIGHT
        RIGHT -> LEFT
    }
}

@Serializable
enum class GameMode {
    CLASSIC,
    DAILY,
    ZEN
}

@Serializable
enum class BoardMask {
    SQUARE,
    CORNERS_CUT,
    DIAMOND,
    CROSS,
    RING
}

@Serializable
data class CellPos(val row: Int, val col: Int)

@Serializable
data class PortalEndpoint(
    val cell: CellPos,
    val side: Direction // Direction exiting the board into this portal
)

@Serializable
data class PortalPair(
    val pairId: Int,
    val a: PortalEndpoint,
    val b: PortalEndpoint
)

@Serializable
data class Tile(
    val id: Int,
    val row: Int,
    val col: Int,
    val direction: Direction,
    val linkGroupId: Int? = null,
    val iceLayers: Int = 0
) {
    val pos: CellPos get() = CellPos(row, col)
    val isFrozen: Boolean get() = iceLayers > 0
}

@Serializable
data class LevelData(
    val mode: GameMode,
    val levelNumber: Int, // For DAILY this is yyyyMMdd (e.g. 20261225)
    val size: Int,
    val mask: BoardMask,
    val activeMaskCells: List<CellPos>,
    val portals: List<PortalPair>,
    val initialTiles: List<Tile>,
    @Transient val initialSolutionOrder: List<Int> = emptyList(),
    val displayNumber: Int = levelNumber // For DAILY: day index since launch epoch
) {
    val maskSet: Set<CellPos> get() = activeMaskCells.toHashSet()
}

data class RaySegment(
    val fromRow: Float,
    val fromCol: Float,
    val toRow: Float,
    val toCol: Float,
    val exitsViaPortalId: Int? = null
)

data class RayTraceResult(
    val isClear: Boolean,
    val blockerPos: CellPos? = null,
    val isCycle: Boolean = false,
    val segments: List<RaySegment> = emptyList(),
    val usedPortalIds: List<Int> = emptyList()
)

@Serializable
data class SavedMoveSnapshot(
    val tiles: List<Tile>,
    val movesTaken: Int,
    val score: Int = 0
)

@Serializable
data class SavedLevelSession(
    val mode: GameMode,
    val levelNumber: Int,
    val displayNumber: Int,
    val size: Int,
    val mask: BoardMask,
    val activeMaskCells: List<CellPos>,
    val portals: List<PortalPair>,
    val initialTiles: List<Tile>,
    val currentTiles: List<Tile>,
    val heartsRemaining: Int,
    val shieldsRemaining: Int,
    val mistakes: Int,
    val elapsedSeconds: Int,
    val undosLeft: Int,
    val shufflesLeft: Int,
    val revivedThisLevel: Boolean,
    val movesTaken: Int,
    val score: Int = 0,
    val combo: Int = 0,
    val undoStack: List<SavedMoveSnapshot> = emptyList()
)

@Serializable
data class PlayerProgress(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val coins: Int = 60,
    val hints: Int = 3,
    val shields: Int = 1,
    val currentClassicLevel: Int = 1,
    val highestClassicLevel: Int = 1,
    val zenLevel: Int = 1,
    val levelStars: Map<Int, Int> = emptyMap(),
    val dailyStreak: Int = 0,
    val lastDailyCompletedIso: String? = null,
    val dailyBestTimeSeconds: Int? = null,
    val dailyLastShareText: String? = null,
    val unlockedThemeIds: Set<String> = setOf("obsidian_pulse"),
    val selectedThemeId: String = "obsidian_pulse",
    val soundEnabled: Boolean = true,
    val musicEnabled: Boolean = true,
    val musicVolume: Float = 0.45f,
    val hapticsEnabled: Boolean = true,
    val colorBlindCuesEnabled: Boolean = true,
    val consecutiveFailures: Map<String, Int> = emptyMap(),
    val savedClassicSession: SavedLevelSession? = null,
    val savedDailySession: SavedLevelSession? = null
) {
    val totalStars: Int get() = levelStars.values.sum()

    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}
