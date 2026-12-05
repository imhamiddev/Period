package dev.imhamid.period.house

import dev.imhamid.period.data.HousePlan
import dev.imhamid.period.data.HouseWorld
import dev.imhamid.period.data.RoomState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The map of plots: what can be bought, where walls stand, where pieces fit. */
class HouseWorldTest {
    private val one = HousePlan.single()
    private val four = HousePlan(mapOf("0,0" to "hall", "0,1" to "bedroom", "1,0" to "yard", "1,1" to "kitchen"))

    @Test
    fun `a new home is one hall and can grow to its neighbours`() {
        assertTrue(one.indoor(0, 0))
        assertFalse(one.owns(1, 0))
        assertEquals(listOf(1 to 0, 0 to 1), one.expandable())
    }

    @Test
    fun `land is bought next to land you own, never inside the map's edge`() {
        assertEquals(setOf(2 to 0, 2 to 1, 0 to 2, 1 to 2), four.expandable().toSet())
        val corner = HousePlan(mapOf("4,4" to "yard"))
        assertEquals(setOf(3 to 4, 4 to 3), corner.expandable().toSet())
    }

    @Test
    fun `land price grows with the plots you own`() {
        assertEquals(80, HouseWorld.plotPrice(1, 80, 20))
        assertEquals(140, HouseWorld.plotPrice(4, 80, 20))
        assertEquals(80 + 20 * 24, HouseWorld.plotPrice(25, 80, 20))
    }

    @Test
    fun `plot keys parse only inside the 5 by 5 map`() {
        assertEquals(4 to 4, HouseWorld.parse("4,4"))
        assertNull(HouseWorld.parse("5,0"))
        assertNull(HouseWorld.parse("-1,0"))
        assertNull(HouseWorld.parse("a"))
        assertEquals(0 to 1, HouseWorld.plotOf(7.9, 8.0))
    }

    @Test
    fun `floor pieces must lie inside one owned plot`() {
        assertTrue(HouseWorld.fitsInPlot(one, 0.0, 0.0, 3.0, 1.0))
        assertFalse("sticks out of the room", HouseWorld.fitsInPlot(one, 6.0, 0.0, 3.0, 1.0))
        assertFalse("plot not owned", HouseWorld.fitsInPlot(one, 8.0, 0.0, 1.0, 1.0))
        assertTrue(HouseWorld.fitsInPlot(four, 9.0, 1.0, 2.0, 3.0))
        assertFalse("crosses into the next plot", HouseWorld.fitsInPlot(four, 7.0, 1.0, 2.0, 1.0))
    }

    @Test
    fun `pieces of homes made before the map still sit on a wall`() {
        assertNotNull(HouseWorld.wallSpotFor(one, 3.5, 0.0, 0, 1))   // frame on the back wall
        assertNotNull(HouseWorld.wallSpotFor(one, 0.0, 2.5, 90, 1))  // piece on the left wall
        assertNull(HouseWorld.wallSpotFor(one, 3.5, 0.0, 0, 2))      // would start between two cells
        assertNull(HouseWorld.wallSpotFor(one, 7.5, 0.0, 0, 2))      // sticks out past the wall's end
        assertNull(HouseWorld.wallSpotFor(one, 3.5, 1.0, 0, 1))      // not on the wall line
    }

    @Test
    fun `walls between rooms are full walls that take pieces, bare land has no wall`() {
        assertTrue(four.hasOuterWall(0, 0, 0) && four.hasOuterWall(0, 0, 1))
        assertTrue(four.hasPartition(0, 1, 0) && four.hasOuterWall(0, 1, 1))
        assertTrue("an inner room has no outer wall", four.hasPartition(1, 1, 0) && four.hasPartition(1, 1, 1))
        assertTrue(four.hasWall(0, 1, 0) && four.hasWall(1, 1, 1))
        assertFalse("bare land has no wall", four.hasWall(1, 0, 0))
        assertTrue(four.hasFence(1, 0, 0))
        assertFalse(four.hasFence(1, 0, 1))
        // the wall between hall (0,0) and bedroom (0,1) hangs pieces on the bedroom side
        assertEquals(0 to 1, HouseWorld.wallSpotFor(four, 3.5, 8.0, 0, 1)?.let { it.c to it.r })
        assertEquals(0 to 1, HouseWorld.wallSpotFor(four, 0.0, 11.5, 90, 1)?.let { it.c to it.r })
        assertNull("no wall in front of bare land", HouseWorld.wallSpotFor(four, 11.5, 0.0, 0, 1))
    }

    @Test
    fun `merged plots lose the wall between them`() {
        val merged = HousePlan(mapOf("0,0" to "hall", "0,1" to "bedroom"), setOf("0,1,0"))
        assertTrue(merged.joined(0, 1, 0))
        assertFalse(merged.hasPartition(0, 1, 0))
        assertFalse(merged.hasWall(0, 1, 0))
        assertNull(HouseWorld.wallSpotFor(merged, 3.5, 8.0, 0, 1))
        // a bed may now lie across the seam, but not out of the merged space
        assertTrue(HouseWorld.fitsInPlot(merged, 2.0, 6.0, 2.0, 3.0))
        assertFalse(HouseWorld.fitsInPlot(four, 2.0, 6.0, 2.0, 3.0))
        assertFalse(HouseWorld.fitsInPlot(merged, 7.0, 6.0, 2.0, 3.0))
    }

    @Test
    fun `a piece across four merged plots needs every seam merged`() {
        val types = mapOf("0,0" to "hall", "1,0" to "hall", "0,1" to "hall", "1,1" to "hall")
        val some = HousePlan(types, setOf("1,0,1", "0,1,0"))
        assertFalse("the seam between (1,0) and (1,1) is still a wall", HouseWorld.fitsInPlot(some, 7.0, 7.0, 2.0, 2.0))
        val all = HousePlan(types, setOf("1,0,1", "0,1,0", "1,1,0", "1,1,1"))
        assertTrue(HouseWorld.fitsInPlot(all, 7.0, 7.0, 2.0, 2.0))
    }

    @Test
    fun `only rooms merge with rooms and land with land`() {
        assertTrue(four.canMerge(0, 1, 0))        // hall - bedroom
        assertFalse(four.canMerge(1, 1, 0))       // kitchen - bare land
        assertFalse(four.canMerge(0, 0, 0))       // nothing behind the hall
        assertEquals(setOf(Triple(0, 1, 0)), four.mergeOptions(0, 0).map { Triple(it.c, it.r, it.side) }.toSet())
        assertEquals(setOf(Triple(1, 1, 1)), four.mergeOptions(1, 1).map { Triple(it.c, it.r, it.side) }.toSet())
    }

    @Test
    fun `the plan reads the merge flags the server sends`() {
        val rooms = mapOf(
            "0,0" to RoomState("hall"),
            "0,1" to RoomState("bedroom", mn = true),
            "1,1" to RoomState("kitchen", mw = true),
        )
        val plan = HousePlan.of(rooms)
        assertTrue(plan.joined(0, 1, 0))
        assertTrue(plan.joined(1, 1, 1))
        assertFalse(plan.joined(0, 1, 1))
    }

    @Test
    fun `the view box covers the plots and the land next to them`() {
        assertEquals(listOf(0, 0, 3, 3), four.viewBox().toList())
        assertEquals(listOf(0, 0, 2, 2), one.viewBox().toList())
    }
}
