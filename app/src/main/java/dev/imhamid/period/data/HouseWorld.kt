package dev.imhamid.period.data

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * The shared home is a [GRID] x [GRID] map of plots, every plot [PLOT] x [PLOT] cells. A plot is bare land (`yard`)
 * or a built room (hall, bedroom, kitchen, ...). Placed pieces use world cells: plot (c, r) covers
 * x in [c*PLOT, (c+1)*PLOT) and z in [r*PLOT, (r+1)*PLOT). The first room is plot 0,0, so homes made before
 * the map existed keep working unchanged.
 *
 * This file has no Android or Compose code, so it is easy to test (HouseWorldTest).
 */
object HouseWorld {
    const val PLOT = 8
    const val GRID = 5
    const val CELLS = PLOT * GRID
    const val YARD = "yard"

    /** Old doorway cells of the low partition (kept for the tests of older versions; walls between rooms are full now). */
    const val DOOR_FROM = 3
    const val DOOR_TO = 5

    fun key(c: Int, r: Int) = "$c,$r"

    fun parse(key: String): Pair<Int, Int>? {
        val p = key.split(",")
        if (p.size != 2) return null
        val c = p[0].toIntOrNull() ?: return null
        val r = p[1].toIntOrNull() ?: return null
        return if (inGrid(c, r)) c to r else null
    }

    fun inGrid(c: Int, r: Int) = c in 0 until GRID && r in 0 until GRID

    /** Land price: the second plot costs [base], every later one [step] more. */
    fun plotPrice(owned: Int, base: Int, step: Int): Int = base + step * max(0, owned - 1)

    /** Which plot a world point belongs to (points on the far edge belong to the next plot). */
    fun plotOf(x: Double, z: Double): Pair<Int, Int> = floor(x / PLOT + 1e-9).toInt() to floor(z / PLOT + 1e-9).toInt()

    private fun isInt(v: Double) = abs(v - Math.rint(v)) < 1e-6

    /**
     * A floor piece covering x0..x0+dw, z0..z0+dd must lie inside owned land. It may reach into a neighbouring plot only
     * when every plot it touches is owned and the plots it crosses are merged (HousePlan.joined).
     */
    fun fitsInPlot(plan: HousePlan, x0: Double, z0: Double, dw: Double, dd: Double): Boolean {
        val e = 1e-6
        if (dw <= 0 || dd <= 0 || x0 < -e || z0 < -e || x0 + dw > CELLS + e || z0 + dd > CELLS + e) return false
        val c0 = floor((x0 + e) / PLOT).toInt(); val c1 = floor((x0 + dw - e) / PLOT).toInt()
        val r0 = floor((z0 + e) / PLOT).toInt(); val r1 = floor((z0 + dd - e) / PLOT).toInt()
        for (c in c0..c1) for (r in r0..r1) {
            if (!plan.owns(c, r)) return false
            if (c > c0 && !plan.joined(c, r, 1)) return false
            if (r > r0 && !plan.joined(c, r, 0)) return false
        }
        return true
    }

    /**
     * Where a wall piece of width [w] stands: rotation 0 hangs on the back wall (z = r*PLOT, running along x),
     * 90 on the left wall (x = c*PLOT, running along z). Null when there is no hangable wall there.
     */
    fun wallSpotFor(plan: HousePlan, x: Double, z: Double, rot: Int, w: Int): WallSpot? {
        if (rot != 0 && rot != 90) return null
        val back = rot == 0
        val along = if (back) x else z
        val line = if (back) z else x
        if (!isInt(line / PLOT)) return null
        val lineIdx = Math.rint(line / PLOT).toInt()
        val a0 = along - w / 2.0
        if (!isInt(a0)) return null
        val segIdx = floor(along / PLOT + 1e-9).toInt()
        val spot = if (back) WallSpot(segIdx, lineIdx, 0) else WallSpot(lineIdx, segIdx, 1)
        if (!plan.hasWall(spot.c, spot.r, spot.side)) return null
        val start = spot.start().toDouble()
        if (a0 < start - 1e-6 || a0 + w > start + PLOT + 1e-6) return null
        return spot
    }
}

/** A merge or split that can be done from a plot: the wall of plot ([c], [r]) on [side] is shared with [other]. */
data class MergeOption(val c: Int, val r: Int, val side: Int, val other: Pair<Int, Int>, val merged: Boolean)

/** One wall of a room that pieces can hang on. side 0 = back wall (north edge, along x), 1 = left wall (west edge, along z). */
data class WallSpot(val c: Int, val r: Int, val side: Int) {
    /** First cell of this wall in world coordinates (along its own axis). */
    fun start(): Int = if (side == 0) c * HouseWorld.PLOT else r * HouseWorld.PLOT

    /** The fixed coordinate of the wall line. */
    fun line(): Int = if (side == 0) r * HouseWorld.PLOT else c * HouseWorld.PLOT

    /** Rotation value stored for a piece hanging here. */
    fun rot(): Int = if (side == 0) 0 else 90
}

/**
 * What is built where: plot key -> plot type, plus which neighbouring plots are merged (key "c,r,side": the wall of plot
 * (c, r) on [side] 0 = back / 1 = left is gone). Walls and expansion spots all derive from it.
 */
class HousePlan(private val types: Map<String, String>, private val joins: Set<String> = emptySet()) {
    fun type(c: Int, r: Int): String? = types[HouseWorld.key(c, r)]
    fun owns(c: Int, r: Int): Boolean = type(c, r) != null
    fun indoor(c: Int, r: Int): Boolean = type(c, r).let { it != null && it != HouseWorld.YARD }
    val count: Int get() = types.size

    /** Owned plots in drawing order (far to near). */
    fun owned(): List<Pair<Int, Int>> =
        types.keys.mapNotNull { HouseWorld.parse(it) }.sortedWith(compareBy({ it.first + it.second }, { it.second }))

    /** Land you can still buy: inside the map, free, and touching an owned plot. */
    fun expandable(): List<Pair<Int, Int>> {
        val out = LinkedHashSet<Pair<Int, Int>>()
        for ((c, r) in owned()) for ((dc, dr) in NEIGH) {
            val nc = c + dc; val nr = r + dr
            if (HouseWorld.inGrid(nc, nr) && !owns(nc, nr)) out.add(nc to nr)
        }
        return out.sortedWith(compareBy({ it.first + it.second }, { it.second }))
    }

    private fun behind(c: Int, r: Int, side: Int): Pair<Int, Int> = if (side == 0) c to r - 1 else c - 1 to r

    /** True when the wall of (c, r) on [side] has been merged away: both plots are one space. */
    fun joined(c: Int, r: Int, side: Int): Boolean = "$c,$r,$side" in joins

    /** A built room whose wall has nothing behind it: full height, pieces can hang on it. */
    fun hasOuterWall(c: Int, r: Int, side: Int): Boolean {
        if (!indoor(c, r)) return false
        val (bc, br) = behind(c, r, side)
        return !owns(bc, br)
    }

    /**
     * A built room whose wall has another plot behind it that is not merged with it. It is a full wall (the player can
     * make it low in the house settings, which is only a view setting).
     */
    fun hasPartition(c: Int, r: Int, side: Int): Boolean {
        if (!indoor(c, r) || joined(c, r, side)) return false
        val (bc, br) = behind(c, r, side)
        return owns(bc, br)
    }

    /** Any wall pieces can hang on: the outside wall of a room, or the wall between two rooms. */
    fun hasWall(c: Int, r: Int, side: Int): Boolean = hasOuterWall(c, r, side) || hasPartition(c, r, side)

    /** Bare land edge that gets a low garden fence: only where nothing is behind it. */
    fun hasFence(c: Int, r: Int, side: Int): Boolean {
        if (type(c, r) != HouseWorld.YARD) return false
        val (bc, br) = behind(c, r, side)
        return !owns(bc, br)
    }

    /** Every wall that pieces can hang on. */
    fun outerWalls(): List<WallSpot> = owned().flatMap { (c, r) ->
        listOf(0, 1).filter { hasWall(c, r, it) }.map { WallSpot(c, r, it) }
    }

    /** Can plots (c, r) and its neighbour behind it on [side] be merged? Rooms with rooms, land with land. */
    fun canMerge(c: Int, r: Int, side: Int): Boolean {
        val (bc, br) = behind(c, r, side)
        if (!owns(c, r) || !owns(bc, br)) return false
        return (type(c, r) == HouseWorld.YARD) == (type(bc, br) == HouseWorld.YARD)
    }

    /** The neighbours of (c, r) that can be merged with it: plot, side of the shared wall, and whether they already are. */
    fun mergeOptions(c: Int, r: Int): List<MergeOption> {
        val out = ArrayList<MergeOption>()
        // behind it (c, r-1) and left of it (c-1, r): the wall belongs to (c, r)
        if (canMerge(c, r, 0)) out.add(MergeOption(c, r, 0, c to r - 1, joined(c, r, 0)))
        if (canMerge(c, r, 1)) out.add(MergeOption(c, r, 1, c - 1 to r, joined(c, r, 1)))
        // in front (c, r+1) and right (c+1, r): the wall belongs to that plot
        if (canMerge(c, r + 1, 0)) out.add(MergeOption(c, r + 1, 0, c to r + 1, joined(c, r + 1, 0)))
        if (canMerge(c + 1, r, 1)) out.add(MergeOption(c + 1, r, 1, c + 1 to r, joined(c + 1, r, 1)))
        return out
    }

    /**
     * The shared walls between the plots in [keys] (every touching pair once, as "the wall of the plot that owns it"):
     * the walls the player can merge or split by hand. Pairs that cannot merge (a room next to bare land) are left out.
     */
    fun wallsBetween(keys: Set<String>): List<MergeOption> {
        val out = ArrayList<MergeOption>()
        for (k in keys) {
            val (c, r) = HouseWorld.parse(k) ?: continue
            if (HouseWorld.key(c, r - 1) in keys && canMerge(c, r, 0)) out.add(MergeOption(c, r, 0, c to r - 1, joined(c, r, 0)))
            if (HouseWorld.key(c - 1, r) in keys && canMerge(c, r, 1)) out.add(MergeOption(c, r, 1, c - 1 to r, joined(c, r, 1)))
        }
        return out
    }

    /** How many touching pairs among [keys] can never merge (a room next to bare land). */
    fun unmergeablePairs(keys: Set<String>): Int {
        var n = 0
        for (k in keys) {
            val (c, r) = HouseWorld.parse(k) ?: continue
            if (HouseWorld.key(c, r - 1) in keys && owns(c, r - 1) && !canMerge(c, r, 0)) n++
            if (HouseWorld.key(c - 1, r) in keys && owns(c - 1, r) && !canMerge(c, r, 1)) n++
        }
        return n
    }

    /** Size of the used area in plots (columns, rows), at least 1 x 1. */
    fun extent(): Pair<Int, Int> {
        val o = owned()
        if (o.isEmpty()) return 1 to 1
        return (o.maxOf { it.first } + 1) to (o.maxOf { it.second } + 1)
    }

    /** Bounding box of owned plots plus the land that can be bought next to them, as plot ranges. */
    fun viewBox(): IntArray {
        val all = owned() + expandable()
        if (all.isEmpty()) return intArrayOf(0, 0, 1, 1)
        return intArrayOf(all.minOf { it.first }, all.minOf { it.second }, all.maxOf { it.first } + 1, all.maxOf { it.second } + 1)
    }

    companion object {
        private val NEIGH = listOf(1 to 0, 0 to 1, -1 to 0, 0 to -1)

        /** The plan a server without rooms implies: one hall. */
        fun single(): HousePlan = HousePlan(mapOf(HouseWorld.key(0, 0) to "hall"))

        fun clampCell(v: Int) = min(HouseWorld.GRID - 1, max(0, v))

        /** The plan of what the server sends: plot types and the merged walls. */
        fun of(rooms: Map<String, RoomState>): HousePlan {
            val joins = HashSet<String>()
            for ((k, rs) in rooms) {
                val (c, r) = HouseWorld.parse(k) ?: continue
                if (rs.mn) joins.add("$c,$r,0")
                if (rs.mw) joins.add("$c,$r,1")
            }
            return HousePlan(rooms.mapValues { it.value.t }, joins)
        }
    }
}
