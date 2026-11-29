package dev.imhamid.period.ui

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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

internal const val ROOM = 8
internal const val WALL_H = 4f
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

internal fun heightOf(b: String): Float = when (b) {
    "sofa" -> 0.6f; "armchair" -> 0.65f; "beanbag" -> 0.5f; "bed" -> 0.55f; "bookshelf" -> 1.8f
    "coffee_table" -> 0.4f; "counter" -> 0.95f; "desk" -> 0.8f; "desk_chair" -> 0.65f; "dining_table" -> 0.8f
    "floor_lamp" -> 1.7f; "fridge" -> 1.9f; "nightstand" -> 0.65f; "plant_big" -> 1.4f; "plant_small" -> 0.6f
    "cat" -> 0.45f; "tv_stand" -> 1.0f; "wardrobe" -> 2.1f; "aquarium" -> 1.0f; "chair_wood" -> 0.65f
    "gift_box" -> 0.5f; "teddy" -> 0.6f
    else -> 0.7f
}

private fun isDeco(b: String) = b == "plant_big" || b == "plant_small" || b == "floor_lamp" || b == "cat" || b == "teddy" || b == "gift_box"

internal fun wallHeightOf(b: String): Float = when (b) {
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

internal fun polyPath(pts: List<Offset>): Path {
    val path = Path()
    path.moveTo(pts[0].x, pts[0].y)
    for (i in 1 until pts.size) path.lineTo(pts[i].x, pts[i].y)
    path.close()
    return path
}

internal fun DrawScope.poly(pts: List<Offset>, c: Color) = drawPath(polyPath(pts), c)
private fun DrawScope.polyStroke(pts: List<Offset>, c: Color, w: Float) = drawPath(polyPath(pts), c, style = Stroke(width = w))

private fun DrawScope.box(P: Proj, x0: Float, z0: Float, x1: Float, z1: Float, h: Float, c: Color) {
    poly(listOf(P.p(x0, z1), P.p(x1, z1), P.p(x1, z1, h), P.p(x0, z1, h)), c)
    poly(listOf(P.p(x1, z0), P.p(x1, z1), P.p(x1, z1, h), P.p(x1, z0, h)), c.dark(0.2f))
    poly(listOf(P.p(x0, z0, h), P.p(x1, z0, h), P.p(x1, z1, h), P.p(x0, z1, h)), c.light(0.25f))
}

internal fun ellipse(P: Proj, cx: Float, cz: Float, rx: Float, rz: Float, h: Float): List<Offset> =
    (0 until 36).map { k ->
        val t = (2.0 * PI * k / 36.0)
        P.p(cx + (cos(t) * rx).toFloat(), cz + (sin(t) * rz).toFloat(), h)
    }

internal fun DrawScope.floorThing(P: Proj, b: String, kind: String, c: Color?, c2: Color?, w: Float, d: Float, cx: Float, cz: Float, bad: Boolean, r: Int = 0) {
    furniture(P, b, kind, c, c2, w, d, cx, cz, r, bad)
}

internal fun DrawScope.wallThing(P: Proj, b: String, c: Color?, r: Int, along: Float, w: Float, y: Float, bad: Boolean) {
    wallArt(P, b, c, r, along, w, y, bad)
}

private fun DrawScope.drawRoom(P: Proj, wall: Look?, floor: Look?) {
    drawDioramaRoom(P, wall, floor)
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
    itemShadow(P, l.kind, l.b, w, d, w / 2f, d / 2f)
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
    fun draw(ds: DrawScope, time: Float = 0f) {
        with(ds) {
            w = size.width; h = size.height
            HouseAnim.t = time
            val P = proj()
            val wallId = theme["wall"]
            val floorId = theme["floor"]
            drawRoom(P, wallId?.let { HouseLooks.of(it) }, floorId?.let { HouseLooks.of(it) })
            val stroke = 3.dp.toPx()
            val snapshot = items.entries.map { it.key to it.value }
            val dg = drag
            fun bad(u: String) = dg != null && dg.uid == u && !dg.valid
            // gentle bounce for the selected piece, a clear lift while it is being dragged
            fun lift(u: String): Float = when {
                dg != null && dg.uid == u -> 0.28f
                u == sel -> 0.05f + 0.05f * (0.5f + 0.5f * sin(time * 3.2f))
                else -> 0f
            }
            val pulse = 0.55f + 0.35f * (0.5f + 0.5f * sin(time * 4f))
            val edgeC = PinkEdge.copy(alpha = pulse + 0.1f)
            // wall things, then rugs, then furniture back to front
            for ((u, pl) in snapshot) {
                val e = cat[pl.i] ?: continue
                if (e.kind != "wall") continue
                val l = HouseLooks.of(pl.i)
                val along = (if (pl.r == 0) pl.x else pl.z).toFloat()
                wallThing(P, l?.b ?: "", l?.c, pl.r, along, e.w.toFloat(), yOf(e.id), bad(u))
                if (u == sel) {
                    val wh = wallHeightOf(l?.b ?: ""); val y = yOf(e.id)
                    polyStroke(listOf(P.wall(pl.r, along - e.w / 2f, y - wh / 2f), P.wall(pl.r, along + e.w / 2f, y - wh / 2f), P.wall(pl.r, along + e.w / 2f, y + wh / 2f), P.wall(pl.r, along - e.w / 2f, y + wh / 2f)), edgeC, stroke)
                }
            }
            val rest = snapshot.filter { cat[it.second.i]?.kind != "wall" }
                .sortedWith(compareBy<Pair<String, Placed>>({ if (cat[it.second.i]?.kind == "rug") 0 else 1 }, { it.second.x + it.second.z }))
            for ((u, pl) in rest) {
                val e = cat[pl.i] ?: continue
                val l = HouseLooks.of(pl.i)
                val (dw, dd) = dims(e, pl.r)
                val lf = lift(u)
                itemShadow(P, e.kind, l?.b ?: "", dw.toFloat(), dd.toFloat(), pl.x.toFloat(), pl.z.toFloat())
                val PI2 = if (lf > 0f && e.kind != "rug") Proj(P.a, P.ox, P.oy - lf * P.hv) else P
                floorThing(PI2, l?.b ?: "", e.kind, l?.c, l?.c2, dw.toFloat(), dd.toFloat(), pl.x.toFloat(), pl.z.toFloat(), bad(u), pl.r)
                if (u == sel) {
                    val x0 = (pl.x - dw / 2).toFloat(); val x1 = (pl.x + dw / 2).toFloat(); val z0 = (pl.z - dd / 2).toFloat(); val z1 = (pl.z + dd / 2).toFloat()
                    polyStroke(listOf(P.p(x0, z0, 0.03f), P.p(x1, z0, 0.03f), P.p(x1, z1, 0.03f), P.p(x0, z1, 0.03f)), edgeC, stroke)
                }
            }
            drawSparkles(P)
        }
    }
}

@Composable
internal fun HouseSceneView(s: HouseSceneState, modifier: Modifier = Modifier) {
    val anim = remember { Animatable(1f) }
    val clock = rememberInfiniteTransition(label = "house").animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(tween(1000 * 1000, easing = LinearEasing)),
        label = "t",
    )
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
        s.draw(this, clock.value)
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
