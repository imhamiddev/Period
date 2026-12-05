package dev.imhamid.period.ui

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * High quality pieces: isometric renders of real 3D models (CC0 Kenney "Furniture Kit"), made by tools/render_sprites.py at
 * the app's own camera (azimuth 45, elevation 30). A base listed in assets/house/sprites/sprites.json is drawn from its
 * picture (4 rotations) instead of the hand drawn boxes in HouseArt.kt; every other base still uses the old drawing.
 * Pieces that come in many colours (sofas, beds, rugs...) are rendered grey and multiplied by the item's colour.
 */
object HouseSprites {
    private class Entry(val tint: Boolean, val rot: Map<Int, IntArray>, val h: Float)

    private var entries: Map<String, Entry> = emptyMap()
    private var aref = 96f
    private var appCtx: Context? = null
    private val cache = HashMap<String, ImageBitmap?>()

    fun load(ctx: Context) {
        if (entries.isNotEmpty()) return
        appCtx = ctx.applicationContext
        runCatching {
            val root = JSONObject(ctx.assets.open("house/sprites/sprites.json").bufferedReader().use { it.readText() })
            aref = root.optDouble("aref", 96.0).toFloat()
            val bases = root.getJSONObject("bases")
            val m = HashMap<String, Entry>()
            for (k in bases.keys()) {
                val o = bases.getJSONObject(k)
                val r = o.getJSONObject("r")
                val rot = HashMap<Int, IntArray>()
                for (rk in r.keys()) {
                    val a = r.getJSONArray(rk)
                    rot[rk.toInt()] = intArrayOf(a.getInt(0), a.getInt(1), a.getInt(2), a.getInt(3))
                }
                m[k] = Entry(o.optBoolean("tint"), rot, o.optDouble("h", 0.0).toFloat())
            }
            entries = m
        }
    }

    fun has(base: String) = entries.containsKey(base)

    /** Height in cells of the model drawn for this base (for tapping and the shop picture), or null when it has no picture. */
    fun height(base: String): Float? = entries[base]?.h?.takeIf { it > 0f }

    private fun bitmap(base: String, rot: Int): ImageBitmap? = cache.getOrPut("${base}_$rot") {
        runCatching {
            appCtx!!.assets.open("house/sprites/${base}_$rot.png").use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
        }.getOrNull()
    }

    /** Draws the piece standing with its footprint centre at world cell ([cx], [cz]). False when this base has no picture. */
    fun draw(scope: DrawScope, P: Proj, base: String, c: Color?, cx: Float, cz: Float, bad: Boolean, rotation: Int): Boolean {
        val e = entries[base] ?: return false
        val rot = ((rotation % 360) + 360) % 360
        val a = e.rot[rot] ?: return false
        val img = bitmap(base, rot) ?: return false
        val k = P.a / aref
        val at: Offset = P.p(cx, cz)
        val filter: ColorFilter? = when {
            e.tint && c != null -> ColorFilter.tint(if (bad) lerp(c, Color(0xFFFF5252), 0.45f) else c, BlendMode.Modulate)
            bad -> ColorFilter.tint(Color(0xFFFFB0B0), BlendMode.Modulate)
            else -> null
        }
        with(scope) {
            drawImage(
                img,
                srcOffset = IntOffset.Zero, srcSize = IntSize(img.width, img.height),
                dstOffset = IntOffset((at.x - a[0] * k).roundToInt(), (at.y - a[1] * k).roundToInt()),
                dstSize = IntSize(maxOf(1, (a[2] * k).roundToInt()), maxOf(1, (a[3] * k).roundToInt())),
                colorFilter = filter, filterQuality = FilterQuality.High,
            )
        }
        return true
    }
}
