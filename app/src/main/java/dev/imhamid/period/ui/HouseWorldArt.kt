package dev.imhamid.period.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import dev.imhamid.period.data.HousePlan
import dev.imhamid.period.data.HouseWorld
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin

/*
 * Drawing of the whole map. Every plot is drawn in its own local coordinates (0..PLOT) through Proj.shift,
 * so the old room code (walls, floors, pieces) keeps working unchanged.
 */

private fun Color.lt(f: Float) = lerp(this, Color.White, f)
private fun Color.dk(f: Float) = lerp(this, Color.Black, f)

private const val PLOT_F = HouseWorld.PLOT.toFloat()
private const val LOW_WALL = 1.15f

/** The same view, moved so that world cell (wx, wz) becomes the origin. */
internal fun Proj.shift(wx: Float, wz: Float) = Proj(a, ox + (wx - wz) * a, oy + (wx + wz) * a * 0.5f)

/** Is any part of plot (c, r) on screen? Used to skip the invisible rooms when zoomed in. */
internal fun DrawScope.plotVisible(P: Proj, c: Int, r: Int): Boolean {
    val x0 = c * PLOT_F; val z0 = r * PLOT_F
    val left = P.p(x0, z0 + PLOT_F).x
    val right = P.p(x0 + PLOT_F, z0).x
    val top = P.p(x0, z0, WALL_H + 0.6f).y
    val bottom = P.p(x0 + PLOT_F, z0 + PLOT_F, -0.5f).y
    val pad = P.a
    return right > -pad && left < size.width + pad && bottom > -pad && top < size.height + pad
}

private fun DrawScope.slabs(P: Proj, plan: HousePlan, c: Int, r: Int, base: Color) {
    val R = PLOT_F
    val slab = 0.34f
    val rr = Stroke(width = max(2f, P.a * 0.1f), join = StrokeJoin.Round)
    if (!plan.owns(c, r + 1)) {
        val q = listOf(P.p(0f, R), P.p(R, R), P.p(R, R, -slab), P.p(0f, R, -slab))
        drawPath(polyPath(q), base, style = rr)
        drawPath(polyPath(q), Brush.verticalGradient(listOf(base.lt(0.1f), base.dk(0.06f)), startY = q[3].y, endY = q[0].y))
    }
    if (!plan.owns(c + 1, r)) {
        val q = listOf(P.p(R, 0f), P.p(R, R), P.p(R, R, -slab), P.p(R, 0f, -slab))
        drawPath(polyPath(q), base.dk(0.14f), style = rr)
        drawPath(polyPath(q), Brush.verticalGradient(listOf(base.dk(0.08f), base.dk(0.2f)), startY = q[3].y, endY = q[0].y))
    }
}

private fun DrawScope.floorTiles(P: Proj, floor: Look?) {
    val n = HouseWorld.PLOT
    val R = PLOT_F
    val fc = floor?.tcs?.takeIf { it.isNotEmpty() }
        ?: listOf(Color(0xFFE8C9A0), Color(0xFFDFBB90), Color(0xFFECD0AA), Color(0xFFD9B48A), Color(0xFFE4C39A))
    val ft = floor?.tt ?: "planks"
    // one base quad, then only the tiles that differ from it: far fewer paths than 64 per room
    drawPath(polyPath(listOf(P.p(0f, 0f), P.p(R, 0f), P.p(R, R), P.p(0f, R))), fc[0])
    for (i in 0 until n) for (j in 0 until n) {
        val col = when (ft) {
            "checker" -> fc[(i + j) % fc.size]
            "planks" -> fc[(j + (if (i % 4 == 3) 1 else 0)) % fc.size]
            "stone" -> fc[(i * 3 + j * 5) % fc.size]
            else -> fc[0]
        }
        if (col == fc[0]) continue
        drawPath(polyPath(listOf(P.p(i.toFloat(), j.toFloat()), P.p(i + 1f, j.toFloat()), P.p(i + 1f, j + 1f), P.p(i.toFloat(), j + 1f))), col)
    }
    val seam = Pal.Ink.copy(alpha = if (ft == "planks") 0.13f else 0.07f)
    val sw = max(1f, P.a * 0.03f)
    if (ft == "planks") {
        for (k in 0..n) drawLine(seam, P.p(0f, k.toFloat()), P.p(R, k.toFloat()), strokeWidth = sw)
        for (j in 0 until n) for (i in 0..n step 4) {
            val xi = (i + (j % 2) * 2).toFloat()
            if (xi in 0f..R) drawLine(seam, P.p(xi, j.toFloat()), P.p(xi, j + 1f), strokeWidth = sw)
        }
    } else if (ft != "carpet") {
        for (k in 0..n) {
            drawLine(seam, P.p(k.toFloat(), 0f), P.p(k.toFloat(), R), strokeWidth = sw)
            drawLine(seam, P.p(0f, k.toFloat()), P.p(R, k.toFloat()), strokeWidth = sw)
        }
    }
}

private fun DrawScope.fullWall(P: Proj, side: Int, wall: Look?, otherOuter: Boolean) {
    val R = PLOT_F
    val H = WALL_H
    val wc = wall?.tcs?.takeIf { it.isNotEmpty() }
    val stripe = wall?.tt == "stripe"
    val backBase = wc?.get(0) ?: Color(0xFFF7CFE0)
    val leftBase = wc?.get(0)?.dk(0.07f) ?: Color(0xFFDCCDF5)
    for (k in 0 until HouseWorld.PLOT) {
        if (side == 0) {
            val cb = if (stripe && wc != null) wc[k % wc.size] else backBase
            val q = listOf(P.p(k.toFloat(), 0f), P.p(k + 1f, 0f), P.p(k + 1f, 0f, H), P.p(k.toFloat(), 0f, H))
            drawPath(polyPath(q), Brush.verticalGradient(listOf(cb.lt(0.1f), cb.dk(0.05f)), startY = q[3].y, endY = q[0].y))
        } else {
            val cl = if (stripe && wc != null) wc[k % wc.size].dk(0.07f) else leftBase
            val q = listOf(P.p(0f, k.toFloat()), P.p(0f, k + 1f), P.p(0f, k + 1f, H), P.p(0f, k.toFloat(), H))
            drawPath(polyPath(q), Brush.verticalGradient(listOf(cl.lt(0.06f), cl.dk(0.07f)), startY = q[3].y, endY = q[0].y))
        }
    }
    val trim = Pal.Milk
    val th = 0.2f
    val topC = Color(0xFFFFFAF2)
    if (side == 0) {
        val wash = P.p(R * 0.62f, 0f, H * 0.55f)
        drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0f)), center = wash, radius = P.a * 3.2f), radius = P.a * 3.2f, center = wash)
        drawPath(polyPath(listOf(P.p(0f, 0f), P.p(R, 0f), P.p(R, 0f, 0.26f), P.p(0f, 0f, 0.26f))), trim)
        drawPath(polyPath(listOf(P.p(0f, 0f, H - 0.2f), P.p(R, 0f, H - 0.2f), P.p(R, 0f, H), P.p(0f, 0f, H))), trim)
        val x0 = if (otherOuter) -th else 0f
        drawPath(polyPath(listOf(P.p(x0, -th, H), P.p(R, -th, H), P.p(R, 0f, H), P.p(x0, 0f, H))), topC)
        drawPath(polyPath(listOf(P.p(x0, -th, H), P.p(R, -th, H), P.p(R, -th, H - 0.12f), P.p(x0, -th, H - 0.12f))), trim.dk(0.04f))
    } else {
        drawPath(polyPath(listOf(P.p(0f, 0f), P.p(0f, R), P.p(0f, R, 0.26f), P.p(0f, 0f, 0.26f))), trim.dk(0.07f))
        drawPath(polyPath(listOf(P.p(0f, 0f, H - 0.2f), P.p(0f, R, H - 0.2f), P.p(0f, R, H), P.p(0f, 0f, H))), trim.dk(0.07f))
        val z0 = if (otherOuter) -th else 0f
        drawPath(polyPath(listOf(P.p(-th, z0, H), P.p(0f, z0, H), P.p(0f, R, H), P.p(-th, R, H))), topC)
        drawPath(polyPath(listOf(P.p(-th, z0, H), P.p(-th, R, H), P.p(-th, R, H - 0.12f), P.p(-th, z0, H - 0.12f))), trim.dk(0.12f))
    }
    // contact darkening along the wall
    for (k in 1..4) {
        val m = 0.18f * k
        val q = if (side == 0) listOf(P.p(0f, 0f), P.p(R, 0f), P.p(R, m), P.p(0f, m)) else listOf(P.p(0f, 0f), P.p(m, 0f), P.p(m, R), P.p(0f, R))
        drawPath(polyPath(q), Pal.Ink.copy(alpha = 0.05f))
    }
}

/** A knee-high wall between two plots, with a doorway in the middle. */
private fun DrawScope.lowWall(P: Proj, side: Int, wall: Look?) {
    val H = LOW_WALL
    val th = 0.16f
    val wc = wall?.tcs?.takeIf { it.isNotEmpty() }
    val base = (wc?.get(0) ?: if (side == 0) Color(0xFFF7CFE0) else Color(0xFFDCCDF5)).let { if (side == 1 && wc != null) it.dk(0.07f) else it }
    val topC = Color(0xFFFFFAF2)
    val doorA = HouseWorld.DOOR_FROM.toFloat()
    val doorB = HouseWorld.DOOR_TO.toFloat()
    fun seg(a: Float, b: Float) {
        if (b <= a) return
        if (side == 0) {
            val q = listOf(P.p(a, 0f), P.p(b, 0f), P.p(b, 0f, H), P.p(a, 0f, H))
            drawPath(polyPath(q), Brush.verticalGradient(listOf(base.lt(0.1f), base.dk(0.05f)), startY = q[3].y, endY = q[0].y))
            drawPath(polyPath(listOf(P.p(a, -th, H), P.p(b, -th, H), P.p(b, 0f, H), P.p(a, 0f, H))), topC)
            drawPath(polyPath(listOf(P.p(a, 0f), P.p(b, 0f), P.p(b, 0f, 0.2f), P.p(a, 0f, 0.2f))), Pal.Milk)
        } else {
            val q = listOf(P.p(0f, a), P.p(0f, b), P.p(0f, b, H), P.p(0f, a, H))
            drawPath(polyPath(q), Brush.verticalGradient(listOf(base.lt(0.06f), base.dk(0.07f)), startY = q[3].y, endY = q[0].y))
            drawPath(polyPath(listOf(P.p(-th, a, H), P.p(0f, a, H), P.p(0f, b, H), P.p(-th, b, H))), topC.dk(0.05f))
            drawPath(polyPath(listOf(P.p(0f, a), P.p(0f, b), P.p(0f, b, 0.2f), P.p(0f, a, 0.2f))), Pal.Milk.dk(0.07f))
        }
    }
    seg(0f, doorA)
    seg(doorB, PLOT_F)
    // the sill of the doorway, a slightly lighter strip on the floor
    val sill = Color.White.copy(alpha = 0.22f)
    if (side == 0) drawPath(polyPath(listOf(P.p(doorA, -0.05f), P.p(doorB, -0.05f), P.p(doorB, 0.22f), P.p(doorA, 0.22f))), sill)
    else drawPath(polyPath(listOf(P.p(-0.05f, doorA), P.p(-0.05f, doorB), P.p(0.22f, doorB), P.p(0.22f, doorA))), sill)
}

/** Slab, floor and walls of a built room. */
internal fun DrawScope.drawRoomBase(P: Proj, plan: HousePlan, c: Int, r: Int, wall: Look?, floor: Look?, lowWalls: Boolean = false) {
    slabs(P, plan, c, r, Color(0xFFE5C396))
    floorTiles(P, floor)
    val R = PLOT_F
    // warm light pool on the floor
    val pool = P.p(R * 0.55f, R * 0.55f)
    drawCircle(
        Brush.radialGradient(listOf(Color(0xFFFFE9B8).copy(alpha = 0.3f), Color(0xFFFFE9B8).copy(alpha = 0f)), center = pool, radius = P.a * R * 0.9f),
        radius = P.a * R * 0.9f, center = pool,
    )
    // a wall is tall everywhere (also between two rooms); a merged wall is gone. "Low walls" in the house settings
    // only lowers the walls between rooms, so you can see into the room behind.
    val backOuter = plan.hasOuterWall(c, r, 0)
    val leftOuter = plan.hasOuterWall(c, r, 1)
    val backPart = plan.hasPartition(c, r, 0)
    val leftPart = plan.hasPartition(c, r, 1)
    val backFull = backOuter || (backPart && !lowWalls)
    val leftFull = leftOuter || (leftPart && !lowWalls)
    if (backFull) fullWall(P, 0, wall, leftFull) else if (backPart) lowWall(P, 0, wall)
    if (leftFull) fullWall(P, 1, wall, backFull) else if (leftPart) lowWall(P, 1, wall)
}

private fun hash(a: Int, b: Int, i: Int): Float {
    var h = a * 73856093 xor b * 19349663 xor i * 83492791
    h = h xor (h ushr 13)
    h *= 0x5bd1e995
    h = h xor (h ushr 15)
    return ((h and 0xFFFF) / 65535f)
}

/** Bare land: grass, a fence on the outer sides, a few swaying tufts and flowers. */
internal fun DrawScope.drawYardBase(P: Proj, plan: HousePlan, c: Int, r: Int) {
    val t = HouseAnim.t
    val R = PLOT_F
    slabs(P, plan, c, r, Color(0xFFC9A57A))
    val g1 = Color(0xFFBFE3A8); val g2 = Color(0xFFB2DA9A)
    drawPath(polyPath(listOf(P.p(0f, 0f), P.p(R, 0f), P.p(R, R), P.p(0f, R))), g1)
    for (i in 0 until HouseWorld.PLOT) for (j in 0 until HouseWorld.PLOT) {
        if ((i + j) % 2 == 0) continue
        drawPath(polyPath(listOf(P.p(i.toFloat(), j.toFloat()), P.p(i + 1f, j.toFloat()), P.p(i + 1f, j + 1f), P.p(i.toFloat(), j + 1f))), g2)
    }
    val flowerC = listOf(Color(0xFFFFFFFF), Color(0xFFFFD6E5), Color(0xFFFFE08A), Color(0xFFD6ECFF))
    for (i in 0 until 14) {
        val x = 0.4f + hash(c, r, i) * (R - 0.8f)
        val z = 0.4f + hash(r, c, i + 50) * (R - 0.8f)
        val sway = sin(t * 1.6f + i) * P.a * 0.03f
        val at = P.p(x, z, 0.02f) + Offset(sway, 0f)
        if (i % 3 == 0) {
            drawCircle(flowerC[i % flowerC.size], P.a * 0.06f, at + Offset(0f, -P.a * 0.12f))
            drawLine(Color(0xFF7BBF6A), at, at + Offset(0f, -P.a * 0.1f), strokeWidth = max(1f, P.a * 0.025f))
        } else {
            drawLine(Color(0xFF8FCB7A), at, at + Offset(sway * 2f, -P.a * 0.14f), strokeWidth = max(1.2f, P.a * 0.03f), cap = StrokeCap.Round)
            drawLine(Color(0xFF8FCB7A), at + Offset(P.a * 0.04f, 0f), at + Offset(P.a * 0.07f + sway, -P.a * 0.1f), strokeWidth = max(1.2f, P.a * 0.03f), cap = StrokeCap.Round)
        }
    }
    val wood = Color(0xFFF1D9B5)
    for (side in 0..1) {
        if (!plan.hasFence(c, r, side)) continue
        for (k in 0..HouseWorld.PLOT step 2) {
            val kf = k.toFloat()
            if (side == 0) rbox(P, kf - 0.07f, -0.07f, kf + 0.07f, 0.07f, 0f, 0.55f, wood) else rbox(P, -0.07f, kf - 0.07f, 0.07f, kf + 0.07f, 0f, 0.55f, wood)
        }
        if (side == 0) rbox(P, 0f, -0.03f, R, 0.03f, 0.28f, 0.38f, wood.dk(0.04f), 0.02f) else rbox(P, -0.03f, 0f, 0.03f, R, 0.28f, 0.38f, wood.dk(0.04f), 0.02f)
    }
}

/** Land you can buy: a soft dashed square on the ground (a plus sign is drawn on top by [drawLandMark]). */
internal fun DrawScope.drawLandTile(P: Proj, c: Int, r: Int, hot: Boolean) {
    val t = HouseAnim.t
    val Q = P.shift(c * PLOT_F, r * PLOT_F)
    val R = PLOT_F
    val pulse = 0.5f + 0.5f * sin(t * 2.2f + c + r)
    val quad = listOf(Q.p(0f, 0f), Q.p(R, 0f), Q.p(R, R), Q.p(0f, R))
    drawPath(polyPath(quad), Color(0xFFFFE9C9).copy(alpha = if (hot) 0.55f else 0.28f + 0.08f * pulse))
    val dash = PathEffect.dashPathEffect(floatArrayOf(max(4f, P.a * 0.5f), max(3f, P.a * 0.35f)), t * P.a * 0.6f)
    drawPath(polyPath(quad), Color(0xFFE8417A).copy(alpha = 0.5f + 0.25f * pulse), style = Stroke(width = max(1.5f, P.a * 0.06f), pathEffect = dash, join = StrokeJoin.Round))
}

private val labelPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
    textAlign = android.graphics.Paint.Align.CENTER
    isFakeBoldText = true
}

internal fun DrawScope.drawLabel(s: String, cx: Float, baseY: Float, size: Float, color: Color, alpha: Float = 1f) {
    if (s.isEmpty()) return
    labelPaint.textSize = size
    labelPaint.color = color.copy(alpha = alpha).toArgb()
    drawContext.canvas.nativeCanvas.drawText(s, cx, baseY, labelPaint)
}

private fun Color.toArgb(): Int = android.graphics.Color.argb((alpha * 255f).toInt().coerceIn(0, 255), (red * 255f).toInt(), (green * 255f).toInt(), (blue * 255f).toInt())

/** The "+" bubble over a plot you can buy, bobbing a little, with its price underneath. */
internal fun DrawScope.drawLandMark(P: Proj, c: Int, r: Int, price: Int, afford: Boolean, appear: Float) {
    val t = HouseAnim.t
    val mid = P.p(c * PLOT_F + PLOT_F / 2f, r * PLOT_F + PLOT_F / 2f)
    val bob = sin(t * 2.4f + c * 1.3f + r) * P.a * 0.12f
    val rad = P.a * 0.95f * (0.6f + 0.4f * appear)
    val at = mid + Offset(0f, -P.a * 0.9f + bob)
    drawCircle(Color.Black.copy(alpha = 0.08f * appear), rad * 0.9f, mid + Offset(0f, P.a * 0.1f))
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFF8FB8), Color(0xFFE8417A)), center = at + Offset(-rad * 0.3f, -rad * 0.3f), radius = rad * 1.5f), radius = rad, center = at)
    val arm = rad * 0.5f
    drawLine(Color.White, at + Offset(-arm, 0f), at + Offset(arm, 0f), strokeWidth = max(2f, rad * 0.26f), cap = StrokeCap.Round)
    drawLine(Color.White, at + Offset(0f, -arm), at + Offset(0f, arm), strokeWidth = max(2f, rad * 0.26f), cap = StrokeCap.Round)
    val ts = max(10f, P.a * 0.62f)
    val pillW = ts * 3.2f
    drawRoundRectPill(mid + Offset(0f, P.a * 0.55f), pillW, ts * 1.5f, (if (afford) Color.White else Color(0xFFFFE3E3)).copy(alpha = 0.92f * appear))
    drawLabel(Fa.n(price), mid.x, mid.y + P.a * 0.55f + ts * 0.4f, ts, if (afford) Color(0xFF6A3F63) else Color(0xFFC62828), appear)
}

private fun DrawScope.drawRoundRectPill(center: Offset, w: Float, h: Float, color: Color) {
    drawRoundRect(color, topLeft = Offset(center.x - w / 2f, center.y - h / 2f), size = androidx.compose.ui.geometry.Size(w, h), cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2f, h / 2f))
}

/** Outline of the selected plot, pulsing, with its name on a pill. */
internal fun DrawScope.drawPlotSelection(P: Proj, c: Int, r: Int, name: String, appear: Float) {
    val t = HouseAnim.t
    val Q = P.shift(c * PLOT_F, r * PLOT_F)
    val R = PLOT_F
    val pulse = 0.55f + 0.35f * (0.5f + 0.5f * sin(t * 4f))
    val quad = listOf(Q.p(0f, 0f, 0.04f), Q.p(R, 0f, 0.04f), Q.p(R, R, 0.04f), Q.p(0f, R, 0.04f))
    drawPath(polyPath(quad), Color(0xFFE8417A).copy(alpha = 0.07f * appear))
    drawPath(polyPath(quad), Color(0xFFE8417A).copy(alpha = (pulse + 0.1f) * appear), style = Stroke(width = max(2f, P.a * 0.1f), join = StrokeJoin.Round))
    val ts = max(11f, P.a * 0.7f)
    val at = Q.p(R / 2f, R, 0.04f) + Offset(0f, ts * 1.4f + sin(t * 2f) * P.a * 0.05f)
    drawRoundRectPill(at, ts * (name.length * 0.62f + 2.4f), ts * 1.7f, Color(0xFFE8417A).copy(alpha = 0.95f * appear))
    drawLabel(name, at.x, at.y + ts * 0.36f, ts, Color.White, appear)
}

/** Dust motes drifting in the warm light of one room. */
internal fun DrawScope.drawSparkles(P: Proj, seed: Int = 0) {
    val t = HouseAnim.t
    val R = PLOT_F
    for (i in 0 until 8) {
        val u = ((i * 0.6180339f) + t * 0.012f * (1f + (i % 3) * 0.4f) + seed * 0.13f) % 1f
        val x = (0.1f + 0.8f * ((i * 0.37f + seed * 0.11f) % 1f)) * R
        val z = (0.1f + 0.8f * ((i * 0.71f + 0.2f + seed * 0.07f) % 1f)) * R
        val h = u * (WALL_H - 0.4f) + 0.3f
        val al = (sin(u * PI.toFloat())).coerceIn(0f, 1f) * 0.5f
        drawCircle(Color.White.copy(alpha = al), max(1.2f, P.a * (0.025f + 0.012f * (i % 3))), P.p(x, z, h) + Offset(sin(t * 0.8f + i) * P.a * 0.1f, 0f))
    }
}
