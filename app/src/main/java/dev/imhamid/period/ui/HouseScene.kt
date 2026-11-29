package dev.imhamid.period.ui

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import dev.imhamid.period.data.HouseItem
import dev.imhamid.period.data.HouseState
import dev.imhamid.period.data.Placed
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/*
 * The shared home, drawn natively (isometric room on a Compose Canvas).
 * It replaces the old WebView + three.js scene, which stayed blank on some phones/WebViews.
 * Same data as before: catalog.json (looks) + HouseState.layout (what stands where).
 */

private const val ROOM = 8
private const val WALL_H = 4f
private val PinkEdge = Color(0xFFE8417A)

// ---------------------------------------------------------------------- looks (extra fields of catalog.json)
class Look(
    val b: String,
    val c: Color?,
    val c2: Color?,
    val y: Float,
    val tt: String,
    val tcs: List<Color>,
    val w: Int,
    val d: Int,
    val kind: String,
)

object HouseLooks {
    private var map: Map<String, Look> = emptyMap()

    fun load(ctx: Context) {
        if (map.isNotEmpty()) return
        runCatching {
            val root = JSONObject(ctx.assets.open("house/catalog.json").bufferedReader().use { it.readText() })
            val arr = root.getJSONArray("items")
            val m = HashMap<String, Look>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val opts = o.optJSONObject("o")
                val t = o.optJSONObject("t")
                val cols = ArrayList<Color>()
                val ca = t?.optJSONArray("c")
                if (ca != null) for (k in 0 until ca.length()) col(ca.getString(k))?.let { cols.add(it) }
                m[o.getString("id")] = Look(
                    o.optString("b"), col(opts?.optString("c")), col(opts?.optString("c2")),
                    o.optDouble("y", 2.0).toFloat(), t?.optString("t") ?: "", cols,
                    o.optInt("w", 1), o.optInt("d", 1), o.optString("kind", "floor"),
                )
            }
            map = m
        }
    }

    fun of(id: String): Look? = map[id]

    private fun col(s: String?): Color? =
        if (s.isNullOrEmpty()) null else runCatching { Color(android.graphics.Color.parseColor(s)) }.getOrNull()
}

private fun Color.light(f: Float) = lerp(this, Color.White, f)
private fun Color.dark(f: Float) = lerp(this, Color.Black, f)

private fun heightOf(b: String): Float = when (b) {
    "sofa" -> 0.6f; "armchair" -> 0.65f; "beanbag" -> 0.5f; "bed" -> 0.55f; "bookshelf" -> 1.8f
    "coffee_table" -> 0.4f; "counter" -> 0.95f; "desk" -> 0.8f; "desk_chair" -> 0.65f; "dining_table" -> 0.8f
    "floor_lamp" -> 1.7f; "fridge" -> 1.9f; "nightstand" -> 0.65f; "plant_big" -> 1.4f; "plant_small" -> 0.6f
    "cat" -> 0.45f; "tv_stand" -> 1.0f; "wardrobe" -> 2.1f; "aquarium" -> 1.0f; "chair_wood" -> 0.65f
    "gift_box" -> 0.5f; "teddy" -> 0.6f
    else -> 0.7f
}

private fun isDeco(b: String) = b == "plant_big" || b == "plant_small" || b == "floor_lamp" || b == "cat" || b == "teddy" || b == "gift_box"

private fun baseColor(b: String): Color = when (b) {
    "bookshelf", "wardrobe", "chair_wood" -> Color(0xFFC58F5A)
    "coffee_table", "dining_table", "nightstand", "desk" -> Color(0xFFD9A870)
    "counter" -> Color(0xFFF5EFE8)
    "fridge" -> Color(0xFFECEFF1)
    "tv_stand" -> Color(0xFF546E7A)
    "aquarium" -> Color(0xFF81D4FA)
    "floor_lamp" -> Color(0xFFFFE082)
    "plant_big", "plant_small" -> Color(0xFFD7A07A)
    "cat" -> Color(0xFFFFE0B2)
    "teddy" -> Color(0xFFD7B59A)
    "gift_box" -> Color(0xFFEF5350)
    else -> Color(0xFFD9A870)
}

private fun emojiOf(b: String): String = when (b) {
    "sofa", "armchair", "beanbag" -> "🛋"
    "bed" -> "🛏"
    "bookshelf", "wall_shelf" -> "📚"
    "coffee_table" -> "☕"
    "counter" -> "🍳"
    "desk" -> "💻"
    "desk_chair", "chair_wood" -> "🪑"
    "dining_table" -> "🍽"
    "floor_lamp" -> "💡"
    "fridge" -> "❄"
    "nightstand" -> "🕯"
    "plant_big", "plant_small" -> "🌿"
    "cat" -> "🐱"
    "tv_stand" -> "📺"
    "wardrobe" -> "🚪"
    "aquarium" -> "🐠"
    "gift_box" -> "🎁"
    "teddy" -> "🐻"
    "frame_art" -> "🖼"
    "frame_heart" -> "❤"
    "window_day" -> "🌤"
    "wall_clock" -> "🕒"
    else -> ""
}

private fun wallHeightOf(b: String): Float = when (b) {
    "frame_art" -> 1.2f; "frame_heart" -> 0.9f; "window_day" -> 1.6f; "wall_clock" -> 0.8f
    "wall_shelf" -> 0.35f; "mirror_round" -> 1.1f; "string_lights" -> 0.35f
    else -> 1f
}

// ---------------------------------------------------------------------- projection
class Proj(val a: Float, val ox: Float, val oy: Float) {
    val hv = a * 0.95f
    fun p(x: Float, z: Float, h: Float = 0f) = Offset(ox + (x - z) * a, oy + (x + z) * a * 0.5f - h * hv)

    /** Floor cell coordinates under a screen point. */
    fun floorAt(sx: Float, sy: Float): Pair<Float, Float> {
        val u = (sx - ox) / a
        val v = (sy - oy) / (a * 0.5f)
        return Pair((u + v) / 2f, (v - u) / 2f)
    }

    fun wall(r: Int, along: Float, y: Float): Offset = if (r == 0) p(along, 0f, y) else p(0f, along, y)
}

// ---------------------------------------------------------------------- drawing
private val emojiPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
    textAlign = android.graphics.Paint.Align.CENTER
}

private fun DrawScope.emoji(s: String, cx: Float, baseY: Float, size: Float, alpha: Float = 1f) {
    if (s.isEmpty()) return
    emojiPaint.textSize = size
    emojiPaint.alpha = (alpha * 255f).toInt().coerceIn(0, 255)
    drawContext.canvas.nativeCanvas.drawText(s, cx, baseY, emojiPaint)
}

private fun polyPath(pts: List<Offset>): Path {
    val path = Path()
    path.moveTo(pts[0].x, pts[0].y)
    for (i in 1 until pts.size) path.lineTo(pts[i].x, pts[i].y)
    path.close()
    return path
}

private fun DrawScope.poly(pts: List<Offset>, c: Color) = drawPath(polyPath(pts), c)
private fun DrawScope.polyStroke(pts: List<Offset>, c: Color, w: Float) = drawPath(polyPath(pts), c, style = Stroke(width = w))

private fun DrawScope.box(P: Proj, x0: Float, z0: Float, x1: Float, z1: Float, h: Float, c: Color) {
    poly(listOf(P.p(x0, z1), P.p(x1, z1), P.p(x1, z1, h), P.p(x0, z1, h)), c)
    poly(listOf(P.p(x1, z0), P.p(x1, z1), P.p(x1, z1, h), P.p(x1, z0, h)), c.dark(0.2f))
    poly(listOf(P.p(x0, z0, h), P.p(x1, z0, h), P.p(x1, z1, h), P.p(x0, z1, h)), c.light(0.25f))
}

private fun ellipse(P: Proj, cx: Float, cz: Float, rx: Float, rz: Float, h: Float): List<Offset> =
    (0 until 36).map { k ->
        val t = (2.0 * PI * k / 36.0)
        P.p(cx + (cos(t) * rx).toFloat(), cz + (sin(t) * rz).toFloat(), h)
    }

private fun DrawScope.floorThing(P: Proj, b: String, kind: String, c: Color?, c2: Color?, w: Float, d: Float, cx: Float, cz: Float, bad: Boolean) {
    val x0 = cx - w / 2f; val x1 = cx + w / 2f; val z0 = cz - d / 2f; val z1 = cz + d / 2f
    fun tint(col: Color) = if (bad) lerp(col, Color.Red, 0.5f) else col
    if (kind == "rug") {
        val a = tint(c ?: Color(0xFFF8BBD0)); val a2 = tint(c2 ?: a.dark(0.1f))
        if (b == "rug_round") {
            poly(ellipse(P, cx, cz, w / 2f, d / 2f, 0.02f), a)
            poly(ellipse(P, cx, cz, w / 2f * 0.62f, d / 2f * 0.62f, 0.03f), a2)
        } else {
            poly(listOf(P.p(x0, z0, 0.02f), P.p(x1, z0, 0.02f), P.p(x1, z1, 0.02f), P.p(x0, z1, 0.02f)), a)
            val m = 0.22f
            poly(listOf(P.p(x0 + m, z0 + m, 0.03f), P.p(x1 - m, z0 + m, 0.03f), P.p(x1 - m, z1 - m, 0.03f), P.p(x0 + m, z1 - m, 0.03f)), a2)
        }
        return
    }
    val col = tint(c ?: baseColor(b))
    val h = heightOf(b)
    if (isDeco(b)) {
        val m = 0.14f
        box(P, x0 + m, z0 + m, x1 - m, z1 - m, 0.12f, col.light(0.3f))
        val es = P.a * 2.1f
        val top = P.p(cx, cz, 0.12f)
        emoji(emojiOf(b), top.x, top.y + es * 0.1f, if (h > 1f) es * 1.5f else es)
    } else {
        box(P, x0, z0, x1, z1, h, col)
        val es = P.a * (if (h > 1.2f) 1.5f else 1.25f)
        val mid = P.p(cx, cz, h * (if (h > 1.2f) 0.6f else 1f))
        emoji(emojiOf(b), mid.x, mid.y + es * 0.3f, es)
    }
}

private fun DrawScope.wallThing(P: Proj, b: String, c: Color?, r: Int, along: Float, w: Float, y: Float, bad: Boolean) {
    val a0 = along - w / 2f; val a1 = along + w / 2f
    val wh = wallHeightOf(b)
    val shade = if (r == 90) 0.08f else 0f
    fun tint(col: Color): Color = (if (bad) lerp(col, Color.Red, 0.5f) else col).dark(shade)
    fun quad(m: Float, ya: Float, yb: Float) = listOf(P.wall(r, a0 + m, ya), P.wall(r, a1 - m, ya), P.wall(r, a1 - m, yb), P.wall(r, a0 + m, yb))
    fun oval(rx: Float, ry: Float) = (0 until 28).map { k ->
        val t = 2.0 * PI * k / 28.0
        P.wall(r, along + (cos(t) * rx).toFloat(), y + (sin(t) * ry).toFloat())
    }
    val mid = P.wall(r, along, y)
    when (b) {
        "wall_clock" -> {
            poly(oval(w / 2f - 0.08f, wh / 2f), tint(Color.White))
            polyStroke(oval(w / 2f - 0.08f, wh / 2f), tint(Color(0xFFB0A090)), 3f)
            emoji(emojiOf(b), mid.x, mid.y + P.a * 0.3f, P.a * 0.9f)
        }
        "mirror_round" -> {
            poly(oval(w / 2f - 0.08f, wh / 2f), tint(Color(0xFFD6F1FF)))
            polyStroke(oval(w / 2f - 0.08f, wh / 2f), tint(Color.White), 5f)
        }
        "wall_shelf" -> {
            poly(quad(0.05f, y - wh / 2f, y + wh / 2f), tint(Color(0xFFC58F5A)))
            emoji(emojiOf(b), mid.x, mid.y - P.a * 0.1f, P.a * 0.9f)
        }
        "string_lights" -> {
            val colors = listOf(Color(0xFFFFD54F), Color(0xFFF48FB1), Color(0xFF81D4FA), Color(0xFFA5D6A7), Color(0xFFFFAB91))
            var prev: Offset? = null
            for (k in 0..10) {
                val t = k / 10f
                val pt = P.wall(r, a0 + 0.1f + (w - 0.2f) * t, y + 0.15f - 0.3f * sin(t * PI.toFloat()))
                prev?.let { drawLine(tint(Color(0xFF8D6E63)), it, pt, strokeWidth = 2f) }
                prev = pt
                if (k % 2 == 0) drawCircle(tint(colors[(k / 2) % colors.size]), radius = P.a * 0.1f, center = pt)
            }
        }
        else -> { // frame_art, frame_heart, window_day
            val frame = if (b == "window_day") (c ?: Color(0xFFF8BBD0)) else Color(0xFFFFFAF5)
            val inner = when (b) { "window_day" -> Color(0xFFBFE6FF); "frame_heart" -> Color(0xFFF8BBD0); else -> Color(0xFFFFD1DC) }
            poly(quad(0.06f, y - wh / 2f, y + wh / 2f), tint(frame))
            poly(quad(0.16f, y - wh / 2f + 0.1f, y + wh / 2f - 0.1f), tint(inner))
            emoji(emojiOf(b), mid.x, mid.y + P.a * 0.3f, P.a * 0.95f)
        }
    }
}

private fun DrawScope.drawRoom(P: Proj, wall: Look?, floor: Look?) {
    val R = ROOM.toFloat()
    // floor
    val fc = floor?.tcs?.takeIf { it.isNotEmpty() } ?: listOf(Color(0xFFE3B784), Color(0xFFD9A870))
    val ft = floor?.tt ?: "planks"
    for (i in 0 until ROOM) for (j in 0 until ROOM) {
        val col = when (ft) {
            "checker" -> fc[(i + j) % fc.size]
            "planks" -> fc[j % fc.size]
            "stone" -> fc[(i * 3 + j * 5) % fc.size]
            else -> fc[0]
        }
        poly(listOf(P.p(i.toFloat(), j.toFloat()), P.p(i + 1f, j.toFloat()), P.p(i + 1f, j + 1f), P.p(i.toFloat(), j + 1f)), col)
    }
    val grid = Color(0x14000000)
    for (k in 0..ROOM) {
        drawLine(grid, P.p(k.toFloat(), 0f), P.p(k.toFloat(), R), strokeWidth = 1f)
        drawLine(grid, P.p(0f, k.toFloat()), P.p(R, k.toFloat()), strokeWidth = 1f)
    }
    // walls
    val wc = wall?.tcs?.takeIf { it.isNotEmpty() } ?: listOf(Color(0xFFFFF1E0))
    val stripe = wall?.tt == "stripe"
    for (k in 0 until ROOM) {
        val cb = if (stripe) wc[k % wc.size] else wc[0]
        poly(listOf(P.p(k.toFloat(), 0f), P.p(k + 1f, 0f), P.p(k + 1f, 0f, WALL_H), P.p(k.toFloat(), 0f, WALL_H)), cb)
        poly(listOf(P.p(0f, k.toFloat()), P.p(0f, k + 1f), P.p(0f, k + 1f, WALL_H), P.p(0f, k.toFloat(), WALL_H)), cb.dark(0.07f))
    }
    val edge = Color(0x22000000)
    drawLine(edge, P.p(0f, 0f), P.p(0f, 0f, WALL_H), strokeWidth = 3f)
    drawLine(edge, P.p(0f, 0f, WALL_H), P.p(R, 0f, WALL_H), strokeWidth = 3f)
    drawLine(edge, P.p(0f, 0f, WALL_H), P.p(0f, R, WALL_H), strokeWidth = 3f)
    drawLine(edge, P.p(0f, 0f), P.p(R, 0f), strokeWidth = 3f)
    drawLine(edge, P.p(0f, 0f), P.p(0f, R), strokeWidth = 3f)
}

/** Picture of an item for the shop / bag (also used when the item is a wall colour or a floor). */
internal fun DrawScope.drawThumb(id: String) {
    val l = HouseLooks.of(id) ?: return
    val s = min(size.width, size.height)
    val ox0 = (size.width - s) / 2f
    val oy0 = (size.height - s) / 2f
    if (l.kind == "paint" || l.kind == "tile") {
        val cols = l.tcs.ifEmpty { listOf(Color.LightGray) }
        val n = 4
        val cell = s * 0.8f / n
        val sx = ox0 + s * 0.1f; val sy = oy0 + s * 0.1f
        for (i in 0 until n) for (j in 0 until n) {
            val c = when {
                l.kind == "paint" && l.tt == "stripe" -> cols[i % cols.size]
                l.kind == "paint" -> cols[0]
                l.tt == "checker" -> cols[(i + j) % cols.size]
                l.tt == "planks" -> cols[j % cols.size]
                l.tt == "stone" -> cols[(i * 3 + j * 5) % cols.size]
                else -> cols[0]
            }
            drawRect(c, topLeft = Offset(sx + i * cell, sy + j * cell), size = androidx.compose.ui.geometry.Size(cell + 0.5f, cell + 0.5f))
        }
        return
    }
    val w = l.w.toFloat(); val d = max(l.d, 0).toFloat()
    if (l.kind == "wall") {
        val a = min(s * 0.85f / max(w, 1f), s * 0.8f / (1.7f * 0.95f))
        val hv = a * 0.95f
        val P = Proj(a, ox0 + s / 2f - (w / 2f) * a, oy0 + s / 2f + l.y * hv)
        wallThing(P, l.b, l.c, 0, w / 2f, w, l.y, false)
        return
    }
    val h = if (l.kind == "rug") 0.1f else heightOf(l.b)
    val a = min(s * 0.92f / (w + d), s * 0.8f / ((w + d) * 0.5f + h * 0.95f + 0.8f))
    val ox = ox0 + s / 2f - (w - d) / 2f * a
    val oy = oy0 + (s - ((w + d) * a * 0.5f + h * a * 0.95f)) / 2f + h * a * 0.95f + (if (isDeco(l.b)) a * 0.2f else 0f)
    val P = Proj(a, ox, oy)
    floorThing(P, l.b, l.kind, l.c, l.c2, w, d, w / 2f, d / 2f, false)
}

// ---------------------------------------------------------------------- state + rules
class HouseDrag(val uid: String, val start: Placed, val gx: Float, val gz: Float) {
    var valid by mutableStateOf(true)
}

class HouseSceneState(private val vm: AppVM) {
    private val cat: Map<String, HouseItem> = vm.houseCatalog.items.associateBy { it.id }
    val items = mutableStateMapOf<String, Placed>()
    var sel by mutableStateOf<String?>(null)
    var drag by mutableStateOf<HouseDrag?>(null)
    var theme by mutableStateOf<Map<String, String>>(emptyMap())
    var burst by mutableIntStateOf(0)
    var w = 0f
    var h = 0f
    private var uidSeq = 0
    private val pending = HashMap<String, Long>()

    fun proj(): Proj {
        val a = max(1f, w * 0.96f / (2f * ROOM))
        val hv = a * 0.95f
        val total = ROOM * a + WALL_H * hv
        val oy = max(0f, (h * 0.9f - total) / 2f) + WALL_H * hv
        return Proj(a, w / 2f, oy)
    }

    // ---- server state -> scene
    fun push(st: HouseState) {
        val now = System.currentTimeMillis()
        pending.entries.removeAll { it.value < now }
        val lay = st.layout
        for (u in items.keys.toList()) if (u !in lay && drag?.uid != u && u !in pending) items.remove(u)
        for ((u, p) in lay) {
            if (drag?.uid == u || u in pending) continue
            if (items[u] != p) items[u] = p
        }
        theme = st.theme
        val s = sel
        if (s != null && s !in items) select(null)
    }

    fun select(uid: String?) {
        sel = uid
        vm.houseSel = if (uid == null) null else (uid to (items[uid]?.i ?: ""))
    }

    private fun touch(uid: String) { pending[uid] = System.currentTimeMillis() + 4000 }

    // ---- rules (same as the old engine.js)
    private fun yOf(id: String) = HouseLooks.of(id)?.y ?: 2f
    private fun dims(e: HouseItem, r: Int): Pair<Double, Double> = if (r == 90 || r == 270) e.d.toDouble() to e.w.toDouble() else e.w.toDouble() to e.d.toDouble()
    private fun isInt(v: Double) = abs(v - Math.rint(v)) < 1e-6
    private fun overlap(a0: Double, aw: Double, b0: Double, bw: Double) = a0 < b0 + bw - 1e-6 && b0 < a0 + aw - 1e-6
    private fun rnd(v: Double) = floor(v + 0.5)

    fun canPlace(e: HouseItem, x: Double, z: Double, r: Int, ign: String?): Boolean {
        val R = ROOM.toDouble()
        if (e.kind == "wall") {
            if (r != 0 && r != 90) return false
            val back = r == 0
            val along = if (back) x else z
            val off = if (back) z else x
            if (abs(off) > 1e-6) return false
            val a0 = along - e.w / 2.0
            if (a0 < -1e-6 || a0 + e.w > R + 1e-6 || !isInt(a0)) return false
            for ((uid, it) in items) {
                if (uid == ign) continue
                val ie = cat[it.i] ?: continue
                if (ie.kind != "wall" || it.r != r) continue
                val oa = (if (back) it.x else it.z) - ie.w / 2.0
                if (overlap(a0, e.w.toDouble(), oa, ie.w.toDouble()) && abs(yOf(ie.id) - yOf(e.id)) < 1.2f) return false
            }
            return true
        }
        val (dw, dd) = dims(e, r)
        val ox = x - dw / 2; val oz = z - dd / 2
        if (!isInt(ox) || !isInt(oz) || ox < -1e-6 || oz < -1e-6 || ox + dw > R + 1e-6 || oz + dd > R + 1e-6) return false
        for ((uid, it) in items) {
            if (uid == ign) continue
            val ie = cat[it.i] ?: continue
            if (ie.kind != e.kind) continue
            val (iw, id) = dims(ie, it.r)
            if (overlap(ox, dw, it.x - iw / 2, iw) && overlap(oz, dd, it.z - id / 2, id)) return false
        }
        return true
    }

    private fun findSpot(e: HouseItem): Placed? {
        val R = ROOM
        if (e.kind == "wall") {
            for (a in 0..(R - e.w)) {
                if (canPlace(e, a + e.w / 2.0, 0.0, 0, null)) return Placed(e.id, a + e.w / 2.0, 0.0, 0)
                if (canPlace(e, 0.0, a + e.w / 2.0, 90, null)) return Placed(e.id, 0.0, a + e.w / 2.0, 90)
            }
            return null
        }
        val tries = ArrayList<Triple<Double, Double, Double>>()
        val c = R / 2.0
        for (x in 0..(R - e.w)) for (z in 0..(R - e.d)) {
            val cx = x + e.w / 2.0; val cz = z + e.d / 2.0
            tries.add(Triple(cx, cz, abs(cx - c) + abs(cz - c)))
        }
        tries.sortBy { it.third }
        for (t in tries) if (canPlace(e, t.first, t.second, 0, null)) return Placed(e.id, t.first, t.second, 0)
        return null
    }

    // ---- actions (called from the buttons)
    fun place(id: String) {
        val e = cat[id] ?: return
        if (e.isTheme) { vm.houseTheme(id); return }
        val spot = findSpot(e)
        if (spot == null) { vm.toast("جای خالی پیدا نشد؛ یه چیزی رو جابه‌جا یا جمع کن"); return }
        val uid = "u" + System.currentTimeMillis().toString(36).takeLast(5) + (uidSeq++).toString(36)
        items[uid] = spot
        touch(uid)
        select(uid)
        vm.housePut(uid, id, spot.x, spot.z, spot.r)
    }

    fun rotate() {
        val uid = sel ?: return
        val it = items[uid] ?: return
        val e = cat[it.i] ?: return
        var nx = it.x; var nz = it.z; val nr: Int
        val R = ROOM.toDouble()
        if (e.kind == "wall") {
            nr = if (it.r == 0) 90 else 0
            if (nr == 90) { nz = it.x; nx = 0.0 } else { nx = it.z; nz = 0.0 }
        } else {
            nr = (it.r + 90) % 360
            val d0 = dims(e, it.r); val d1 = dims(e, nr)
            var ox = rnd(it.x - d0.first / 2); var oz = rnd(it.z - d0.second / 2)
            ox = max(0.0, min(R - d1.first, ox)); oz = max(0.0, min(R - d1.second, oz))
            nx = ox + d1.first / 2; nz = oz + d1.second / 2
        }
        if (!canPlace(e, nx, nz, nr, uid)) { vm.toast("اینجا جا برای چرخوندن نیست"); return }
        items[uid] = Placed(it.i, nx, nz, nr)
        touch(uid)
        vm.housePut(uid, it.i, nx, nz, nr)
    }

    fun store() {
        val uid = sel ?: return
        items.remove(uid)
        touch(uid)
        select(null)
        vm.houseRemove(uid)
    }

    // ---- touch
    private fun floorBox(pl: Placed): FloatArray? {
        val e = cat[pl.i] ?: return null
        val (dw, dd) = dims(e, pl.r)
        return floatArrayOf((pl.x - dw / 2).toFloat(), (pl.z - dd / 2).toFloat(), (pl.x + dw / 2).toFloat(), (pl.z + dd / 2).toFloat())
    }

    fun hit(P: Proj, p: Offset): String? {
        val floorItems = items.entries.filter { cat[it.value.i]?.kind == "floor" }.sortedByDescending { it.value.x + it.value.z }
        for ((u, pl) in floorItems) {
            val b = floorBox(pl) ?: continue
            val bn = HouseLooks.of(pl.i)?.b ?: ""
            val top = heightOf(bn)
            val left = P.p(b[0], b[3]).x; val right = P.p(b[2], b[1]).x
            val topY = P.p(b[0], b[1], top).y - (if (isDeco(bn)) P.a * 0.5f else P.a * 0.1f)
            val botY = P.p(b[2], b[3]).y
            if (p.x in left..right && p.y in topY..botY) return u
        }
        for ((u, pl) in items) {
            val e = cat[pl.i] ?: continue
            if (e.kind != "wall") continue
            val back = pl.r == 0
            val along = (if (back) pl.x else pl.z).toFloat()
            val y = yOf(e.id); val wh = wallHeightOf(HouseLooks.of(e.id)?.b ?: "")
            val c1 = P.wall(pl.r, along - e.w / 2f, y - wh / 2f); val c2 = P.wall(pl.r, along + e.w / 2f, y + wh / 2f)
            val l = min(c1.x, c2.x); val r = max(c1.x, c2.x); val t = min(c1.y, c2.y); val bt = max(c1.y, c2.y)
            if (p.x in l..r && p.y in t..bt) return u
        }
        val (fx, fz) = P.floorAt(p.x, p.y)
        for ((u, pl) in items) {
            if (cat[pl.i]?.kind != "rug") continue
            val b = floorBox(pl) ?: continue
            if (fx in b[0]..b[2] && fz in b[1]..b[3]) return u
        }
        return null
    }

    private var downOnEmpty = false

    fun down(p: Offset) {
        val P = proj()
        val u = hit(P, p)
        if (u == null) { downOnEmpty = true; return }
        downOnEmpty = false
        select(u)
        val pl = items[u] ?: return
        val (fx, fz) = P.floorAt(p.x, p.y)
        drag = HouseDrag(u, pl, (fx - pl.x).toFloat(), (fz - pl.z).toFloat())
    }

    fun move(p: Offset) {
        val dg = drag ?: return
        val pl = items[dg.uid] ?: return
        val e = cat[pl.i] ?: return
        val P = proj()
        if (e.kind == "wall") {
            val back = p.x >= P.ox
            val along = if (back) (p.x - P.ox) / P.a else (P.ox - p.x) / P.a
            val a0 = max(0.0, min((ROOM - e.w).toDouble(), rnd(along - e.w / 2.0)))
            val c = a0 + e.w / 2.0
            val np = if (back) Placed(e.id, c, 0.0, 0) else Placed(e.id, 0.0, c, 90)
            dg.valid = canPlace(e, np.x, np.z, np.r, dg.uid)
            items[dg.uid] = np
        } else {
            val (fx, fz) = P.floorAt(p.x, p.y)
            val (dw, dd) = dims(e, pl.r)
            val R = ROOM.toDouble()
            val ox = max(0.0, min(R - dw, rnd(fx - dg.gx - dw / 2.0)))
            val oz = max(0.0, min(R - dd, rnd(fz - dg.gz - dd / 2.0)))
            val np = Placed(pl.i, ox + dw / 2, oz + dd / 2, pl.r)
            dg.valid = canPlace(e, np.x, np.z, np.r, dg.uid)
            items[dg.uid] = np
        }
    }

    fun up(moved: Boolean) {
        val dg = drag
        if (dg == null) { if (downOnEmpty && !moved) select(null); downOnEmpty = false; return }
        drag = null
        if (!moved) return
        val cur = items[dg.uid] ?: return
        if (dg.valid) {
            if (cur != dg.start) { touch(dg.uid); vm.housePut(dg.uid, cur.i, cur.x, cur.z, cur.r) }
        } else {
            items[dg.uid] = dg.start
        }
    }

    // ---- drawing
    fun draw(ds: DrawScope) {
        with(ds) {
            w = size.width; h = size.height
            val P = proj()
            drawRoom(P, HouseLooks.of(theme["wall"] ?: "wall_cream"), HouseLooks.of(theme["floor"] ?: "floor_wood"))
            val stroke = 3.dp.toPx()
            val snapshot = items.entries.map { it.key to it.value }
            val dg = drag
            fun bad(u: String) = dg != null && dg.uid == u && !dg.valid
            // wall things, then rugs, then furniture back to front
            for ((u, pl) in snapshot) {
                val e = cat[pl.i] ?: continue
                if (e.kind != "wall") continue
                val l = HouseLooks.of(pl.i)
                val along = (if (pl.r == 0) pl.x else pl.z).toFloat()
                wallThing(P, l?.b ?: "", l?.c, pl.r, along, e.w.toFloat(), yOf(e.id), bad(u))
                if (u == sel) {
                    val wh = wallHeightOf(l?.b ?: ""); val y = yOf(e.id)
                    polyStroke(listOf(P.wall(pl.r, along - e.w / 2f, y - wh / 2f), P.wall(pl.r, along + e.w / 2f, y - wh / 2f), P.wall(pl.r, along + e.w / 2f, y + wh / 2f), P.wall(pl.r, along - e.w / 2f, y + wh / 2f)), PinkEdge, stroke)
                }
            }
            val rest = snapshot.filter { cat[it.second.i]?.kind != "wall" }
                .sortedWith(compareBy<Pair<String, Placed>>({ if (cat[it.second.i]?.kind == "rug") 0 else 1 }, { it.second.x + it.second.z }))
            for ((u, pl) in rest) {
                val e = cat[pl.i] ?: continue
                val l = HouseLooks.of(pl.i)
                val (dw, dd) = dims(e, pl.r)
                floorThing(P, l?.b ?: "", e.kind, l?.c, l?.c2, dw.toFloat(), dd.toFloat(), pl.x.toFloat(), pl.z.toFloat(), bad(u))
                if (u == sel) {
                    val x0 = (pl.x - dw / 2).toFloat(); val x1 = (pl.x + dw / 2).toFloat(); val z0 = (pl.z - dd / 2).toFloat(); val z1 = (pl.z + dd / 2).toFloat()
                    polyStroke(listOf(P.p(x0, z0, 0.03f), P.p(x1, z0, 0.03f), P.p(x1, z1, 0.03f), P.p(x0, z1, 0.03f)), PinkEdge, stroke)
                }
            }
        }
    }
}

@Composable
internal fun HouseSceneView(s: HouseSceneState, modifier: Modifier = Modifier) {
    val anim = remember { Animatable(1f) }
    LaunchedEffect(s.burst) {
        if (s.burst > 0) { anim.snapTo(0f); anim.animateTo(1f, tween(1500)) }
    }
    Canvas(
        modifier.pointerInput(s) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val start = down.position
                s.down(start)
                var moved = false
                while (true) {
                    val ev = awaitPointerEvent()
                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                    if (!ch.pressed) { s.up(moved); break }
                    if (!moved && (ch.position - start).getDistance() > viewConfiguration.touchSlop) moved = true
                    if (moved) { s.move(ch.position); ch.consume() }
                }
            }
        },
    ) {
        s.draw(this)
        val t = anim.value
        if (t < 1f) {
            for (i in 0 until 9) {
                val x = size.width * (0.15f + 0.09f * i)
                val y = size.height * 0.55f - t * size.height * (0.25f + 0.02f * (i % 4)) - (i % 3) * 18f
                emoji("❤", x, y, s.proj().a * 1.3f, 1f - t)
            }
        }
    }
}
