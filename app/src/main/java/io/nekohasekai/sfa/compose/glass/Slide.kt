package io.nekohasekai.sfa.compose.glass

import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlin.math.sign

internal data class Destination(
    val page: Page,
    val tab: Int,
    val depth: Int,
    val empty: Boolean,
) {
    fun durationTo(next: Destination) = if (depth == next.depth) 640 else 585

    fun directionTo(next: Destination): Int =
        when {
            next.depth != depth -> (next.depth - depth).sign
            next.tab != tab -> (next.tab - tab).sign
            empty && !next.empty && next.tab == 0 -> 1
            else -> 0
        }
}

internal val slideCurve = CubicBezierEasing(.31f, .06f, .21f, 1f)
internal val panelCurve = CubicBezierEasing(.25f, .12f, .18f, 1f)

internal fun playbackRate(remaining: Float) = (remaining / 180f).coerceIn(1f, 1.75f)

// Rounding each page separately can leave a one-pixel seam at half pixels.
internal fun pageShift(
    distance: Int,
    direction: Int,
    progress: Float,
    leaving: Boolean,
): Int {
    val travel = (progress * distance).roundToInt()
    return direction * (if (leaving) -travel else distance - travel)
}

private val inert =
    Modifier.clearAndSetSemantics {}.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
        }
    }

/** A shared clock keeps both pages exactly one viewport apart. Only the latest
 * destination is queued when the user moves the lens during a transition. */
@Composable
internal fun <T : Any> SlidingPages(
    target: T,
    vertical: Boolean,
    direction: (T, T) -> Int,
    duration: (T, T) -> Int,
    content: @Composable (T, Boolean) -> Unit,
) {
    val requested by rememberUpdatedState(target)
    var current by remember { mutableStateOf(target) }
    var leaving by remember { mutableStateOf<T?>(null) }
    var progress by remember { mutableFloatStateOf(1f) }
    val window = layout
    LaunchedEffect(window) {
        leaving = null
        current = requested
        val motion = coroutineContext[MotionDurationScale]
        snapshotFlow { requested }.collect { next ->
            val start = current
            if (start == next) return@collect
            val length = duration(start, next)
            current = next
            if (direction(start, next) == 0 || motion?.scaleFactor == 0f) return@collect
            leaving = start
            progress = 0f
            var elapsed = 0f
            var speed = 1f
            var last = withFrameNanos { it }
            var queued = next
            while (elapsed < length) {
                val now = withFrameNanos { it }
                val factor = motion?.scaleFactor ?: 1f
                if (factor == 0f) break
                elapsed += (now - last) / 1e6f * speed / factor
                last = now
                if (queued != requested) {
                    queued = requested
                    speed = playbackRate(length - elapsed)
                }
                progress = slideCurve.transform((elapsed / length).coerceIn(0f, 1f))
            }
            progress = 1f
            leaving = null
        }
    }
    val sign = leaving?.let { direction(it, current) } ?: 0
    Box(Modifier.fillMaxSize().clipToBounds()) {
        for (page in listOfNotNull(leaving, current)) {
            key(page) {
                val old = page != current
                Box(
                    Modifier
                        .fillMaxSize()
                        // Place the layer so the glass can follow its actual position
                        // in the wallpaper, including the last frame of a transition.
                        .layout { measurable, constraints ->
                            val sheet = measurable.measure(constraints)
                            layout(sheet.width, sheet.height) {
                                val distance = if (vertical) sheet.height else sheet.width
                                val shift = pageShift(distance, sign, progress, old)
                                sheet.placeWithLayer(if (vertical) 0 else shift, if (vertical) shift else 0)
                            }
                        }.then(if (old || page != target) inert else Modifier),
                ) { content(page, old) }
            }
        }
    }
}

@Composable
internal fun Modifier.revealOnChange(
    value: Any?,
    duration: Int,
    travel: Int,
): Modifier {
    val amount = remember { Animatable(1f) }
    var previous by remember { mutableStateOf(value) }
    LaunchedEffect(value) {
        if (previous != value) {
            previous = value
            amount.snapTo(0f)
            amount.animateTo(1f, tween(duration, easing = CubicBezierEasing(.19f, 1.2f, .25f, 1f)))
        }
    }
    return graphicsLayer {
        alpha = (.28f + .72f * amount.value).coerceIn(0f, 1f)
        translationY = (1 - amount.value) * travel.dp.toPx()
    }
}
