package dev.imhamid.period.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/*
 * Small shared motion helpers. Everything is a spring or a short ease so the app feels soft and alive;
 * all of it runs on the graphics layer (no re-layout), so lists and cards stay smooth.
 */

/**
 * A card, row or block that rises and fades in the first time it appears. [delayMs] staggers neighbours.
 * It plays once per composition, so scrolling a list back and forth is calm.
 */
fun Modifier.appear(delayMs: Int = 0): Modifier = composed {
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        p.animateTo(1f, tween(460, delayMillis = delayMs, easing = FastOutSlowInEasing))
    }
    graphicsLayer {
        val v = p.value
        alpha = v
        translationY = (1f - v) * 14.dp.toPx()
        val s = 0.97f + 0.03f * v
        scaleX = s
        scaleY = s
    }
}

/** A quick springy "pop" every time [key] changes to true: for selected chips, badges and check marks. */
fun Modifier.popWhen(on: Boolean): Modifier = composed {
    val p = remember { Animatable(1f) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(on) {
        if (first) { first = false; return@LaunchedEffect }
        if (on) {
            p.snapTo(0.86f)
            p.animateTo(1f, spring(dampingRatio = 0.38f, stiffness = Spring.StiffnessMediumLow))
        }
    }
    graphicsLayer { scaleX = p.value; scaleY = p.value }
}

/** A tiny wobble when a number or badge changes: call with the value that changes. */
fun Modifier.bumpOn(value: Any?): Modifier = composed {
    val p = remember { Animatable(1f) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(value) {
        if (first) { first = false; return@LaunchedEffect }
        p.snapTo(1.18f)
        p.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessLow))
    }
    graphicsLayer { scaleX = p.value; scaleY = p.value }
}
