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
        assertNotNull(
            "Level 35+ remains mathematically solvable with ice tiles",
            RayTracer.solveForward(lvl38.size, lvl38.initialTiles, lvl38.portals)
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
        val level = LevelGenerator.generate(GameMode.CLASSIC, 18)
        val reshuffled = LevelGenerator.reshuffleRemaining(
            size = level.size,
            remainingTiles = level.initialTiles,
            portals = level.portals,
            saltSeed = 42L
        )
        if (reshuffled != null) {
            assertEquals(level.initialTiles.size, reshuffled.size)
            assertNotNull(RayTracer.solveForward(level.size, reshuffled, level.portals))
        }
    }
}
