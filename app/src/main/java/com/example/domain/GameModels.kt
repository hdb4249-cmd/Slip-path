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

    fun rotateCW(): Direction = when (this) {
        UP -> RIGHT
        RIGHT -> DOWN
        DOWN -> LEFT
        LEFT -> UP
    }

    fun rotateCCW(): Direction = when (this) {
        UP -> LEFT
        LEFT -> DOWN
        DOWN -> RIGHT
        RIGHT -> UP
    }

    fun rotateCCW(times: Int): Direction {
        var d = this
        repeat(((times % 4) + 4) % 4) { d = d.rotateCCW() }
        return d
    }

    fun cwIndex(): Int = when (this) {
        UP -> 0
        RIGHT -> 1
        DOWN -> 2
        LEFT -> 3
    }

    fun clockwiseStepsTo(target: Direction): Int =
        ((target.cwIndex() - cwIndex()) + 4) % 4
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
enum class DeflectorType {
    /** "/" mirror: UP↔RIGHT, DOWN↔LEFT */
    SLASH,
    /** "\" mirror: UP↔LEFT, DOWN↔RIGHT */
    BACKSLASH;

    fun reflect(dir: Direction): Direction = when (this) {
        SLASH -> when (dir) {
            Direction.UP -> Direction.RIGHT
            Direction.RIGHT -> Direction.UP
            Direction.DOWN -> Direction.LEFT
            Direction.LEFT -> Direction.DOWN
        }
        BACKSLASH -> when (dir) {
            Direction.UP -> Direction.LEFT
            Direction.LEFT -> Direction.UP
            Direction.DOWN -> Direction.RIGHT
            Direction.RIGHT -> Direction.DOWN
        }
    }
}

@Serializable
data class CellPos(val row: Int, val col: Int)

@Serializable
data class Deflector(
    val cell: CellPos,
    val type: DeflectorType
)

@Serializable
data class PortalEndpoint(
    val cell: CellPos,
    val side: Direction // Direction exiting the cell into this portal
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
    val iceLayers: Int = 0,
    val keyId: Int? = null,
    val lockId: Int? = null,
    val rotateOnNeighborClear: Boolean = false
) {
    val pos: CellPos get() = CellPos(row, col)
    val isFrozen: Boolean get() = iceLayers > 0
    val isLocked: Boolean get() = lockId != null
    val isImmobile: Boolean get() = isFrozen || isLocked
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
    val displayNumber: Int = levelNumber, // For DAILY: day index since launch epoch
    val deflectors: List<Deflector> = emptyList(),
    val wallCells: List<CellPos> = emptyList(),
    val parTimeSeconds: Int = 0,
    val complexityRating: Int = 1 // 1=Easy .. 5=Master
) {
    val maskSet: Set<CellPos> get() = activeMaskCells.toHashSet()
    val wallSet: Set<CellPos> get() = wallCells.toHashSet()
    val deflectorMap: Map<CellPos, DeflectorType> get() = deflectors.associate { it.cell to it.type }
}

data class RaySegment(
    val fromRow: Float,
    val fromCol: Float,
    val toRow: Float,
    val toCol: Float,
    val exitsViaPortalId: Int? = null,
    val bouncedAtDeflector: CellPos? = null
)

data class RayTraceResult(
    val isClear: Boolean,
    val blockerPos: CellPos? = null,
    val isCycle: Boolean = false,
    val hitWall: Boolean = false,
    val segments: List<RaySegment> = emptyList(),
    val usedPortalIds: List<Int> = emptyList(),
    val bouncedDeflectors: List<CellPos> = emptyList()
)

@Serializable
data class SavedMoveSnapshot(
    val tiles: List<Tile>,
    val movesTaken: Int,
    val score: Int = 0,
    val combo: Int = 0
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
    val undoStack: List<SavedMoveSnapshot> = emptyList(),
    val deflectors: List<Deflector> = emptyList(),
    val wallCells: List<CellPos> = emptyList(),
    val parTimeSeconds: Int = 0,
    val complexityRating: Int = 1,
    val remainingComboMs: Long = 0L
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
    val bestScores: Map<String, Int> = emptyMap(),
    val dailyStreak: Int = 0,
    val lastDailyCompletedIso: String? = null,
    val dailyBestTimeSeconds: Int? = null,
    val dailyBestTimesBySize: Map<Int, Int> = emptyMap(),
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
        const val CURRENT_SCHEMA_VERSION = 2
    }
}
