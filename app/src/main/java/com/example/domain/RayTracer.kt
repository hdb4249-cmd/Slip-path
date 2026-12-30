package com.example.domain

import java.util.ArrayDeque

object RayTracer {

    data class MoveEffectsResult(
        val updatedTiles: List<Tile>,
        val meltedPositions: List<CellPos>,
        val unlockedPositions: List<CellPos>,
        val rotatedPositions: List<CellPos>,
        val rotatedSteps: Map<CellPos, Int> = emptyMap()
    )

    fun buildPortalMap(portals: List<PortalPair>): Map<PortalEndpoint, Pair<Int, PortalEndpoint>> {
        val map = HashMap<PortalEndpoint, Pair<Int, PortalEndpoint>>(portals.size * 2)
        for (pair in portals) {
            map[pair.a] = pair.pairId to pair.b
            map[pair.b] = pair.pairId to pair.a
        }
        return map
    }

    /**
     * Identifies inactive mask cells completely enclosed by active mask cells (e.g., the center
     * hole of a RING board). These act as solid bumper walls rather than open escape borders.
     */
    fun computeInteriorHoleWalls(size: Int, maskCells: Set<CellPos>?): Set<CellPos> {
        if (maskCells == null || maskCells.size >= size * size) return emptySet()
        val exterior = HashSet<CellPos>(size * size)
        val queue = ArrayDeque<CellPos>()

        fun enqueueIfInactive(r: Int, c: Int) {
            if (r !in 0 until size || c !in 0 until size) return
            val pos = CellPos(r, c)
            if (pos !in maskCells && exterior.add(pos)) {
                queue.add(pos)
            }
        }

        for (i in 0 until size) {
            enqueueIfInactive(0, i)
            enqueueIfInactive(size - 1, i)
            enqueueIfInactive(i, 0)
            enqueueIfInactive(i, size - 1)
        }

        while (queue.isNotEmpty()) {
            val cur = queue.removeFirst()
            for (d in Direction.entries) {
                enqueueIfInactive(cur.row + d.dr, cur.col + d.dc)
            }
        }

        val interior = HashSet<CellPos>()
        for (r in 0 until size) {
            for (c in 0 until size) {
                val pos = CellPos(r, c)
                if (pos !in maskCells && pos !in exterior) {
                    interior.add(pos)
                }
            }
        }
        return interior
    }

    fun computeSolidWalls(
        size: Int,
        maskCells: Set<CellPos>?,
        explicitWalls: Set<CellPos>
    ): Set<CellPos> {
        val holes = computeInteriorHoleWalls(size, maskCells)
        if (holes.isEmpty()) return explicitWalls
        if (explicitWalls.isEmpty()) return holes
        return holes + explicitWalls
    }

    fun traceRay(
        size: Int,
        start: CellPos,
        direction: Direction,
        occupied: Map<CellPos, Tile>,
        portalMap: Map<PortalEndpoint, Pair<Int, PortalEndpoint>>,
        maskCells: Set<CellPos>? = null,
        wallCells: Set<CellPos> = emptySet(),
        deflectors: Map<CellPos, DeflectorType> = emptyMap(),
        precomputedSolidWalls: Set<CellPos>? = null
    ): RayTraceResult {
        val solidWalls = precomputedSolidWalls ?: computeSolidWalls(size, maskCells, wallCells)
        var r = start.row
        var c = start.col
        var dir = direction
        var segStartR = r.toFloat()
        var segStartC = c.toFloat()

        val segments = ArrayList<RaySegment>(4)
        val visitedPortals = HashSet<PortalEndpoint>(4)
        val visitedStates = HashSet<Long>(8)
        val usedPortalIds = ArrayList<Int>(2)
        val bouncedDeflectors = ArrayList<CellPos>(2)

        val maxSteps = (size * size * 6).coerceAtLeast(32)
        var steps = 0

        while (steps < maxSteps) {
            steps++
            val stateKey = (((r.toLong() shl 16) or c.toLong()) shl 3) or dir.ordinal.toLong()
            if (steps > 1 && !visitedStates.add(stateKey)) {
                return RayTraceResult(
                    isClear = false,
                    isCycle = true,
                    segments = segments,
                    usedPortalIds = usedPortalIds,
                    bouncedDeflectors = bouncedDeflectors
                )
            }

            val nr = r + dir.dr
            val nc = c + dir.dc
            val nextPos = CellPos(nr, nc)
            val exitEndpoint = PortalEndpoint(CellPos(r, c), dir)

            // Check portal attached to the edge we are exiting (supports both outer and interior walls!)
            val warpAtEdge = if (nr !in 0 until size || nc !in 0 until size || nextPos in solidWalls || (maskCells != null && nextPos !in maskCells)) {
                portalMap[exitEndpoint]
            } else null

            if (warpAtEdge != null) {
                if (exitEndpoint in visitedPortals) {
                    return RayTraceResult(
                        isClear = false,
                        isCycle = true,
                        segments = segments,
                        usedPortalIds = usedPortalIds,
                        bouncedDeflectors = bouncedDeflectors
                    )
                }
                val (pairId, dest) = warpAtEdge
                visitedPortals.add(exitEndpoint)
                visitedPortals.add(dest)
                usedPortalIds.add(pairId)

                segments.add(
                    RaySegment(
                        fromRow = segStartR,
                        fromCol = segStartC,
                        toRow = r.toFloat() + dir.dr * 0.55f,
                        toCol = c.toFloat() + dir.dc * 0.55f,
                        exitsViaPortalId = pairId
                    )
                )

                if (occupied.containsKey(dest.cell) || dest.cell in solidWalls) {
                    return RayTraceResult(
                        isClear = false,
                        blockerPos = dest.cell,
                        hitWall = dest.cell in solidWalls,
                        segments = segments,
                        usedPortalIds = usedPortalIds,
                        bouncedDeflectors = bouncedDeflectors
                    )
                }

                r = dest.cell.row
                c = dest.cell.col
                dir = dest.side.opposite()
                val exitDeflector = deflectors[dest.cell]
                if (exitDeflector != null) {
                    segments.add(
                        RaySegment(
                            fromRow = r.toFloat() - dir.dr * 0.55f,
                            fromCol = c.toFloat() - dir.dc * 0.55f,
                            toRow = r.toFloat(),
                            toCol = c.toFloat(),
                            bouncedAtDeflector = dest.cell
                        )
                    )
                    bouncedDeflectors.add(dest.cell)
                    dir = exitDeflector.reflect(dir)
                    segStartR = r.toFloat()
                    segStartC = c.toFloat()
                } else {
                    segStartR = r.toFloat() - dir.dr * 0.55f
                    segStartC = c.toFloat() - dir.dc * 0.55f
                }
                continue
            }

            if (nr !in 0 until size || nc !in 0 until size) {
                segments.add(
                    RaySegment(
                        fromRow = segStartR,
                        fromCol = segStartC,
                        toRow = r.toFloat() + dir.dr * (size + 1.5f),
                        toCol = c.toFloat() + dir.dc * (size + 1.5f)
                    )
                )
                return RayTraceResult(
                    isClear = true,
                    segments = segments,
                    usedPortalIds = usedPortalIds,
                    bouncedDeflectors = bouncedDeflectors
                )
            }

            if (nextPos in solidWalls) {
                segments.add(
                    RaySegment(
                        fromRow = segStartR,
                        fromCol = segStartC,
                        toRow = nr.toFloat() - dir.dr * 0.45f,
                        toCol = nc.toFloat() - dir.dc * 0.45f
                    )
                )
                return RayTraceResult(
                    isClear = false,
                    blockerPos = nextPos,
                    hitWall = true,
                    segments = segments,
                    usedPortalIds = usedPortalIds,
                    bouncedDeflectors = bouncedDeflectors
                )
            }

            if (maskCells != null && nextPos !in maskCells) {
                // Exterior cutout void (e.g. DIAMOND / CORNERS_CUT / CROSS edge) escapes cleanly
                segments.add(
                    RaySegment(
                        fromRow = segStartR,
                        fromCol = segStartC,
                        toRow = r.toFloat() + dir.dr * (size + 1.5f),
                        toCol = c.toFloat() + dir.dc * (size + 1.5f)
                    )
                )
                return RayTraceResult(
                    isClear = true,
                    segments = segments,
                    usedPortalIds = usedPortalIds,
                    bouncedDeflectors = bouncedDeflectors
                )
            }

            if (occupied.containsKey(nextPos)) {
                segments.add(
                    RaySegment(
                        fromRow = segStartR,
                        fromCol = segStartC,
                        toRow = nr.toFloat() - dir.dr * 0.45f,
                        toCol = nc.toFloat() - dir.dc * 0.45f
                    )
                )
                return RayTraceResult(
                    isClear = false,
                    blockerPos = nextPos,
                    segments = segments,
                    usedPortalIds = usedPortalIds,
                    bouncedDeflectors = bouncedDeflectors
                )
            }

            val deflector = deflectors[nextPos]
            if (deflector != null) {
                segments.add(
                    RaySegment(
                        fromRow = segStartR,
                        fromCol = segStartC,
                        toRow = nr.toFloat(),
                        toCol = nc.toFloat(),
                        bouncedAtDeflector = nextPos
                    )
                )
                bouncedDeflectors.add(nextPos)
                r = nr
                c = nc
                dir = deflector.reflect(dir)
                segStartR = nr.toFloat()
                segStartC = nc.toFloat()
                continue
            }

            r = nr
            c = nc
        }

        return RayTraceResult(
            isClear = false,
            isCycle = true,
            segments = segments,
            usedPortalIds = usedPortalIds,
            bouncedDeflectors = bouncedDeflectors
        )
    }

    /**
     * Returns the full group of tiles associated with [tappedTile] (1 tile or twin pair).
     */
    fun getTileGroup(tappedTile: Tile, tiles: List<Tile>): List<Tile> {
        val groupId = tappedTile.linkGroupId ?: return listOf(tappedTile)
        return tiles.filter { it.linkGroupId == groupId }
    }

    /**
     * Evaluates whether a tile group can launch together.
     */
    fun evaluateGroup(
        size: Int,
        group: List<Tile>,
        allTiles: List<Tile>,
        portalMap: Map<PortalEndpoint, Pair<Int, PortalEndpoint>>,
        maskCells: Set<CellPos>? = null,
        wallCells: Set<CellPos> = emptySet(),
        deflectors: Map<CellPos, DeflectorType> = emptyMap()
    ): Map<Int, RayTraceResult> {
        val occupied = allTiles.associateBy { it.pos }
        val solidWalls = computeSolidWalls(size, maskCells, wallCells)
        val results = LinkedHashMap<Int, RayTraceResult>(group.size)
        for (tile in group) {
            results[tile.id] = traceRay(
                size = size,
                start = tile.pos,
                direction = tile.direction,
                occupied = occupied,
                portalMap = portalMap,
                maskCells = maskCells,
                wallCells = wallCells,
                deflectors = deflectors,
                precomputedSolidWalls = solidWalls
            )
        }
        return results
    }

    /**
     * Applies orthogonal ice melting after [clearedPositions] leave the board.
     */
    fun meltAdjacentIce(tiles: List<Tile>, clearedPositions: Collection<CellPos>): Pair<List<Tile>, List<CellPos>> {
        val melted = ArrayList<CellPos>()
        val clearedCounts = HashMap<CellPos, Int>()
        for (pos in clearedPositions) {
            for (d in Direction.entries) {
                val adj = CellPos(pos.row + d.dr, pos.col + d.dc)
                clearedCounts[adj] = (clearedCounts[adj] ?: 0) + 1
            }
        }
        val updated = tiles.map { tile ->
            val hits = clearedCounts[tile.pos] ?: 0
            if (!tile.isFrozen || hits <= 0) {
                tile
            } else {
                melted.add(tile.pos)
                tile.copy(iceLayers = (tile.iceLayers - hits).coerceAtLeast(0))
            }
        }
        return updated to melted
    }

    /**
     * Applies all post-clear board effects:
     * 1) Multi-layer orthogonal ice thaw (1 hit per cleared orthogonal neighbor)
     * 2) Key → Lock unlocking across the entire board
     * 3) Spinner 90° clockwise rotation for unfrozen orthogonal neighbors
     */
    fun applyMoveEffects(
        remainingTiles: List<Tile>,
        clearedGroup: List<Tile>
    ): MoveEffectsResult {
        val clearedCounts = HashMap<CellPos, Int>(clearedGroup.size * 4)
        val clearedKeyIds = HashSet<Int>()
        for (t in clearedGroup) {
            t.keyId?.let { clearedKeyIds.add(it) }
            for (d in Direction.entries) {
                val adj = CellPos(t.row + d.dr, t.col + d.dc)
                clearedCounts[adj] = (clearedCounts[adj] ?: 0) + 1
            }
        }

        val melted = ArrayList<CellPos>()
        val unlocked = ArrayList<CellPos>()
        val rotated = ArrayList<CellPos>()
        val rotatedSteps = HashMap<CellPos, Int>()

        val updated = remainingTiles.map { tile ->
            val hits = clearedCounts[tile.pos] ?: 0
            val wasFrozen = tile.isFrozen
            var nextIce = tile.iceLayers
            var nextLock = tile.lockId
            var nextDir = tile.direction

            if (wasFrozen && hits > 0) {
                nextIce = (tile.iceLayers - hits).coerceAtLeast(0)
                melted.add(tile.pos)
            }
            if (nextLock != null && nextLock in clearedKeyIds) {
                nextLock = null
                unlocked.add(tile.pos)
            }
            // Frozen tiles stay locked in orientation until thawed
            if (tile.rotateOnNeighborClear && !wasFrozen && hits > 0) {
                val cwSteps = hits % 4
                repeat(cwSteps) { nextDir = nextDir.rotateCW() }
                if (nextDir != tile.direction) {
                    rotated.add(tile.pos)
                    rotatedSteps[tile.pos] = cwSteps
                }
            }

            if (nextIce != tile.iceLayers || nextLock != tile.lockId || nextDir != tile.direction) {
                tile.copy(iceLayers = nextIce, lockId = nextLock, direction = nextDir)
            } else {
                tile
            }
        }

        return MoveEffectsResult(
            updatedTiles = updated,
            meltedPositions = melted,
            unlockedPositions = unlocked,
            rotatedPositions = rotated,
            rotatedSteps = rotatedSteps
        )
    }

    /**
     * Deterministic greedy forward solver (exact whenever no spinner tiles exist).
     */
    fun solveForward(
        size: Int,
        tiles: List<Tile>,
        portals: List<PortalPair>,
        maskCells: Set<CellPos>? = null,
        wallCells: Set<CellPos> = emptySet(),
        deflectors: Map<CellPos, DeflectorType> = emptyMap()
    ): List<Int>? {
        val portalMap = buildPortalMap(portals)
        val solidWalls = computeSolidWalls(size, maskCells, wallCells)
        var remainingList = tiles
        val order = ArrayList<Int>(tiles.size)

        while (remainingList.isNotEmpty()) {
            val occupied = remainingList.associateBy { it.pos }
            val candidates = buildCandidateGroups(remainingList)

            var clearedGroup: List<Tile>? = null
            for (group in candidates) {
                if (group.any { it.isImmobile }) continue
                val allClear = group.all { t ->
                    traceRay(
                        size = size,
                        start = t.pos,
                        direction = t.direction,
                        occupied = occupied,
                        portalMap = portalMap,
                        maskCells = maskCells,
                        wallCells = wallCells,
                        deflectors = deflectors,
                        precomputedSolidWalls = solidWalls
                    ).isClear
                }
                if (allClear) {
                    clearedGroup = group
                    break
                }
            }

            if (clearedGroup == null) return null

            val clearedIds = clearedGroup.map { it.id }.toHashSet()
            clearedGroup.forEach { order.add(it.id) }
            val rawRest = remainingList.filterNot { it.id in clearedIds }
            remainingList = applyMoveEffects(rawRest, clearedGroup).updatedTiles
        }

        return order
    }

    /**
     * Complete solver supporting both monotonic boards (fast greedy pass) and
     * order-sensitive Spinner boards (bounded DFS with state memoization).
     */
    fun solve(
        size: Int,
        tiles: List<Tile>,
        portals: List<PortalPair>,
        maskCells: Set<CellPos>? = null,
        wallCells: Set<CellPos> = emptySet(),
        deflectors: Map<CellPos, DeflectorType> = emptyMap(),
        maxNodes: Int = 2_500
    ): List<Int>? {
        val greedy = solveForward(size, tiles, portals, maskCells, wallCells, deflectors)
        if (greedy != null) return greedy

        // Only boards with rotating spinners can fail greedy while remaining solvable
        if (tiles.none { it.rotateOnNeighborClear }) return null

        val portalMap = buildPortalMap(portals)
        val solidWalls = computeSolidWalls(size, maskCells, wallCells)
        val visited = HashSet<String>(512)
        val path = ArrayList<Int>(tiles.size)
        var nodesVisited = 0

        fun stateKey(current: List<Tile>): String {
            val sb = StringBuilder(current.size * 6)
            for (t in current) {
                sb.append(t.id).append(':')
                    .append(t.direction.ordinal).append(':')
                    .append(t.iceLayers).append(':')
                    .append(t.lockId ?: -1).append(';')
            }
            return sb.toString()
        }

        fun dfs(current: List<Tile>): Boolean {
            if (current.isEmpty()) return true
            if (++nodesVisited > maxNodes) return false
            val key = stateKey(current)
            if (!visited.add(key)) return false

            val occupied = current.associateBy { it.pos }
            val candidates = buildCandidateGroups(current)
            // Prioritize spinner moves & key moves to explore order-critical branches first
            val ordered = candidates.sortedByDescending { grp ->
                (if (grp.any { it.rotateOnNeighborClear }) 4 else 0) +
                    (if (grp.any { it.keyId != null }) 2 else 0) +
                    grp.size
            }

            for (group in ordered) {
                if (group.any { it.isImmobile }) continue
                val allClear = group.all { t ->
                    traceRay(
                        size = size,
                        start = t.pos,
                        direction = t.direction,
                        occupied = occupied,
                        portalMap = portalMap,
                        maskCells = maskCells,
                        wallCells = wallCells,
                        deflectors = deflectors,
                        precomputedSolidWalls = solidWalls
                    ).isClear
                }
                if (!allClear) continue

                val clearedIds = group.map { it.id }.toHashSet()
                val next = applyMoveEffects(current.filterNot { it.id in clearedIds }, group).updatedTiles
                val prevSize = path.size
                group.forEach { path.add(it.id) }
                if (dfs(next)) return true
                while (path.size > prevSize) path.removeAt(path.lastIndex)
            }
            return false
        }

        return if (dfs(tiles.sortedBy { it.id })) path else null
    }

    /**
     * Measures how many parallel peeling rounds are required to clear the board
     * (higher = deeper blocking chains and richer deduction).
     */
    fun computeWaveDepth(
        size: Int,
        tiles: List<Tile>,
        portals: List<PortalPair>,
        maskCells: Set<CellPos>? = null,
        wallCells: Set<CellPos> = emptySet(),
        deflectors: Map<CellPos, DeflectorType> = emptyMap()
    ): Int {
        val portalMap = buildPortalMap(portals)
        val solidWalls = computeSolidWalls(size, maskCells, wallCells)
        var remaining = tiles
        var waves = 0

        while (remaining.isNotEmpty()) {
            val occupied = remaining.associateBy { it.pos }
            val candidates = buildCandidateGroups(remaining)
            val clearGroups = candidates.filter { grp ->
                grp.none { it.isImmobile } && grp.all { t ->
                    traceRay(
                        size = size,
                        start = t.pos,
                        direction = t.direction,
                        occupied = occupied,
                        portalMap = portalMap,
                        maskCells = maskCells,
                        wallCells = wallCells,
                        deflectors = deflectors,
                        precomputedSolidWalls = solidWalls
                    ).isClear
                }
            }
            if (clearGroups.isEmpty()) return 0
            waves++
            val clearedTiles = clearGroups.flatten()
            val clearedIds = clearedTiles.map { it.id }.toHashSet()
            remaining = applyMoveEffects(remaining.filterNot { it.id in clearedIds }, clearedTiles).updatedTiles
        }
        return waves
    }

    fun countAvailableMoves(
        size: Int,
        tiles: List<Tile>,
        portals: List<PortalPair>,
        maskCells: Set<CellPos>? = null,
        wallCells: Set<CellPos> = emptySet(),
        deflectors: Map<CellPos, DeflectorType> = emptyMap()
    ): Int {
        val portalMap = buildPortalMap(portals)
        val solidWalls = computeSolidWalls(size, maskCells, wallCells)
        val occupied = tiles.associateBy { it.pos }
        var moves = 0

        for (group in buildCandidateGroups(tiles)) {
            if (group.any { it.isImmobile }) continue
            if (group.all {
                    traceRay(
                        size = size,
                        start = it.pos,
                        direction = it.direction,
                        occupied = occupied,
                        portalMap = portalMap,
                        maskCells = maskCells,
                        wallCells = wallCells,
                        deflectors = deflectors,
                        precomputedSolidWalls = solidWalls
                    ).isClear
                }
            ) {
                moves++
            }
        }
        return moves
    }

    /**
     * Finds a guaranteed-winning next move tile ID (uses complete solver so hints
     * never trap players on spinner boards).
     */
    fun findNextHintTileId(
        size: Int,
        tiles: List<Tile>,
        portals: List<PortalPair>,
        maskCells: Set<CellPos>? = null,
        wallCells: Set<CellPos> = emptySet(),
        deflectors: Map<CellPos, DeflectorType> = emptyMap()
    ): Int? {
        val solution = solve(size, tiles, portals, maskCells, wallCells, deflectors)
        return solution?.firstOrNull()
    }

    private fun buildCandidateGroups(tiles: List<Tile>): List<List<Tile>> {
        val sorted = tiles.sortedWith(compareBy({ it.row }, { it.col }))
        val twinsByGroup = sorted
            .filter { it.linkGroupId != null }
            .groupBy { it.linkGroupId!! }
        val visitedGroups = HashSet<Int>()
        val candidates = ArrayList<List<Tile>>(sorted.size)
        for (tile in sorted) {
            val gid = tile.linkGroupId
            if (gid != null) {
                if (visitedGroups.add(gid)) {
                    candidates.add(twinsByGroup[gid].orEmpty())
                }
            } else {
                candidates.add(listOf(tile))
            }
        }
        return candidates
    }
}
