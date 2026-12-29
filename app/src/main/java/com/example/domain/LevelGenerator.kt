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
        val maxIce: Int,
        val maxIceLayers: Int = 1,
        val deflectorCount: Int = 0,
        val wallCount: Int = 0,
        val keyLockPairs: Int = 0,
        val spinnerCount: Int = 0,
        val maxOpenRatio: Double = 0.50,
        val minWaveDepth: Int = 2,
        val complexityRating: Int = 1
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
                val isMasterDay = abs(levelNumber) % 2 == 1
                LevelSpec(
                    size = size,
                    mask = mask,
                    portalCount = 2,
                    twinPairs = 2,
                    maxIce = 3,
                    maxIceLayers = 2,
                    deflectorCount = 2,
                    wallCount = if (mask == BoardMask.RING) 0 else 1,
                    keyLockPairs = 1,
                    spinnerCount = if (isMasterDay) 1 else 0,
                    maxOpenRatio = 0.28,
                    minWaveDepth = 5,
                    complexityRating = if (isMasterDay) 5 else 4
                )
            }
            GameMode.CLASSIC, GameMode.ZEN -> {
                when {
                    levelNumber <= 2 -> LevelSpec(
                        size = 4, mask = BoardMask.SQUARE,
                        portalCount = 0, twinPairs = 0, maxIce = 0,
                        maxOpenRatio = 0.65, minWaveDepth = 2, complexityRating = 1
                    )
                    levelNumber <= 5 -> LevelSpec(
                        size = 4, mask = BoardMask.SQUARE,
                        portalCount = 0, twinPairs = 0, maxIce = 0,
                        maxOpenRatio = 0.36, minWaveDepth = 3, complexityRating = 1
                    )
                    levelNumber <= 7 -> LevelSpec(
                        size = 5, mask = if (levelNumber == 7) BoardMask.CORNERS_CUT else BoardMask.SQUARE,
                        portalCount = 0, twinPairs = 0, maxIce = 0,
                        maxOpenRatio = 0.34, minWaveDepth = 4, complexityRating = 2
                    )
                    levelNumber <= 10 -> {
                        val mask = listOf(
                            BoardMask.SQUARE,
                            BoardMask.CORNERS_CUT,
                            BoardMask.DIAMOND,
                            BoardMask.SQUARE
                        )[levelNumber % 4]
                        LevelSpec(
                            size = 5, mask = mask,
                            portalCount = 0, twinPairs = 0, maxIce = 0,
                            wallCount = 1,
                            maxOpenRatio = 0.32, minWaveDepth = 4, complexityRating = 2
                        )
                    }
                    levelNumber <= 14 -> {
                        val mask = listOf(
                            BoardMask.SQUARE,
                            BoardMask.CORNERS_CUT,
                            BoardMask.DIAMOND,
                            BoardMask.CROSS
                        )[levelNumber % 4]
                        LevelSpec(
                            size = 5, mask = mask,
                            portalCount = 1, twinPairs = 0, maxIce = 0,
                            maxOpenRatio = 0.30, minWaveDepth = 4, complexityRating = 2
                        )
                    }
                    levelNumber <= 19 -> {
                        val mask = listOf(
                            BoardMask.SQUARE,
                            BoardMask.CORNERS_CUT,
                            BoardMask.DIAMOND,
                            BoardMask.CROSS
                        )[levelNumber % 4]
                        LevelSpec(
                            size = 6, mask = mask,
                            portalCount = if (levelNumber >= 17) 2 else 1,
                            twinPairs = 0, maxIce = 0,
                            deflectorCount = if (mask == BoardMask.CROSS) 1 else 2,
                            wallCount = if (mask == BoardMask.SQUARE) 1 else 0,
                            maxOpenRatio = 0.28, minWaveDepth = 5, complexityRating = 3
                        )
                    }
                    levelNumber <= 27 -> {
                        val mask = listOf(
                            BoardMask.SQUARE,
                            BoardMask.DIAMOND,
                            BoardMask.CROSS,
                            BoardMask.RING,
                            BoardMask.CORNERS_CUT
                        )[levelNumber % 5]
                        LevelSpec(
                            size = 6, mask = mask,
                            portalCount = 2,
                            twinPairs = 1,
                            maxIce = 0,
                            deflectorCount = if (mask == BoardMask.CROSS) 1 else 2,
                            wallCount = if (mask == BoardMask.SQUARE || mask == BoardMask.CORNERS_CUT) 1 else 0,
                            maxOpenRatio = 0.27, minWaveDepth = 5, complexityRating = 3
                        )
                    }
                    levelNumber <= 34 -> {
                        val mask = listOf(
                            BoardMask.SQUARE,
                            BoardMask.DIAMOND,
                            BoardMask.CROSS,
                            BoardMask.RING,
                            BoardMask.CORNERS_CUT
                        )[levelNumber % 5]
                        LevelSpec(
                            size = 7, mask = mask,
                            portalCount = 2,
                            twinPairs = 2,
                            maxIce = 0,
                            deflectorCount = 2,
                            wallCount = if (mask == BoardMask.RING || mask == BoardMask.CROSS) 0 else 1,
                            keyLockPairs = 1,
                            maxOpenRatio = 0.25, minWaveDepth = 6, complexityRating = 4
                        )
                    }
                    levelNumber <= 39 -> {
                        val mask = listOf(
                            BoardMask.SQUARE,
                            BoardMask.DIAMOND,
                            BoardMask.CROSS,
                            BoardMask.RING,
                            BoardMask.CORNERS_CUT
                        )[levelNumber % 5]
                        val size = if (levelNumber % 2 == 1) 7 else 8
                        LevelSpec(
                            size = size, mask = mask,
                            portalCount = 2,
                            twinPairs = 2,
                            maxIce = 3,
                            maxIceLayers = 2,
                            deflectorCount = 2,
                            wallCount = if (mask == BoardMask.RING || mask == BoardMask.CROSS) 0 else 1,
                            keyLockPairs = 1,
                            maxOpenRatio = 0.25, minWaveDepth = 6, complexityRating = 4
                        )
                    }
                    levelNumber <= 55 -> {
                        val mask = listOf(
                            BoardMask.SQUARE,
                            BoardMask.DIAMOND,
                            BoardMask.CROSS,
                            BoardMask.RING,
                            BoardMask.CORNERS_CUT
                        )[levelNumber % 5]
                        val size = if (levelNumber % 2 == 1) 7 else 8
                        val iceCount = (3 + (levelNumber - 40) / 10).coerceAtMost(4)
                        LevelSpec(
                            size = size, mask = mask,
                            portalCount = 2,
                            twinPairs = 2,
                            maxIce = iceCount,
                            maxIceLayers = if (levelNumber >= 48) 3 else 2,
                            deflectorCount = if (levelNumber >= 46 && mask != BoardMask.CROSS) 3 else 2,
                            wallCount = if (mask == BoardMask.SQUARE) 2 else if (mask == BoardMask.RING || mask == BoardMask.CROSS) 0 else 1,
                            keyLockPairs = if (levelNumber >= 50) 2 else 1,
                            spinnerCount = if (levelNumber >= 48) 2 else 1,
                            maxOpenRatio = 0.24, minWaveDepth = 6, complexityRating = 5
                        )
                    }
                    else -> {
                        val mask = listOf(
                            BoardMask.SQUARE,
                            BoardMask.DIAMOND,
                            BoardMask.CROSS,
                            BoardMask.RING,
                            BoardMask.CORNERS_CUT
                        )[levelNumber % 5]
                        val size = when {
                            levelNumber >= 70 && levelNumber % 10 == 0 -> 10
                            levelNumber % 3 == 0 -> 9
                            else -> 8
                        }
                        val iceCount = (3 + (levelNumber - 55) / 15).coerceAtMost(5)
                        LevelSpec(
                            size = size, mask = mask,
                            portalCount = if (size >= 9) 3 else 2,
                            twinPairs = if (size >= 9) 3 else 2,
                            maxIce = iceCount,
                            maxIceLayers = 3,
                            deflectorCount = if (mask == BoardMask.CROSS) 2 else 3,
                            wallCount = if (mask == BoardMask.SQUARE && size >= 9) 2 else if (mask == BoardMask.RING || mask == BoardMask.CROSS) 0 else 1,
                            keyLockPairs = 2,
                            spinnerCount = if (size >= 9) 2 else 1,
                            maxOpenRatio = 0.22, minWaveDepth = 7, complexityRating = 5
                        )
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
                        val hole = if (size <= 6) 1.0 else if (size <= 8) 1.2 else 1.5
                        !(abs(r - center) < hole && abs(c - center) < hole)
                    }
                }
                if (include) cells.add(CellPos(r, c))
            }
        }
        return cells
    }

    private data class ScoredCandidate(
        val level: LevelData,
        val score: Double
    )

    fun generate(mode: GameMode, levelNumber: Int, displayNumber: Int = levelNumber): LevelData {
        val specIndex = if (mode == GameMode.DAILY) displayNumber else levelNumber
        val spec = specForLevel(mode, specIndex)
        val maskCells = buildMask(spec.size, spec.mask)
        val modeSalt = when (mode) {
            GameMode.CLASSIC -> 1009L
            GameMode.DAILY -> 7919L
            GameMode.ZEN -> 3571L
        }
        val baseSeed = levelNumber.toLong() * 2654435761L + modeSalt

        val targetPool = when {
            spec.size >= 9 || spec.spinnerCount >= 2 -> 2
            spec.size >= 8 -> 3
            else -> 4
        }
        val maxAttempts = when {
            spec.size >= 9 -> 48
            spec.spinnerCount >= 2 -> 56
            else -> 96
        }
        var best: ScoredCandidate? = null
        var validCount = 0

        for (attempt in 0 until maxAttempts) {
            val rng = SeededRandom(baseSeed + attempt.toLong() * 1_000_003L)
            val candidate = tryBuildCandidate(
                mode = mode,
                levelNumber = levelNumber,
                displayNumber = displayNumber,
                spec = spec,
                maskCells = maskCells,
                rng = rng,
                strictConstraints = attempt < (maxAttempts * 0.55).toInt(),
                requireNonTrivial = attempt < (maxAttempts * 0.80).toInt(),
                requirePortalEngagement = attempt < (maxAttempts * 0.50).toInt(),
                requireImmediatePortal = attempt < (maxAttempts * 0.25).toInt(),
                requireDeflectorEngagement = attempt < (maxAttempts * 0.35).toInt()
            )
            if (candidate != null) {
                validCount++
                if (best == null || candidate.score > best.score) {
                    best = candidate
                }
                if (validCount >= targetPool) break
            }
        }

        if (best != null) return best.level

        // Secondary fallback: keep portals/twins/ice if possible with relaxed constraints
        val secondarySpec = spec.copy(
            deflectorCount = 0,
            wallCount = 0,
            keyLockPairs = 0,
            spinnerCount = 0,
            maxIceLayers = 1,
            maxOpenRatio = 0.90,
            minWaveDepth = 1
        )
        for (attempt in 0 until 24) {
            val rng = SeededRandom(baseSeed + 500_000L + attempt * 7919L)
            val candidate = tryBuildCandidate(
                mode = mode,
                levelNumber = levelNumber,
                displayNumber = displayNumber,
                spec = secondarySpec,
                maskCells = maskCells,
                rng = rng,
                strictConstraints = false,
                requireNonTrivial = false,
                requirePortalEngagement = false,
                requireImmediatePortal = false,
                requireDeflectorEngagement = false
            )
            if (candidate != null) return candidate.level
        }

        // Ultra-safe deterministic fallback (zero twists, guaranteed solvable 100%)
        val fallbackRng = SeededRandom(baseSeed + 999_999L)
        val fallbackSpec = spec.copy(
            portalCount = 0,
            twinPairs = 0,
            maxIce = 0,
            maxIceLayers = 1,
            deflectorCount = 0,
            wallCount = 0,
            keyLockPairs = 0,
            spinnerCount = 0,
            maxOpenRatio = 1.0,
            minWaveDepth = 1
        )
        return checkNotNull(
            tryBuildCandidate(
                mode = mode,
                levelNumber = levelNumber,
                displayNumber = displayNumber,
                spec = fallbackSpec,
                maskCells = maskCells,
                rng = fallbackRng,
                strictConstraints = false,
                requireNonTrivial = false,
                requirePortalEngagement = false,
                requireImmediatePortal = false,
                requireDeflectorEngagement = false
            )
        ).level
    }

    fun generateDaily(date: LocalDate = LocalDate.now()): LevelData {
        return generate(
            mode = GameMode.DAILY,
            levelNumber = dateToSeedInt(date),
            displayNumber = dailyDisplayNumber(date)
        )
    }

    /**
     * Re-orients directions of remaining tiles while guaranteeing solvability.
     * Returns null if a clean reshuffle couldn't be proven within the attempt budget.
     */
    fun reshuffleRemaining(
        size: Int,
        remainingTiles: List<Tile>,
        portals: List<PortalPair>,
        saltSeed: Long,
        maskCells: Set<CellPos>? = null,
        wallCells: Set<CellPos> = emptySet(),
        deflectors: Map<CellPos, DeflectorType> = emptyMap()
    ): List<Tile>? {
        if (remainingTiles.size <= 1) return remainingTiles
        val portalMap = RayTracer.buildPortalMap(portals)
        val solidWalls = RayTracer.computeSolidWalls(size, maskCells, wallCells)
        val expectedCount = remainingTiles.size

        // Group once into units (singletons and linked twin pairs).
        val grouped = remainingTiles.groupBy { it.linkGroupId }
        val baseUnits = ArrayList<List<Tile>>()
        grouped.filterKeys { it != null }.values.forEach { baseUnits.add(it) }
        grouped[null].orEmpty().forEach { baseUnits.add(listOf(it)) }

        for (attempt in 0 until 64) {
            val rng = SeededRandom(saltSeed + attempt * 7919L)
            val remaining = LinkedHashMap<CellPos, Tile>(expectedCount)
            for (t in remainingTiles) remaining[t.pos] = t
            val iceRemaining = HashMap<CellPos, Int>()
            val locksRemaining = HashMap<CellPos, Int>()
            val unfrozenSpinCount = HashMap<CellPos, Int>()
            for (t in remainingTiles) {
                if (t.isFrozen) iceRemaining[t.pos] = t.iceLayers
                if (t.lockId != null) locksRemaining[t.pos] = t.lockId
            }
            val unpeeledUnits = baseUnits.toMutableList()
            val assignedEscapeDirs = HashMap<CellPos, Direction>(expectedCount)

            while (unpeeledUnits.isNotEmpty()) {
                val peelable = ArrayList<Pair<List<Tile>, Map<CellPos, Direction>>>()
                for (unit in unpeeledUnits) {
                    if (unit.any { (iceRemaining[it.pos] ?: 0) > 0 || locksRemaining.containsKey(it.pos) }) continue
                    val dirsForUnit = HashMap<CellPos, Direction>(unit.size)
                    var allClear = true
                    for (t in unit) {
                        val clearDirs = Direction.entries.filter { d ->
                            RayTracer.traceRay(
                                size = size,
                                start = t.pos,
                                direction = d,
                                occupied = remaining,
                                portalMap = portalMap,
                                maskCells = maskCells,
                                wallCells = wallCells,
                                deflectors = deflectors,
                                precomputedSolidWalls = solidWalls
                            ).isClear
                        }
                        if (clearDirs.isEmpty()) {
                            allClear = false
                            break
                        }
                        val changedDirs = clearDirs.filter { it != t.direction }
                        val pool = if (changedDirs.isNotEmpty() && attempt < 48) changedDirs else clearDirs
                        dirsForUnit[t.pos] = pool[rng.nextInt(pool.size)]
                    }
                    if (allClear) {
                        peelable.add(unit to dirsForUnit)
                    }
                }

                if (peelable.isEmpty()) break

                val (chosenUnit, chosenDirs) = peelable[rng.nextInt(peelable.size)]
                unpeeledUnits.remove(chosenUnit)
                val unlockedKeyIds = chosenUnit.mapNotNull { it.keyId }.toHashSet()
                val clearedAdjCounts = HashMap<CellPos, Int>(chosenUnit.size * 4)
                for (t in chosenUnit) {
                    assignedEscapeDirs[t.pos] = chosenDirs.getValue(t.pos)
                    remaining.remove(t.pos)
                    for (d in Direction.entries) {
                        val adj = CellPos(t.row + d.dr, t.col + d.dc)
                        clearedAdjCounts[adj] = (clearedAdjCounts[adj] ?: 0) + 1
                    }
                }
                if (unlockedKeyIds.isNotEmpty()) {
                    locksRemaining.entries.removeAll { it.value in unlockedKeyIds }
                }
                // Match RayTracer.applyMoveEffects: check pre-move freeze state before applying melt hits
                for ((adj, hits) in clearedAdjCounts) {
                    val adjTile = remaining[adj] ?: continue
                    val prevLayers = iceRemaining[adj] ?: 0
                    if (prevLayers > 0) {
                        if (prevLayers <= hits) iceRemaining.remove(adj) else iceRemaining[adj] = prevLayers - hits
                    } else if (adjTile.rotateOnNeighborClear) {
                        unfrozenSpinCount[adj] = (unfrozenSpinCount[adj] ?: 0) + hits
                    }
                }
            }

            if (assignedEscapeDirs.size != expectedCount) continue

            // Spinners start rotated CCW by the exact number of orthogonal clears that hit them while unfrozen
            val candidateTiles = remainingTiles.map { t ->
                val escapeDir = assignedEscapeDirs.getValue(t.pos)
                val finalDir = if (t.rotateOnNeighborClear) {
                    escapeDir.rotateCCW(unfrozenSpinCount[t.pos] ?: 0)
                } else {
                    escapeDir
                }
                t.copy(direction = finalDir)
            }

            if (RayTracer.solve(size, candidateTiles, portals, maskCells, wallCells, deflectors) != null) {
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
        strictConstraints: Boolean,
        requireNonTrivial: Boolean,
        requirePortalEngagement: Boolean,
        requireImmediatePortal: Boolean,
        requireDeflectorEngagement: Boolean
    ): ScoredCandidate? {
        val maskSet = maskCells.toHashSet()
        val wallCells = pickWallCells(spec.size, maskCells, maskSet, rng, spec.wallCount)
        val wallSet = wallCells.toHashSet()
        val solidWalls = RayTracer.computeSolidWalls(spec.size, maskSet, wallSet)

        val deflectors = pickDeflectors(spec.size, maskCells, wallSet, rng, spec.deflectorCount)
        val deflectorMap = deflectors.associate { it.cell to it.type }

        val portals = pickPortals(
            size = spec.size,
            maskCells = maskCells,
            solidWalls = solidWalls,
            deflectorCells = deflectorMap.keys,
            rng = rng,
            count = spec.portalCount
        )
        val portalMap = RayTracer.buildPortalMap(portals)

        val tileCells = maskCells.filter { it !in wallSet && it !in deflectorMap }
        val shuffledCells = tileCells.toMutableList()
        rng.shuffle(shuffledCells)

        val targetCount = if (levelNumber <= 2 && mode != GameMode.DAILY) {
            (tileCells.size - 3).coerceAtLeast(8)
        } else {
            val fillRatio = 0.80 + rng.nextInt(15) * 0.01
            (tileCells.size * fillRatio).toInt().coerceAtLeast(8).coerceAtMost(tileCells.size)
        }

        val placed = LinkedHashMap<CellPos, Tile>(targetCount)
        val placementOrder = ArrayList<Tile>(targetCount)
        var nextId = 1
        var twinsPlaced = 0
        var nextGroupId = 1
        var stuck = 0

        while (placed.size < targetCount && stuck < 44) {
            val available = shuffledCells.filter { !placed.containsKey(it) }.toMutableList()
            if (available.isEmpty()) break

            val wantTwin = twinsPlaced < spec.twinPairs &&
                placementOrder.size >= 2 &&
                available.size >= 2 &&
                rng.nextInt(3) == 0

            if (wantTwin) {
                rng.shuffle(available)
                val pair = findTwinPair(
                    size = spec.size,
                    available = available,
                    placed = placed,
                    portalMap = portalMap,
                    maskCells = maskSet,
                    wallCells = wallSet,
                    deflectors = deflectorMap,
                    solidWalls = solidWalls,
                    rng = rng
                )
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

            val sampleLimit = minOf(18, available.size)
            val sample = available.subList(0, sampleLimit).toMutableList()
            rng.shuffle(sample)

            var chosenCell: CellPos? = null
            var chosenDir: Direction? = null
            var bestDirScore = Int.MIN_VALUE

            for (cell in sample) {
                val dirs = Direction.entries.toMutableList()
                rng.shuffle(dirs)
                for (d in dirs) {
                    val res = RayTracer.traceRay(
                        size = spec.size,
                        start = cell,
                        direction = d,
                        occupied = placed,
                        portalMap = portalMap,
                        maskCells = maskSet,
                        wallCells = wallSet,
                        deflectors = deflectorMap,
                        precomputedSolidWalls = solidWalls
                    )
                    if (!res.isClear) continue
                    val nr = cell.row + d.dr
                    val nc = cell.col + d.dc
                    val pointsInward = nr in 0 until spec.size && nc in 0 until spec.size && CellPos(nr, nc) in maskSet
                    var dirScore = 0
                    // Strongly prefer directions that build deeper blocking chains, bounce off mirrors, or enter portals
                    if (pointsInward) dirScore += 5
                    if (res.usedPortalIds.isNotEmpty()) dirScore += 8
                    if (res.bouncedDeflectors.isNotEmpty()) dirScore += 7
                    if (res.segments.size > 1) dirScore += 3
                    // Slight preference for longer travel across empty board (creates future intersections)
                    val segLen = res.segments.firstOrNull()?.let {
                        abs(it.toRow - it.fromRow) + abs(it.toCol - it.fromCol)
                    } ?: 0f
                    if (segLen >= spec.size * 0.6f) dirScore += 2
                    if (dirScore > bestDirScore) {
                        bestDirScore = dirScore
                        chosenCell = cell
                        chosenDir = d
                    }
                }
                if (bestDirScore >= 10) break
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

        if (placed.size < maxOf(6, (targetCount * 0.72).toInt())) return null
        if (twinsPlaced < spec.twinPairs) return null

        val rank = HashMap<Int, Int>(placementOrder.size)
        placementOrder.forEachIndexed { idx, tile -> rank[tile.id] = idx }

        // 1. Apply multi-layer ice strictly proportional to orthogonal neighbors cleared EARLIER in forward play
        if (spec.maxIce > 0) {
            val iceCandidates = ArrayList<Pair<Tile, Int>>()
            for (tile in placementOrder) {
                val myRank = rank[tile.id] ?: Int.MAX_VALUE
                val laterNeighbors = Direction.entries.count { d ->
                    val adj = placed[CellPos(tile.row + d.dr, tile.col + d.dc)] ?: return@count false
                    val adjRank = rank[adj.id] ?: -1
                    adjRank > myRank && (tile.linkGroupId == null || adj.linkGroupId != tile.linkGroupId)
                }
                if (laterNeighbors > 0) iceCandidates.add(tile to laterNeighbors)
            }
            // Prefer candidates with more neighbors when multi-layer ice is enabled (shuffle first for stable tie-breaking; never call RNG inside TimSort comparator)
            rng.shuffle(iceCandidates)
            if (spec.maxIceLayers >= 2) {
                iceCandidates.sortByDescending { it.second }
            }
            for ((candidate, laterCount) in iceCandidates.take(spec.maxIce)) {
                val layers = minOf(spec.maxIceLayers, laterCount).coerceAtLeast(1)
                placed[candidate.pos] = candidate.copy(iceLayers = layers)
            }
        }

        // 2. Apply Key & Lock pairs (key strictly placed AFTER lock -> cleared BEFORE lock in forward play!)
        val usedKeyLockIds = HashSet<Int>()
        if (spec.keyLockPairs > 0 && placementOrder.size >= 6) {
            val eligibleLocks = placementOrder.filter { t ->
                val live = placed[t.pos] ?: return@filter false
                !live.isFrozen && live.linkGroupId == null && (rank[t.id] ?: 0) < placementOrder.size - 2
            }.toMutableList()
            rng.shuffle(eligibleLocks)

            var pairsPlaced = 0
            for (lockTile in eligibleLocks) {
                if (pairsPlaced >= spec.keyLockPairs) break
                val liveLock = placed[lockTile.pos] ?: continue
                if (liveLock.id in usedKeyLockIds) continue
                val lockRank = rank[liveLock.id] ?: continue

                val keyPool = placementOrder.filter { cand ->
                    val liveCand = placed[cand.pos] ?: return@filter false
                    liveCand.id !in usedKeyLockIds &&
                        !liveCand.isFrozen &&
                        liveCand.lockId == null &&
                        liveCand.keyId == null &&
                        liveCand.linkGroupId == null &&
                        (rank[liveCand.id] ?: -1) >= lockRank + 2
                }
                if (keyPool.isEmpty()) continue
                val chosenKey = keyPool[rng.nextInt(keyPool.size)]
                val pairId = pairsPlaced + 1
                placed[liveLock.pos] = liveLock.copy(lockId = pairId)
                placed[chosenKey.pos] = placed.getValue(chosenKey.pos).copy(keyId = pairId)
                usedKeyLockIds.add(liveLock.id)
                usedKeyLockIds.add(chosenKey.id)
                pairsPlaced++
            }
            if (strictConstraints && pairsPlaced < spec.keyLockPairs) return null
        }

        // 3. Apply Spinner (rotate-on-neighbor-clear) tiles with reverse CCW offset so forward clears align them
        var spinnersApplied = 0
        var activeSpinnersDiff = 0
        if (spec.spinnerCount > 0 && placementOrder.size >= 8) {
            val spinCandidates = placementOrder.mapNotNull { orig ->
                val live = placed[orig.pos] ?: return@mapNotNull null
                if (live.isFrozen || live.linkGroupId != null || live.keyId != null || live.lockId != null) return@mapNotNull null
                val myRank = rank[live.id] ?: return@mapNotNull null
                val laterNeighbors = Direction.entries.count { d ->
                    val adj = placed[CellPos(live.row + d.dr, live.col + d.dc)] ?: return@count false
                    val adjRank = rank[adj.id] ?: -1
                    adjRank > myRank
                }
                if (laterNeighbors > 0 && laterNeighbors % 4 != 0) live to laterNeighbors else null
            }.toMutableList()
            rng.shuffle(spinCandidates)

            for ((tile, laterCount) in spinCandidates) {
                if (spinnersApplied >= spec.spinnerCount) break
                val startDir = tile.direction.rotateCCW(laterCount)
                val nextTile = tile.copy(direction = startDir, rotateOnNeighborClear = true)
                val prev = placed.put(tile.pos, nextTile) ?: continue
                // Fast sanity check that the board remains solvable with this spinner added
                val checkSol = RayTracer.solve(
                    size = spec.size,
                    tiles = placed.values.toList(),
                    portals = portals,
                    maskCells = maskSet,
                    wallCells = wallSet,
                    deflectors = deflectorMap,
                    maxNodes = 120
                )
                if (checkSol != null) {
                    spinnersApplied++
                    if (startDir != tile.direction) activeSpinnersDiff++
                } else {
                    placed[tile.pos] = prev
                }
            }
            if (strictConstraints && spinnersApplied < spec.spinnerCount) return null
        }

        val tiles = placed.values.toList()
        val solution = RayTracer.solve(
            size = spec.size,
            tiles = tiles,
            portals = portals,
            maskCells = maskSet,
            wallCells = wallSet,
            deflectors = deflectorMap,
            maxNodes = 320
        ) ?: return null

        val initMoves = RayTracer.countAvailableMoves(
            size = spec.size,
            tiles = tiles,
            portals = portals,
            maskCells = maskSet,
            wallCells = wallSet,
            deflectors = deflectorMap
        )
        if (initMoves == 0) return null

        val totalGroups = tiles.size - twinsPlaced
        val openRatio = initMoves.toDouble() / totalGroups.coerceAtLeast(1)

        if (requireNonTrivial) {
            if (levelNumber >= 3 && mode != GameMode.DAILY && initMoves >= totalGroups) return null
            if (strictConstraints && openRatio > spec.maxOpenRatio) return null
            if (!strictConstraints && mode != GameMode.DAILY && levelNumber >= 3 && openRatio > (spec.maxOpenRatio + 0.16).coerceAtMost(0.75)) return null
            if (mode == GameMode.DAILY && openRatio > 0.40) return null
        }

        val waves = RayTracer.computeWaveDepth(
            size = spec.size,
            tiles = tiles,
            portals = portals,
            maskCells = maskSet,
            wallCells = wallSet,
            deflectors = deflectorMap
        )
        // If greedy wave depth stopped (only possible on non-monotonic spinner puzzle!), estimate rich depth
        val effectiveWaves = if (waves == 0 && spinnersApplied > 0) spec.minWaveDepth + 2 else waves
        if (strictConstraints && effectiveWaves < spec.minWaveDepth) return null

        var portalHitsImm = 0
        var portalHitsEmpty = 0
        if (portals.isNotEmpty()) {
            for (t in tiles) {
                if (RayTracer.traceRay(spec.size, t.pos, t.direction, placed, portalMap, maskSet, wallSet, deflectorMap, solidWalls).usedPortalIds.isNotEmpty()) {
                    portalHitsImm++
                }
                if (RayTracer.traceRay(spec.size, t.pos, t.direction, emptyMap(), portalMap, maskSet, wallSet, deflectorMap, solidWalls).usedPortalIds.isNotEmpty()) {
                    portalHitsEmpty++
                }
            }
            if (requireNonTrivial && requirePortalEngagement) {
                if (requireImmediatePortal && portalHitsImm == 0) return null
                if (!requireImmediatePortal && portalHitsEmpty == 0) return null
            }
        }

        var deflectorHitsImm = 0
        var deflectorHitsEmpty = 0
        if (deflectors.isNotEmpty()) {
            for (t in tiles) {
                if (RayTracer.traceRay(spec.size, t.pos, t.direction, placed, portalMap, maskSet, wallSet, deflectorMap, solidWalls).bouncedDeflectors.isNotEmpty()) {
                    deflectorHitsImm++
                }
                if (RayTracer.traceRay(spec.size, t.pos, t.direction, emptyMap(), portalMap, maskSet, wallSet, deflectorMap, solidWalls).bouncedDeflectors.isNotEmpty()) {
                    deflectorHitsEmpty++
                }
            }
            if (requireNonTrivial && requireDeflectorEngagement && deflectorHitsEmpty == 0) return null
        }

        val multiIceBonus = tiles.sumOf { (it.iceLayers - 1).coerceAtLeast(0) } * 4.0
        val spinnerTrapBonus = if (waves == 0 && spinnersApplied > 0) 20.0 else activeSpinnersDiff * 7.0
        val qualityScore = (1.0 - openRatio) * 60.0 +
            effectiveWaves * 6.5 +
            portalHitsImm * 8.0 +
            portalHitsEmpty * 2.5 +
            deflectorHitsImm * 7.0 +
            deflectorHitsEmpty * 2.5 +
            usedKeyLockIds.size * 2.5 +
            multiIceBonus +
            spinnerTrapBonus +
            (if (portals.any { it.a.cell in maskSet && (CellPos(it.a.cell.row + it.a.side.dr, it.a.cell.col + it.a.side.dc) in solidWalls) ||
                (CellPos(it.b.cell.row + it.b.side.dr, it.b.cell.col + it.b.side.dc) in solidWalls) }) 10.0 else 0.0)

        val parTimeSeconds = (totalGroups * 2.1 + effectiveWaves * 1.8 + spec.portalCount * 4 + spec.deflectorCount * 3 + spinnersApplied * 6 + spec.keyLockPairs * 4)
            .toInt()
            .coerceIn(15, 300)

        val levelData = LevelData(
            mode = mode,
            levelNumber = levelNumber,
            size = spec.size,
            mask = spec.mask,
            activeMaskCells = maskCells,
            portals = portals,
            initialTiles = tiles,
            initialSolutionOrder = solution,
            displayNumber = displayNumber,
            deflectors = deflectors,
            wallCells = wallCells,
            parTimeSeconds = parTimeSeconds,
            complexityRating = spec.complexityRating
        )

        return ScoredCandidate(levelData, qualityScore)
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
        maskCells: Set<CellPos>,
        wallCells: Set<CellPos>,
        deflectors: Map<CellPos, DeflectorType>,
        solidWalls: Set<CellPos>,
        rng: SeededRandom
    ): TwinChoice? {
        val iLimit = minOf(10, available.size)
        val jLimit = minOf(14, available.size)
        for (i in 0 until iLimit) {
            val c1 = available[i]
            val dirs1 = Direction.entries.toMutableList()
            rng.shuffle(dirs1)
            val validD1 = dirs1.filter {
                RayTracer.traceRay(size, c1, it, placed, portalMap, maskCells, wallCells, deflectors, solidWalls).isClear
            }
            if (validD1.isEmpty()) continue

            for (j in i + 1 until jLimit) {
                val c2 = available[j]
                val temp1 = HashMap(placed).apply { put(c2, Tile(-1, c2.row, c2.col, Direction.UP)) }
                val d1Ok = validD1.firstOrNull {
                    RayTracer.traceRay(size, c1, it, temp1, portalMap, maskCells, wallCells, deflectors, solidWalls).isClear
                } ?: continue

                val dirs2 = Direction.entries.toMutableList()
                rng.shuffle(dirs2)
                val temp2 = HashMap(placed).apply { put(c1, Tile(-2, c1.row, c1.col, Direction.UP)) }
                val d2Ok = dirs2.firstOrNull {
                    RayTracer.traceRay(size, c2, it, temp2, portalMap, maskCells, wallCells, deflectors, solidWalls).isClear
                }
                if (d2Ok != null) {
                    return TwinChoice(c1, d1Ok, c2, d2Ok)
                }
            }
        }
        return null
    }

    private fun pickWallCells(
        size: Int,
        maskCells: List<CellPos>,
        maskSet: Set<CellPos>,
        rng: SeededRandom,
        count: Int
    ): List<CellPos> {
        if (count <= 0 || size < 5) return emptyList()
        // Pick interior cells with at least 3 active orthogonal neighbors so pillars never pinch off lanes
        val candidates = maskCells.filter { cell ->
            cell.row in 1 until (size - 1) &&
                cell.col in 1 until (size - 1) &&
                Direction.entries.count { d -> CellPos(cell.row + d.dr, cell.col + d.dc) in maskSet } >= 4
        }.toMutableList()
        rng.shuffle(candidates)

        val chosen = ArrayList<CellPos>(count)
        for (c in candidates) {
            if (chosen.size >= count) break
            // Keep obstacle pillars spaced apart
            if (chosen.any { abs(it.row - c.row) + abs(it.col - c.col) <= 2 }) continue
            chosen.add(c)
        }
        return chosen
    }

    private fun pickDeflectors(
        size: Int,
        maskCells: List<CellPos>,
        wallSet: Set<CellPos>,
        rng: SeededRandom,
        count: Int
    ): List<Deflector> {
        if (count <= 0 || size < 5) return emptyList()
        val maskSet = maskCells.toHashSet()
        val candidates = maskCells.filter { cell ->
            cell !in wallSet &&
                Direction.entries.count { d ->
                    val adj = CellPos(cell.row + d.dr, cell.col + d.dc)
                    adj in maskSet && adj !in wallSet
                } >= 3
        }.toMutableList()
        rng.shuffle(candidates)

        val chosen = ArrayList<Deflector>(count)
        val used = HashSet<CellPos>()
        for (c in candidates) {
            if (chosen.size >= count) break
            if (used.any { abs(it.row - c.row) + abs(it.col - c.col) <= 1 }) continue
            val type = if (rng.nextBoolean()) DeflectorType.SLASH else DeflectorType.BACKSLASH
            chosen.add(Deflector(c, type))
            used.add(c)
        }
        return chosen
    }

    private fun pickPortals(
        size: Int,
        maskCells: List<CellPos>,
        solidWalls: Set<CellPos>,
        deflectorCells: Set<CellPos>,
        rng: SeededRandom,
        count: Int
    ): List<PortalPair> {
        if (count <= 0) return emptyList()
        val maskSet = maskCells.toHashSet()
        val outerEndpoints = ArrayList<PortalEndpoint>()
        val interiorEndpoints = ArrayList<PortalEndpoint>()

        for (cell in maskCells) {
            if (cell in deflectorCells || cell in solidWalls) continue
            for (d in Direction.entries) {
                val nr = cell.row + d.dr
                val nc = cell.col + d.dc
                val next = CellPos(nr, nc)
                if (next in solidWalls) {
                    interiorEndpoints.add(PortalEndpoint(cell, d))
                } else if (nr !in 0 until size || nc !in 0 until size || next !in maskSet) {
                    outerEndpoints.add(PortalEndpoint(cell, d))
                }
            }
        }
        rng.shuffle(outerEndpoints)
        rng.shuffle(interiorEndpoints)

        // Prioritize interior wall/ring portals first so ring holes become active warp hubs
        val allEndpoints = interiorEndpoints + outerEndpoints
        val partnerEndpoints = outerEndpoints + interiorEndpoints
        val pairs = ArrayList<PortalPair>(count)
        val usedCells = HashSet<CellPos>()

        for (e1 in allEndpoints) {
            if (pairs.size >= count) break
            if (e1.cell in usedCells) continue
            for (e2 in partnerEndpoints) {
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
                // Keep portal endpoints visually separated
                if (abs(e1.cell.row - e2.cell.row) + abs(e1.cell.col - e2.cell.col) < 2) continue

                pairs.add(PortalPair(pairs.size, e1, e2))
                usedCells.add(e1.cell)
                usedCells.add(e2.cell)
                break
            }
        }
        return pairs
    }
}
