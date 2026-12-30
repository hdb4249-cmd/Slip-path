package com.example

import com.example.domain.BoardMask
import com.example.domain.CellPos
import com.example.domain.Deflector
import com.example.domain.DeflectorType
import com.example.domain.Direction
import com.example.domain.GameMode
import com.example.domain.LevelGenerator
import com.example.domain.PortalEndpoint
import com.example.domain.PortalPair
import com.example.domain.RayTracer
import com.example.domain.Tile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class LevelGeneratorTest {

    @Test
    fun classicLevels1Through80_areAllGuaranteedSolvable() {
        for (level in 1..80) {
            val data = LevelGenerator.generate(GameMode.CLASSIC, level)
            val maskSet = data.maskSet
            val wallSet = data.wallSet
            val deflectorMap = data.deflectorMap
            assertTrue("Level $level should have tiles", data.initialTiles.isNotEmpty())
            assertTrue(
                "Level $level must start with >= 1 clear move",
                RayTracer.countAvailableMoves(data.size, data.initialTiles, data.portals, maskSet, wallSet, deflectorMap) >= 1
            )
            val solution = RayTracer.solve(data.size, data.initialTiles, data.portals, maskSet, wallSet, deflectorMap)
            assertNotNull("Level $level failed solvability verification", solution)
            assertEquals(
                "Solution for level $level must clear every tile",
                data.initialTiles.size,
                solution!!.size
            )
            for (tile in data.initialTiles) {
                assertTrue("Tile $tile outside mask on level $level", tile.pos in maskSet)
                assertFalse("Tile $tile overlaps wall on level $level", tile.pos in wallSet)
                assertFalse("Tile $tile overlaps deflector on level $level", tile.pos in deflectorMap)
            }
        }
    }

    @Test
    fun progressiveTwists_appearAtExpectedMilestones() {
        val lvl5 = LevelGenerator.generate(GameMode.CLASSIC, 5)
        assertTrue("Intro levels have no portals", lvl5.portals.isEmpty())
        assertTrue("Intro levels have no twins", lvl5.initialTiles.none { it.linkGroupId != null })
        assertTrue("Intro levels have no ice", lvl5.initialTiles.none { it.isFrozen })

        val lvl12 = LevelGenerator.generate(GameMode.CLASSIC, 12)
        assertTrue("Level 11+ includes portals", lvl12.portals.isNotEmpty())

        val lvl18 = LevelGenerator.generate(GameMode.CLASSIC, 18)
        assertTrue("Level 15+ includes deflectors", lvl18.deflectors.isNotEmpty())

        val lvl22 = LevelGenerator.generate(GameMode.CLASSIC, 22)
        assertTrue("Level 20+ includes linked twin arrows", lvl22.initialTiles.any { it.linkGroupId != null })

        val lvl30 = LevelGenerator.generate(GameMode.CLASSIC, 30)
        assertTrue("Level 28+ includes key/lock tiles", lvl30.initialTiles.any { it.isLocked && it.keyId == null } &&
            lvl30.initialTiles.any { it.keyId != null })

        val lvl38 = LevelGenerator.generate(GameMode.CLASSIC, 38)
        assertTrue("Level 35+ includes ice-locked tiles", lvl38.initialTiles.any { it.isFrozen })
        assertNotNull(
            "Level 35+ remains mathematically solvable with ice tiles",
            RayTracer.solve(lvl38.size, lvl38.initialTiles, lvl38.portals, lvl38.maskSet, lvl38.wallSet, lvl38.deflectorMap)
        )

        val lvl45 = LevelGenerator.generate(GameMode.CLASSIC, 45)
        assertTrue("Level 40+ includes spinners", lvl45.initialTiles.any { it.rotateOnNeighborClear })
    }

    @Test
    fun midGameLevels_areTighterThanLegacyTrivialBoards() {
        var totalOpenRatio = 0.0
        var count = 0
        for (level in 15..55) {
            val data = LevelGenerator.generate(GameMode.CLASSIC, level)
            val twins = data.initialTiles.count { it.linkGroupId != null } / 2
            val groups = (data.initialTiles.size - twins).coerceAtLeast(1)
            val moves = RayTracer.countAvailableMoves(
                data.size, data.initialTiles, data.portals, data.maskSet, data.wallSet, data.deflectorMap
            )
            totalOpenRatio += moves.toDouble() / groups
            count++
        }
        val avgOpen = totalOpenRatio / count
        assertTrue("Expected avg Turn-1 open ratio <= 0.34, got $avgOpen", avgOpen <= 0.34)
    }

    @Test
    fun dailyMonthBoundary_alternatesSizeUsingMonotonicDayCounter() {
        val dec31 = LevelGenerator.generateDaily(LocalDate.of(2026, 12, 31))
        val jan01 = LevelGenerator.generateDaily(LocalDate.of(2027, 1, 1))
        assertTrue(
            "Adjacent days across month boundary should alternate board size (dec31=${dec31.size}, jan01=${jan01.size})",
            dec31.size != jan01.size
        )
    }

    @Test
    fun dailyPuzzlesFor30ConsecutiveDays_areAllGuaranteedSolvable() {
        val start = LocalDate.of(2026, 12, 1)
        for (offset in 0 until 30) {
            val date = start.plusDays(offset.toLong())
            val data = LevelGenerator.generateDaily(date)
            val solution = RayTracer.solve(data.size, data.initialTiles, data.portals, data.maskSet, data.wallSet, data.deflectorMap)
            assertNotNull("Daily puzzle for $date failed solvability check", solution)
            assertEquals(data.initialTiles.size, solution!!.size)
        }
    }

    @Test
    fun portalRayTracing_warpsCleanlyAndDetectsCycles() {
        val portal = PortalPair(
            pairId = 0,
            a = PortalEndpoint(CellPos(0, 0), Direction.LEFT),
            b = PortalEndpoint(CellPos(2, 0), Direction.LEFT)
        )
        val portalMap = RayTracer.buildPortalMap(listOf(portal))
        val selfCycleTile = Tile(1, 0, 0, Direction.LEFT)
        val result = RayTracer.traceRay(
            size = 4,
            start = selfCycleTile.pos,
            direction = selfCycleTile.direction,
            occupied = mapOf(selfCycleTile.pos to selfCycleTile),
            portalMap = portalMap
        )
        assertTrue("Warp ray should exit cleanly when row 2 is open", result.isClear)
        assertEquals(listOf(0), result.usedPortalIds)

        // Block portal exit cell
        val blocker = Tile(2, 2, 0, Direction.RIGHT)
        val blockedResult = RayTracer.traceRay(
            size = 4,
            start = selfCycleTile.pos,
            direction = selfCycleTile.direction,
            occupied = mapOf(selfCycleTile.pos to selfCycleTile, blocker.pos to blocker),
            portalMap = portalMap
        )
        assertFalse("Warp ray must be blocked when destination cell is occupied", blockedResult.isClear)
        assertEquals(blocker.pos, blockedResult.blockerPos)
    }

    @Test
    fun portalRayTracing_detectsInfiniteLoopCycle() {
        val cyclePortal = PortalPair(
            pairId = 0,
            a = PortalEndpoint(CellPos(0, 0), Direction.LEFT),
            b = PortalEndpoint(CellPos(0, 3), Direction.RIGHT)
        )
        val portalMap = RayTracer.buildPortalMap(listOf(cyclePortal))
        val loopingTile = Tile(1, 0, 1, Direction.LEFT)
        val result = RayTracer.traceRay(
            size = 4,
            start = loopingTile.pos,
            direction = loopingTile.direction,
            occupied = mapOf(loopingTile.pos to loopingTile),
            portalMap = portalMap
        )
        assertFalse("Infinite portal loop must not be clear", result.isClear)
        assertTrue("Infinite portal loop must report isCycle = true", result.isCycle || result.blockerPos == loopingTile.pos)

        val emptyRowResult = RayTracer.traceRay(
            size = 4,
            start = CellPos(0, 2),
            direction = Direction.LEFT,
            occupied = emptyMap(),
            portalMap = portalMap
        )
        assertFalse("Unobstructed infinite portal loop must not be clear", emptyRowResult.isClear)
        assertTrue("Unobstructed infinite portal loop must return isCycle = true", emptyRowResult.isCycle)
    }

    @Test
    fun deflectorMirror_bouncesRayAndDetectsMirrorLoop() {
        val slash = Deflector(CellPos(1, 3), DeflectorType.SLASH) // RIGHT -> UP
        val deflectorMap = mapOf(slash.cell to slash.type)
        val tile = Tile(1, 1, 0, Direction.RIGHT)
        val clearRes = RayTracer.traceRay(
            size = 5,
            start = tile.pos,
            direction = tile.direction,
            occupied = mapOf(tile.pos to tile),
            portalMap = emptyMap(),
            deflectors = deflectorMap
        )
        assertTrue("Deflected ray heading UP from (1,3) should exit cleanly", clearRes.isClear)
        assertEquals(listOf(CellPos(1, 3)), clearRes.bouncedDeflectors)

        val blocker = Tile(2, 0, 3, Direction.LEFT)
        val blockedRes = RayTracer.traceRay(
            size = 5,
            start = tile.pos,
            direction = tile.direction,
            occupied = mapOf(tile.pos to tile, blocker.pos to blocker),
            portalMap = emptyMap(),
            deflectors = deflectorMap
        )
        assertFalse("Deflected ray must be blocked by tile above mirror", blockedRes.isClear)
        assertEquals(blocker.pos, blockedRes.blockerPos)
    }

    @Test
    fun ringInteriorHole_blocksRayUnlessPortalAttached() {
        val size = 6
        val maskCells = LevelGenerator.buildMask(size, BoardMask.RING).toHashSet()
        // Center hole on 6x6 RING is (2,2), (2,3), (3,2), (3,3)
        val solidWalls = RayTracer.computeSolidWalls(size, maskCells, emptySet())
        assertTrue(CellPos(2, 2) in solidWalls)

        val t = Tile(1, 2, 1, Direction.RIGHT)
        val blocked = RayTracer.traceRay(
            size = size,
            start = t.pos,
            direction = t.direction,
            occupied = mapOf(t.pos to t),
            portalMap = emptyMap(),
            maskCells = maskCells
        )
        assertFalse("Interior ring hole must block ray", blocked.isClear)
        assertTrue("Interior ring hole must set hitWall = true", blocked.hitWall)

        val interiorPortal = PortalPair(
            pairId = 0,
            a = PortalEndpoint(CellPos(2, 1), Direction.RIGHT),
            b = PortalEndpoint(CellPos(0, 5), Direction.RIGHT)
        )
        val warped = RayTracer.traceRay(
            size = size,
            start = t.pos,
            direction = t.direction,
            occupied = mapOf(t.pos to t),
            portalMap = RayTracer.buildPortalMap(listOf(interiorPortal)),
            maskCells = maskCells
        )
        assertTrue("Interior portal on ring hole edge must warp cleanly", warped.isClear)
        assertEquals(listOf(0), warped.usedPortalIds)
    }

    @Test
    fun spinnerBacktrackingSolver_unlocksAndFindsOrderSensitiveSolution() {
        // Tile 1 (spinner) faces LEFT into blocker Tile 2; clearing Tile 2 rotates Tile 1 CW from LEFT -> UP (clear!)
        val spinner = Tile(1, 2, 2, Direction.LEFT, rotateOnNeighborClear = true)
        val neighbor = Tile(2, 2, 1, Direction.LEFT)
        val solution = RayTracer.solve(size = 5, tiles = listOf(spinner, neighbor), portals = emptyList())
        assertNotNull("Spinner puzzle should be solvable when neighbor clears first", solution)
        assertEquals(listOf(2, 1), solution)
    }

    @Test
    fun keyUnlockAndMultiLayerIce_resolveCorrectly() {
        val key = Tile(1, 1, 1, Direction.UP, keyId = 7)
        val lock = Tile(2, 2, 2, Direction.RIGHT, lockId = 7)
        val frozen2 = Tile(3, 1, 2, Direction.UP, iceLayers = 2)
        val res1 = RayTracer.applyMoveEffects(listOf(lock, frozen2), listOf(key))
        assertEquals(listOf(CellPos(1, 2)), res1.meltedPositions)
        assertEquals(listOf(CellPos(2, 2)), res1.unlockedPositions)
        assertFalse(res1.updatedTiles.first { it.id == 2 }.isLocked)
        assertEquals(1, res1.updatedTiles.first { it.id == 3 }.iceLayers)
    }

    @Test
    fun meltAdjacentIce_onlyMeltsOrthogonalNeighbors() {
        val frozenOrth = Tile(1, 1, 2, Direction.UP, iceLayers = 1)
        val frozenDiag = Tile(2, 2, 2, Direction.DOWN, iceLayers = 1)
        val (updated, melted) = RayTracer.meltAdjacentIce(
            tiles = listOf(frozenOrth, frozenDiag),
            clearedPositions = listOf(CellPos(1, 1))
        )
        assertEquals(listOf(CellPos(1, 2)), melted)
        assertFalse(updated.first { it.id == 1 }.isFrozen)
        assertTrue(updated.first { it.id == 2 }.isFrozen)
    }

    @Test
    fun reshuffleRemaining_preservesSolvability() {
        val level18 = LevelGenerator.generate(GameMode.CLASSIC, 18)
        val reshuffled18 = LevelGenerator.reshuffleRemaining(
            size = level18.size,
            remainingTiles = level18.initialTiles,
            portals = level18.portals,
            saltSeed = 42L,
            maskCells = level18.maskSet,
            wallCells = level18.wallSet,
            deflectors = level18.deflectorMap
        )
        assertNotNull("Level 18 reshuffle should produce a solvable board", reshuffled18)
        assertEquals(level18.initialTiles.size, reshuffled18!!.size)
        assertNotNull(RayTracer.solve(level18.size, reshuffled18, level18.portals, level18.maskSet, level18.wallSet, level18.deflectorMap))

        val level45 = LevelGenerator.generate(GameMode.CLASSIC, 45)
        val reshuffled45 = LevelGenerator.reshuffleRemaining(
            size = level45.size,
            remainingTiles = level45.initialTiles,
            portals = level45.portals,
            saltSeed = 1337L,
            maskCells = level45.maskSet,
            wallCells = level45.wallSet,
            deflectors = level45.deflectorMap
        )
        assertNotNull("Level 45 (all mechanics) reshuffle should produce a solvable board", reshuffled45)
        assertEquals(level45.initialTiles.size, reshuffled45!!.size)
        assertNotNull(RayTracer.solve(level45.size, reshuffled45, level45.portals, level45.maskSet, level45.wallSet, level45.deflectorMap))
    }

    @Test
    fun directionCwIndex_matchesRotateCWSteps() {
        for (start in Direction.entries) {
            var cur = start
            for (steps in 0 until 4) {
                val delta = ((cur.cwIndex() - start.cwIndex()) + 4) % 4
                assertEquals("CW delta from $start to $cur", steps, delta)
                cur = cur.rotateCW()
            }
        }
    }

    @Test
    fun portalExitIntoDeflector_reflectsRayCleanly() {
        // Exit LEFT from (0,0) -> warp to (2,0) entering rightward -> hit SLASH "/" mirror at (2,0) -> reflect UP
        val portal = PortalPair(
            pairId = 0,
            a = PortalEndpoint(CellPos(0, 0), Direction.LEFT),
            b = PortalEndpoint(CellPos(2, 0), Direction.LEFT)
        )
        val mirror = Deflector(CellPos(2, 0), DeflectorType.SLASH) // RIGHT -> UP
        val tile = Tile(1, 0, 0, Direction.LEFT)
        val blocker = Tile(2, 1, 0, Direction.RIGHT)
        val blockedRes = RayTracer.traceRay(
            size = 4,
            start = tile.pos,
            direction = tile.direction,
            occupied = mapOf(tile.pos to tile, blocker.pos to blocker),
            portalMap = RayTracer.buildPortalMap(listOf(portal)),
            deflectors = mapOf(mirror.cell to mirror.type)
        )
        assertFalse("Ray exiting portal onto '/' mirror heading RIGHT must reflect UP into blocker", blockedRes.isClear)
        assertEquals(blocker.pos, blockedRes.blockerPos)
        assertEquals(listOf(CellPos(2, 0)), blockedRes.bouncedDeflectors)
    }

    @Test
    fun directionClockwiseStepsAndRotatedSteps_matchTrueRotation() {
        assertEquals(1, Direction.UP.clockwiseStepsTo(Direction.RIGHT))
        assertEquals(2, Direction.UP.clockwiseStepsTo(Direction.DOWN))
        assertEquals(3, Direction.UP.clockwiseStepsTo(Direction.LEFT))
        assertEquals(2, Direction.RIGHT.clockwiseStepsTo(Direction.LEFT))
        assertEquals(2, Direction.DOWN.clockwiseStepsTo(Direction.UP))

        // Twin pair clearing 2 orthogonal neighbors of a spinner rotates it 180° CW (2 steps)
        val spinner = Tile(1, 1, 1, Direction.UP, rotateOnNeighborClear = true)
        val n1 = Tile(2, 0, 1, Direction.UP)
        val n2 = Tile(3, 1, 2, Direction.RIGHT)
        val res = RayTracer.applyMoveEffects(listOf(spinner), listOf(n1, n2))
        assertEquals(Direction.DOWN, res.updatedTiles.single().direction)
        assertEquals(2, res.rotatedSteps[CellPos(1, 1)])
    }
}
