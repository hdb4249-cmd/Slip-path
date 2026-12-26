package com.example.domain

object RayTracer {

    fun buildPortalMap(portals: List<PortalPair>): Map<PortalEndpoint, Pair<Int, PortalEndpoint>> {
        val map = HashMap<PortalEndpoint, Pair<Int, PortalEndpoint>>(portals.size * 2)
        for (pair in portals) {
            map[pair.a] = pair.pairId to pair.b
            map[pair.b] = pair.pairId to pair.a
        }
        return map
    }

    fun traceRay(
        size: Int,
        start: CellPos,
        direction: Direction,
        occupied: Map<CellPos, Tile>,
        portalMap: Map<PortalEndpoint, Pair<Int, PortalEndpoint>>
    ): RayTraceResult {
        var r = start.row
        var c = start.col
        var dir = direction
        var segStartR = r.toFloat()
        var segStartC = c.toFloat()

        val segments = ArrayList<RaySegment>(3)
        val visitedPortals = HashSet<PortalEndpoint>(4)
        val usedPortalIds = ArrayList<Int>(2)

        val maxSteps = size * size * 4
        var steps = 0

        while (steps < maxSteps) {
            steps++
            val nr = r + dir.dr
            val nc = c + dir.dc

            if (nr in 0 until size && nc in 0 until size) {
                val nextPos = CellPos(nr, nc)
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
                        usedPortalIds = usedPortalIds
                    )
                }
                r = nr
                c = nc
            } else {
                val endpoint = PortalEndpoint(CellPos(r, c), dir)
                val warp = portalMap[endpoint]
                if (warp != null) {
                    if (endpoint in visitedPortals) {
                        return RayTraceResult(isClear = false, isCycle = true, segments = segments)
                    }
                    val (pairId, dest) = warp
                    visitedPortals.add(endpoint)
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

                    if (occupied.containsKey(dest.cell)) {
                        return RayTraceResult(
                            isClear = false,
                            blockerPos = dest.cell,
                            segments = segments,
                            usedPortalIds = usedPortalIds
                        )
                    }

                    r = dest.cell.row
                    c = dest.cell.col
                    dir = dest.side.opposite()
                    segStartR = r.toFloat() - dir.dr * 0.55f
                    segStartC = c.toFloat() - dir.dc * 0.55f
                } else {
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
                        usedPortalIds = usedPortalIds
                    )
                }
            }
        }

        return RayTraceResult(isClear = false, isCycle = true, segments = segments)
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
     * Frozen tiles cannot launch. For linked twins, ALL rays must be clear.
     */
    fun evaluateGroup(
        size: Int,
        group: List<Tile>,
        allTiles: List<Tile>,
        portalMap: Map<PortalEndpoint, Pair<Int, PortalEndpoint>>
    ): Map<Int, RayTraceResult> {
        val occupied = allTiles.associateBy { it.pos }
        val results = LinkedHashMap<Int, RayTraceResult>(group.size)
        for (tile in group) {
            results[tile.id] = traceRay(size, tile.pos, tile.direction, occupied, portalMap)
        }
        return results
    }

    /**
     * Applies orthogonal ice melting after [clearedPositions] leave the board.
     */
    fun meltAdjacentIce(tiles: List<Tile>, clearedPositions: Collection<CellPos>): Pair<List<Tile>, List<CellPos>> {
        val melted = ArrayList<CellPos>()
        val clearedSet = clearedPositions.toHashSet()
        val updated = tiles.map { tile ->
            if (!tile.isFrozen) {
                tile
            } else {
                val neighborCleared = Direction.entries.any { d ->
                    CellPos(tile.row + d.dr, tile.col + d.dc) in clearedSet
                }
                if (neighborCleared) {
                    melted.add(tile.pos)
                    tile.copy(iceLayers = (tile.iceLayers - 1).coerceAtLeast(0))
                } else {
                    tile
                }
            }
        }
        return updated to melted
    }

    /**
     * Deterministic greedy forward solver.
     * Because valid moves strictly remove blockers and melt ice (monotonic confluence),
     * if any solution exists this solver is guaranteed to find one.
     */
    fun solveForward(
        size: Int,
        tiles: List<Tile>,
        portals: List<PortalPair>
    ): List<Int>? {
        val portalMap = buildPortalMap(portals)
        val remaining = LinkedHashMap<CellPos, Tile>(tiles.size)
        for (t in tiles) remaining[t.pos] = t

        val order = ArrayList<Int>(tiles.size)

        while (remaining.isNotEmpty()) {
            val visitedGroups = HashSet<Int>()
            val candidates = ArrayList<List<Tile>>(remaining.size)

            val sortedValues = remaining.values.sortedWith(compareBy({ it.row }, { it.col }))
            val twinsByGroup = sortedValues
                .filter { it.linkGroupId != null }
                .groupBy { it.linkGroupId!! }
            for (tile in sortedValues) {
                val gid = tile.linkGroupId
                if (gid != null) {
                    if (visitedGroups.add(gid)) {
                        candidates.add(twinsByGroup[gid].orEmpty())
                    }
                } else {
                    candidates.add(listOf(tile))
                }
            }

            var clearedGroup: List<Tile>? = null
            for (group in candidates) {
                if (group.any { it.isFrozen }) continue
                val allClear = group.all { t ->
                    traceRay(size, t.pos, t.direction, remaining, portalMap).isClear
                }
                if (allClear) {
                    clearedGroup = group
                    break
                }
            }

            if (clearedGroup == null) return null

            val clearedPositions = clearedGroup.map { it.pos }
            for (t in clearedGroup) {
                remaining.remove(t.pos)
                order.add(t.id)
            }

            for (pos in clearedPositions) {
                for (d in Direction.entries) {
                    val adj = CellPos(pos.row + d.dr, pos.col + d.dc)
                    val adjTile = remaining[adj]
                    if (adjTile != null && adjTile.isFrozen) {
                        remaining[adj] = adjTile.copy(iceLayers = adjTile.iceLayers - 1)
                    }
                }
            }
        }

        return order
    }

    fun countAvailableMoves(
        size: Int,
        tiles: List<Tile>,
        portals: List<PortalPair>
    ): Int {
        val portalMap = buildPortalMap(portals)
        val occupied = tiles.associateBy { it.pos }
        val seenGroups = HashSet<Int>()
        var moves = 0

        for (tile in tiles) {
            val gid = tile.linkGroupId
            val group = if (gid != null) {
                if (!seenGroups.add(gid)) continue
                tiles.filter { it.linkGroupId == gid }
            } else {
                listOf(tile)
            }
            if (group.any { it.isFrozen }) continue
            if (group.all { traceRay(size, it.pos, it.direction, occupied, portalMap).isClear }) {
                moves++
            }
        }
        return moves
    }

    /**
     * Finds a guaranteed-clear tile (or twin pair lead tile) for the Hint button.
     */
    fun findNextHintTileId(
        size: Int,
        tiles: List<Tile>,
        portals: List<PortalPair>
    ): Int? {
        val solution = solveForward(size, tiles, portals)
        return solution?.firstOrNull()
    }
}
