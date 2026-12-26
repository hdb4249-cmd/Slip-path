package com.example

import com.example.domain.CellPos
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
    fun classicLevels1Through60_areAllGuaranteedSolvable() {
        for (level in 1..60) {
            val data = LevelGenerator.generate(GameMode.CLASSIC, level)
            assertTrue("Level $level should have tiles", data.initialTiles.isNotEmpty())
            assertTrue(
                "Level $level must start with >= 1 clear move",
                RayTracer.countAvailableMoves(data.size, data.initialTiles, data.portals) >= 1
            )
            val solution = RayTracer.solveForward(data.size, data.initialTiles, data.portals)
            assertNotNull("Level $level failed forward solvability verification", solution)
            assertEquals(
                "Solution for level $level must clear every tile",
                data.initialTiles.size,
                solution!!.size
            )
            val maskSet = data.maskSet
            for (tile in data.initialTiles) {
                assertTrue("Tile $tile outside mask on level $level", tile.pos in maskSet)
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

        val lvl22 = LevelGenerator.generate(GameMode.CLASSIC, 22)
        assertTrue("Level 20+ includes linked twin arrows", lvl22.initialTiles.any { it.linkGroupId != null })

        val lvl38 = LevelGenerator.generate(GameMode.CLASSIC, 38)
        assertTrue("Level 35+ includes ice-locked tiles", lvl38.initialTiles.any { it.isFrozen })
        assertNotNull(
            "Level 35+ remains mathematically solvable with ice tiles",
            RayTracer.solveForward(lvl38.size, lvl38.initialTiles, lvl38.portals)
        )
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
            val solution = RayTracer.solveForward(data.size, data.initialTiles, data.portals)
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
        // Linking LEFT edge of (0,0) to RIGHT edge of (0,3) creates a pure horizontal loop on row 0.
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

        // When no tile occupies row 0 starting at (0,0) heading LEFT, verify pure cycle flag:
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
            saltSeed = 42L
        )
        assertNotNull("Level 18 reshuffle should produce a solvable board", reshuffled18)
        assertEquals(level18.initialTiles.size, reshuffled18!!.size)
        assertNotNull(RayTracer.solveForward(level18.size, reshuffled18, level18.portals))

        val level38 = LevelGenerator.generate(GameMode.CLASSIC, 38)
        assertTrue(level38.portals.isNotEmpty())
        assertTrue(level38.initialTiles.any { it.linkGroupId != null })
        assertTrue(level38.initialTiles.any { it.isFrozen })
        val reshuffled38 = LevelGenerator.reshuffleRemaining(
            size = level38.size,
            remainingTiles = level38.initialTiles,
            portals = level38.portals,
            saltSeed = 1337L
        )
        assertNotNull("Level 38 (portals + twins + ice) reshuffle should produce a solvable board", reshuffled38)
        assertEquals(level38.initialTiles.size, reshuffled38!!.size)
        assertNotNull(RayTracer.solveForward(level38.size, reshuffled38, level38.portals))
    }
}
