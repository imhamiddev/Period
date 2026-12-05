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
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.positionChange
import dev.imhamid.period.data.HousePlan
import dev.imhamid.period.data.HouseWorld
import dev.imhamid.period.data.RoomState
import dev.imhamid.period.data.WallSpot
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

internal const val ROOM = dev.imhamid.period.data.HouseWorld.PLOT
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
            HouseRecipes.load(root)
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
    else -> HouseSprites.height(b) ?: HouseRecipes.floorOf(b)?.h ?: 0.7f
}

private fun isDeco(b: String) = b == "plant_big" || b == "plant_small" || b == "floor_lamp" || b == "cat" || b == "teddy" || b == "gift_box" || HouseRecipes.floorOf(b)?.small == true

internal fun wallHeightOf(b: String): Float = when (b) {
    "frame_art" -> 1.2f; "frame_heart" -> 0.9f; "window_day" -> 1.6f; "wall_clock" -> 0.8f
    "wall_shelf" -> 0.35f; "mirror_round" -> 1.1f; "string_lights" -> 0.35f
    else -> HouseRecipes.wallOf(b)?.h ?: 1f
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
    if (HouseSprites.draw(this, P, b, c, cx, cz, bad, r)) return
    furniture(P, b, kind, c, c2, w, d, cx, cz, r, bad)
}

internal fun DrawScope.wallThing(P: Proj, b: String, c: Color?, r: Int, along: Float, w: Float, y: Float, bad: Boolean) {
    wallArt(P, b, c, r, along, w, y, bad)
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
        val wh = max(wallHeightOf(l.b), 0.5f)
        val a = min(s * 0.85f / max(w, 1f), s * 0.8f / (max(wh, 1.7f) * 0.95f))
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

internal const val ZOOM_MIN = 0.55f
internal const val ZOOM_MAX = 3.4f

private fun easeOutBack(x: Float): Float {
    val c1 = 1.70158f
    val c3 = c1 + 1f
    val t = x - 1f
    return 1f + c3 * t * t * t + c1 * t * t
}

/** Screen projection for a wall piece: the origin sits on its own wall line, so `wall(r, along, y)` works in world cells. */
private fun wallP(P: Proj, pl: Placed): Proj = if (pl.r == 0) P.shift(0f, pl.z.toFloat()) else P.shift(pl.x.toFloat(), 0f)

private fun DrawScope.popped(pivot: Offset, s: Float, block: DrawScope.() -> Unit) {
    if (s >= 0.999f) block() else scale(s, pivot) { block() }
}

/** View settings of the home that live on the phone only. */
object HousePrefs {
    private fun sp(ctx: android.content.Context) = ctx.applicationContext.getSharedPreferences("house_view", android.content.Context.MODE_PRIVATE)
    fun lowWalls(ctx: android.content.Context): Boolean = sp(ctx).getBoolean("low_walls", false)
    fun setLowWalls(ctx: android.content.Context, v: Boolean) { sp(ctx).edit().putBoolean("low_walls", v).apply() }
}

class HouseSceneState(private val vm: AppVM) {
    private val cat: Map<String, HouseItem> = vm.houseCatalog.items.associateBy { it.id }
    private val world = vm.houseCatalog.world
    val items = mutableStateMapOf<String, Placed>()
    var sel by mutableStateOf<String?>(null)
    var drag by mutableStateOf<HouseDrag?>(null)
    /** plot key -> plot, as the server says (or the one hall of a server without the world migration). */
    var rooms by mutableStateOf<Map<String, RoomState>>(emptyMap())
    var plan by mutableStateOf(HousePlan.single())
    /** True while the server has no `rooms` yet (migrations_014 not run): the home cannot grow. */
    var legacy by mutableStateOf(true)
    var burst by mutableIntStateOf(0)
    /** The room that style items (walls, floors) and new pieces go to. */
    var selRoom by mutableStateOf<String?>(null)
    /** A buyable plot the user tapped (the build panel opens for it). */
    var landSel by mutableStateOf<String?>(null)
    var landPrice by mutableIntStateOf(0)
    /** Manual merge: while on, a tap on a built plot or land picks / drops it; the bar at the bottom merges or splits the picked ones. */
    var mergeMode by mutableStateOf(false)
    var mergePick by mutableStateOf<Set<String>>(emptySet())
    var coins by mutableIntStateOf(0)
    /** The build panel is open: keep the selected plot outlined. */
    var keepSel by mutableStateOf(false)
    /** View setting (house settings): the walls between rooms are knee-high so you can see into the room behind. */
    var lowWalls by mutableStateOf(false)
    var zoom by mutableFloatStateOf(1f)
    var panX by mutableFloatStateOf(0f)
    var panY by mutableFloatStateOf(0f)
    var glideId by mutableIntStateOf(0)
    var w = 0f
    var h = 0f
    private var uidSeq = 0
    private val pending = HashMap<String, Long>()
    private val born = HashMap<String, Float>()
    private val plotBorn = HashMap<String, Float>()
    private var seeded = false
    /** After the next server update, glide the camera to this plot (a plot was just bought). */
    var pendingFocus: String? = null
    private var selPing = 0L
    private var glideTarget: Triple<Float, Float, Float>? = null
    private var lastTapT = 0L
    private var lastTapP = Offset.Zero

    // ---- camera
    private fun fitScale(): Float {
        val vb = plan.viewBox()
        val nx = (vb[2] - vb[0]) * HouseWorld.PLOT
        val nz = (vb[3] - vb[1]) * HouseWorld.PLOT
        val spanH = (nx + nz) * 0.5f + WALL_H * 0.95f + 0.8f
        return max(1f, min(w * 0.96f / (nx + nz), h * 0.86f / spanH))
    }

    fun proj(): Proj {
        val vb = plan.viewBox()
        val R = HouseWorld.PLOT
        val a = fitScale() * zoom
        val mx = (vb[0] + vb[2]) * R / 2f
        val mz = (vb[1] + vb[3]) * R / 2f
        val hv = a * 0.95f
        val ox = w / 2f + panX - (mx - mz) * a
        val oy = h * 0.46f + panY - (mx + mz) * a * 0.5f + WALL_H * hv * 0.5f
        return Proj(a, ox, oy)
    }

    private fun clampPan() {
        val vb = plan.viewBox()
        val nx = (vb[2] - vb[0]) * HouseWorld.PLOT
        val nz = (vb[3] - vb[1]) * HouseWorld.PLOT
        val a = fitScale() * zoom
        val mx = (nx + nz) * a * 0.5f + w * 0.1f
        val my = ((nx + nz) * 0.5f + WALL_H) * a * 0.5f + h * 0.1f
        panX = panX.coerceIn(-mx, mx)
        panY = panY.coerceIn(-my, my)
    }

    fun panBy(d: Offset) { panX += d.x; panY += d.y; clampPan() }

    /** Pinch / two-finger drag: the point under the fingers stays under the fingers. */
    fun transform(centroid: Offset, zoomChange: Float, pan: Offset) {
        val z0 = zoom
        val z1 = (z0 * zoomChange).coerceIn(ZOOM_MIN, ZOOM_MAX)
        val cx = w / 2f
        val cy = h * 0.46f
        val k = z1 / z0
        panX = (centroid.x - cx) - (centroid.x - cx - panX) * k + pan.x
        panY = (centroid.y - cy) - (centroid.y - cy - panY) * k + pan.y
        zoom = z1
        clampPan()
    }

    fun glide(z: Float, px: Float, py: Float) {
        glideTarget = Triple(z.coerceIn(ZOOM_MIN, ZOOM_MAX), px, py)
        glideId++
    }

    fun stopGlide() {
        if (glideTarget != null) { glideTarget = null; glideId++ }
    }

    suspend fun runGlide() {
        val t = glideTarget ?: return
        val z0 = zoom; val x0 = panX; val y0 = panY
        val a = Animatable(0f)
        a.animateTo(1f, tween(420, easing = FastOutSlowInEasing)) {
            zoom = z0 + (t.first - z0) * value
            panX = x0 + (t.second - x0) * value
            panY = y0 + (t.third - y0) * value
        }
        glideTarget = null
    }

    fun fitAll() = glide(1f, 0f, 0f)

    fun zoomBy(f: Float) {
        val z1 = (zoom * f).coerceIn(ZOOM_MIN, ZOOM_MAX)
        val k = z1 / zoom
        glide(z1, panX * k, panY * k)
    }

    /** Bring a world point to the middle of the view at zoom [z]. */
    fun focusPoint(px: Float, pz: Float, z: Float) {
        val vb = plan.viewBox()
        val R = HouseWorld.PLOT
        val a = fitScale() * z
        val mx = (vb[0] + vb[2]) * R / 2f
        val mz = (vb[1] + vb[3]) * R / 2f
        val dx = ((px - mx) - (pz - mz)) * a
        val dy = ((px - mx) + (pz - mz)) * a * 0.5f
        glide(z, -dx, -dy)
    }

    fun focusPlot(key: String, z: Float = 1.8f) {
        val (c, r) = HouseWorld.parse(key) ?: return
        focusPoint(c * HouseWorld.PLOT + HouseWorld.PLOT / 2f, r * HouseWorld.PLOT + HouseWorld.PLOT / 2f, z)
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
        legacy = st.rooms.isEmpty()
        val rs = if (legacy) mapOf(HouseWorld.key(0, 0) to RoomState("hall", st.theme["wall"], st.theme["floor"])) else st.rooms
        rooms = rs
        plan = HousePlan.of(rs)
        coins = st.coins
        landPrice = HouseWorld.plotPrice(rs.size, world.plotBase, world.plotStep)
        selRoom = selRoom?.takeIf { it in rs } ?: HouseWorld.key(0, 0).takeIf { it in rs } ?: rs.keys.firstOrNull()
        landSel = landSel?.takeIf { it !in rs }
        mergePick = mergePick.filter { it in rs }.toSet()
        if (!seeded) {
            // what is already there when the home opens does not pop in
            for (u in items.keys) born[u] = -10f
            for (k in rs.keys) plotBorn[k] = -10f
            seeded = true
        }
        val s = sel
        if (s != null && s !in items) select(null)
        pendingFocus?.let { k -> if (k in rs) { pendingFocus = null; focusPlot(k, 1.3f) } }
    }

    fun select(uid: String?) {
        sel = uid
        vm.houseSel = if (uid == null) null else (uid to (items[uid]?.i ?: ""))
    }

    private fun touch(uid: String) { pending[uid] = System.currentTimeMillis() + 4000 }

    // ---- rules
    private fun yOf(id: String) = HouseLooks.of(id)?.y ?: 2f
    private fun dims(e: HouseItem, r: Int): Pair<Double, Double> = if (r == 90 || r == 270) e.d.toDouble() to e.w.toDouble() else e.w.toDouble() to e.d.toDouble()
    private fun isInt(v: Double) = abs(v - Math.rint(v)) < 1e-6
    private fun overlap(a0: Double, aw: Double, b0: Double, bw: Double) = a0 < b0 + bw - 1e-6 && b0 < a0 + aw - 1e-6
    private fun rnd(v: Double) = floor(v + 0.5)

    /** Can pieces hang on this wall right now? Walls between rooms stop counting while they are shown low. */
    private fun wallUsable(spot: WallSpot) = plan.hasOuterWall(spot.c, spot.r, spot.side) || (!lowWalls && plan.hasPartition(spot.c, spot.r, spot.side))

    private fun wallSpotOf(pl: Placed): WallSpot {
        val n = HouseWorld.PLOT
        return if (pl.r == 0) WallSpot(floor(pl.x / n + 1e-9).toInt(), Math.rint(pl.z / n).toInt(), 0)
        else WallSpot(Math.rint(pl.x / n).toInt(), floor(pl.z / n + 1e-9).toInt(), 1)
    }

    /** Is something hanging on this wall? (Merging the wall away would leave it floating.) */
    fun hasWallPiecesOn(spot: WallSpot): Boolean = items.values.any { cat[it.i]?.kind == "wall" && wallSpotOf(it) == spot }

    /** Does a piece stand across this wall, half on each side? (Only merged plots allow that, so they cannot be split.) */
    fun straddles(spot: WallSpot): Boolean {
        val n = HouseWorld.PLOT.toDouble(); val line = spot.line().toDouble(); val e = 1e-6
        for (pl in items.values) {
            val it = cat[pl.i] ?: continue
            if (it.kind == "wall") continue
            val (dw, dd) = dims(it, pl.r)
            val ox = pl.x - dw / 2; val oz = pl.z - dd / 2
            if (spot.side == 0) {
                if (oz < line - e && oz + dd > line + e && ox < (spot.c + 1) * n - e && ox + dw > spot.c * n + e) return true
            } else {
                if (ox < line - e && ox + dw > line + e && oz < (spot.r + 1) * n - e && oz + dd > spot.r * n + e) return true
            }
        }
        return false
    }

    /** Is a wall piece standing where there is a wall to see? (A merged wall, or a low one, hides the pieces on it.) */
    private fun wallPieceShown(pl: Placed): Boolean = wallUsable(wallSpotOf(pl))

    fun canPlace(e: HouseItem, x: Double, z: Double, r: Int, ign: String?): Boolean {
        if (e.kind == "wall") {
            val spot0 = HouseWorld.wallSpotFor(plan, x, z, r, e.w) ?: return false
            if (!wallUsable(spot0)) return false
            val back = r == 0
            val a0 = (if (back) x else z) - e.w / 2.0
            for ((uid, it) in items) {
                if (uid == ign) continue
                val ie = cat[it.i] ?: continue
                if (ie.kind != "wall" || it.r != r) continue
                val sameLine = if (back) abs(it.z - z) < 1e-6 else abs(it.x - x) < 1e-6
                if (!sameLine) continue
                val oa = (if (back) it.x else it.z) - ie.w / 2.0
                if (overlap(a0, e.w.toDouble(), oa, ie.w.toDouble()) && abs(yOf(ie.id) - yOf(e.id)) < 1.2f) return false
            }
            return true
        }
        val (dw, dd) = dims(e, r)
        val ox = x - dw / 2; val oz = z - dd / 2
        if (!isInt(ox) || !isInt(oz)) return false
        if (!HouseWorld.fitsInPlot(plan, ox, oz, dw, dd)) return false
        for ((uid, it) in items) {
            if (uid == ign) continue
            val ie = cat[it.i] ?: continue
            if (ie.kind != e.kind) continue
            val (iw, id) = dims(ie, it.r)
            if (overlap(ox, dw, it.x - iw / 2, iw) && overlap(oz, dd, it.z - id / 2, id)) return false
        }
        return true
    }

    /** The selected room first, then the others. */
    private fun plotOrder(): List<Pair<Int, Int>> {
        val owned = plan.owned()
        val s = selRoom?.let { HouseWorld.parse(it) }
        return if (s != null && s in owned) listOf(s) + owned.filter { it != s } else owned
    }

    private fun findSpot(e: HouseItem): Placed? {
        val n = HouseWorld.PLOT
        for ((c, r) in plotOrder()) {
            if (e.kind == "wall") {
                for (side in 0..1) {
                    val spot = WallSpot(c, r, side)
                    if (!wallUsable(spot)) continue
                    for (a in 0..(n - e.w)) {
                        val center = spot.start() + a + e.w / 2.0
                        val pl = if (side == 0) Placed(e.id, center, spot.line().toDouble(), 0) else Placed(e.id, spot.line().toDouble(), center, 90)
                        if (canPlace(e, pl.x, pl.z, pl.r, null)) return pl
                    }
                }
            } else {
                val tries = ArrayList<Triple<Double, Double, Double>>()
                val mc = c * n + n / 2.0
                val mr = r * n + n / 2.0
                for (lx in 0..(n - e.w)) for (lz in 0..(n - e.d)) {
                    val cx = c * n + lx + e.w / 2.0
                    val cz = r * n + lz + e.d / 2.0
                    tries.add(Triple(cx, cz, abs(cx - mc) + abs(cz - mr)))
                }
                tries.sortBy { it.third }
                for (t in tries) if (canPlace(e, t.first, t.second, 0, null)) return Placed(e.id, t.first, t.second, 0)
            }
        }
        return null
    }

    // ---- actions (called from the buttons)
    fun place(id: String) {
        val e = cat[id] ?: return
        if (e.isTheme) { applyTheme(id); return }
        val spot = findSpot(e)
        if (spot == null) {
            vm.toast(if (e.kind == "wall") "دیوار خالی پیدا نشد؛ یه پنجره یا تابلو رو جابه‌جا کن" else "جای خالی پیدا نشد؛ یه چیزی رو جابه‌جا کن یا اتاق جدید بساز")
            return
        }
        val uid = "u" + System.currentTimeMillis().toString(36).takeLast(5) + (uidSeq++).toString(36)
        items[uid] = spot
        touch(uid)
        select(uid)
        vm.housePut(uid, id, spot.x, spot.z, spot.r)
        val (pc, pr) = HouseWorld.plotOf(spot.x, spot.z)
        // bring the room into view when the piece went to another one
        if (HouseWorld.key(pc, pr) != selRoom) focusPlot(HouseWorld.key(pc, pr), max(zoom, 1.4f))
    }

    /** Wall paint / floor: goes to the selected room. */
    fun applyTheme(id: String) {
        val room = selRoom ?: HouseWorld.key(0, 0)
        if (legacy) vm.houseTheme(id) else vm.houseThemeRoom(room, id)
    }

    fun rotate() {
        val uid = sel ?: return
        val it = items[uid] ?: return
        val e = cat[it.i] ?: return
        val n = HouseWorld.PLOT.toDouble()
        var nx = it.x; var nz = it.z; val nr: Int
        val (pc, pr) = HouseWorld.plotOf(it.x, it.z)
        if (e.kind == "wall") {
            nr = if (it.r == 0) 90 else 0
            if (nr == 90) { val local = it.x - pc * n; nx = pc * n; nz = pr * n + local } else { val local = it.z - pr * n; nz = pr * n; nx = pc * n + local }
        } else {
            nr = (it.r + 90) % 360
            val d0 = dims(e, it.r); val d1 = dims(e, nr)
            var ox = rnd(it.x - d0.first / 2); var oz = rnd(it.z - d0.second / 2)
            ox = max(pc * n, min((pc + 1) * n - d1.first, ox)); oz = max(pr * n, min((pr + 1) * n - d1.second, oz))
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
            if (e.kind != "wall" || !wallPieceShown(pl)) continue
            val Pw = wallP(P, pl)
            val along = (if (pl.r == 0) pl.x else pl.z).toFloat()
            val y = yOf(e.id); val wh = wallHeightOf(HouseLooks.of(e.id)?.b ?: "")
            val c1 = Pw.wall(pl.r, along - e.w / 2f, y - wh / 2f); val c2 = Pw.wall(pl.r, along + e.w / 2f, y + wh / 2f)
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
        val u = if (mergeMode) null else hit(P, p)   // while picking plots to merge, a piece never catches the finger
        if (u == null) { downOnEmpty = true; return }
        downOnEmpty = false
        select(u)
        val pl = items[u] ?: return
        val (fx, fz) = P.floorAt(p.x, p.y)
        drag = HouseDrag(u, pl, (fx - pl.x).toFloat(), (fz - pl.z).toFloat())
    }

    /** A second finger came down: the piece that was being dragged goes back where it was. */
    fun cancelDrag() {
        val dg = drag ?: return
        items[dg.uid] = dg.start
        drag = null
        downOnEmpty = false
    }

    fun move(p: Offset) {
        val dg = drag ?: return
        val pl = items[dg.uid] ?: return
        val e = cat[pl.i] ?: return
        val P = proj()
        if (e.kind == "wall") {
            // the wall whose would-be spot is nearest to the finger
            var best: Placed? = null
            var bestD = Float.MAX_VALUE
            for (spot in plan.outerWalls().filter { wallUsable(it) }) {
                val along: Float = if (spot.side == 0) (p.x - P.ox) / P.a + spot.line() else spot.line() - (p.x - P.ox) / P.a
                val a0 = max(spot.start().toDouble(), min((spot.start() + HouseWorld.PLOT - e.w).toDouble(), rnd(along - e.w / 2.0)))
                val c = a0 + e.w / 2.0
                val np = if (spot.side == 0) Placed(e.id, c, spot.line().toDouble(), 0) else Placed(e.id, spot.line().toDouble(), c, 90)
                val Pw = wallP(P, np)
                val centre = Pw.wall(np.r, c.toFloat(), yOf(e.id))
                val dist = (centre - p).getDistance()
                if (dist < bestD) { bestD = dist; best = np }
            }
            val np = best ?: return
            dg.valid = canPlace(e, np.x, np.z, np.r, dg.uid)
            items[dg.uid] = np
        } else {
            val (fx, fz) = P.floorAt(p.x, p.y)
            val (dw, dd) = dims(e, pl.r)
            val n = HouseWorld.PLOT.toDouble()
            var ox = rnd(fx - dg.gx - dw / 2.0)
            var oz = rnd(fz - dg.gz - dd / 2.0)
            val (pc, pr) = HouseWorld.plotOf(ox + dw / 2.0, oz + dd / 2.0)
            if (plan.owns(pc, pr)) {
                // snap inside the room under the finger (a piece may sit across the seam of merged plots)
                if (!HouseWorld.fitsInPlot(plan, ox, oz, dw, dd)) {
                    ox = max(pc * n, min((pc + 1) * n - dw, ox)); oz = max(pr * n, min((pr + 1) * n - dd, oz))
                }
            } else {
                ox = max(0.0, min(HouseWorld.CELLS - dw, ox)); oz = max(0.0, min(HouseWorld.CELLS - dd, oz))
            }
            val np = Placed(pl.i, ox + dw / 2, oz + dd / 2, pl.r)
            dg.valid = canPlace(e, np.x, np.z, np.r, dg.uid)
            items[dg.uid] = np
        }
    }

    fun up(moved: Boolean, p: Offset) {
        val dg = drag
        if (dg == null) { if (downOnEmpty && !moved) tap(p); downOnEmpty = false; return }
        drag = null
        if (!moved) return
        val cur = items[dg.uid] ?: return
        if (dg.valid) {
            if (cur != dg.start) { touch(dg.uid); vm.housePut(dg.uid, cur.i, cur.x, cur.z, cur.r) }
        } else {
            items[dg.uid] = dg.start
        }
    }

    /** A tap on an empty spot: pick a room or a buyable plot; a double tap zooms. */
    private fun tap(p: Offset) {
        if (mergeMode) {
            val (mx, mz) = proj().floorAt(p.x, p.y)
            val (mc, mr) = HouseWorld.plotOf(mx.toDouble(), mz.toDouble())
            val mk = HouseWorld.key(mc, mr)
            if (plan.owns(mc, mr)) mergePick = if (mk in mergePick) mergePick - mk else mergePick + mk
            return
        }
        val now = System.currentTimeMillis()
        val dbl = now - lastTapT < 320 && (p - lastTapP).getDistance() < 70f
        lastTapT = now; lastTapP = p
        if (dbl) {
            lastTapT = 0L
            if (zoom > 1.4f) fitAll() else { val (fx, fz) = proj().floorAt(p.x, p.y); focusPoint(fx, fz, 2.3f) }
            return
        }
        if (sel != null) select(null)
        val (fx, fz) = proj().floorAt(p.x, p.y)
        val (c, r) = HouseWorld.plotOf(fx.toDouble(), fz.toDouble())
        val key = HouseWorld.key(c, r)
        if (plan.owns(c, r)) {
            selRoom = key; landSel = null; selPing = now
        } else if (!legacy && (c to r) in plan.expandable()) {
            landSel = key; selPing = now
        } else {
            landSel = null
        }
    }

    // ---- drawing
    fun draw(ds: DrawScope, time: Float = 0f) {
        with(ds) {
            w = size.width; h = size.height
            HouseAnim.t = time
            val P = proj()
            val nowMs = System.currentTimeMillis()
            if (!legacy) for ((c, r) in plan.expandable()) if (plotVisible(P, c, r)) drawLandTile(P, c, r, landSel == HouseWorld.key(c, r))

            val snapshot = items.entries.map { it.key to it.value }
            val byPlot = HashMap<String, ArrayList<Pair<String, Placed>>>()
            val orphans = ArrayList<Pair<String, Placed>>()
            for (e in snapshot) {
                val (pc, pr) = HouseWorld.plotOf(e.second.x, e.second.z)
                if (plan.owns(pc, pr)) byPlot.getOrPut(HouseWorld.key(pc, pr)) { ArrayList() }.add(e) else orphans.add(e)
                if (e.first !in born) born[e.first] = if (seeded) time else -10f
            }
            val dg = drag
            fun bad(u: String) = dg != null && dg.uid == u && !dg.valid
            // gentle bounce for the selected piece, a clear lift while it is being dragged
            fun lift(u: String): Float = when {
                dg != null && dg.uid == u -> 0.28f
                u == sel -> 0.05f + 0.05f * (0.5f + 0.5f * sin(time * 3.2f))
                else -> 0f
            }
            fun pop(u: String): Float {
                val age = time - (born[u] ?: -10f)
                return if (age in 0f..0.5f) 0.55f + 0.45f * easeOutBack(age / 0.5f) else 1f
            }
            val pulse = 0.55f + 0.35f * (0.5f + 0.5f * sin(time * 4f))
            val edgeC = PinkEdge.copy(alpha = pulse + 0.1f)
            val stroke = 3.dp.toPx()

            fun drawPiece(u: String, pl: Placed) {
                val e = cat[pl.i] ?: return
                val l = HouseLooks.of(pl.i)
                val Pw = P
                val (dw, dd) = dims(e, pl.r)
                val lf = lift(u)
                popped(P.p(pl.x.toFloat(), pl.z.toFloat()), pop(u)) {
                    itemShadow(Pw, e.kind, l?.b ?: "", dw.toFloat(), dd.toFloat(), pl.x.toFloat(), pl.z.toFloat())
                    val PI2 = if (lf > 0f && e.kind != "rug") Proj(P.a, P.ox, P.oy - lf * P.hv) else P
                    floorThing(PI2, l?.b ?: "", e.kind, l?.c, l?.c2, dw.toFloat(), dd.toFloat(), pl.x.toFloat(), pl.z.toFloat(), bad(u), pl.r)
                }
                if (u == sel) {
                    val x0 = (pl.x - dw / 2).toFloat(); val x1 = (pl.x + dw / 2).toFloat(); val z0 = (pl.z - dd / 2).toFloat(); val z1 = (pl.z + dd / 2).toFloat()
                    drawPath(polyPath(listOf(P.p(x0, z0, 0.03f), P.p(x1, z0, 0.03f), P.p(x1, z1, 0.03f), P.p(x0, z1, 0.03f))), edgeC, style = Stroke(width = stroke))
                }
            }

            fun drawWallPiece(u: String, pl: Placed) {
                val e = cat[pl.i] ?: return
                val l = HouseLooks.of(pl.i)
                val Pw = wallP(P, pl)
                val along = (if (pl.r == 0) pl.x else pl.z).toFloat()
                popped(Pw.wall(pl.r, along, yOf(e.id)), pop(u)) {
                    wallThing(Pw, l?.b ?: "", l?.c, pl.r, along, e.w.toFloat(), yOf(e.id), bad(u))
                }
                if (u == sel) {
                    val wh = wallHeightOf(l?.b ?: ""); val y = yOf(e.id)
                    drawPath(polyPath(listOf(Pw.wall(pl.r, along - e.w / 2f, y - wh / 2f), Pw.wall(pl.r, along + e.w / 2f, y - wh / 2f), Pw.wall(pl.r, along + e.w / 2f, y + wh / 2f), Pw.wall(pl.r, along - e.w / 2f, y + wh / 2f))), edgeC, style = Stroke(width = stroke))
                }
            }

            fun drawPlotItems(list: List<Pair<String, Placed>>) {
                for ((u, pl) in list) if (cat[pl.i]?.kind == "wall" && wallPieceShown(pl)) drawWallPiece(u, pl)
                val rest = list.filter { cat[it.second.i]?.kind != "wall" }
                    .sortedWith(compareBy<Pair<String, Placed>>({ if (cat[it.second.i]?.kind == "rug") 0 else 1 }, { it.second.x + it.second.z }))
                for ((u, pl) in rest) drawPiece(u, pl)
            }

            var idx = 0
            for ((c, r) in plan.owned()) {
                idx++
                if (!plotVisible(P, c, r)) continue
                val key = HouseWorld.key(c, r)
                val rs = rooms[key]
                val Q = P.shift(c * HouseWorld.PLOT.toFloat(), r * HouseWorld.PLOT.toFloat())
                val born0 = plotBorn.getOrPut(key) { if (seeded) time else -10f }
                val age = time - born0
                val ps = if (age in 0f..0.6f) 0.86f + 0.14f * easeOutBack(age / 0.6f) else 1f
                popped(P.p((c + 0.5f) * HouseWorld.PLOT, (r + 0.5f) * HouseWorld.PLOT), ps) {
                    if (plan.indoor(c, r)) drawRoomBase(Q, plan, c, r, rs?.wall?.let { HouseLooks.of(it) }, rs?.floor?.let { HouseLooks.of(it) }, lowWalls) else drawYardBase(Q, plan, c, r)
                    byPlot[key]?.let { drawPlotItems(it) }
                    if (plan.indoor(c, r) && idx <= 9) drawSparkles(Q, c * 5 + r)
                }
            }
            if (orphans.isNotEmpty()) drawPlotItems(orphans)

            // selected plot outline + name
            if (mergeMode) {
                var n = 0
                for (k in mergePick) {
                    val (c, r) = HouseWorld.parse(k) ?: continue
                    n++
                    if (plotVisible(P, c, r)) drawPlotSelection(P, c, r, Fa.n(n) + " · " + roomName(rooms[k]?.t), 1f)
                }
            }
            val sk = if (mergeMode) null else if (landSel != null) landSel else if (keepSel || nowMs - selPing < 2600) selRoom else null
            if (sk != null) {
                val (c, r) = HouseWorld.parse(sk) ?: (0 to 0)
                val fadeIn = ((nowMs - selPing) / 220f).coerceIn(0f, 1f)
                val fadeOut = if (keepSel || landSel != null) 1f else ((2600 - (nowMs - selPing)) / 400f).coerceIn(0f, 1f)
                val name = if (landSel != null) "زمین خالی" else roomName(rooms[sk]?.t)
                drawPlotSelection(P, c, r, name, min(fadeIn, fadeOut))
            }
            if (!legacy) for ((c, r) in plan.expandable()) if (plotVisible(P, c, r)) drawLandMark(P, c, r, landPrice, coins >= landPrice, 1f)
        }
    }

    private fun roomName(t: String?): String = when {
        t == null -> ""
        t == HouseWorld.YARD -> "حیاط"
        else -> vm.houseCatalog.room(t)?.name ?: "اتاق"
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
    LaunchedEffect(s.glideId) { if (s.glideId > 0) s.runGlide() }
    Canvas(
        modifier.pointerInput(s) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                s.stopGlide()
                s.down(down.position)
                var moved = false
                var multi = false
                while (true) {
                    val ev = awaitPointerEvent()
                    val pressed = ev.changes.count { it.pressed }
                    if (pressed >= 2) {
                        if (!multi) { multi = true; s.cancelDrag() }
                        s.transform(ev.calculateCentroid(), ev.calculateZoom(), ev.calculatePan())
                        ev.changes.forEach { it.consume() }
                        continue
                    }
                    if (multi) { if (pressed == 0) break; continue }
                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                    if (!ch.pressed) { s.up(moved, ch.position); break }
                    if (!moved && (ch.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                    if (moved) {
                        if (s.drag != null) s.move(ch.position) else s.panBy(ch.positionChange())
                        ch.consume()
                    }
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
