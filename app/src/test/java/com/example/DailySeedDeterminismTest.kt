package com.example

import com.example.domain.LevelGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.time.LocalDate

class DailySeedDeterminismTest {

    @Test
    fun sameDate_producesIdenticalPuzzleBoard() {
        val date = LocalDate.of(2026, 12, 25)
        val first = LevelGenerator.generateDaily(date)
        val second = LevelGenerator.generateDaily(date)

        assertEquals(first.levelNumber, second.levelNumber)
        assertEquals(first.displayNumber, second.displayNumber)
        assertEquals(first.size, second.size)
        assertEquals(first.mask, second.mask)
        assertEquals(first.portals, second.portals)
        assertEquals(first.initialTiles, second.initialTiles)
        assertEquals(first.initialSolutionOrder, second.initialSolutionOrder)
    }

    @Test
    fun differentDates_produceDifferentSeedsAndBoards() {
        val d1 = LocalDate.of(2026, 12, 25)
        val d2 = LocalDate.of(2026, 12, 26)
        val p1 = LevelGenerator.generateDaily(d1)
        val p2 = LevelGenerator.generateDaily(d2)

        assertEquals(20261225, p1.levelNumber)
        assertEquals(20261226, p2.levelNumber)
        assertEquals(p1.displayNumber + 1, p2.displayNumber)
        assertNotEquals(p1.initialTiles, p2.initialTiles)
    }
}
