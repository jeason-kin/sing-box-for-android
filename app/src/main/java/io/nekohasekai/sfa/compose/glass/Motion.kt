package io.nekohasekai.sfa.compose.glass

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import kotlin.math.*

@Composable
internal fun Orb(
    welcome: Boolean,
    online: Boolean,
    busy: Boolean,
    diameter: Dp,
    action: () -> Unit,
) {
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
    Box(Modifier.size(diameter).tap(label, .9f) { if (!busy) action() }, contentAlignment = Alignment.Center) {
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
                    alpha = if (off) .82f else 1f
                }.shadow(16.dp, CircleShape, false, Color(0x80123e77), Color(0x80123e77)),
            contentAlignment = Alignment.Center,
        ) {
            Backdrop(
                Modifier.matchParentSize().clip(CircleShape).then(
                    if (off) {
                        Modifier.drawWithContent {
                            val paint =
                                Paint().apply {
                                    colorFilter =
                                        ColorFilter.colorMatrix(
                                            ColorMatrix().apply { setToSaturation(.06f) },
                                        )
                                }
                            drawIntoCanvas { it.saveLayer(Rect(Offset.Zero, size), paint) }
                            drawContent()
                            drawContext.canvas.restore()
                        }
                    } else {
                        Modifier
                    },
                ),
                diameter / 2,
                orb = true,
            )
            Canvas(Modifier.matchParentSize()) {
                val r = size.width / 2
                val w = Color.White
                drawCircle(
                    Brush.verticalGradient(listOf(Color(0x28ffffff), Color(0x37278fee), Color(0x5038e2ff))),
                    alpha = if (off) .22f else 1f,
                )
                drawCircle(
                    Brush.radialGradient(
                        0f to Color.Transparent,
                        .78f to Color.Transparent,
                        .94f to Color(0x5985ebff),
                        1f to Color(0xccffffff),
                    ),
                )

                fun glint(
                    x: Float,
                    y: Float,
                    color: Color,
                ) {
                    val p = Offset(x * r, y * r)
                    scale(1f, .4f, p) { drawCircle(Brush.radialGradient(listOf(color, Color.Transparent), p, .7f * r), .7f * r, p) }
                }
                glint(.66f, .18f, Color(0xcdffffff))
                glint(.88f, 1.86f, Color(0xa6daffff))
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
                val pulse = if (off) 0f else (1 - cos(wave * 2 * PI.toFloat())) / 2
                drawCircle(w.copy(.9f - pulse * .55f), r * (1.075f + pulse * .055f), style = Stroke(.9.dp.toPx()))
                drawCircle(w.copy(.85f), r * .986f, style = Stroke(1.6.dp.toPx()))
                drawCircle(w.copy(.3f), r * .89f, style = Stroke(.9.dp.toPx()))
                drawArc(
                    w,
                    197f,
                    55f,
                    false,
                    Offset(r * .11f, r * .11f),
                    Size(r * 1.78f, r * 1.78f),
                    style = Stroke(2.dp.toPx(), cap = StrokeCap.Round),
                )
                drawArc(
                    w,
                    22f,
                    56f,
                    false,
                    Offset(r * .07f, r * .07f),
                    Size(r * 1.86f, r * 1.86f),
                    style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round),
                )
            }
            val glyph = if (welcome) Glyph.Plus else Glyph.Power
            val side = if (welcome) 66 else 74
            val turn = Modifier.graphicsLayer { rotationZ = spin.value }
            Mark(glyph, side, Color(0xbe1254ab), 2.7f, turn.offset(y = 2.dp).blur(4.dp, BlurredEdgeTreatment.Unbounded))
            Mark(glyph, side, Color.White, if (welcome) 1.85f else 2f, turn)
        }
    }
}

private fun DrawScope.drop(
    x: Float,
    k: Float,
    lift: Float,
    dark: Boolean,
) {
    val w = 48 + 5.5f * abs(k) + 1.45f * lift
    val h = 28.6f - 1.7f * abs(k) + 1.15f * lift
    val left = h - 1.7f * k
    val right = h + 1.7f * k
    val a = -w + left
    val b = w - right
    val cx = (50 + 100 * x - 1.7f * k).coerceIn(w - 1, 401 - w)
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
    val opacity = if (dark) .46f else 1f
    // The SVG gradient vector is expressed in the bounding box of the lens.
    val gradient = Offset(.35f / (2 * w), 1f / (2 * h)) / (1f + .35f * .35f)
    val start = Offset(-w, -h)
    scale(size.width / 400, size.height / 60, Offset.Zero) {
        translate(cx, 30f) {
            drawPath(
                path,
                Brush.linearGradient(
                    0f to Color(0xc7ffffff),
                    .44f to Color(0x75f0fbff),
                    .81f to Color(0x8cecfaff),
                    1f to Color(0xdeffffff),
                    start = start,
                    end = start + gradient / gradient.getDistanceSquared(),
                ),
                opacity,
            )
            drawPath(path, Color.White, .79f * opacity, Stroke(1.15.dp.toPx() / (size.height / 60)))
            val glint =
                Path().apply {
                    moveTo(a - 18 + shine * .35f, -left + 8)
                    quadraticTo(a - 11 + shine, -left + 1, a + 7 + shine, -left + .95f)
                    moveTo(b - 9 + shine, right - .7f)
                    quadraticTo(b + 9, right - .5f, b + 17, right - 7)
                }
            drawPath(glint, Color.White, .9f * opacity, Stroke(1.65f, cap = StrokeCap.Round))
        }
    }
}

@Composable
internal fun Selector(
    labels: List<String>,
    index: Int,
    nav: Boolean = false,
    onSelect: (Int) -> Unit,
) {
    val bg = scene
    val water = remember { Water(index) }
    var drag by remember { mutableStateOf<Float?>(null) }
    val target by rememberUpdatedState(drag ?: index.toFloat())
    val action by rememberUpdatedState(onSelect)
    var frame by remember { mutableIntStateOf(0) }
    LaunchedEffect(index, drag != null) {
        var last = withFrameNanos { it }
        do {
            val now = withFrameNanos { it }
            val moving = water.advance(target.toDouble(), drag != null, (now - last) / 1e9)
            last = now
            frame++
        } while (moving || drag != null)
    }
    val outer =
        if (nav) {
            Modifier.height(74.dp).padding(7.dp)
        } else {
            Modifier.height(45.dp).background(bg.soft, CircleShape).padding(4.dp)
        }
    Box(
        outer.fillMaxWidth().pointerInput(labels.size) {
            fun position(x: Float) = (x / size.width * labels.size - .5f).coerceIn(0f, labels.lastIndex.toFloat())
            detectHorizontalDragGestures(
                onDragStart = { drag = position(it.x) },
                onDragEnd = {
                    drag?.let { action(it.roundToInt()) }
                    drag = null
                },
                onDragCancel = { drag = null },
            ) { change, _ -> drag = position(change.position.x) }
        },
    ) {
        frame // Redraw together so the tint and the moving lens stay in phase.
        val x = water.x.toFloat()
        val k = water.deform.toFloat()
        val rise = water.lift.toFloat()
        if (nav) {
            Canvas(Modifier.matchParentSize()) { drop(x, k, rise, bg.dark) }
        } else {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val cell = maxWidth / labels.size
                Box(
                    Modifier
                        .offset(x = cell * x)
                        .width(cell)
                        .fillMaxHeight()
                        .graphicsLayer {
                            scaleX = 1f + abs(k) * .075f
                            scaleY = 1f - abs(k) * .034f
                        }.shadow(4.dp, CircleShape, false, Color(0x44142c59), Color(0x44142c59))
                        .background(Brush.linearGradient(listOf(Color(0x61ffffff), Color.Transparent, Color(0x30ffffff))), CircleShape)
                        .background(if (bg.dark) Color.Transparent else Color(0x25ffffff), CircleShape)
                        .border(1.dp, bg.edge, CircleShape),
                )
            }
        }
        Row(Modifier.fillMaxSize()) {
            labels.forEachIndexed { i, title ->
                val focus = (1 - abs(i - x)).coerceAtLeast(0f)
                val tint = lerp(bg.ink, bg.blue, focus * focus * (3 - 2 * focus))
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .semantics { selected = index == i }
                        .tap { action(i) },
                    verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (nav) {
                        Mark(
                            listOf(Glyph.Home, Glyph.Nodes, Glyph.Activity, Glyph.Settings)[i],
                            24,
                            tint,
                            if (i ==
                                index
                            ) {
                                2.05f
                            } else {
                                1.8f
                            },
                        )
                    }
                    Label(
                        title,
                        if (nav) 12 else 14,
                        tint,
                        if (nav) {
                            500
                        } else if (index == i) {
                            700
                        } else {
                            500
                        },
                    )
                }
            }
        }
    }
}
