package dev.imhamid.period.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.imhamid.period.data.DayLog
import dev.imhamid.period.engine.CycleEngine
import dev.imhamid.period.engine.Overview
import dev.imhamid.period.engine.Phase
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** One soft colour per cycle phase; the calendar, the home dial and the cycle history all use the same ones. */
object PhasePal {
    val Follicular = Color(0xFFFFD45E)
    val Fertile = Color(0xFF8BE36F)
    val Ovulation = Color(0xFF8CC8FF)
    val Luteal = Color(0xFFFFA97A)
    val Pms = Color(0xFF9B7BFF)
    val Ink = Color(0xFF3B2A33)
}

fun phaseColor(p: Phase?): Color = when (p) {
    Phase.MENSTRUAL -> C.Period
    Phase.FOLLICULAR -> PhasePal.Follicular
    Phase.FERTILE -> PhasePal.Fertile
    Phase.OVULATION -> PhasePal.Ovulation
    Phase.LUTEAL -> PhasePal.Luteal
    Phase.PMS -> PhasePal.Pms
    null -> C.Track
}

/** Text colour that stays readable on top of [phaseColor]. */
fun phaseOnColor(p: Phase?): Color = when (p) {
    Phase.FOLLICULAR, Phase.FERTILE, Phase.OVULATION -> PhasePal.Ink
    null -> C.Text
    else -> Color.White
}

/** Mascot / default face for a phase when nothing is logged for the day. */
fun faceOfPhase(p: Phase?): FaceKind = when (p) {
    Phase.MENSTRUAL -> FaceKind.Sad
    Phase.FOLLICULAR -> FaceKind.Smile
    Phase.FERTILE, Phase.OVULATION -> FaceKind.Happy
    Phase.LUTEAL -> FaceKind.Calm
    Phase.PMS -> FaceKind.Angry
    null -> FaceKind.Smile
}

fun faceOfMood(id: String): FaceKind = when (id) {
    "happy", "excited", "confident" -> FaceKind.Happy
    "in_love" -> FaceKind.Smile
    "relaxed" -> FaceKind.Calm
    "sad", "depressed", "exhausted" -> FaceKind.Sad
    "angry" -> FaceKind.Angry
    "anxious" -> FaceKind.Worried
    else -> FaceKind.Neutral
}

/** Face for a logged day, or null when no mood was logged. The lowest-valence mood wins ("sad" shows even next to "happy"). */
fun faceOfDay(dl: DayLog?): FaceKind? {
    if (dl == null) return null
    val worst = dl.moods.mapNotNull { Catalog.mood(it) }.minByOrNull { it.valence }
    if (worst != null) return faceOfMood(worst.id)
    return when (dl.mood) {
        null -> null
        1 -> FaceKind.Sad
        2 -> FaceKind.Worried
        3 -> FaceKind.Neutral
        4 -> FaceKind.Smile
        else -> FaceKind.Happy
    }
}

/**
 * Cycle dial: one soft arc per phase (period, follicular, fertile, ovulation, luteal, PMS), a knob for today,
 * a pale disc tinted with the current phase and a mascot inside whose expression follows [mood].
 */
@Composable
fun LunarRing(engine: CycleEngine?, ov: Overview?, size: Dp = 300.dp, mood: FaceKind = FaceKind.Smile, content: @Composable () -> Unit) {
    var started by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { started = true }
    val prog by animateFloatAsState(if (started) 1f else 0f, tween(1300, easing = FastOutSlowInEasing), label = "ring")
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        0.92f, 1.1f, infiniteRepeatable(tween(1600), RepeatMode.Reverse), label = "p",
    )
    val tint = phaseColor(ov?.phase)
    val disc = lerp(Color.White, tint, 0.14f)
    val track = C.Track.copy(alpha = 0.45f)
    val inner = size - 60.dp
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val stroke = 22.dp.toPx()
            val pad = stroke / 2 + 2.dp.toPx()
            val d = this.size.minDimension - pad * 2
            val tl = Offset(pad, pad)
            val sz = Size(d, d)
            val c = Offset(this.size.width / 2, this.size.height / 2)
            drawArc(track, -90f, 360f, false, tl, sz, style = Stroke(stroke))
            drawCircle(disc, d / 2 - stroke / 2 - 6.dp.toPx(), c)
            drawCircle(tint.copy(alpha = 0.35f), d / 2 - stroke / 2 - 6.dp.toPx(), c, style = Stroke(2.dp.toPx()))
            val seg = engine?.segmentFor(engine.today)
            if (engine != null && seg != null && ov != null) {
                val n = seg.length
                val r = d / 2
                val capDeg = Math.toDegrees((stroke / 2 / r).toDouble()).toFloat()
                // group consecutive days with the same phase into one arc
                var i = 1
                while (i <= n) {
                    val ph = engine.phaseOn(seg.start.plusDays(i - 1L))
                    var j = i
                    while (j + 1 <= n && engine.phaseOn(seg.start.plusDays(j.toLong())) == ph) j++
                    val a0 = -90f + (i - 1) / n.toFloat() * 360f
                    val run = (j - i + 1) / n.toFloat() * 360f
                    val sw = max(0.1f, run - 4f - 2 * capDeg) * prog
                    drawArc(phaseColor(ph), a0 + 2f + capDeg, sw, false, tl, sz, style = Stroke(stroke, cap = StrokeCap.Round))
                    i = j + 1
                }
                // today's knob
                val day = (ov.cycleDay ?: 1).coerceIn(1, n)
                val ang = Math.toRadians((-90f + (day - 0.5f) / n * 360f * prog).toDouble())
                val k = Offset(c.x + (r * Math.cos(ang)).toFloat(), c.y + (r * Math.sin(ang)).toFloat())
                drawCircle(Color.Black.copy(alpha = 0.10f), 19.dp.toPx() * pulse, k)
                drawCircle(Color.White, 14.dp.toPx(), k)
                drawCircle(tint, 9.dp.toPx(), k)
            }
        }
        Mascot(mood, lerp(tint, Color.White, 0.2f), Modifier.size(inner).clip(CircleShape), scale = 0.6f)
        Box(Modifier.size(size).padding(top = size * 0.16f), contentAlignment = Alignment.TopCenter) { content() }
    }
}

/** Round mascot peeking up from the bottom of the dial. Blinks, bobs and morphs smoothly between expressions. */
@Composable
fun Mascot(kind: FaceKind, body: Color, modifier: Modifier = Modifier, scale: Float = 1f) {
    val e = exprOf(kind)
    val mouth by animateFloatAsState(e.mouth, tween(500), label = "mouth")
    val brow by animateFloatAsState(e.brow, tween(500), label = "brow")
    val closed by animateFloatAsState(e.closed, tween(500), label = "closed")
    val cheeks by animateFloatAsState(e.cheeks, tween(500), label = "cheeks")
    val inf = rememberInfiniteTransition(label = "mascot")
    val bob by inf.animateFloat(-1f, 1f, infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "bob")
    val blink by inf.animateFloat(
        1f, 1f,
        infiniteRepeatable(keyframes { durationMillis = 4200; 1f at 3900; 0.05f at 4020; 1f at 4140 }),
        label = "blink",
    )
    Canvas(modifier) {
        val w = this.size.width
        val h = this.size.height
        val r = w * 0.40f * scale
        val c = Offset(w / 2, h * 0.98f + bob * 3.dp.toPx())
        drawCircle(lerp(body, Color.Black, 0.10f), r, Offset(c.x + r * 0.07f, c.y - r * 0.02f))
        drawCircle(body, r, c)
        faceFeatures(c.x, c.y - r * 0.55f, w * 0.53f * scale, PhasePal.Ink, Expr(mouth, brow, closed, cheeks), blink)
    }
}

/** Simplified uterus with fallopian tubes and ovaries, drawn on a path so it scales with [size]. */
@Composable
fun Uterus(size: Dp, circle: Color, modifier: Modifier = Modifier, glow: Color? = null) {
    Box(modifier.size(size).clip(CircleShape).background(circle), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size * 0.78f)) {
            val w = this.size.width
            val h = this.size.height
            val dark = Color(0xFFC8433F)
            val mid = Color(0xFFE5675F)
            val light = Color(0xFFF7B5AE)
            val stroke = Stroke(w * 0.06f, cap = StrokeCap.Round)
            // tubes
            val left = Path().apply {
                moveTo(w * 0.42f, h * 0.36f)
                cubicTo(w * 0.28f, h * 0.20f, w * 0.18f, h * 0.18f, w * 0.10f, h * 0.30f)
                cubicTo(w * 0.06f, h * 0.38f, w * 0.12f, h * 0.46f, w * 0.20f, h * 0.44f)
            }
            val right = Path().apply {
                moveTo(w * 0.58f, h * 0.36f)
                cubicTo(w * 0.72f, h * 0.20f, w * 0.82f, h * 0.18f, w * 0.90f, h * 0.30f)
                cubicTo(w * 0.94f, h * 0.38f, w * 0.88f, h * 0.46f, w * 0.80f, h * 0.44f)
            }
            drawPath(left, dark, style = stroke)
            drawPath(right, dark, style = stroke)
            // ovaries
            drawCircle(Color.White, w * 0.085f, Offset(w * 0.16f, h * 0.50f))
            drawCircle(Color.White, w * 0.085f, Offset(w * 0.84f, h * 0.50f))
            drawCircle(glow ?: light, w * 0.035f, Offset(w * 0.16f, h * 0.50f))
            drawCircle(glow ?: light, w * 0.035f, Offset(w * 0.84f, h * 0.50f))
            // body
            val body = Path().apply {
                moveTo(w * 0.36f, h * 0.30f)
                cubicTo(w * 0.40f, h * 0.24f, w * 0.60f, h * 0.24f, w * 0.64f, h * 0.30f)
                cubicTo(w * 0.72f, h * 0.46f, w * 0.66f, h * 0.66f, w * 0.56f, h * 0.76f)
                lineTo(w * 0.44f, h * 0.76f)
                cubicTo(w * 0.34f, h * 0.66f, w * 0.28f, h * 0.46f, w * 0.36f, h * 0.30f)
                close()
            }
            drawPath(body, mid)
            drawPath(body, dark, style = Stroke(w * 0.025f))
            // cavity
            val cavity = Path().apply {
                moveTo(w * 0.42f, h * 0.36f)
                lineTo(w * 0.58f, h * 0.36f)
                lineTo(w * 0.52f, h * 0.66f)
                lineTo(w * 0.48f, h * 0.66f)
                close()
            }
            drawPath(cavity, light)
            // cervix
            drawRoundRect(dark, Offset(w * 0.455f, h * 0.76f), Size(w * 0.09f, h * 0.14f), androidx.compose.ui.geometry.CornerRadius(w * 0.03f))
        }
    }
}

enum class FaceKind { Smile, Happy, Calm, Neutral, Sad, Worried, Angry }

/** mouth: -1 frown .. 1 big smile; brow: -1 worried .. 1 angry; closed: 1 = happy closed eyes; cheeks: blush amount. */
private class Expr(val mouth: Float, val brow: Float, val closed: Float, val cheeks: Float)

private fun exprOf(k: FaceKind) = when (k) {
    FaceKind.Smile -> Expr(0.55f, 0f, 0f, 0.5f)
    FaceKind.Happy -> Expr(1f, 0f, 0f, 1f)
    FaceKind.Calm -> Expr(0.35f, 0f, 1f, 0.3f)
    FaceKind.Neutral -> Expr(0f, 0f, 0f, 0f)
    FaceKind.Sad -> Expr(-0.8f, -0.8f, 0f, 0f)
    FaceKind.Worried -> Expr(-0.3f, -1f, 0f, 0f)
    FaceKind.Angry -> Expr(-0.5f, 1f, 0f, 0f)
}

/** Eyes, brows, cheeks and mouth around ([cx], [cy]); [u] is the face width. Shared by the mascot and the small calendar faces. */
private fun DrawScope.faceFeatures(cx: Float, cy: Float, u: Float, ink: Color, e: Expr, blink: Float = 1f) {
    val dx = u * 0.19f
    val eyeY = cy - u * 0.10f
    val r = u * 0.055f
    val st = Stroke(u * 0.07f, cap = StrokeCap.Round)
    if (e.cheeks > 0.05f) {
        val cheek = Color(0xFFFF8FA3).copy(alpha = 0.40f * e.cheeks)
        drawCircle(cheek, u * 0.07f, Offset(cx - dx - u * 0.09f, cy + u * 0.07f))
        drawCircle(cheek, u * 0.07f, Offset(cx + dx + u * 0.09f, cy + u * 0.07f))
    }
    if (e.closed > 0.5f) {
        drawArc(ink, 200f, 140f, false, Offset(cx - dx - u * 0.08f, eyeY - u * 0.06f), Size(u * 0.16f, u * 0.12f), style = st)
        drawArc(ink, 200f, 140f, false, Offset(cx + dx - u * 0.08f, eyeY - u * 0.06f), Size(u * 0.16f, u * 0.12f), style = st)
    } else {
        val eh = r * 2f * blink.coerceIn(0.08f, 1f)
        drawOval(ink, Offset(cx - dx - r, eyeY - eh / 2), Size(r * 2, eh))
        drawOval(ink, Offset(cx + dx - r, eyeY - eh / 2), Size(r * 2, eh))
    }
    val b = e.brow
    if (abs(b) > 0.08f) {
        val bw = u * 0.10f
        val by = eyeY - u * 0.15f
        val t = u * 0.05f * b
        val col = ink.copy(alpha = min(1f, abs(b) * 1.5f))
        drawLine(col, Offset(cx - dx - bw, by - t), Offset(cx - dx + bw, by + t), u * 0.05f, StrokeCap.Round)
        drawLine(col, Offset(cx + dx - bw, by + t), Offset(cx + dx + bw, by - t), u * 0.05f, StrokeCap.Round)
    }
    val my = cy + u * 0.16f
    val mw = u * (0.13f + 0.05f * max(0f, e.mouth))
    val mouth = Path().apply {
        moveTo(cx - mw, my)
        quadraticTo(cx, my + e.mouth * mw * 1.2f, cx + mw, my)
    }
    drawPath(mouth, ink, style = st)
}

/** Small round face drawn on a canvas (used by the calendar). */
@Composable
fun Face(color: Color, kind: FaceKind, size: Dp = 28.dp, modifier: Modifier = Modifier, ink: Color = PhasePal.Ink) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        drawCircle(color, w / 2, Offset(w / 2, w / 2))
        faceFeatures(w / 2, w * 0.5f, w, ink, exprOf(kind))
    }
}
