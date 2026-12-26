package com.example.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

object LevelGenerator {

    private val DAILY_EPOCH = LocalDate.of(2026, 1, 1)

    data class LevelSpec(
        val size: Int,
        val mask: BoardMask,
        val portalCount: Int,
        val twinPairs: Int,
        val maxIce: Int
    )

    fun dateToSeedInt(date: LocalDate): Int =
        date.year * 10000 + date.monthValue * 100 + date.dayOfMonth

    fun dailyDisplayNumber(date: LocalDate): Int =
        (ChronoUnit.DAYS.between(DAILY_EPOCH, date).toInt() + 1).coerceAtLeast(1)

    fun specForLevel(mode: GameMode, levelNumber: Int): LevelSpec {
        return when (mode) {
            GameMode.DAILY -> {
                val masks = listOf(
                    BoardMask.DIAMOND,
                    BoardMask.CROSS,
                    BoardMask.RING,
                    BoardMask.CORNERS_CUT
                )
                val mask = masks[abs(levelNumber) % masks.size]
                val size = if (abs(levelNumber) % 2 == 0) 7 else 8
                LevelSpec(size = size, mask = mask, portalCount = 1, twinPairs = 2, maxIce = 3)
            }
            GameMode.CLASSIC, GameMode.ZEN -> {
                when {
                    levelNumber <= 2 -> LevelSpec(4, BoardMask.SQUARE, 0, 0, 0)
                    levelNumber <= 4 -> LevelSpec(4, BoardMask.SQUARE, 0, 0, 0)
                    levelNumber <= 6 -> LevelSpec(5, BoardMask.SQUARE, 0, 0, 0)
                    levelNumber <= 10 -> {
                        val mask = listOf(
                            BoardMask.SQUARE,
                            BoardMask.CORNERS_CUT,
                            BoardMask.DIAMOND,
                            BoardMask.SQUARE
                        )[levelNumber % 4]
                        LevelSpec(5, mask, 0, 0, 0)
                    }
                    levelNumber <= 19 -> {
                        val mask = listOf(
                            BoardMask.SQUARE,
                            BoardMask.CORNERS_CUT,
                            BoardMask.DIAMOND,
                            BoardMask.CROSS
                        )[levelNumber % 4]
                        val size = if (levelNumber <= 14) 5 else 6
                        LevelSpec(size, mask, portalCount = 1, twinPairs = 0, maxIce = 0)
                    }
                    levelNumber <= 34 -> {
                        val mask = listOf(
                            BoardMask.SQUARE,
                            BoardMask.DIAMOND,
                            BoardMask.CROSS,
                            BoardMask.RING,
                            BoardMask.CORNERS_CUT
                        )[levelNumber % 5]
                        val size = if (levelNumber <= 26) 6 else 7
                        val twins = if (levelNumber <= 26) 1 else 2
                        LevelSpec(size, mask, portalCount = 1, twinPairs = twins, maxIce = 0)
                    }
                    else -> {
                        val mask = listOf(
                            BoardMask.SQUARE,
                            BoardMask.DIAMOND,
                            BoardMask.CROSS,
                            BoardMask.RING,
                            BoardMask.CORNERS_CUT
                        )[levelNumber % 5]
                        val size = if (levelNumber % 2 == 1) 7 else 8
                        val ice = (2 + (levelNumber - 35) / 15).coerceAtMost(4)
                        LevelSpec(size, mask, portalCount = 1, twinPairs = 2, maxIce = ice)
                    }
                }
            }
        }
    }

    fun buildMask(size: Int, mask: BoardMask): List<CellPos> {
        val cells = ArrayList<CellPos>(size * size)
        val center = (size - 1) / 2.0
        for (r in 0 until size) {
            for (c in 0 until size) {
                val include = when (mask) {
                    BoardMask.SQUARE -> true
                    BoardMask.CORNERS_CUT ->
                        !((r == 0 || r == size - 1) && (c == 0 || c == size - 1))
                    BoardMask.DIAMOND ->
                        (abs(r - center) + abs(c - center)) <= (center + 1.0)
                    BoardMask.CROSS -> {
                        val halfBand = if (size >= 7) 1.5 else 1.0
                        abs(r - center) <= halfBand || abs(c - center) <= halfBand
                    }
                    BoardMask.RING -> {
                        val hole = if (size <= 6) 1.0 else 1.2
                        !(abs(r - center) < hole && abs(c - center) < hole)
                    }
                }
                if (include) cells.add(CellPos(r, c))
            }
        }
        return cells
    }

    fun generate(mode: GameMode, levelNumber: Int, displayNumber: Int = levelNumber): LevelData {
        val spec = specForLevel(mode, levelNumber)
        val maskCells = buildMask(spec.size, spec.mask)
        val modeSalt = when (mode) {
            GameMode.CLASSIC -> 1009L
            GameMode.DAILY -> 7919L
            GameMode.ZEN -> 3571L
        }
        val baseSeed = levelNumber.toLong() * 2654435761L + modeSalt

        for (attempt in 0 until 120) {
            val rng = SeededRandom(baseSeed + attempt.toLong() * 1_000_003L)
            val candidate = tryBuildCandidate(
                mode = mode,
                levelNumber = levelNumber,
                displayNumber = displayNumber,
                spec = spec,
                maskCells = maskCells,
                rng = rng,
                requireNonTrivial = (attempt < 90)
            )
            if (candidate != null) return candidate
        }

        // Ultra-safe deterministic fallback (zero twists, guaranteed solvable 100%)
        val fallbackRng = SeededRandom(baseSeed + 999_999L)
        val fallbackSpec = spec.copy(portalCount = 0, twinPairs = 0, maxIce = 0)
        return checkNotNull(
            tryBuildCandidate(
                mode = mode,
                levelNumber = levelNumber,
                displayNumber = displayNumber,
                spec = fallbackSpec,
                maskCells = maskCells,
                rng = fallbackRng,
                requireNonTrivial = false
            )
        )
    }

    fun generateDaily(date: LocalDate = LocalDate.now()): LevelData {
        return generate(
            mode = GameMode.DAILY,
            levelNumber = dateToSeedInt(date),
            displayNumber = dailyDisplayNumber(date)
        )
    }

    /**
     * Re-orients directions of remaining tiles while guaranteeing forward solvability.
     * Returns null if a clean reshuffle couldn't be proven within the attempt budget.
     */
    fun reshuffleRemaining(
        size: Int,
        remainingTiles: List<Tile>,
        portals: List<PortalPair>,
        saltSeed: Long
    ): List<Tile>? {
        if (remainingTiles.size <= 1) return remainingTiles
        val portalMap = RayTracer.buildPortalMap(portals)
        val allPositions = remainingTiles.map { it.pos }

        for (attempt in 0 until 32) {
            val rng = SeededRandom(saltSeed + attempt * 7919L)
            val placed = LinkedHashMap<CellPos, Tile>(remainingTiles.size)
            val grouped = remainingTiles.groupBy { it.linkGroupId }
            val singles = grouped[null].orEmpty().toMutableList()
            val twinGroups = grouped.filterKeys { it != null }.values.toMutableList()

            rng.shuffle(singles)
            rng.shuffle(twinGroups)

            val units: MutableList<List<Tile>> = ArrayList()
            for (g in twinGroups) units.add(g)
            for (s in singles) units.add(listOf(s))
            rng.shuffle(units)

            val remainingUnits = units.toMutableList()
            var stuck = 0
            while (remainingUnits.isNotEmpty() && stuck < 20) {
                val unit = remainingUnits.removeAt(0)
                if (unit.size == 1) {
                    val t = unit[0]
                    val dirs = Direction.entries.toMutableList()
                    rng.shuffle(dirs)
                    val chosen = dirs.firstOrNull { d ->
                        RayTracer.traceRay(size, t.pos, d, placed, portalMap).isClear
                    }
                    if (chosen != null) {
                        placed[t.pos] = t.copy(direction = chosen)
                        stuck = 0
                    } else {
                        remainingUnits.add(unit)
                        stuck++
                    }
                } else {
                    val t1 = unit[0]
                    val t2 = unit[1]
                    val dirs1 = Direction.entries.toMutableList()
                    rng.shuffle(dirs1)
                    var pairOk = false
                    val temp1 = HashMap(placed).apply { put(t2.pos, t2) }
                    val temp2 = HashMap(placed).apply { put(t1.pos, t1) }
                    for (d1 in dirs1) {
                        if (!RayTracer.traceRay(size, t1.pos, d1, temp1, portalMap).isClear) continue
                        val dirs2 = Direction.entries.toMutableList()
                        rng.shuffle(dirs2)
                        val d2 = dirs2.firstOrNull { dir2 ->
                            RayTracer.traceRay(size, t2.pos, dir2, temp2, portalMap).isClear
                        }
                        if (d2 != null) {
                            placed[t1.pos] = t1.copy(direction = d1)
                            placed[t2.pos] = t2.copy(direction = d2)
                            pairOk = true
                            break
                        }
                    }
                    if (pairOk) {
                        stuck = 0
                    } else {
                        remainingUnits.add(unit)
                        stuck++
                    }
                }
            }

            if (placed.size != allPositions.size) continue
            val candidateTiles = placed.values.toList()
            if (RayTracer.solveForward(size, candidateTiles, portals) != null) {
                return candidateTiles
            }
        }
        return null
    }

    private fun tryBuildCandidate(
        mode: GameMode,
        levelNumber: Int,
        displayNumber: Int,
        spec: LevelSpec,
        maskCells: List<CellPos>,
        rng: SeededRandom,
        requireNonTrivial: Boolean
    ): LevelData? {
        val portals = pickPortals(spec.size, maskCells, rng, spec.portalCount)
        val portalMap = RayTracer.buildPortalMap(portals)

        val shuffledCells = maskCells.toMutableList()
        rng.shuffle(shuffledCells)

        val targetCount = if (levelNumber <= 2 && mode != GameMode.DAILY) {
            (maskCells.size - 4).coerceAtLeast(8)
        } else {
            val fillRatio = 0.78 + rng.nextInt(15) * 0.01
            (maskCells.size * fillRatio).toInt().coerceAtLeast(8)
        }

        val placed = LinkedHashMap<CellPos, Tile>(targetCount)
        val placementOrder = ArrayList<Tile>(targetCount)
        var nextId = 1
        var twinsPlaced = 0
        var nextGroupId = 1
        var stuck = 0

        while (placed.size < targetCount && stuck < 40) {
            val available = shuffledCells.filter { !placed.containsKey(it) }.toMutableList()
            if (available.isEmpty()) break

            val wantTwin = twinsPlaced < spec.twinPairs &&
                placementOrder.size >= 2 &&
                available.size >= 2 &&
                rng.nextInt(3) == 0

            if (wantTwin) {
                rng.shuffle(available)
                val pair = findTwinPair(spec.size, available, placed, portalMap, rng)
                if (pair != null) {
                    val (c1, d1, c2, d2) = pair
                    val gid = nextGroupId++
                    val t1 = Tile(nextId++, c1.row, c1.col, d1, linkGroupId = gid)
                    val t2 = Tile(nextId++, c2.row, c2.col, d2, linkGroupId = gid)
                    placed[c1] = t1
                    placed[c2] = t2
                    placementOrder.add(t1)
                    placementOrder.add(t2)
                    twinsPlaced++
                    stuck = 0
                    continue
                }
            }

            val sampleLimit = minOf(16, available.size)
            val sample = available.subList(0, sampleLimit).toMutableList()
            rng.shuffle(sample)

            var chosenCell: CellPos? = null
            var chosenDir: Direction? = null

            for (cell in sample) {
                val dirs = Direction.entries.toMutableList()
                rng.shuffle(dirs)
                for (d in dirs) {
                    if (RayTracer.traceRay(spec.size, cell, d, placed, portalMap).isClear) {
                        chosenCell = cell
                        chosenDir = d
                        val nr = cell.row + d.dr
                        val nc = cell.col + d.dc
                        // Prefer inward-facing arrows slightly to create deeper blocking chains
                        if (nr in 0 until spec.size && nc in 0 until spec.size) break
                    }
                }
                if (chosenCell != null) break
            }

            if (chosenCell != null && chosenDir != null) {
                val tile = Tile(nextId++, chosenCell.row, chosenCell.col, chosenDir)
                placed[chosenCell] = tile
                placementOrder.add(tile)
                stuck = 0
            } else {
                stuck++
            }
        }

        if (placed.size < maxOf(6, (targetCount * 0.7).toInt())) return null
        if (twinsPlaced < spec.twinPairs) return null

        // Apply ice ONLY to tiles with at least one orthogonal neighbor placed strictly LATER
        // (guaranteed to clear first in forward play, preventing any deadlock).
        if (spec.maxIce > 0) {
            val rank = HashMap<Int, Int>(placementOrder.size)
            placementOrder.forEachIndexed { idx, tile -> rank[tile.id] = idx }

            val iceCandidates = ArrayList<Tile>()
            for (tile in placementOrder) {
                val hasLaterNeighbor = Direction.entries.any { d ->
                    val adj = placed[CellPos(tile.row + d.dr, tile.col + d.dc)] ?: return@any false
                    val adjRank = rank[adj.id] ?: -1
                    val myRank = rank[tile.id] ?: Int.MAX_VALUE
                    adjRank > myRank && (tile.linkGroupId == null || adj.linkGroupId != tile.linkGroupId)
                }
                if (hasLaterNeighbor) iceCandidates.add(tile)
            }
            rng.shuffle(iceCandidates)
            for (candidate in iceCandidates.take(spec.maxIce)) {
                placed[candidate.pos] = candidate.copy(iceLayers = 1)
            }
        }

        val tiles = placed.values.toList()
        val solution = RayTracer.solveForward(spec.size, tiles, portals) ?: return null
        val initMoves = RayTracer.countAvailableMoves(spec.size, tiles, portals)
        if (initMoves == 0) return null

        if (requireNonTrivial) {
            val totalGroups = tiles.size - twinsPlaced
            if (levelNumber >= 3 && mode != GameMode.DAILY && initMoves >= totalGroups) return null
            if (mode == GameMode.DAILY && initMoves >= (totalGroups * 0.65).toInt()) return null
        }

        return LevelData(
            mode = mode,
            levelNumber = levelNumber,
            size = spec.size,
            mask = spec.mask,
            activeMaskCells = maskCells,
            portals = portals,
            initialTiles = tiles,
            initialSolutionOrder = solution,
            displayNumber = displayNumber
        )
    }

    private data class TwinChoice(
        val c1: CellPos,
        val d1: Direction,
        val c2: CellPos,
        val d2: Direction
    )

    private fun findTwinPair(
        size: Int,
        available: List<CellPos>,
        placed: Map<CellPos, Tile>,
        portalMap: Map<PortalEndpoint, Pair<Int, PortalEndpoint>>,
        rng: SeededRandom
    ): TwinChoice? {
        val iLimit = minOf(10, available.size)
        val jLimit = minOf(14, available.size)
        for (i in 0 until iLimit) {
            val c1 = available[i]
            val dirs1 = Direction.entries.toMutableList()
            rng.shuffle(dirs1)
            val validD1 = dirs1.filter { RayTracer.traceRay(size, c1, it, placed, portalMap).isClear }
            if (validD1.isEmpty()) continue

            for (j in i + 1 until jLimit) {
                val c2 = available[j]
                val temp1 = HashMap(placed).apply { put(c2, Tile(-1, c2.row, c2.col, Direction.UP)) }
                val d1Ok = validD1.firstOrNull { RayTracer.traceRay(size, c1, it, temp1, portalMap).isClear }
                    ?: continue

                val dirs2 = Direction.entries.toMutableList()
                rng.shuffle(dirs2)
                val temp2 = HashMap(placed).apply { put(c1, Tile(-2, c1.row, c1.col, Direction.UP)) }
                val d2Ok = dirs2.firstOrNull { RayTracer.traceRay(size, c2, it, temp2, portalMap).isClear }
                if (d2Ok != null) {
                    return TwinChoice(c1, d1Ok, c2, d2Ok)
                }
            }
        }
        return null
    }

    private fun pickPortals(
        size: Int,
        maskCells: List<CellPos>,
        rng: SeededRandom,
        count: Int
    ): List<PortalPair> {
        if (count <= 0) return emptyList()
        val endpoints = ArrayList<PortalEndpoint>()
        for (cell in maskCells) {
            for (d in Direction.entries) {
                val nr = cell.row + d.dr
                val nc = cell.col + d.dc
                if (nr !in 0 until size || nc !in 0 until size) {
                    endpoints.add(PortalEndpoint(cell, d))
                }
            }
        }
        rng.shuffle(endpoints)

        val pairs = ArrayList<PortalPair>(count)
        val usedCells = HashSet<CellPos>()
        for (e1 in endpoints) {
            if (pairs.size >= count) break
            if (e1.cell in usedCells) continue
            for (e2 in endpoints) {
                if (e2 == e1 || e2.cell == e1.cell || e2.cell in usedCells) continue
                if (e1.side == e2.side) continue
                val sameRowOpposite =
                    (e1.side == Direction.LEFT || e1.side == Direction.RIGHT) &&
                        e2.side == e1.side.opposite() &&
                        e1.cell.row == e2.cell.row
                val sameColOpposite =
                    (e1.side == Direction.UP || e1.side == Direction.DOWN) &&
                        e2.side == e1.side.opposite() &&
                        e1.cell.col == e2.cell.col
                if (sameRowOpposite || sameColOpposite) continue

                pairs.add(PortalPair(pairs.size, e1, e2))
                usedCells.add(e1.cell)
                usedCells.add(e2.cell)
                break
            }
        }
        return pairs
    }
}
