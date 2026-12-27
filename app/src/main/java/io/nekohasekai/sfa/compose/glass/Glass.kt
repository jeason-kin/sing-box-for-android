package io.nekohasekai.sfa.compose.glass

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.core.graphics.PathParser
import kotlin.math.*

internal data class Scene(
    val photo: Bitmap,
    val viewport: IntSize,
    val origin: Offset,
    val paper: Paper,
    val dark: Boolean,
    val subpage: Boolean,
) {
    val ink = if (dark) Color(0xfff6f9ff) else Color(0xff081e38)
    val sub = if (dark) Color(0xffddeaff) else Color(0xff233b59)
    val blue = if (dark) Color(0xff8bd6ff) else Color(0xff004bc8)
    val green = if (dark) Color(0xff96ffe3) else Color(0xff005b42)
    val cyan = if (dark) Color(0xff62f0d1) else Color(0xff006e75)
    val milk = if (dark) Color(0x20d6faff) else Color(0x4affffff)
    val line = if (dark) Color(0x24cceaff) else Color(0x182e5272)
    val soft = if (dark) Color(0x2694b7e3) else Color(0x14122f54)
    val edge = Color.White.copy(alpha = if (dark) .37f else .75f)
    val scale =
        max(viewport.width * 1.04f / photo.width, viewport.height * 1.06f / photo.height) *
            (if (paper.custom) paper.zoom else 1f)
    val start =
        Offset(
            -.02f * viewport.width + (1.04f * viewport.width - photo.width * scale) * (if (paper.custom) paper.x else .5f),
            -.05f * viewport.height + (1.06f * viewport.height - photo.height * scale) * (if (paper.custom) paper.y else .5f),
        )
    val veil =
        when {
            dark -> {
                Brush.verticalGradient(
                    0f to Color(0xc9031535),
                    .31f to Color(0x8a09204f),
                    .5f to Color(0x7d051b45),
                    1f to Color(0xc9020e28),
                )
            }

            subpage -> {
                Brush.verticalGradient(
                    0f to Color(0x26e4f5ff),
                    .3f to Color(0x2eedf6ff),
                    .52f to Color(0x55deefff),
                    1f to Color(0x18e4f4ff),
                )
            }

            paper.id != 0 -> {
                Brush.verticalGradient(
                    0f to Color(0x88effaff),
                    .28f to Color.Transparent,
                    .43f to Color(0x35001e41),
                    .6f to Color(0x17b2ddff),
                    1f to Color(0x55f0f7ff),
                )
            }

            else -> {
                Brush.verticalGradient(
                    0f to Color(0x32f8fbff),
                    .34f to Color.Transparent,
                    .43f to Color(0x2e113f77),
                    .53f to Color.Transparent,
                    .87f to Color(0x27c9eaff),
                    1f to Color.Transparent,
                )
            }
        }
}

internal val LocalScene = staticCompositionLocalOf<Scene> { error("Missing glass backdrop") }
internal val scene: Scene @Composable get() = LocalScene.current
internal val LocalShort = compositionLocalOf { false }

// Work in local device pixels. The wallpaper transform is shared by the screen,
// the glass surfaces and the sphere, including when a card moves during scroll.
@RequiresApi(33)
private fun lensShader(
    bitmap: Bitmap,
    orb: Boolean,
): RuntimeShader {
    val distort =
        if (orb) {
            """
        float2 uv = (p - halfSize) / halfSize.x;
        float f = min(1.0, length(uv));
        float bend = 1.04 + 0.32*f*f - 2.35*pow(f,12.0);
        p = halfSize + halfSize.x * (uv*bend + float2(0.0,0.78*(1.0-pow(f,7.0))));
    """
        } else {
            """
        float2 delta = p - halfSize;
        float2 n = max(abs(delta) - halfSize + radius, float2(0.0));
        float d = length(n);
        float lip = max(0.01,min(10.0*dp, radius*0.41));
        float t = clamp((radius-d)/lip,0.0,1.0);
        p -= sign(delta)*n/max(dp,d)*sin(3.14159265*pow(t,0.57))*(1.0-t)*17.6*dp;
    """
        }
    return RuntimeShader(
        """
        uniform shader photo;
        uniform float2 offset;
        uniform float scale;
        uniform float2 halfSize;
        uniform float radius;
        uniform float dp;
        half4 main(float2 pos) {
            float2 p = pos;
            $distort
            half4 c = photo.eval((p+offset)/scale);
            half gray = dot(c.rgb, half3(0.213,0.715,0.072));
            return half4(mix(half3(gray), c.rgb, 1.15), 1.0);
        }
        """,
    ).apply {
        setInputShader(
            "photo",
            BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setFilterMode(BitmapShader.FILTER_MODE_LINEAR)
            },
        )
    }
}

@Composable
internal fun Backdrop(
    modifier: Modifier,
    radius: Dp = 0.dp,
    fog: Float = 0f,
    orb: Boolean = false,
) {
    val bg = scene
    var position by remember { mutableStateOf(Offset.Zero) }
    val shader =
        remember(bg.photo, orb, radius) {
            if (Build.VERSION.SDK_INT >= 33 && radius > 0.dp) lensShader(bg.photo, orb) else null
        }
    val blur = hypot(fog, bg.paper.blur)
    Canvas(
        modifier
            .onGloballyPositioned { position = it.positionInRoot() }
            .then(if (blur > 0f) Modifier.blur(blur.dp) else Modifier),
    ) {
        val point = position - bg.origin
        val offset = point - bg.start
        if (Build.VERSION.SDK_INT >= 33 && shader != null && drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
            shader.setFloatUniform("halfSize", size.width / 2, size.height / 2)
            shader.setFloatUniform("offset", offset.x, offset.y)
            shader.setFloatUniform("scale", bg.scale)
            if (!orb) {
                shader.setFloatUniform("radius", min(radius.toPx(), size.minDimension / 2))
                shader.setFloatUniform("dp", density)
            }
            drawRect(ShaderBrush(shader))
        } else {
            drawImage(
                bg.photo.asImageBitmap(),
                dstOffset = IntOffset(-offset.x.roundToInt(), -offset.y.roundToInt()),
                dstSize = IntSize((bg.photo.width * bg.scale).roundToInt(), (bg.photo.height * bg.scale).roundToInt()),
                filterQuality = FilterQuality.Low,
            )
        }
        if (!orb) translate(-point.x, -point.y) { drawRect(bg.veil, size = bg.viewport.toSize()) }
    }
}

internal enum class Finish { Form, List, Clear, Route, Nav, Tray, Icon, Paper }

@Composable
internal fun Glass(
    modifier: Modifier = Modifier,
    radius: Dp = 31.dp,
    finish: Finish = Finish.Form,
    content: @Composable BoxScope.() -> Unit,
) {
    val bg = scene
    val dark = bg.dark
    val shape = RoundedCornerShape(radius)
    val tint =
        when (finish) {
            Finish.Clear -> {
                Color(0x09ffffff)
            }

            Finish.Nav -> {
                if (dark) Color(0x3800122f) else Color(0x27ffffff)
            }

            Finish.Tray -> {
                if (dark) Color(0xca0a1c38) else Color(0xd6edf7ff)
            }

            Finish.Paper -> {
                if (dark) Color(0xd911233e) else Color(0xd4ecf5ff)
            }

            Finish.Icon -> {
                Color(0xcf062e37)
            }

            else -> {
                when {
                    bg.paper.custom -> if (dark) Color(0x7700142c) else Color(0x87f4fbff)
                    dark -> Color(0x5504132e)
                    finish == Finish.Route -> Color(0x42e5f6ff)
                    finish == Finish.List -> Color(0x59f6fbff)
                    else -> Color(0x65f3fbff)
                }
            }
        }
    val fog =
        when (finish) {
            Finish.Route -> 1.45f
            Finish.Nav -> 3f
            Finish.Clear -> 1f
            Finish.List -> 3.2f
            Finish.Paper -> 26f
            Finish.Tray, Finish.Icon -> 12f
            else -> 4f
        }
    var shine by remember { mutableStateOf<Offset?>(null) }
    val shadow = if (dark) Color(0xa0020d26) else Color(0x98162e53)
    val rim = if (dark) Color(0x8ee2f5ff) else Color.White
    Box(
        modifier
            .shadow(11.dp, shape, false, shadow, shadow)
            .clip(shape)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        shine = event.changes.firstOrNull { it.pressed }?.position
                    }
                }
            }.border(1.dp, Brush.linearGradient(listOf(rim, bg.edge, Color(0x55ffffff), bg.edge, rim)), shape),
    ) {
        Backdrop(Modifier.matchParentSize(), radius, fog)
        Canvas(Modifier.matchParentSize()) {
            drawRect(tint)
            if (finish == Finish.Icon) {
                drawRect(Brush.radialGradient(listOf(Color(0xaa1269c4), Color.Transparent), Offset(size.width, 0f), size.width))
                drawRect(
                    Brush.radialGradient(
                        listOf(Color(0xb5599d3f), Color.Transparent),
                        Offset.Zero.copy(y = size.height),
                        size.width * .8f,
                    ),
                )
            }
            drawRect(
                Brush.linearGradient(
                    0f to Color.White.copy(if (dark) .09f else .25f),
                    .32f to Color.Transparent,
                    .73f to Color(0x11ffffff),
                    1f to Color.White.copy(if (dark) .04f else .19f),
                ),
            )
            drawRect(
                Brush.radialGradient(
                    listOf(Color(0x23ffffff), Color.Transparent),
                    shine ?: Offset(.21f * size.width, 0f),
                    size.width * .58f,
                ),
            )
            val r = min(radius.toPx(), size.minDimension / 2)
            drawRoundRect(
                Brush.verticalGradient(listOf(Color(0x70ffffff), Color(0x16ffffff), Color(0x55ffffff))),
                cornerRadius =
                    androidx.compose.ui.geometry
                        .CornerRadius(r),
                alpha = if (dark) .65f else 1f,
                style = Stroke(5.dp.toPx()),
            )
        }
        content()
    }
}

@Composable
internal fun Mark(
    glyph: Glyph,
    side: Int = 21,
    color: Color = scene.ink,
    stroke: Float = 1.8f,
    modifier: Modifier = Modifier,
) {
    val path = remember(glyph) { PathParser.createPathFromPathData(glyph.path).asComposePath() }
    Canvas(modifier.size(side.dp)) {
        scale(size.width / 24f, pivot = Offset.Zero) {
            drawPath(path, color, style = Stroke(if (glyph == Glyph.More) 3.5f else stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
internal fun Label(
    text: String,
    size: Int = 15,
    color: Color = scene.ink,
    weight: Int = 500,
    modifier: Modifier = Modifier,
    lines: Int = 1,
    tracking: Float = 0f,
    shadow: Shadow? = null,
) {
    Text(
        text,
        modifier,
        color,
        fontSize = size.sp,
        fontWeight = FontWeight(weight),
        letterSpacing = tracking.sp,
        maxLines = lines,
        overflow = TextOverflow.Ellipsis,
        style = TextStyle(shadow = shadow, lineHeight = (size * 1.35f).sp),
    )
}

internal fun Modifier.tap(
    label: String? = null,
    scale: Float = .955f,
    action: () -> Unit,
): Modifier =
    composed {
        val source = remember { MutableInteractionSource() }
        val pressed by source.collectIsPressedAsState()
        val factor by animateFloatAsState(if (pressed) scale else 1f, spring(.56f, 500f))
        graphicsLayer {
            scaleX = factor
            scaleY = factor
        }.semantics { if (label != null) contentDescription = label }
            .clickable(source, indication = null, role = Role.Button, onClick = action)
    }

@Composable
internal fun RoundAction(
    icon: Glyph,
    label: String,
    size: Int = 42,
    action: () -> Unit,
) {
    Glass(Modifier.size(size.dp).tap(label, action = action), 50.dp, Finish.Clear) {
        Mark(icon, modifier = Modifier.align(Alignment.Center))
    }
}

@Composable
internal fun Primary(
    title: String,
    glyph: Glyph? = null,
    height: Int = 52,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(height.dp)
            .tap(action = onClick)
            .shadow(10.dp, CircleShape, false, Color(0xbb0453cd), Color(0xcc0453cd))
            .background(Brush.linearGradient(listOf(Color(0xee398eff), Color(0xe80064f5), Color(0xe8005de6))), CircleShape)
            .border(1.5.dp, Brush.verticalGradient(listOf(Color(0xb0ffffff), Color(0x33ffffff), Color(0x5effffff))), CircleShape),
        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (glyph == Glyph.Plus) Mark(glyph, 21, Color.White, 2.2f)
        Label(title, 16, Color.White, 600)
        if (glyph == Glyph.External) Mark(glyph, 19, Color.White)
    }
}
