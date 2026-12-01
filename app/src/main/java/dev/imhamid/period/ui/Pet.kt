package dev.imhamid.period.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.imhamid.period.data.PetMood

/** Body colors the owner can pick from (index stored in settings). */
val PetColors = listOf(
    Color(0xFFFFB3C7), Color(0xFFC9B6FF), Color(0xFFA8E6CF), Color(0xFFFFCBA4), Color(0xFFA5D8FF), Color(0xFFFFE08A),
)

private val Ink = Color(0xFF3B2A35)

/**
 * The companion, drawn with plain shapes (no image files). [stage] 0..3 makes it bigger, [mood] changes the face,
 * [accessory] is one of none/bow/glasses/scarf/crown. Tapping it makes it hop.
 */
@Composable
fun PetView(stage: Int, mood: PetMood, colorIndex: Int, accessory: String, size: Dp, modifier: Modifier = Modifier, onTap: (() -> Unit)? = null) {
    val body = PetColors[colorIndex.coerceIn(0, PetColors.lastIndex)]
    val idle = rememberInfiniteTransition(label = "pet")
    val speed = when (mood) { PetMood.HAPPY -> 650; PetMood.SLEEPING -> 2600; else -> 1500 }
    val bob by idle.animateFloat(0f, 1f, infiniteRepeatable(tween(speed, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "bob")
    val blink by idle.animateFloat(0f, 1f, infiniteRepeatable(tween(3200), RepeatMode.Restart), label = "blink")
    var taps by remember { mutableIntStateOf(0) }
    val hop by animateFloatAsState(if (taps % 2 == 1) 1f else 0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow), label = "hop")
    val amp = if (mood == PetMood.HAPPY) 0.035f else if (mood == PetMood.SLEEPING) 0.012f else 0.02f

    Box(
        modifier.size(size).let { m -> if (onTap != null) m.pressable(role = null) { taps++; onTap() } else m },
    ) {
        Canvas(Modifier.size(size)) {
            val s = this.size.minDimension
            val grow = 0.72f + stage * 0.09f
            val dy = -(bob * amp + hop * 0.12f) * s
            drawPet(s, grow, dy, body, mood, accessory, blinking = blink > 0.94f)
        }
    }
}

private fun DrawScope.drawPet(s: Float, grow: Float, dy: Float, body: Color, mood: PetMood, accessory: String, blinking: Boolean) {
    val cx = s / 2f
    val bw = s * 0.62f * grow
    val bh = s * 0.54f * grow
    val bottom = s * 0.93f
    val top = bottom - bh + dy
    val cy = top + bh / 2f
    val dark = body.copy(red = body.red * 0.82f, green = body.green * 0.82f, blue = body.blue * 0.82f)

    // ground shadow
    drawOval(Color(0x22000000), Offset(cx - bw * 0.42f, bottom - s * 0.02f), Size(bw * 0.84f, s * 0.045f))

    // tail
    val tail = Path().apply {
        moveTo(cx + bw * 0.42f, cy + bh * 0.22f)
        cubicTo(cx + bw * 0.78f, cy + bh * 0.28f, cx + bw * 0.76f, cy - bh * 0.18f, cx + bw * 0.58f, cy - bh * 0.2f)
    }
    drawPath(tail, body, style = Stroke(width = s * 0.055f * grow, cap = StrokeCap.Round))

    // ears (behind the head)
    fun ear(sign: Float) {
        val ex = cx + sign * bw * 0.28f
        val p = Path().apply {
            moveTo(ex - sign * bw * 0.18f, top + bh * 0.16f)
            lineTo(ex + sign * bw * 0.04f, top - bh * 0.2f)
            lineTo(ex + sign * bw * 0.2f, top + bh * 0.22f)
            close()
        }
        drawPath(p, body)
        val inner = Path().apply {
            moveTo(ex - sign * bw * 0.08f, top + bh * 0.14f)
            lineTo(ex + sign * bw * 0.04f, top - bh * 0.1f)
            lineTo(ex + sign * bw * 0.13f, top + bh * 0.16f)
            close()
        }
        drawPath(inner, Color(0xFFFF9DB5).copy(alpha = 0.75f))
    }
    ear(-1f); ear(1f)

    // body / head
    drawOval(body, Offset(cx - bw / 2f, top), Size(bw, bh))
    drawOval(dark.copy(alpha = 0.18f), Offset(cx - bw * 0.36f, top + bh * 0.62f), Size(bw * 0.72f, bh * 0.34f)) // soft belly shade

    // cheeks
    val cheek = Color(0xFFFF8FAB).copy(alpha = 0.55f)
    drawCircle(cheek, bw * 0.075f, Offset(cx - bw * 0.3f, cy + bh * 0.16f))
    drawCircle(cheek, bw * 0.075f, Offset(cx + bw * 0.3f, cy + bh * 0.16f))

    // eyes
    val ey = cy - bh * 0.04f
    val ex = bw * 0.2f
    val er = bw * 0.062f
    val stroke = Stroke(width = s * 0.016f, cap = StrokeCap.Round)
    fun happyEye(x: Float) = drawArc(Ink, 200f, 140f, false, Offset(x - er * 1.1f, ey - er * 0.7f), Size(er * 2.2f, er * 2.2f), style = stroke)
    fun sleepEye(x: Float) = drawArc(Ink, 20f, 140f, false, Offset(x - er * 1.1f, ey - er * 1.3f), Size(er * 2.2f, er * 2.2f), style = stroke)
    fun roundEye(x: Float) {
        drawCircle(Ink, er, Offset(x, ey))
        drawCircle(Color.White, er * 0.38f, Offset(x + er * 0.3f, ey - er * 0.35f))
    }
    val closed = blinking && mood != PetMood.SLEEPING
    when {
        mood == PetMood.SLEEPING -> { sleepEye(cx - ex); sleepEye(cx + ex) }
        closed -> { sleepEye(cx - ex); sleepEye(cx + ex) }
        mood == PetMood.HAPPY -> { happyEye(cx - ex); happyEye(cx + ex) }
        else -> { roundEye(cx - ex); roundEye(cx + ex) }
    }
    if (mood == PetMood.SAD) { // tear
        drawOval(Color(0xFF7FC8FF), Offset(cx - ex - er * 0.4f, ey + er * 1.6f), Size(er * 0.8f, er * 1.3f))
    }

    // nose + mouth
    val my = cy + bh * 0.13f
    drawCircle(Color(0xFFFF7A9A), bw * 0.022f, Offset(cx, my - bh * 0.045f))
    val mw = bw * 0.1f
    when (mood) {
        PetMood.HAPPY -> drawArc(Ink, 20f, 140f, false, Offset(cx - mw, my - mw * 0.6f), Size(mw * 2f, mw * 1.6f), style = stroke)
        PetMood.SAD -> drawArc(Ink, 200f, 140f, false, Offset(cx - mw * 0.8f, my + mw * 0.1f), Size(mw * 1.6f, mw * 1.2f), style = stroke)
        PetMood.SLEEPING -> drawCircle(Ink.copy(alpha = 0.55f), mw * 0.22f, Offset(cx, my + mw * 0.35f))
        else -> drawLine(Ink, Offset(cx - mw * 0.6f, my + mw * 0.3f), Offset(cx + mw * 0.6f, my + mw * 0.3f), s * 0.014f, StrokeCap.Round)
    }

    // accessories
    when (accessory) {
        "bow" -> {
            val bx = cx + bw * 0.3f
            val by = top + bh * 0.05f
            val c = Color(0xFFFF5C8A)
            val l = Path().apply { moveTo(bx, by); lineTo(bx - bw * 0.14f, by - bw * 0.08f); lineTo(bx - bw * 0.14f, by + bw * 0.08f); close() }
            val r = Path().apply { moveTo(bx, by); lineTo(bx + bw * 0.14f, by - bw * 0.08f); lineTo(bx + bw * 0.14f, by + bw * 0.08f); close() }
            drawPath(l, c); drawPath(r, c)
            drawCircle(Color(0xFFD63A66), bw * 0.036f, Offset(bx, by))
        }
        "glasses" -> {
            val gr = bw * 0.12f
            val gs = Stroke(width = s * 0.014f)
            drawCircle(Ink, gr, Offset(cx - ex, ey), style = gs)
            drawCircle(Ink, gr, Offset(cx + ex, ey), style = gs)
            drawLine(Ink, Offset(cx - ex + gr, ey), Offset(cx + ex - gr, ey), s * 0.014f)
        }
        "scarf" -> {
            val c = Color(0xFF7C4DFF)
            drawRoundRect(c, Offset(cx - bw * 0.36f, bottom - bh * 0.3f), Size(bw * 0.72f, bh * 0.14f), androidx.compose.ui.geometry.CornerRadius(bh * 0.07f))
            drawRoundRect(c, Offset(cx + bw * 0.12f, bottom - bh * 0.2f), Size(bw * 0.12f, bh * 0.26f), androidx.compose.ui.geometry.CornerRadius(bh * 0.04f))
            drawRoundRect(Color.White.copy(alpha = 0.55f), Offset(cx - bw * 0.3f, bottom - bh * 0.265f), Size(bw * 0.6f, bh * 0.025f), androidx.compose.ui.geometry.CornerRadius(bh * 0.012f))
        }
        "crown" -> {
            val c = Color(0xFFFFC107)
            val cw = bw * 0.34f
            val cy0 = top - bh * 0.02f + dy * 0f
            val p = Path().apply {
                moveTo(cx - cw / 2f, cy0)
                lineTo(cx - cw / 2f, cy0 - bh * 0.17f)
                lineTo(cx - cw / 4f, cy0 - bh * 0.07f)
                lineTo(cx, cy0 - bh * 0.2f)
                lineTo(cx + cw / 4f, cy0 - bh * 0.07f)
                lineTo(cx + cw / 2f, cy0 - bh * 0.17f)
                lineTo(cx + cw / 2f, cy0)
                close()
            }
            drawPath(p, c)
            drawCircle(Color(0xFFE53935), bw * 0.018f, Offset(cx, cy0 - bh * 0.05f))
        }
    }
}
