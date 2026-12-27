package io.nekohasekai.sfa.compose.glass

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import kotlin.math.*
import androidx.compose.ui.graphics.shadow.Shadow as SurfaceShadow

@Composable
internal fun Orb(
    welcome: Boolean,
    online: Boolean,
    busy: Boolean,
    diameter: Dp,
    action: () -> Unit,
) {
    val reduced = LocalReducedMotion.current
    var touch by remember(reduced) { mutableStateOf(Offset.Zero) }
    val off = !online && !busy && !welcome
    val cycle = rememberInfiniteTransition()
    val wave by cycle.animateFloat(0f, 1f, infiniteRepeatable(tween(if (busy) 780 else 3800, easing = LinearEasing)))
    val sweep by cycle.animateFloat(-1f, 2f, infiniteRepeatable(tween(5400, easing = FastOutSlowInEasing)))
    val squeeze = remember { Animatable(1f) }
    val spin = remember { Animatable(0f) }
    LaunchedEffect(busy) {
        if (busy) {
            squeeze.animateTo(
                1f,
                keyframes {
                    durationMillis = 780
                    0.90f at 0
                    1.09f at 220
                    0.98f at 430
                },
            )
        } else {
            squeeze.animateTo(1f, spring(.48f))
        }
    }
    LaunchedEffect(busy) {
        spin.snapTo(0f)
        if (busy) spin.animateTo(360f, tween(820, easing = CubicBezierEasing(.45f, .06f, .25f, 1f)))
    }
    val label =
        if (welcome) {
            "新增配置"
        } else if (online) {
            "断开连接"
        } else {
            "连接"
        }
    Box(
        Modifier
            .size(diameter)
            .pointerInput(reduced) {
                if (reduced) return@pointerInput
                awaitPointerEventScope {
                    while (true) {
                        val point = awaitPointerEvent().changes.firstOrNull { it.pressed }?.position
                        touch = if (point == null) Offset.Zero else Offset(point.x / size.width - .5f, point.y / size.height - .5f)
                    }
                }
            }.tap(label, .9f) { if (!busy) action() },
        contentAlignment = Alignment.Center,
    ) {
        if (!off) {
            Canvas(Modifier.matchParentSize()) {
                val f = (wave / .72f).coerceAtMost(1f)
                val a = (.68f * min(f / .18f, (1 - f) / .82f)).coerceIn(0f, 1f)
                drawCircle(Color.White.copy(a), size.width / 2 * (.99f + .53f * (1 - (1 - f).pow(2))), style = Stroke(1.dp.toPx()))
            }
        }
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer {
                    scaleX = squeeze.value
                    scaleY = 1f + (1f - squeeze.value) * .55f
                }.dropShadow(CircleShape, SurfaceShadow(22.dp, Color(0x4f123e77), (-12).dp, DpOffset(0.dp, 20.dp)))
                .dropShadow(CircleShape, SurfaceShadow(7.dp, Color(0x330b3766), offset = DpOffset(0.dp, 3.dp))),
            contentAlignment = Alignment.Center,
        ) {
            Backdrop(
                Modifier
                    .matchParentSize()
                    .clip(CircleShape)
                    .graphicsLayer {
                        translationX = -touch.x * 5.dp.toPx()
                        translationY = -touch.y * 5.dp.toPx()
                        scaleX = if (touch == Offset.Zero) 1f else 1.045f
                        scaleY = scaleX
                    },
                diameter / 2,
                orb = true,
            )
            Canvas(Modifier.matchParentSize()) {
                val r = size.width / 2
                val w = Color.White
                drawCircle(
                    Brush.verticalGradient(0f to Color(0x11ffffff), .43f to Color.Transparent, 1f to Color(0x29247db5)),
                    alpha = if (off) .6f else 1f,
                )
                drawCircle(Brush.radialGradient(.85f to Color.Transparent, .97f to Color(0x26001c49), 1f to Color(0x95deffff)), radius = r)
                clipPath(Path().apply { addOval(Rect(center, r)) }) {
                    highlight(Offset(.64f * r, .14f * r), .54f * r, .2f * r, Color(0x9affffff))
                    highlight(Offset(1.28f * r, 1.92f * r), .66f * r, .16f * r, Color(0xabddffff))
                }
                if (!off) {
                    val x = sweep * size.width
                    drawCircle(
                        Brush.linearGradient(
                            listOf(Color.Transparent, Color(0x5affffff), Color.Transparent),
                            Offset(x - r * .3f, r),
                            Offset(x, r * 1.17f),
                        ),
                    )
                }
                // The two reflections taper to a point at both ends in the 160-unit SVG.
                scale(size.width / 160f, pivot = Offset.Zero) {
                    drawCircle(w.copy(.17f), 86f, Offset(80f, 80f), style = Stroke(.9f))
                    drawCircle(w.copy(.26f), 78.6f, Offset(80f, 80f), style = Stroke(1.2f))
                    drawPath(
                        Path().apply {
                            moveTo(12f, 60f)
                            quadraticTo(22f, 18f, 71f, 9f)
                            quadraticTo(30f, 22f, 12f, 60f)
                            moveTo(91f, 154f)
                            quadraticTo(134f, 149f, 149f, 111f)
                            quadraticTo(128f, 146f, 91f, 154f)
                        },
                        w,
                    )
                }
            }
            val glyph = if (welcome) Glyph.Plus else Glyph.Power
            val side =
                if (layout.tablet) {
                    (diameter.value * .43f).roundToInt()
                } else if (welcome) {
                    66
                } else {
                    74
                }
            val turn =
                Modifier.graphicsLayer {
                    rotationZ = spin.value
                    translationX = touch.x * 7.dp.toPx()
                    translationY = touch.y * 7.dp.toPx()
                }
            Mark(glyph, side, Color(0x7a1254ab), 2.7f, turn.offset(y = 2.dp).blur(4.dp, BlurredEdgeTreatment.Unbounded))
            Mark(glyph, side, Color.White, if (welcome) 1.85f else 2f, turn)
        }
    }
}

internal fun dropCenter(
    x: Float,
    k: Float,
    lift: Float,
): Float {
    val half = 48 + 5.5f * abs(k) + 1.45f * lift
    return (50 + 100 * x - 1.7f * k).coerceIn(half - 1, 401 - half)
}

private fun DrawScope.drop(
    x: Float,
    k: Float,
    lift: Float,
    vertical: Boolean = false,
) {
    val w = 48 + 5.5f * abs(k) + 1.45f * lift
    val h = 28.6f - 1.7f * abs(k) + 1.15f * lift
    val left = h - 1.7f * k
    val right = h + 1.7f * k
    val a = -w + left
    val b = w - right
    val cx = dropCenter(x, k, lift)
    val path =
        Path().apply {
            moveTo(a, -left)
            cubicTo(a + 13, -left - 1.25f, b - 13, -right - 1.25f, b, -right)
            arcTo(Rect(Offset(b, 0f), right), -90f, 180f, false)
            cubicTo(b - 13, right + 1.25f, a + 13, left + 1.25f, a, left)
            arcTo(Rect(Offset(a, 0f), left), 90f, 180f, false)
            close()
        }
    val shine = 6 * k
    // The SVG gradient vector is expressed in the bounding box of the lens.
    val gradient = Offset(.35f / (2 * w), 1f / (2 * h)) / (1f + .35f * .35f)
    val start = Offset(-w, -h)
    val length = if (vertical) size.height else size.width
    val thickness = if (vertical) size.width else size.height
    scale(length / 400, thickness / 60, Offset.Zero) {
        translate(cx, 30f) {
            drawPath(
                path,
                Brush.linearGradient(
                    0f to Color(0x8fffffff),
                    .14f to Color(0x2eb0eaff),
                    .42f to Color(0x1f0d87ff),
                    .74f to Color(0x29048bff),
                    1f to Color(0x9cd9ffff),
                    start = start,
                    end = start + gradient / gradient.getDistanceSquared(),
                ),
            )
            drawPath(path, Color.White, .79f, Stroke(1.15.dp.toPx() / (thickness / 60)))
            val glint =
                Path().apply {
                    moveTo(a - 18 + shine * .35f, -left + 8)
                    quadraticTo(a - 11 + shine, -left + 1, a + 7 + shine, -left + .95f)
                    moveTo(b - 9 + shine, right - .7f)
                    quadraticTo(b + 9, right - .5f, b + 17, right - 7)
                }
            drawPath(glint, Color.White, .9f, Stroke(1.65f, cap = StrokeCap.Round))
        }
    }
}

internal data class SegmentLens(
    val position: Float,
    val sx: Float = 1f,
    val sy: Float = 1f,
)

private val segmentCurve = CubicBezierEasing(.26f, .6f, .32f, 1f)
private val releaseCurve = CubicBezierEasing(.19f, 1.2f, .25f, 1f)

// The segment settles before its page does. Keyframe offsets apply after easing.
internal fun segmentAt(
    start: SegmentLens,
    end: Float,
    phase: Float,
): SegmentLens {
    val apex = SegmentLens(start.position * .38f + end * .62f, 1.075f, .966f)
    val settle = SegmentLens(end, 1.006f, .998f)
    return when {
        phase < .32f -> start.interpolate(apex, phase / .32f)
        phase < .69f -> apex.interpolate(settle, (phase - .32f) / .37f)
        else -> settle.interpolate(SegmentLens(end), (phase - .69f) / .31f)
    }
}

private fun SegmentLens.interpolate(
    other: SegmentLens,
    t: Float,
) = SegmentLens(position + (other.position - position) * t, sx + (other.sx - sx) * t, sy + (other.sy - sy) * t)

@Composable
private fun segmentMotion(
    index: Int,
    drag: Float?,
    reduced: Boolean,
): SegmentLens {
    var lens by remember { mutableStateOf(SegmentLens(index.toFloat())) }
    var previous by remember { mutableIntStateOf(index) }
    LaunchedEffect(index, drag, reduced) {
        val end = index.toFloat()
        val changed = previous != index
        previous = index
        val start = lens
        when {
            reduced -> {
                lens = SegmentLens(drag ?: end)
            }

            drag != null -> {
                lens = SegmentLens(drag, 1.035f, 1.02f)
            }

            changed -> {
                animate(0f, 1f, animationSpec = tween(365, easing = segmentCurve)) { phase, _ ->
                    lens = segmentAt(start, end, phase)
                }
            }

            start != SegmentLens(end) -> {
                animate(0f, 1f, animationSpec = tween(350, easing = releaseCurve)) { phase, _ ->
                    lens = start.interpolate(SegmentLens(end), phase)
                }
            }
        }
    }
    return lens
}

@Composable
internal fun Selector(
    labels: List<String>,
    index: Int,
    nav: Boolean = false,
    onSelect: (Int) -> Unit,
) {
    val bg = scene
    val window = layout
    val vertical = nav && window.rail
    val water = remember(window) { Water(index) }
    var drag by remember(window) { mutableStateOf<Float?>(null) }
    val target by rememberUpdatedState(drag ?: index.toFloat())
    val action by rememberUpdatedState(onSelect)
    val active by rememberUpdatedState(index)
    var frame by remember { mutableIntStateOf(0) }
    // Keep one clock across press/release and rapid retargets. Resetting
    // last on each index change otherwise loses a frame of travel.
    val reduced = LocalReducedMotion.current
    val segment = if (nav) null else key(window) { segmentMotion(index, drag, reduced) }
    LaunchedEffect(window, reduced, nav) {
        if (!nav) return@LaunchedEffect
        val motion = coroutineContext[MotionDurationScale]
        snapshotFlow { target to (drag != null) }.collect {
            if (reduced || motion?.scaleFactor == 0f) {
                water.snap(target.toDouble())
                frame++
                return@collect
            }
            var last = withFrameNanos { it }
            while (true) {
                val factor = motion?.scaleFactor ?: 1f
                if (factor == 0f) {
                    water.snap(target.toDouble())
                    frame++
                    break
                }
                val now = withFrameNanos { it }
                val moving = water.advance(target.toDouble(), drag != null, (now - last) / 1e9 / factor)
                frame++
                if (!moving) break
                last = now
            }
        }
    }
    val outer =
        if (nav) {
            Modifier.fillMaxSize().padding(7.dp)
        } else {
            Modifier.height(if (window.tablet) 52.dp else 45.dp).background(bg.soft, CircleShape).padding(4.dp)
        }
    Box(
        outer.fillMaxWidth().pointerInput(labels.size, window) {
            fun position(point: Offset): Float {
                val fraction = if (vertical) point.y / size.height else point.x / size.width
                return (fraction * labels.size - .5f).coerceIn(0f, labels.lastIndex.toFloat())
            }
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                if (nav && position(down.position).roundToInt() == active) drag = active.toFloat()
                var moved = false
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val pointer = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (pointer.isConsumed || event.changes.size > 1) break
                    val delta = pointer.position - down.position
                    if (abs(if (vertical) delta.y else delta.x) >= 5.dp.toPx()) moved = true
                    if (moved) {
                        pointer.consume()
                        drag = position(pointer.position)
                    }
                    if (!pointer.pressed) {
                        if (moved) drag?.roundToInt()?.takeIf { it != active }?.let(action)
                        break
                    }
                }
                drag = null
            }
        },
    ) {
        frame // Redraw together so the tint and the moving lens stay in phase.
        val x = segment?.position ?: water.x.toFloat()
        val k = water.deform.toFloat()
        val rise = water.lift.toFloat()
        if (nav) {
            BoxWithConstraints(Modifier.matchParentSize()) {
                val shift = (dropCenter(x, k, rise) / 400 - .5f)
                val stretch = 1f + (5.5f * abs(k) + 1.45f * rise) / 48
                val squash = 1f + (1.15f * rise - 1.7f * abs(k)) / 28.6f
                val width = maxWidth * if (vertical) .945f else .237f
                val height = maxHeight * if (vertical) .237f else .945f
                Backdrop(
                    Modifier
                        .align(Alignment.Center)
                        .offset(x = if (vertical) 0.dp else maxWidth * shift, y = if (vertical) maxHeight * shift else 0.dp)
                        .size(width, height)
                        .graphicsLayer {
                            scaleX = if (vertical) squash else stretch
                            scaleY = if (vertical) stretch else squash
                        }.dropShadow(CircleShape, SurfaceShadow(2.dp, Color(0x38091e41), offset = DpOffset(0.dp, 2.dp)))
                        .clip(CircleShape),
                    radius = 100.dp,
                    fog = .72f,
                    bead = true,
                )
            }
            Canvas(Modifier.matchParentSize()) {
                if (vertical) {
                    withTransform({
                        translate(size.width, 0f)
                        rotate(90f, Offset.Zero)
                    }) { drop(x, k, rise, true) }
                } else {
                    drop(x, k, rise)
                }
            }
        } else {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val cell = maxWidth / labels.size
                Box(
                    Modifier
                        .offset(x = cell * x)
                        .width(cell)
                        .fillMaxHeight()
                        .graphicsLayer {
                            scaleX = segment?.sx ?: 1f
                            scaleY = segment?.sy ?: 1f
                        }.shadow(4.dp, CircleShape, false, Color(0x44142c59), Color(0x44142c59))
                        .background(Brush.linearGradient(listOf(Color(0x61ffffff), Color.Transparent, Color(0x30ffffff))), CircleShape)
                        .background(if (bg.dark) Color.Transparent else Color(0x25ffffff), CircleShape)
                        .border(1.dp, bg.edge, CircleShape),
                )
            }
        }

        @Composable fun item(
            i: Int,
            modifier: Modifier,
        ) {
            val title = labels[i]
            val focus = (1 - abs(i - x)).coerceAtLeast(0f)
            val tint = lerp(bg.ink, if (nav && bg.light) Color(0xffacffff) else bg.blue, focus * focus * (3 - 2 * focus))
            val button =
                modifier
                    .semantics {
                        selected = index == i
                        if (vertical && window.tiny) contentDescription = title
                    }.tap { action(i) }

            @Composable fun icon() {
                Mark(
                    listOf(Glyph.Home, Glyph.Nodes, Glyph.Activity, Glyph.Settings)[i],
                    if (window.portrait) 25 else 24,
                    tint,
                    if (i == index) 2.05f else 1.8f,
                )
            }
            if (nav && window.portrait) {
                Row(button, Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                    icon()
                    Label(title, 15, tint)
                }
            } else {
                Column(
                    button,
                    Arrangement.spacedBy(if (vertical) 4.dp else 3.dp, Alignment.CenterVertically),
                    Alignment.CenterHorizontally,
                ) {
                    if (nav) icon()
                    if (!vertical ||
                        !window.tiny
                    ) {
                        Label(
                            title,
                            if (nav) {
                                12
                            } else if (window.tablet) {
                                15
                            } else {
                                14
                            },
                            tint,
                            if (!nav && i == index) 700 else 500,
                        )
                    }
                }
            }
        }
        if (vertical) {
            Column(Modifier.fillMaxSize()) { labels.indices.forEach { item(it, Modifier.weight(1f).fillMaxWidth()) } }
        } else {
            Row(Modifier.fillMaxSize()) { labels.indices.forEach { item(it, Modifier.weight(1f).fillMaxHeight()) } }
        }
    }
}
