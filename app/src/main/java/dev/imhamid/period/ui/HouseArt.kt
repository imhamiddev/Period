package dev.imhamid.period.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/*
 * Pastel Cozy Isometric 3D Diorama.
 * The look comes from the "Period Cozy Room" scene designed in Spline (pink back wall, lilac side wall,
 * plank floor, cream trim, soft lamps). Spline has no native Kotlin runtime, so the same design language is
 * drawn here with Compose Canvas primitives: rounded clay-like boxes, gradients, contact shadows and a few
 * time-driven animations (lamp glow, plant sway, cat tail, fish, twinkling lights).
 * Rules, coins, shop, inventory and storage live elsewhere (HouseScene.kt / data/House.kt) and are untouched.
 */

/** Seconds since the scene started; written once per frame by HouseSceneState.draw. */
internal object HouseAnim {
    @JvmField var t: Float = 0f
}

internal object Pal {
    val Cream = Color(0xFFFFF1E6)
    val Milk = Color(0xFFFFFAF5)
    val Pink = Color(0xFFF6BCD4)
    val PinkDeep = Color(0xFFF4A8C8)
    val PinkSoft = Color(0xFFFFD2E6)
    val Lilac = Color(0xFFC8B4F4)
    val LilacSoft = Color(0xFFE6D8FF)
    val Butter = Color(0xFFFFE39A)
    val Mint = Color(0xFF9ED9B3)
    val MintSoft = Color(0xFFD3F5E4)
    val Wood = Color(0xFFE8C9A0)
    val WoodDark = Color(0xFFD9B48A)
    val Gold = Color(0xFFF4C76A)
    val Sky = Color(0xFFCFE9FF)
    val Ink = Color(0xFF6A3F63)

    fun defaultFor(b: String): Color = when (b) {
        "bookshelf", "wardrobe", "chair_wood" -> Cream
        "coffee_table", "dining_table", "nightstand", "desk" -> Wood
        "counter" -> Milk
        "fridge" -> MintSoft
        "tv_stand" -> LilacSoft
        "aquarium" -> Sky
        "floor_lamp" -> Butter
        "plant_big", "plant_small" -> Pink
        "cat" -> Color(0xFFFFE0B2)
        "teddy" -> Color(0xFFF3D2B0)
        "gift_box" -> PinkDeep
        "bed" -> Cream
        else -> Wood
    }
}

private fun Color.lt(f: Float) = lerp(this, Color.White, f)
private fun Color.dk(f: Float) = lerp(this, Color.Black, f)

// ---------------------------------------------------------------------- primitives

/** Soft contact shadow on the floor under an object. */
internal fun DrawScope.softShadow(P: Proj, cx: Float, cz: Float, rx: Float, rz: Float, strength: Float = 0.2f) {
    for (k in 3 downTo 1) {
        val f = 1f + k * 0.09f
        drawPath(polyPath(ellipse(P, cx + 0.06f, cz + 0.06f, rx * f, rz * f, 0.004f)), Pal.Ink.copy(alpha = strength / 3f))
    }
}

/** Rounded, clay-like isometric box between footprint (x0,z0)-(x1,z1) and heights h0..h1 (cells). */
internal fun DrawScope.rbox(P: Proj, x0: Float, z0: Float, x1: Float, z1: Float, h0: Float, h1: Float, c: Color, bevel: Float = 0.05f) {
    if (x1 <= x0 || z1 <= z0 || h1 <= h0) return
    val rr = max(0.8f, P.a * bevel)
    val st = Stroke(width = rr * 2f, join = StrokeJoin.Round)
    val front = listOf(P.p(x0, z1, h0), P.p(x1, z1, h0), P.p(x1, z1, h1), P.p(x0, z1, h1))
    val side = listOf(P.p(x1, z0, h0), P.p(x1, z1, h0), P.p(x1, z1, h1), P.p(x1, z0, h1))
    val top = listOf(P.p(x0, z0, h1), P.p(x1, z0, h1), P.p(x1, z1, h1), P.p(x0, z1, h1))
    val cf = c
    val cs = c.dk(0.16f)
    val ct = c.lt(0.3f)
    // rounded silhouette first, flat faces on top
    drawPath(polyPath(front), cf, style = st)
    drawPath(polyPath(side), cs, style = st)
    drawPath(polyPath(top), ct, style = st)
    drawPath(polyPath(front), Brush.verticalGradient(listOf(cf.lt(0.1f), cf.dk(0.05f)), startY = front[3].y, endY = front[0].y))
    drawPath(polyPath(side), Brush.verticalGradient(listOf(cs.lt(0.06f), cs.dk(0.08f)), startY = side[3].y, endY = side[0].y))
    drawPath(polyPath(top), ct)
    // light catching the top edges
    drawLine(ct.lt(0.45f).copy(alpha = 0.75f), top[3], top[2], strokeWidth = rr, cap = StrokeCap.Round)
    drawLine(ct.lt(0.25f).copy(alpha = 0.5f), top[2], top[1], strokeWidth = rr, cap = StrokeCap.Round)
}

/** Upright rounded cylinder (pots, stools, lamp bases). */
internal fun DrawScope.cyl(P: Proj, cx: Float, cz: Float, rx: Float, rz: Float, h0: Float, h1: Float, c: Color) {
    val bot = ellipse(P, cx, cz, rx, rz, h0)
    val top = ellipse(P, cx, cz, rx, rz, h1)
    val lb = bot.minBy { it.x }
    val rb = bot.maxBy { it.x }
    val lt = top.minBy { it.x }
    val rt = top.maxBy { it.x }
    val body = listOf(lb, rb, rt, lt)
    val rr = max(0.8f, P.a * 0.04f)
    drawPath(polyPath(bot), c.dk(0.2f))
    drawPath(polyPath(body), Brush.linearGradient(listOf(c.lt(0.12f), c.dk(0.16f)), start = lt, end = rt))
    drawPath(polyPath(body), c.dk(0.04f), style = Stroke(width = rr, join = StrokeJoin.Round))
    drawPath(polyPath(top), c.lt(0.28f))
    drawPath(polyPath(top), c.lt(0.4f), style = Stroke(width = rr, join = StrokeJoin.Round))
}

/** Shaded round blob (plush toys, leaves, cushions). */
internal fun DrawScope.blob(center: Offset, rad: Float, c: Color) {
    if (rad <= 0f) return
    drawCircle(
        Brush.radialGradient(
            listOf(c.lt(0.38f), c, c.dk(0.16f)),
            center = center + Offset(-rad * 0.3f, -rad * 0.35f),
            radius = rad * 1.35f,
        ),
        radius = rad,
        center = center,
    )
}

/** Flat rectangle laid on a vertical face of a footprint. idx: 0 = +z face, 1 = +x face; a0..a1 along the face (0..1). */
private fun DrawScope.faceQuad(
    P: Proj, idx: Int, x0: Float, z0: Float, x1: Float, z1: Float,
    a0: Float, a1: Float, h0: Float, h1: Float, c: Color, outline: Boolean = true,
) {
    val out = 0.012f
    val pts: List<Offset>
    val col: Color
    if (idx == 0) {
        val xa = x0 + (x1 - x0) * a0; val xb = x0 + (x1 - x0) * a1; val z = z1 + out
        pts = listOf(P.p(xa, z, h0), P.p(xb, z, h0), P.p(xb, z, h1), P.p(xa, z, h1))
        col = c
    } else {
        val za = z0 + (z1 - z0) * a0; val zb = z0 + (z1 - z0) * a1; val x = x1 + out
        pts = listOf(P.p(x, za, h0), P.p(x, zb, h0), P.p(x, zb, h1), P.p(x, za, h1))
        col = c.dk(0.14f)
    }
    drawPath(polyPath(pts), col)
    if (outline) drawPath(polyPath(pts), col.dk(0.18f).copy(alpha = 0.55f), style = Stroke(width = max(1f, P.a * 0.025f), join = StrokeJoin.Round))
}

private fun DrawScope.faceDot(P: Proj, idx: Int, x0: Float, z0: Float, x1: Float, z1: Float, a: Float, h: Float, rad: Float, c: Color) {
    val pt = if (idx == 0) P.p(x0 + (x1 - x0) * a, z1 + 0.02f, h) else P.p(x1 + 0.02f, z0 + (z1 - z0) * a, h)
    blob(pt, P.a * rad, c)
}

private class Rc(var x0: Float, var z0: Float, var x1: Float, var z1: Float)

/** Rectangle strip of thickness t along a side of the footprint. 0:+z 1:+x 2:-z 3:-x */
private fun strip(r: Rc, idx: Int, t: Float): Rc = when (idx) {
    0 -> Rc(r.x0, r.z1 - t, r.x1, r.z1)
    1 -> Rc(r.x1 - t, r.z0, r.x1, r.z1)
    2 -> Rc(r.x0, r.z0, r.x1, r.z0 + t)
    else -> Rc(r.x0, r.z0, r.x0 + t, r.z1)
}

private fun shrink(r: Rc, idx: Int, t: Float) {
    when (idx) {
        0 -> r.z1 -= t
        1 -> r.x1 -= t
        2 -> r.z0 += t
        else -> r.x0 += t
    }
}

private fun partAlong(r: Rc, idx: Int, t0: Float, t1: Float): Rc {
    val dx = r.x1 - r.x0
    val dz = r.z1 - r.z0
    return when (idx) {
        0 -> Rc(r.x0, r.z1 - dz * t1, r.x1, r.z1 - dz * t0)
        1 -> Rc(r.x1 - dx * t1, r.z0, r.x1 - dx * t0, r.z1)
        2 -> Rc(r.x0, r.z0 + dz * t0, r.x1, r.z0 + dz * t1)
        else -> Rc(r.x0 + dx * t0, r.z0, r.x0 + dx * t1, r.z1)
    }
}

private fun DrawScope.rb(P: Proj, r: Rc, h0: Float, h1: Float, c: Color, bevel: Float = 0.05f) =
    rbox(P, r.x0, r.z0, r.x1, r.z1, h0, h1, c, bevel)

/** Sofa / armchair / bed / chair: a base, a back (and arms) on the side opposite the front, cushions on top. */
private fun DrawScope.seatLike(
    P: Proj, area: Rc, front: Int, baseH: Float, backH: Float, armH: Float, col: Color, cushion: Color,
    backT: Float = 0.3f, armT: Float = 0.24f, cushions: Int = 1, cushionH: Float = 0.16f,
) {
    val back = (front + 2) % 4
    val arms = if (armH > 0f) listOf((front + 1) % 4, (front + 3) % 4) else emptyList()
    rb(P, area, 0f, baseH, col.dk(0.06f))
    val sides = ArrayList<Triple<Int, Float, Float>>()
    sides.add(Triple(back, backT, backH))
    for (a in arms) sides.add(Triple(a, armT, armH))
    val inner = Rc(area.x0, area.z0, area.x1, area.z1)
    for (s in sides) shrink(inner, s.first, s.second)
    // sides at the rear of the picture first, then the cushions, then sides at the front of the picture
    for (s in sides) if (s.first >= 2) rb(P, strip(area, s.first, s.second), baseH * 0.6f, s.third, col)
    if (inner.x1 > inner.x0 && inner.z1 > inner.z0) {
        val alongX = (inner.x1 - inner.x0) >= (inner.z1 - inner.z0)
        val n = max(1, cushions)
        for (i in 0 until n) {
            val f0 = i / n.toFloat() + 0.01f
            val f1 = (i + 1) / n.toFloat() - 0.01f
            val part = if (alongX) Rc(inner.x0 + (inner.x1 - inner.x0) * f0, inner.z0, inner.x0 + (inner.x1 - inner.x0) * f1, inner.z1)
            else Rc(inner.x0, inner.z0 + (inner.z1 - inner.z0) * f0, inner.x1, inner.z0 + (inner.z1 - inner.z0) * f1)
            rb(P, part, baseH, baseH + cushionH, cushion, 0.07f)
        }
    }
    for (s in sides) if (s.first < 2) rb(P, strip(area, s.first, s.second), baseH * 0.6f, s.third, col)
}

// ---------------------------------------------------------------------- floor things

internal fun DrawScope.itemShadow(P: Proj, kind: String, b: String, w: Float, d: Float, cx: Float, cz: Float) {
    if (kind == "rug") return
    when (b) {
        "floor_lamp" -> softShadow(P, cx, cz, 0.28f, 0.28f)
        "plant_small", "cat", "teddy", "gift_box" -> softShadow(P, cx, cz, w * 0.36f, d * 0.36f)
        else -> softShadow(P, cx, cz, w / 2f + 0.06f, d / 2f + 0.06f)
    }
}

internal fun DrawScope.furniture(P: Proj, b: String, kind: String, c: Color?, c2: Color?, w: Float, d: Float, cx: Float, cz: Float, r: Int, bad: Boolean) {
    val t = HouseAnim.t
    fun tint(col: Color) = if (bad) lerp(col, Color.Red, 0.45f) else col
    val x0 = cx - w / 2f; val x1 = cx + w / 2f; val z0 = cz - d / 2f; val z1 = cz + d / 2f
    val area = Rc(x0, z0, x1, z1)
    val col = tint(c ?: Pal.defaultFor(b))
    val acc = tint(c2 ?: Pal.Pink)
    val front = (((r % 360) / 90) + 4) % 4 // 0:+z 1:+x 2:-z 3:-x
    val visFront = front <= 1

    if (kind == "rug") { rug(P, b, col, tint(c2 ?: col.dk(0.08f)), w, d, cx, cz); return }

    when (b) {
        "sofa" -> {
            seatLike(P, area, front, 0.34f, 0.98f, 0.66f, col, col.lt(0.16f), cushions = 3)
            val pil = partAlong(Rc(x0 + 0.3f, z0 + 0.3f, x1 - 0.3f, z1 - 0.3f), (front + 3) % 4, 0.02f, 0.2f)
            rb(P, pil, 0.5f, 0.78f, acc, 0.12f)
        }
        "armchair" -> seatLike(P, area, front, 0.32f, 0.95f, 0.62f, col, col.lt(0.18f), backT = 0.26f, armT = 0.2f)
        "beanbag" -> {
            cyl(P, cx, cz, 0.42f, 0.42f, 0f, 0.22f, col.dk(0.04f))
            blob(P.p(cx, cz, 0.36f), P.a * 0.52f, col)
            blob(P.p(cx, cz, 0.5f), P.a * 0.3f, col.lt(0.2f))
        }
        "bed" -> {
            val head = (front + 2) % 4
            rb(P, area, 0f, 0.26f, Pal.Cream.dk(0.03f))
            val mat = Rc(x0 + 0.06f, z0 + 0.06f, x1 - 0.06f, z1 - 0.06f)
            val hb = strip(area, head, 0.2f)
            if (head >= 2) rb(P, hb, 0f, 1.12f, Pal.PinkDeep)
            rb(P, mat, 0.26f, 0.44f, Color(0xFFFFFAFC), 0.08f)
            val cover = partAlong(mat, head, 0.38f, 1f)
            rb(P, cover, 0.44f, 0.54f, col, 0.1f)
            val fold = partAlong(mat, head, 0.38f, 0.5f)
            rb(P, fold, 0.54f, 0.58f, col.lt(0.35f), 0.08f)
            // two pillows at the head
            val pillows = partAlong(mat, head, 0.04f, 0.3f)
            val across = if (head == 0 || head == 2) 1 else 0
            for (k in 0 until 2) {
                val f0 = k * 0.5f + 0.04f; val f1 = k * 0.5f + 0.46f
                val pr = if (across == 1) Rc(pillows.x0 + (pillows.x1 - pillows.x0) * f0, pillows.z0, pillows.x0 + (pillows.x1 - pillows.x0) * f1, pillows.z1)
                else Rc(pillows.x0, pillows.z0 + (pillows.z1 - pillows.z0) * f0, pillows.x1, pillows.z0 + (pillows.z1 - pillows.z0) * f1)
                rb(P, pr, 0.44f, 0.6f, if (k == 0) Pal.PinkSoft else Pal.LilacSoft, 0.14f)
            }
            if (head < 2) rb(P, hb, 0f, 1.12f, Pal.PinkDeep)
        }
        "nightstand" -> {
            rb(P, area, 0f, 0.66f, col)
            if (visFront) {
                faceQuad(P, front, x0, z0, x1, z1, 0.12f, 0.88f, 0.34f, 0.58f, Pal.Pink)
                faceDot(P, front, x0, z0, x1, z1, 0.5f, 0.46f, 0.045f, Pal.Gold)
            }
            // tiny lamp on top
            cyl(P, cx, cz, 0.16f, 0.16f, 0.66f, 0.72f, Pal.Pink)
            rb(P, Rc(cx - 0.025f, cz - 0.025f, cx + 0.025f, cz + 0.025f), 0.72f, 0.98f, Pal.Cream)
            lampGlow(P.p(cx, cz, 1.12f), P.a * 0.7f, 0.5f + 0.1f * sin(t * 2.2f))
            cyl(P, cx, cz, 0.22f, 0.22f, 0.98f, 1.22f, Pal.Butter.lt(0.35f))
        }
        "tv_stand" -> {
            rb(P, area, 0f, 0.46f, col)
            if (visFront) {
                faceQuad(P, front, x0, z0, x1, z1, 0.06f, 0.48f, 0.08f, 0.36f, col.dk(0.08f))
                faceQuad(P, front, x0, z0, x1, z1, 0.52f, 0.94f, 0.08f, 0.36f, col.dk(0.08f))
            }
            val tvArea = if (front == 0 || front == 2) Rc(x0 + w * 0.18f, cz - 0.05f, x1 - w * 0.18f, cz + 0.05f) else Rc(cx - 0.05f, z0 + d * 0.18f, cx + 0.05f, z1 - d * 0.18f)
            rb(P, tvArea, 0.46f, 1.28f, Color(0xFF52456B), 0.03f)
            if (visFront) faceQuad(P, front, tvArea.x0, tvArea.z0, tvArea.x1, tvArea.z1, 0.04f, 0.96f, 0.52f, 1.22f, lerp(Color(0xFF9AD6FF), Color(0xFFFFC2E0), (0.5f + 0.5f * sin(t * 0.8f))), outline = false)
        }
        "bookshelf" -> {
            rb(P, area, 0f, 1.82f, col, 0.04f)
            if (visFront) {
                val rows = 4
                val cols = listOf(Pal.Pink, Pal.Lilac, Pal.Butter, Pal.Mint, Pal.PinkSoft)
                for (rr in 0 until rows) {
                    val h0 = 0.12f + rr * 0.42f
                    faceQuad(P, front, x0, z0, x1, z1, 0.06f, 0.94f, h0, h0 + 0.36f, col.dk(0.1f), outline = false)
                    val n = (if (front == 0) w else d) * 3.4f
                    val cnt = n.toInt()
                    for (k in 0 until cnt) {
                        val a0 = 0.09f + (0.82f) * (k / cnt.toFloat())
                        val a1 = a0 + 0.82f / cnt * 0.78f
                        val hh = 0.22f + ((k * 7 + rr * 5) % 5) * 0.025f
                        faceQuad(P, front, x0, z0, x1, z1, a0, a1, h0, h0 + hh, tint(cols[(k + rr) % cols.size]), outline = false)
                    }
                }
            }
        }
        "coffee_table" -> {
            for (k in 0 until 4) {
                val lx = if (k % 2 == 0) x0 + 0.1f else x1 - 0.1f
                val lz = if (k < 2) z0 + 0.12f else z1 - 0.12f
                rbox(P, lx - 0.05f, lz - 0.05f, lx + 0.05f, lz + 0.05f, 0f, 0.34f, Pal.Pink.dk(0.04f), 0.03f)
            }
            rbox(P, x0, z0, x1, z1, 0.32f, 0.42f, col, 0.06f)
            cyl(P, cx - 0.25f, cz, 0.12f, 0.12f, 0.42f, 0.55f, Pal.PinkSoft)
            rbox(P, cx + 0.05f, cz - 0.15f, cx + 0.4f, cz + 0.15f, 0.42f, 0.47f, Pal.Lilac, 0.05f)
        }
        "dining_table" -> {
            for (k in 0 until 4) {
                val lx = if (k % 2 == 0) x0 + 0.14f else x1 - 0.14f
                val lz = if (k < 2) z0 + 0.14f else z1 - 0.14f
                rbox(P, lx - 0.06f, lz - 0.06f, lx + 0.06f, lz + 0.06f, 0f, 0.78f, col.dk(0.1f), 0.03f)
            }
            rbox(P, x0, z0, x1, z1, 0.74f, 0.86f, col, 0.06f)
            rbox(P, x0 + 0.12f, z0 + 0.12f, x1 - 0.12f, z1 - 0.12f, 0.86f, 0.88f, Pal.Milk, 0.02f)
            cyl(P, cx, cz, 0.16f, 0.16f, 0.88f, 0.98f, Pal.PinkSoft)
            blob(P.p(cx, cz, 1.08f), P.a * 0.12f, Pal.Mint)
        }
        "counter" -> {
            rb(P, area, 0f, 0.92f, col, 0.04f)
            rb(P, Rc(x0 - 0.03f, z0 - 0.03f, x1 + 0.03f, z1 + 0.03f), 0.92f, 1.0f, Pal.LilacSoft, 0.05f)
            if (visFront) {
                val n = max(1, if (front == 0) w.toInt() else d.toInt())
                for (k in 0 until n) faceQuad(P, front, x0, z0, x1, z1, k / n.toFloat() + 0.05f, (k + 1) / n.toFloat() - 0.05f, 0.1f, 0.8f, Pal.PinkSoft)
                for (k in 0 until n) faceDot(P, front, x0, z0, x1, z1, (k + 0.5f) / n, 0.68f, 0.035f, Pal.Gold)
            }
            cyl(P, cx - w * 0.2f, cz, 0.14f, 0.14f, 1.0f, 1.03f, Pal.Ink.copy(alpha = 0.6f))
            cyl(P, cx + w * 0.2f, cz, 0.14f, 0.14f, 1.0f, 1.03f, Pal.Ink.copy(alpha = 0.6f))
        }
        "desk" -> {
            rbox(P, x0, z0, x1, z1, 0.66f, 0.78f, col, 0.06f)
            val lg = Pal.Pink.dk(0.03f)
            rbox(P, x0 + 0.06f, z1 - 0.2f, x0 + 0.2f, z1 - 0.06f, 0f, 0.68f, lg, 0.03f)
            rbox(P, x0 + 0.06f, z0 + 0.06f, x0 + 0.2f, z0 + 0.2f, 0f, 0.68f, lg, 0.03f)
            rbox(P, x1 - 0.5f, z0 + 0.06f, x1 - 0.06f, z1 - 0.06f, 0.06f, 0.68f, Pal.Cream, 0.04f)
            // laptop
            val lx = cx - w * 0.18f
            rbox(P, lx - 0.3f, cz - 0.2f, lx + 0.3f, cz + 0.2f, 0.78f, 0.82f, Pal.LilacSoft.dk(0.04f), 0.03f)
            rbox(P, lx - 0.3f, cz - 0.2f, lx + 0.3f, cz - 0.15f, 0.82f, 1.34f, Pal.LilacSoft.dk(0.04f), 0.03f)
            cyl(P, cx + w * 0.3f, cz + 0.12f, 0.1f, 0.1f, 0.78f, 0.92f, Pal.PinkSoft)
        }
        "desk_chair" -> {
            cyl(P, cx, cz, 0.12f, 0.12f, 0f, 0.1f, Pal.Ink.copy(alpha = 0.55f).lt(0.2f))
            rb(P, Rc(cx - 0.05f, cz - 0.05f, cx + 0.05f, cz + 0.05f), 0.08f, 0.42f, Pal.Cream)
            cyl(P, cx, cz, 0.36f, 0.36f, 0.4f, 0.56f, Pal.Lilac)
            rb(P, strip(Rc(cx - 0.34f, cz - 0.34f, cx + 0.34f, cz + 0.34f), (front + 2) % 4, 0.12f), 0.52f, 1.05f, Pal.Lilac.dk(0.04f), 0.07f)
        }
        "chair_wood" -> {
            for (k in 0 until 4) {
                val lx = if (k % 2 == 0) x0 + 0.18f else x1 - 0.18f
                val lz = if (k < 2) z0 + 0.18f else z1 - 0.18f
                rbox(P, lx - 0.04f, lz - 0.04f, lx + 0.04f, lz + 0.04f, 0f, 0.42f, col.dk(0.12f), 0.03f)
            }
            rb(P, Rc(x0 + 0.1f, z0 + 0.1f, x1 - 0.1f, z1 - 0.1f), 0.4f, 0.5f, col, 0.06f)
            rb(P, strip(Rc(x0 + 0.1f, z0 + 0.1f, x1 - 0.1f, z1 - 0.1f), (front + 2) % 4, 0.09f), 0.5f, 1.0f, col, 0.05f)
        }
        "floor_lamp" -> {
            cyl(P, cx, cz, 0.22f, 0.22f, 0f, 0.07f, Pal.Gold)
            rb(P, Rc(cx - 0.035f, cz - 0.035f, cx + 0.035f, cz + 0.035f), 0.07f, 1.35f, Pal.Gold)
            val glow = 0.55f + 0.12f * sin(t * 2.4f)
            lampGlow(P.p(cx, cz, 1.55f), P.a * 1.5f, glow)
            val topC = P.p(cx, cz, 1.72f); val botC = P.p(cx, cz, 1.3f)
            val wTop = P.a * 0.26f; val wBot = P.a * 0.5f
            val shade = listOf(topC + Offset(-wTop, 0f), topC + Offset(wTop, 0f), botC + Offset(wBot, 0f), botC + Offset(-wBot, 0f))
            drawPath(polyPath(shade), Brush.verticalGradient(listOf(Pal.Butter.lt(0.4f), Pal.Butter), startY = topC.y, endY = botC.y))
            drawPath(polyPath(shade), Pal.Butter.dk(0.1f), style = Stroke(width = max(1f, P.a * 0.04f), join = StrokeJoin.Round))
        }
        "fridge" -> {
            rb(P, area, 0f, 1.9f, col)
            if (visFront) {
                faceQuad(P, front, x0, z0, x1, z1, 0.06f, 0.94f, 0.06f, 1.18f, col.lt(0.25f))
                faceQuad(P, front, x0, z0, x1, z1, 0.06f, 0.94f, 1.24f, 1.84f, col.lt(0.25f))
                faceDot(P, front, x0, z0, x1, z1, 0.84f, 0.9f, 0.04f, Pal.Gold)
                faceDot(P, front, x0, z0, x1, z1, 0.84f, 1.5f, 0.04f, Pal.Gold)
                faceDot(P, front, x0, z0, x1, z1, 0.3f, 1.55f, 0.05f, Pal.PinkDeep)
            }
        }
        "wardrobe" -> {
            rb(P, area, 0f, 2.1f, col)
            rb(P, Rc(x0 - 0.04f, z0 - 0.04f, x1 + 0.04f, z1 + 0.04f), 2.1f, 2.2f, Pal.Pink, 0.05f)
            if (visFront) {
                faceQuad(P, front, x0, z0, x1, z1, 0.06f, 0.48f, 0.1f, 2.0f, Pal.Pink)
                faceQuad(P, front, x0, z0, x1, z1, 0.52f, 0.94f, 0.1f, 2.0f, Pal.LilacSoft)
                faceDot(P, front, x0, z0, x1, z1, 0.42f, 1.05f, 0.045f, Pal.Gold)
                faceDot(P, front, x0, z0, x1, z1, 0.58f, 1.05f, 0.045f, Pal.Gold)
            }
        }
        "aquarium" -> {
            rb(P, area, 0f, 0.46f, Pal.Wood)
            val tank = Rc(x0 + 0.06f, z0 + 0.06f, x1 - 0.06f, z1 - 0.06f)
            rb(P, tank, 0.46f, 1.12f, Color(0xFFBFE6FF), 0.03f)
            if (visFront) {
                faceQuad(P, front, tank.x0, tank.z0, tank.x1, tank.z1, 0.04f, 0.96f, 0.5f, 1.08f, Color(0xFF8ED0F5), outline = false)
                for (k in 0 until 3) {
                    val a = 0.2f + 0.3f * k + 0.08f * sin(t * 1.3f + k * 2f)
                    faceDot(P, front, tank.x0, tank.z0, tank.x1, tank.z1, a.coerceIn(0.12f, 0.88f), 0.7f + 0.1f * k + 0.04f * sin(t * 2f + k), 0.07f, if (k == 1) Pal.Butter else Pal.PinkDeep)
                }
                for (k in 0 until 3) {
                    val h = 0.55f + ((t * 0.3f + k * 0.33f) % 1f) * 0.5f
                    faceDot(P, front, tank.x0, tank.z0, tank.x1, tank.z1, 0.12f + 0.06f * k, h, 0.02f, Color.White.copy(alpha = 0.8f))
                }
            }
        }
        "plant_big", "plant_small" -> {
            val big = b == "plant_big"
            val pot = if (big) 0.46f else 0.3f
            cyl(P, cx, cz, pot * 0.8f, pot * 0.8f, 0f, if (big) 0.5f else 0.34f, col)
            val base = if (big) 0.62f else 0.42f
            val leaves = if (big) 7 else 4
            val greens = listOf(Pal.Mint, Color(0xFF8FCFA6), Color(0xFFB4E3C2))
            for (k in 0 until leaves) {
                val ang = k * 2.4f
                val sway = sin(t * 1.4f + k) * 0.05f
                val lx = cx + cos(ang) * (if (big) 0.26f else 0.16f) + sway
                val lz = cz + sin(ang) * (if (big) 0.26f else 0.16f)
                val h = base + (k % 3) * (if (big) 0.3f else 0.16f)
                blob(P.p(lx, lz, h), P.a * (if (big) 0.3f else 0.2f), greens[k % 3])
            }
        }
        "cat" -> {
            val wag = sin(t * 3f) * 0.12f
            blob(P.p(cx, cz, 0.22f), P.a * 0.42f, col)
            blob(P.p(cx + 0.28f, cz + 0.28f, 0.34f), P.a * 0.27f, col.lt(0.06f))
            val hd = P.p(cx + 0.28f, cz + 0.28f, 0.34f)
            val ear = P.a * 0.12f
            drawPath(polyPath(listOf(hd + Offset(-ear * 1.6f, -ear * 1.2f), hd + Offset(-ear * 0.6f, -ear * 3f), hd + Offset(ear * 0.2f, -ear * 1.2f))), col.dk(0.08f))
            drawPath(polyPath(listOf(hd + Offset(ear * 1.6f, -ear * 1.2f), hd + Offset(ear * 0.6f, -ear * 3f), hd + Offset(-ear * 0.2f, -ear * 1.2f))), col.dk(0.08f))
            drawCircle(Pal.Ink, P.a * 0.025f, hd + Offset(-P.a * 0.08f, 0f))
            drawCircle(Pal.Ink, P.a * 0.025f, hd + Offset(P.a * 0.08f, 0f))
            drawCircle(Pal.PinkDeep, P.a * 0.025f, hd + Offset(0f, P.a * 0.06f))
            drawLine(col.dk(0.12f), P.p(cx - 0.3f, cz - 0.3f, 0.22f), P.p(cx - 0.5f + wag, cz - 0.5f, 0.45f), strokeWidth = P.a * 0.1f, cap = StrokeCap.Round)
        }
        "teddy" -> {
            val c0 = col
            blob(P.p(cx, cz, 0.24f), P.a * 0.34f, c0)
            blob(P.p(cx, cz, 0.62f), P.a * 0.26f, c0.lt(0.05f))
            blob(P.p(cx - 0.18f, cz, 0.84f) + Offset(0f, 0f), P.a * 0.1f, c0.dk(0.05f))
            blob(P.p(cx + 0.18f, cz, 0.84f), P.a * 0.1f, c0.dk(0.05f))
            val hd = P.p(cx, cz, 0.6f)
            drawCircle(Pal.Ink, P.a * 0.025f, hd + Offset(-P.a * 0.09f, -P.a * 0.02f))
            drawCircle(Pal.Ink, P.a * 0.025f, hd + Offset(P.a * 0.09f, -P.a * 0.02f))
            blob(hd + Offset(0f, P.a * 0.07f), P.a * 0.08f, Color(0xFFD9A77C))
            drawLine(Pal.PinkDeep, P.p(cx, cz, 0.43f) + Offset(-P.a * 0.12f, 0f), P.p(cx, cz, 0.43f) + Offset(P.a * 0.12f, 0f), strokeWidth = P.a * 0.07f, cap = StrokeCap.Round)
        }
        "gift_box" -> {
            val bx = Rc(cx - 0.3f, cz - 0.3f, cx + 0.3f, cz + 0.3f)
            rb(P, bx, 0f, 0.42f, col)
            rb(P, Rc(cx - 0.34f, cz - 0.34f, cx + 0.34f, cz + 0.34f), 0.4f, 0.52f, col.lt(0.12f))
            rb(P, Rc(cx - 0.05f, cz - 0.34f, cx + 0.05f, cz + 0.34f), 0.52f, 0.54f, Pal.Butter, 0.02f)
            rb(P, Rc(cx - 0.34f, cz - 0.05f, cx + 0.34f, cz + 0.05f), 0.52f, 0.54f, Pal.Butter, 0.02f)
            blob(P.p(cx - 0.1f, cz, 0.62f), P.a * 0.1f, Pal.Butter)
            blob(P.p(cx + 0.1f, cz, 0.62f), P.a * 0.1f, Pal.Butter)
        }
        else -> rb(P, area, 0f, heightOf(b), col)
    }
}

private fun DrawScope.lampGlow(at: Offset, rad: Float, alpha: Float) {
    drawCircle(
        Brush.radialGradient(listOf(Color(0xFFFFE08A).copy(alpha = alpha * 0.6f), Color(0xFFFFE08A).copy(alpha = 0f)), center = at, radius = rad),
        radius = rad,
        center = at,
    )
}

private fun DrawScope.rug(P: Proj, b: String, a: Color, a2: Color, w: Float, d: Float, cx: Float, cz: Float) {
    val x0 = cx - w / 2f; val x1 = cx + w / 2f; val z0 = cz - d / 2f; val z1 = cz + d / 2f
    val edge = Stroke(width = max(1.5f, P.a * 0.06f), join = StrokeJoin.Round)
    if (b == "rug_round") {
        val outer = ellipse(P, cx, cz, w / 2f, d / 2f, 0.03f)
        drawPath(polyPath(outer), a.dk(0.1f), style = edge)
        drawPath(polyPath(outer), a)
        drawPath(polyPath(ellipse(P, cx, cz, w / 2f * 0.75f, d / 2f * 0.75f, 0.04f)), a2)
        drawPath(polyPath(ellipse(P, cx, cz, w / 2f * 0.46f, d / 2f * 0.46f, 0.05f)), a.lt(0.55f))
    } else {
        val q = listOf(P.p(x0, z0, 0.03f), P.p(x1, z0, 0.03f), P.p(x1, z1, 0.03f), P.p(x0, z1, 0.03f))
        drawPath(polyPath(q), a.dk(0.1f), style = edge)
        drawPath(polyPath(q), a)
        val m = 0.2f
        drawPath(polyPath(listOf(P.p(x0 + m, z0 + m, 0.04f), P.p(x1 - m, z0 + m, 0.04f), P.p(x1 - m, z1 - m, 0.04f), P.p(x0 + m, z1 - m, 0.04f))), a2)
        val m2 = 0.42f
        if (w > 1f && d > 1f) drawPath(polyPath(listOf(P.p(x0 + m2, z0 + m2, 0.05f), P.p(x1 - m2, z0 + m2, 0.05f), P.p(x1 - m2, z1 - m2, 0.05f), P.p(x0 + m2, z1 - m2, 0.05f))), a.lt(0.5f))
    }
}

// ---------------------------------------------------------------------- wall things

internal fun DrawScope.wallArt(P: Proj, b: String, c: Color?, r: Int, along: Float, w: Float, y: Float, bad: Boolean) {
    val t = HouseAnim.t
    val a0 = along - w / 2f; val a1 = along + w / 2f
    val wh = wallHeightOf(b)
    val shade = if (r == 90) 0.08f else 0f
    fun tint(col: Color): Color = (if (bad) lerp(col, Color.Red, 0.45f) else col).dk(shade)
    fun quad(m: Float, ya: Float, yb: Float) = listOf(P.wall(r, a0 + m, ya), P.wall(r, a1 - m, ya), P.wall(r, a1 - m, yb), P.wall(r, a0 + m, yb))
    fun oval(rx: Float, ry: Float, n: Int = 32) = (0 until n).map { k ->
        val ang = 2.0 * PI * k / n
        P.wall(r, along + (cos(ang) * rx).toFloat(), y + (sin(ang) * ry).toFloat())
    }
    val mid = P.wall(r, along, y)
    val line = max(1.5f, P.a * 0.05f)
    fun dropShadow(pts: List<Offset>) = drawPath(polyPath(pts.map { it + Offset(P.a * 0.05f, P.a * 0.07f) }), Pal.Ink.copy(alpha = 0.13f))
    when (b) {
        "wall_clock" -> {
            val rim = oval(w / 2f - 0.08f, wh / 2f)
            dropShadow(rim)
            drawPath(polyPath(rim), tint(Pal.PinkDeep))
            drawPath(polyPath(oval(w / 2f - 0.16f, wh / 2f - 0.08f)), tint(Pal.Milk))
            val rad = P.a * 0.28f
            val ms = System.currentTimeMillis()
            val minute = ((ms / 60000L) % 60L).toFloat()
            val hour = ((ms / 3600000L) % 12L).toFloat() + minute / 60f
            val ma = (minute / 60f * 2f * PI).toFloat()
            val ha = (hour / 12f * 2f * PI).toFloat()
            drawLine(tint(Pal.Ink), mid, mid + Offset(sin(ha) * rad * 0.6f, -cos(ha) * rad * 0.6f), strokeWidth = line * 1.2f, cap = StrokeCap.Round)
            drawLine(tint(Pal.Ink), mid, mid + Offset(sin(ma) * rad * 0.9f, -cos(ma) * rad * 0.9f), strokeWidth = line * 0.8f, cap = StrokeCap.Round)
            drawCircle(tint(Pal.Gold), P.a * 0.04f, mid)
        }
        "mirror_round" -> {
            val rim = oval(w / 2f - 0.08f, wh / 2f)
            dropShadow(rim)
            drawPath(polyPath(rim), tint(Pal.Gold))
            val glass = oval(w / 2f - 0.15f, wh / 2f - 0.07f)
            drawPath(polyPath(glass), Brush.linearGradient(listOf(tint(Color(0xFFEAF7FF)), tint(Color(0xFFBFE0F5))), start = mid + Offset(-P.a * 0.4f, -P.a * 0.6f), end = mid + Offset(P.a * 0.4f, P.a * 0.6f)))
            drawLine(Color.White.copy(alpha = 0.7f), mid + Offset(-P.a * 0.18f, -P.a * 0.1f), mid + Offset(P.a * 0.02f, -P.a * 0.38f), strokeWidth = line, cap = StrokeCap.Round)
        }
        "wall_shelf" -> {
            val board = listOf(P.wall(r, a0 + 0.02f, y - 0.05f), P.wall(r, a1 - 0.02f, y - 0.05f), P.wall(r, a1 - 0.02f, y + 0.05f), P.wall(r, a0 + 0.02f, y + 0.05f))
            dropShadow(board)
            drawPath(polyPath(board), tint(Pal.Wood))
            drawPath(polyPath(board), tint(Pal.WoodDark), style = Stroke(width = line, join = StrokeJoin.Round))
            val cols = listOf(Pal.Pink, Pal.Lilac, Pal.Butter)
            for (k in 0 until 3) {
                val ax = a0 + 0.2f + k * 0.18f
                val pts = listOf(P.wall(r, ax, y + 0.05f), P.wall(r, ax + 0.14f, y + 0.05f), P.wall(r, ax + 0.14f, y + 0.4f + 0.04f * k), P.wall(r, ax, y + 0.4f + 0.04f * k))
                drawPath(polyPath(pts), tint(cols[k]))
            }
            blob(P.wall(r, a1 - 0.3f, y + 0.22f), P.a * 0.13f, tint(Pal.Mint))
            val pot = P.wall(r, a1 - 0.3f, y + 0.08f)
            drawCircle(tint(Pal.PinkDeep), P.a * 0.07f, pot)
        }
        "string_lights" -> {
            val colors = listOf(Pal.Butter, Pal.PinkDeep, Pal.Sky, Pal.Mint, Color(0xFFFFAB91))
            var prev: Offset? = null
            for (k in 0..12) {
                val u = k / 12f
                val pt = P.wall(r, a0 + 0.1f + (w - 0.2f) * u, y + 0.15f - 0.3f * sin(u * PI.toFloat()))
                prev?.let { drawLine(tint(Color(0xFF8D6E63)), it, pt, strokeWidth = max(1f, P.a * 0.02f)) }
                prev = pt
                if (k % 2 == 0) {
                    val tw = 0.55f + 0.45f * sin(t * 3f + k * 1.7f)
                    val bc = tint(colors[(k / 2) % colors.size])
                    drawCircle(bc.copy(alpha = 0.28f * tw), P.a * 0.2f, pt + Offset(0f, P.a * 0.06f))
                    drawCircle(bc, P.a * 0.07f, pt + Offset(0f, P.a * 0.06f))
                }
            }
        }
        "window_day" -> {
            val outer = quad(0.04f, y - wh / 2f, y + wh / 2f)
            dropShadow(outer)
            drawPath(polyPath(outer), tint(Pal.Milk))
            val glass = quad(0.12f, y - wh / 2f + 0.08f, y + wh / 2f - 0.08f)
            drawPath(polyPath(glass), Brush.verticalGradient(listOf(tint(Color(0xFF9FD4FF)), tint(Color(0xFFE4F4FF))), startY = glass[3].y, endY = glass[0].y))
            // sun and a drifting cloud
            val sunC = P.wall(r, a0 + 0.45f * w, y + wh * 0.22f)
            drawCircle(Color(0xFFFFE9A8).copy(alpha = 0.35f), P.a * 0.34f, sunC)
            drawCircle(tint(Color(0xFFFFE08A)), P.a * 0.16f, sunC)
            val cx0 = ((t * 0.04f) % 1f)
            val cl = P.wall(r, a0 + 0.2f + (w - 0.4f) * cx0, y - wh * 0.08f)
            drawCircle(Color.White.copy(alpha = 0.9f), P.a * 0.1f, cl)
            drawCircle(Color.White.copy(alpha = 0.9f), P.a * 0.13f, cl + Offset(P.a * 0.13f, -P.a * 0.02f))
            drawCircle(Color.White.copy(alpha = 0.9f), P.a * 0.09f, cl + Offset(P.a * 0.26f, 0f))
            drawLine(tint(Pal.Milk), P.wall(r, along, y - wh / 2f + 0.08f), P.wall(r, along, y + wh / 2f - 0.08f), strokeWidth = line * 1.4f)
            drawLine(tint(Pal.Milk), P.wall(r, a0 + 0.12f, y), P.wall(r, a1 - 0.12f, y), strokeWidth = line * 1.4f)
            // curtains
            val cur = tint(c ?: Pal.Pink)
            drawPath(polyPath(quad(0.0f, y - wh / 2f - 0.02f, y + wh / 2f + 0.1f).let { q -> listOf(q[0], P.wall(r, a0 + 0.2f, y - wh / 2f - 0.02f), P.wall(r, a0 + 0.2f, y + wh / 2f + 0.1f), q[3]) }), cur)
            drawPath(polyPath(quad(0.0f, y - wh / 2f - 0.02f, y + wh / 2f + 0.1f).let { q -> listOf(P.wall(r, a1 - 0.2f, y - wh / 2f - 0.02f), q[1], q[2], P.wall(r, a1 - 0.2f, y + wh / 2f + 0.1f)) }), cur)
            drawLine(tint(Pal.Gold), P.wall(r, a0 - 0.05f, y + wh / 2f + 0.1f), P.wall(r, a1 + 0.05f, y + wh / 2f + 0.1f), strokeWidth = line * 1.6f, cap = StrokeCap.Round)
        }
        else -> { // frame_art, frame_heart
            val outer = quad(0.06f, y - wh / 2f, y + wh / 2f)
            dropShadow(outer)
            drawPath(polyPath(outer), tint(Pal.Milk))
            val inner = quad(0.16f, y - wh / 2f + 0.1f, y + wh / 2f - 0.1f)
            val bgc = if (b == "frame_heart") Pal.PinkSoft else Pal.LilacSoft
            drawPath(polyPath(inner), Brush.verticalGradient(listOf(tint(bgc.lt(0.3f)), tint(bgc)), startY = inner[3].y, endY = inner[0].y))
            if (b == "frame_heart") {
                val hc = mid
                val s = P.a * 0.16f
                blob(hc + Offset(-s * 0.55f, -s * 0.2f), s * 0.7f, tint(Pal.PinkDeep))
                blob(hc + Offset(s * 0.55f, -s * 0.2f), s * 0.7f, tint(Pal.PinkDeep))
                drawPath(polyPath(listOf(hc + Offset(-s * 1.15f, 0f), hc + Offset(s * 1.15f, 0f), hc + Offset(0f, s * 1.35f))), tint(Pal.PinkDeep))
            } else {
                // simple pastel landscape: hills + sun
                val bl = inner[0]; val br = inner[1]
                drawCircle(tint(Pal.Butter), P.a * 0.1f, mid + Offset(P.a * 0.12f, -P.a * 0.2f))
                val hill1 = listOf(bl, mid + Offset(-P.a * 0.1f, -P.a * 0.02f), mid + Offset(P.a * 0.1f, P.a * 0.15f), br)
                drawPath(polyPath(hill1), tint(Pal.Mint))
                drawPath(polyPath(listOf(bl, mid + Offset(-P.a * 0.25f, P.a * 0.1f), br)), tint(Pal.Mint.dk(0.1f)))
            }
        }
    }
}

// ---------------------------------------------------------------------- the room

internal fun DrawScope.drawDioramaRoom(P: Proj, wall: Look?, floor: Look?) {
    val R = ROOM.toFloat()
    val H = WALL_H
    val slab = 0.34f
    // base slab under the floor, like a diorama
    val slabC = Color(0xFFE5C396)
    val slabFront = listOf(P.p(0f, R), P.p(R, R), P.p(R, R, -slab), P.p(0f, R, -slab))
    val slabSide = listOf(P.p(R, 0f), P.p(R, R), P.p(R, R, -slab), P.p(R, 0f, -slab))
    val rr = Stroke(width = max(2f, P.a * 0.1f), join = StrokeJoin.Round)
    drawPath(polyPath(slabFront), slabC, style = rr)
    drawPath(polyPath(slabSide), slabC.dk(0.14f), style = rr)
    drawPath(polyPath(slabFront), Brush.verticalGradient(listOf(slabC.lt(0.1f), slabC.dk(0.06f)), startY = slabFront[3].y, endY = slabFront[0].y))
    drawPath(polyPath(slabSide), Brush.verticalGradient(listOf(slabC.dk(0.08f), slabC.dk(0.2f)), startY = slabSide[3].y, endY = slabSide[0].y))

    // floor
    val fc = floor?.tcs?.takeIf { it.isNotEmpty() }
        ?: listOf(Color(0xFFE8C9A0), Color(0xFFDFBB90), Color(0xFFECD0AA), Color(0xFFD9B48A), Color(0xFFE4C39A))
    val ft = floor?.tt ?: "planks"
    for (i in 0 until ROOM) for (j in 0 until ROOM) {
        val col = when (ft) {
            "checker" -> fc[(i + j) % fc.size]
            "planks" -> fc[(j + (if (i % 4 == 3) 1 else 0)) % fc.size]
            "stone" -> fc[(i * 3 + j * 5) % fc.size]
            else -> fc[0]
        }
        drawPath(polyPath(listOf(P.p(i.toFloat(), j.toFloat()), P.p(i + 1f, j.toFloat()), P.p(i + 1f, j + 1f), P.p(i.toFloat(), j + 1f))), col)
    }
    val seam = Pal.Ink.copy(alpha = if (ft == "planks") 0.13f else 0.07f)
    val sw = max(1f, P.a * 0.03f)
    if (ft == "planks") {
        for (k in 0..ROOM) drawLine(seam, P.p(0f, k.toFloat()), P.p(R, k.toFloat()), strokeWidth = sw)
        for (j in 0 until ROOM) for (i in 0..ROOM step 4) {
            val xi = (i + (j % 2) * 2).toFloat()
            if (xi in 0f..R) drawLine(seam, P.p(xi, j.toFloat()), P.p(xi, j + 1f), strokeWidth = sw)
        }
    } else {
        for (k in 0..ROOM) {
            drawLine(seam, P.p(k.toFloat(), 0f), P.p(k.toFloat(), R), strokeWidth = sw)
            drawLine(seam, P.p(0f, k.toFloat()), P.p(R, k.toFloat()), strokeWidth = sw)
        }
    }
    // warm light pool on the floor
    val pool = P.p(R * 0.55f, R * 0.55f)
    drawCircle(
        Brush.radialGradient(listOf(Color(0xFFFFE9B8).copy(alpha = 0.32f), Color(0xFFFFE9B8).copy(alpha = 0f)), center = pool, radius = P.a * R * 0.9f),
        radius = P.a * R * 0.9f,
        center = pool,
    )
    // contact darkening along the walls
    for (k in 1..4) {
        val m = 0.18f * k
        val al = 0.05f
        drawPath(polyPath(listOf(P.p(0f, 0f), P.p(R, 0f), P.p(R, m), P.p(0f, m))), Pal.Ink.copy(alpha = al))
        drawPath(polyPath(listOf(P.p(0f, 0f), P.p(m, 0f), P.p(m, R), P.p(0f, R))), Pal.Ink.copy(alpha = al))
    }

    // walls: pink back wall + lilac side wall by default, or the bought paint
    val wc = wall?.tcs?.takeIf { it.isNotEmpty() }
    val stripe = wall?.tt == "stripe"
    val backBase = wc?.get(0) ?: Color(0xFFF7CFE0)
    val leftBase = wc?.get(0)?.dk(0.07f) ?: Color(0xFFDCCDF5)
    for (k in 0 until ROOM) {
        val cb = if (stripe && wc != null) wc[k % wc.size] else backBase
        val cl = if (stripe && wc != null) wc[k % wc.size].dk(0.07f) else leftBase
        val bq = listOf(P.p(k.toFloat(), 0f), P.p(k + 1f, 0f), P.p(k + 1f, 0f, H), P.p(k.toFloat(), 0f, H))
        val lq = listOf(P.p(0f, k.toFloat()), P.p(0f, k + 1f), P.p(0f, k + 1f, H), P.p(0f, k.toFloat(), H))
        drawPath(polyPath(bq), Brush.verticalGradient(listOf(cb.lt(0.1f), cb.dk(0.05f)), startY = bq[3].y, endY = bq[0].y))
        drawPath(polyPath(lq), Brush.verticalGradient(listOf(cl.lt(0.06f), cl.dk(0.07f)), startY = lq[3].y, endY = lq[0].y))
    }
    // gentle sunlight wash on the back wall
    val wash = P.p(R * 0.62f, 0f, H * 0.55f)
    drawCircle(
        Brush.radialGradient(listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0f)), center = wash, radius = P.a * 3.2f),
        radius = P.a * 3.2f,
        center = wash,
    )
    // baseboards and crown
    val trim = Pal.Milk
    drawPath(polyPath(listOf(P.p(0f, 0f), P.p(R, 0f), P.p(R, 0f, 0.26f), P.p(0f, 0f, 0.26f))), trim)
    drawPath(polyPath(listOf(P.p(0f, 0f), P.p(0f, R), P.p(0f, R, 0.26f), P.p(0f, 0f, 0.26f))), trim.dk(0.07f))
    drawPath(polyPath(listOf(P.p(0f, 0f, H - 0.2f), P.p(R, 0f, H - 0.2f), P.p(R, 0f, H), P.p(0f, 0f, H))), trim)
    drawPath(polyPath(listOf(P.p(0f, 0f, H - 0.2f), P.p(0f, R, H - 0.2f), P.p(0f, R, H), P.p(0f, 0f, H))), trim.dk(0.07f))
    // thick wall tops (the cut edge of the diorama)
    val th = 0.2f
    val topC = Color(0xFFFFFAF2)
    drawPath(polyPath(listOf(P.p(-th, -th, H), P.p(R, -th, H), P.p(R, 0f, H), P.p(0f, 0f, H), P.p(0f, R, H), P.p(-th, R, H))), topC)
    drawPath(polyPath(listOf(P.p(-th, -th, H), P.p(R, -th, H), P.p(R, -th, H - 0.12f), P.p(-th, -th, H - 0.12f))), trim.dk(0.04f))
    drawPath(polyPath(listOf(P.p(-th, -th, H), P.p(-th, R, H), P.p(-th, R, H - 0.12f), P.p(-th, -th, H - 0.12f))), trim.dk(0.12f))
}

/** Dust motes drifting in the warm light. */
internal fun DrawScope.drawSparkles(P: Proj) {
    val t = HouseAnim.t
    val R = ROOM.toFloat()
    for (i in 0 until 12) {
        val u = ((i * 0.6180339f) + t * 0.012f * (1f + (i % 3) * 0.4f)) % 1f
        val x = (0.1f + 0.8f * ((i * 0.37f) % 1f)) * R
        val z = (0.1f + 0.8f * ((i * 0.71f + 0.2f) % 1f)) * R
        val h = u * (WALL_H - 0.4f) + 0.3f
        val al = (sin(u * PI.toFloat())).coerceIn(0f, 1f) * 0.5f
        drawCircle(Color.White.copy(alpha = al), max(1.2f, P.a * (0.025f + 0.012f * (i % 3))), P.p(x, z, h) + Offset(sin(t * 0.8f + i) * P.a * 0.1f, 0f))
    }
}
