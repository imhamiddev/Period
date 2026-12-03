package dev.imhamid.period.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin

/*
 * Most shop pieces are drawn from a small "recipe" stored in catalog.json (key "recipes", filled by
 * supabase/gen_house_catalog.py): a few boxes, cylinders, blobs, glows ... in the item's own colours.
 * Hand-drawn pieces in HouseArt.kt win; a piece whose base has a recipe uses it instead of the plain box.
 *
 * Floor recipes (coordinates u, v = 0..1 over the footprint seen from the front, heights in cells):
 *   B u0 v0 u1 v1 h0 h1 [bevel]   rounded box          C cu cv rx rz h0 h1   cylinder (radii in cells)
 *   O cu cv h rad                 shaded ball          G cu cv h rad         soft light glow
 *   W cu cv rx rz h               flat disc / water    N cu cv rx rz h0 h1   cone
 *   Q u0 v0 u1 v1 h               flat rectangle
 * Wall recipes (u along the width 0..1, v up the height 0..1):
 *   R u0 v0 u1 v1   rectangle     E cu cv ru rv   oval (radii as fractions)   G cu cv rad   glow
 *   L u0 v0 u1 v1 width   line    P u v u v ...   polygon
 * Every part: kind, numbers, colour, anim. Colour: c, c2, w (milk), k (ink), #rrggbb; each trailing + lightens, - darkens.
 * anim: 0 none, 1 sway, 2 bob, 3 pulse / blink, 4 roam, 5 ripple.
 */
internal class RPart(val t: Char, val v: FloatArray, val role: Int, val fixed: Color, val shade: Int, val anim: Int)

internal class Recipe(val h: Float, val small: Boolean, val round: Boolean, val parts: List<RPart>)

internal object HouseRecipes {
    private var floor: Map<String, Recipe> = emptyMap()
    private var wall: Map<String, Recipe> = emptyMap()

    fun load(root: JSONObject) {
        val fl = HashMap<String, Recipe>()
        val wl = HashMap<String, Recipe>()
        val rs = root.optJSONObject("recipes") ?: return
        val keys = rs.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val o = rs.optJSONObject(k) ?: continue
            val parts = ArrayList<RPart>()
            val arr = o.optJSONArray("p") ?: JSONArray()
            for (i in 0 until arr.length()) parse(arr.optJSONArray(i))?.let { parts.add(it) }
            val rc = Recipe(o.optDouble("h", 0.7).toFloat(), o.optBoolean("small", false), o.optBoolean("round", false), parts)
            if (o.optBoolean("wall", false)) wl[k] = rc else fl[k] = rc
        }
        floor = fl
        wall = wl
    }

    fun floorOf(b: String): Recipe? = floor[b]
    fun wallOf(b: String): Recipe? = wall[b]

    private fun parse(a: JSONArray?): RPart? {
        if (a == null || a.length() < 2) return null
        val t = a.optString(0).firstOrNull() ?: return null
        val nums = ArrayList<Float>()
        var col = "c"
        var anim = 0
        for (i in 1 until a.length()) {
            val x = a.opt(i)
            if (x is Number) nums.add(x.toFloat()) else if (x is String && x.isNotEmpty()) col = x
            if (x is JSONArray) anim = x.optInt(0)
        }
        // an animation is written as a one-element array: [3]
        var shade = 0
        var s = col
        while (s.endsWith("+")) { shade++; s = s.dropLast(1) }
        while (s.endsWith("-")) { shade--; s = s.dropLast(1) }
        var role = 4
        var fixed = Color.Gray
        when (s) {
            "c" -> role = 0
            "c2" -> role = 1
            "w" -> role = 2
            "k" -> role = 3
            else -> fixed = runCatching { Color(android.graphics.Color.parseColor(s)) }.getOrDefault(Color.Gray)
        }
        return RPart(t, nums.toFloatArray(), role, fixed, shade, anim)
    }
}

private fun Color.lt(f: Float) = lerp(this, Color.White, f)
private fun Color.dk(f: Float) = lerp(this, Color.Black, f)

private fun RPart.color(c: Color, c2: Color, bad: Boolean): Color {
    var base = when (role) { 0 -> c; 1 -> c2; 2 -> Pal.Milk; 3 -> Pal.Ink; else -> fixed }
    if (shade > 0) base = base.lt(0.14f * shade) else if (shade < 0) base = base.dk(0.12f * -shade)
    return if (bad) lerp(base, Color.Red, 0.45f) else base
}

/** Footprint point (u, v) in the recipe's own frame -> world, turned to face [front] (0:+z 1:+x 2:-z 3:-x). */
private fun mapU(front: Int, u: Float, v: Float) = when (front) { 0 -> u; 1 -> v; 2 -> 1f - u; else -> 1f - v }
private fun mapV(front: Int, u: Float, v: Float) = when (front) { 0 -> v; 1 -> 1f - u; 2 -> 1f - v; else -> u }

internal fun DrawScope.drawRecipe(P: Proj, rc: Recipe, c: Color?, c2: Color?, bad: Boolean, w: Float, d: Float, cx: Float, cz: Float, r: Int) {
    val t = HouseAnim.t
    val x0 = cx - w / 2f; val z0 = cz - d / 2f
    val front = (((r % 360) / 90) + 4) % 4
    val col = c ?: Pal.Wood
    val acc = c2 ?: col.dk(0.1f)
    fun wx(u: Float, v: Float) = x0 + w * mapU(front, u, v)
    fun wz(u: Float, v: Float) = z0 + d * mapV(front, u, v)
    // painter's order: far parts first, lower first
    val order = rc.parts.withIndex().sortedBy { (i, p) ->
        val a = p.v
        val cu = if (p.t == 'B' || p.t == 'Q') (a[0] + a[2]) / 2f else a[0]
        val cv = if (p.t == 'B' || p.t == 'Q') (a[1] + a[3]) / 2f else a[1]
        wx(cu, cv) + wz(cu, cv) + i * 0.0001f
    }
    for ((_, p) in order) {
        val a = p.v
        val k = p.color(col, acc, bad)
        when (p.t) {
            'B' -> if (a.size >= 6) {
                val ax = wx(a[0], a[1]); val bx = wx(a[2], a[3]); val az = wz(a[0], a[1]); val bz = wz(a[2], a[3])
                rbox(P, minOf(ax, bx), minOf(az, bz), maxOf(ax, bx), maxOf(az, bz), a[4], a[5], k, if (a.size > 6) a[6] else 0.05f)
            }
            'C' -> if (a.size >= 6) cyl(P, wx(a[0], a[1]), wz(a[0], a[1]), a[2], a[3], a[4], a[5], k)
            'O' -> if (a.size >= 4) {
                var ux = wx(a[0], a[1]); val uz = wz(a[0], a[1]); var h = a[2]
                if (p.anim == 1) ux += sin(t * 1.4f + a[0] * 7f) * 0.05f
                if (p.anim == 2) h += sin(t * 2f + a[1] * 5f) * 0.05f
                blob(P.p(ux, uz, h), P.a * a[3], k)
            }
            'G' -> if (a.size >= 4) {
                val pulse = if (p.anim == 3) 0.65f + 0.35f * sin(t * 2.6f + a[0] * 3f) else 1f
                val at = P.p(wx(a[0], a[1]), wz(a[0], a[1]), a[2])
                val rad = P.a * a[3]
                drawCircle(Brush.radialGradient(listOf(k.copy(alpha = 0.55f * pulse), k.copy(alpha = 0f)), center = at, radius = rad), radius = rad, center = at)
            }
            'W' -> if (a.size >= 5) {
                var ux = wx(a[0], a[1]); var uz = wz(a[0], a[1])
                if (p.anim == 4) { ux = x0 + w * (0.5f + 0.32f * sin(t * 0.55f)); uz = z0 + d * (0.5f + 0.32f * sin(t * 0.41f + 1f)) }
                val poly = ellipse(P, ux, uz, a[2], a[3], a[4])
                drawPath(polyPath(poly), k)
                if (p.anim == 5) {
                    for (n in 0 until 2) {
                        val ph = ((t * 0.35f + n * 0.5f) % 1f)
                        drawPath(polyPath(ellipse(P, ux, uz, a[2] * (0.25f + 0.7f * ph), a[3] * (0.25f + 0.7f * ph), a[4] + 0.01f)), k.lt(0.5f).copy(alpha = 0.5f * (1f - ph)), style = Stroke(width = max(1f, P.a * 0.03f)))
                    }
                }
            }
            'N' -> if (a.size >= 6) {
                val ux = wx(a[0], a[1]); val uz = wz(a[0], a[1])
                val bot = ellipse(P, ux, uz, a[2], a[3], a[4])
                val apex = P.p(ux, uz, a[5])
                val lb = bot.minBy { it.x }; val rb = bot.maxBy { it.x }
                drawPath(polyPath(bot), k.dk(0.18f))
                drawPath(polyPath(listOf(lb, rb, apex)), Brush.linearGradient(listOf(k.lt(0.15f), k.dk(0.14f)), start = lb, end = rb))
            }
            'Q' -> if (a.size >= 5) {
                val ax = wx(a[0], a[1]); val bx = wx(a[2], a[3]); val az = wz(a[0], a[1]); val bz = wz(a[2], a[3])
                val xa = minOf(ax, bx); val xb = maxOf(ax, bx); val za = minOf(az, bz); val zb = maxOf(az, bz)
                val h = a[4]
                var kk = k
                if (p.anim == 3) kk = k.lt(0.12f * (0.5f + 0.5f * sin(t * 2.2f)))
                drawPath(polyPath(listOf(P.p(xa, za, h), P.p(xb, za, h), P.p(xb, zb, h), P.p(xa, zb, h))), kk)
            }
        }
    }
}

/** A wall piece from a recipe: [along] is the centre along the wall, [y] the centre height, [wh] the height of the piece. */
internal fun DrawScope.drawWallRecipe(P: Proj, rc: Recipe, c: Color?, r: Int, along: Float, w: Float, y: Float, wh: Float, bad: Boolean) {
    val t = HouseAnim.t
    val col = c ?: Pal.Pink
    val acc = col.dk(0.12f)
    val a0 = along - w / 2f
    val v0 = y - wh / 2f
    val shade = if (r == 90) 0.08f else 0f
    fun pt(u: Float, v: Float) = P.wall(r, a0 + u * w, v0 + v * wh)
    val line = max(1.5f, P.a * 0.05f)
    for (p in rc.parts) {
        val a = p.v
        val k = p.color(col, acc, bad).dk(shade)
        when (p.t) {
            'R' -> if (a.size >= 4) drawPath(polyPath(listOf(pt(a[0], a[1]), pt(a[2], a[1]), pt(a[2], a[3]), pt(a[0], a[3]))), k)
            'E' -> if (a.size >= 4) {
                val pts = (0 until 28).map { n ->
                    val ang = 2.0 * PI * n / 28.0
                    pt(a[0] + (kotlin.math.cos(ang) * a[2]).toFloat(), a[1] + (sin(ang) * a[3]).toFloat())
                }
                drawPath(polyPath(pts), k)
            }
            'G' -> if (a.size >= 3) {
                val pulse = if (p.anim == 3) 0.6f + 0.4f * sin(t * 2.6f + a[0] * 4f) else 1f
                val at = pt(a[0], a[1])
                val rad = P.a * a[2]
                drawCircle(Brush.radialGradient(listOf(k.copy(alpha = 0.5f * pulse), k.copy(alpha = 0f)), center = at, radius = rad), radius = rad, center = at)
            }
            'L' -> if (a.size >= 5) {
                val blink = if (p.anim == 3) (0.7f + 0.3f * sin(t * 3f)) else 1f
                drawLine(k.copy(alpha = blink), pt(a[0], a[1]), pt(a[2], a[3]), strokeWidth = max(1f, line * a[4]), cap = StrokeCap.Round)
            }
            'P' -> if (a.size >= 6) {
                val pts = ArrayList<Offset>()
                var i = 0
                while (i + 1 < a.size) { pts.add(pt(a[i], a[i + 1])); i += 2 }
                drawPath(polyPath(pts), k)
            }
        }
    }
}
