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
import androidx.compose.ui.graphics.shadow.Shadow as SurfaceShadow

internal data class Scene(
    val photo: Bitmap,
    val viewport: IntSize,
    val origin: Offset,
    val paper: Paper,
    val dark: Boolean,
    val subpage: Boolean,
    val tablet: Boolean,
    val lightMap: LightMap,
    val contrast: Contrast = Contrast(dark),
) {
    val light = contrast.light
    val ink = if (light) Color(0xfff6fcff) else Color(0xff041b31)
    val sub = if (light) Color(0xffe0f2ff) else Color(0xff042547)
    val blue = if (light) Color(0xffb8edff) else Color(0xff003eab)
    val green = if (light) Color(0xff83ffe3) else Color(0xff005b42)
    val cyan = if (light) Color(0xff91fbff) else Color(0xff006e75)
    val milk = if (dark) Color(0x1fa1d5ff) else Color(0x23f4fbff)
    val line = if (light) Color(0x40ffffff) else Color(0x23123551)
    val soft = if (light) Color(0x2694b7e3) else Color(0x13183568)
    val edge = Color.White.copy(alpha = if (dark) .37f else .62f)
    val dim =
        when {
            dark -> .59f
            !light -> 1f
            contrast.mixed -> .67f
            else -> .82f
        }
    private val sx = if (tablet) 1.08f else 1.04f
    private val sy = if (tablet) 1.08f else 1.06f
    val scale =
        max(viewport.width * sx / photo.width, viewport.height * sy / photo.height) *
            (if (paper.custom) paper.zoom else 1f)
    private val anchorY =
        when {
            paper.custom -> paper.y
            paper.id == 0 -> max(.33f, .5f - .21f * (sx * viewport.width / (sy * viewport.height) - .46f))
            else -> .5f
        }
    val start =
        Offset(
            (if (tablet) -.04f else -.02f) * viewport.width +
                (sx * viewport.width - photo.width * scale) * (if (paper.custom) paper.x else .5f),
            (if (tablet) -.04f else -.05f) * viewport.height + (sy * viewport.height - photo.height * scale) * anchorY,
        )
    val veil =
        when {
            dark -> {
                Brush.verticalGradient(0f to Color(0xa600152c), .45f to Color(0x7000152e), 1f to Color(0x99001534))
            }

            subpage -> {
                Brush.verticalGradient(0f to Color(0x18e0f7ff), .55f to Color.Transparent, 1f to Color(0x0ee0faff))
            }

            else -> {
                Brush.verticalGradient(
                    0f to Color(0x12dcf8ff),
                    .25f to Color.Transparent,
                    .43f to Color(0x18012945),
                    .62f to Color.Transparent,
                )
            }
        }
}

internal val LocalScene = compositionLocalOf<Scene> { error("Missing glass backdrop") }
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
        float bend = 0.84 - 0.10*f*f - 1.28*pow(f,14.0);
        p = halfSize + halfSize.x * (uv*bend + float2(0.0,0.38*(1.0-pow(f,5.0))));
    """
        } else {
            """
        float2 delta = p - halfSize;
        float2 n = max(abs(delta) - halfSize + radius, float2(0.0));
        float d = length(n);
        float lip = max(0.01,min(21.0*dp, min(radius*0.72, min(halfSize.x,halfSize.y)*0.44)));
        float t = clamp(1.0 - (radius-d)/lip,0.0,1.0);
        float gain = lip * mix(1.35, 1.05, bead);
        float zoom = mix(min(0.099,11.0*dp/max(halfSize.x,halfSize.y)),0.16,bead);
        p -= zoom*delta + sign(delta)*n*(gain*t*t*t/max(0.001,d));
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
        uniform float bead;
        uniform float dim;
        half4 main(float2 pos) {
            float2 p = pos;
            $distort
            half4 c = photo.eval((p+offset)/scale);
            half gray = dot(c.rgb, half3(0.213,0.715,0.072));
            return half4(mix(half3(gray), c.rgb, ${if (orb) "1.09" else "1.10+0.15*bead"}) * dim, 1.0);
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
    bead: Boolean = false,
    clear: Boolean = false,
    underlay: Boolean = false,
) {
    val bg = scene
    var position by remember { mutableStateOf(Offset.Zero) }
    val shader =
        remember(bg.photo, orb, radius) {
            if (Build.VERSION.SDK_INT >= 33 && radius > 0.dp) lensShader(bg.photo, orb) else null
        }
    val brush = remember(shader) { shader?.let { ShaderBrush(it) } }
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    // CSS uses a Gaussian sigma. Android RenderEffect takes a radius in pixels.
    val sigma = (fog + bg.paper.blur) * density
    val blur = if (sigma < .8f) 0f else (sigma - .5f) / (.57735f * density)
    Canvas(
        modifier
            .onGloballyPositioned { position = it.positionInRoot() }
            .then(if (blur > 0f) Modifier.blur(blur.dp) else Modifier),
    ) {
        val point = position - bg.origin
        val offset = point - bg.start
        if (Build.VERSION.SDK_INT >= 33 && shader != null && brush != null && drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
            shader.setFloatUniform("halfSize", size.width / 2, size.height / 2)
            shader.setFloatUniform("offset", offset.x, offset.y)
            shader.setFloatUniform("scale", bg.scale)
            shader.setFloatUniform("dim", if (orb || clear) 1f else bg.dim)
            if (!orb) {
                shader.setFloatUniform("bead", if (bead) 1f else 0f)
                shader.setFloatUniform("radius", min(radius.toPx(), size.minDimension / 2))
                shader.setFloatUniform("dp", density)
            }
            drawRect(brush)
        } else {
            drawImage(
                bg.photo.asImageBitmap(),
                dstOffset = IntOffset(-offset.x.roundToInt(), -offset.y.roundToInt()),
                dstSize = IntSize((bg.photo.width * bg.scale).roundToInt(), (bg.photo.height * bg.scale).roundToInt()),
                filterQuality = FilterQuality.Medium,
            )
            if (radius > 0.dp && !orb && !clear) drawRect(Color.Black.copy(1f - bg.dim))
        }
        if (!underlay && (radius == 0.dp || clear)) translate(-point.x, -point.y) { drawRect(bg.veil, size = bg.viewport.toSize()) }
    }
}

internal enum class Finish(
    val soften: Float,
) {
    Start(.78f),
    Blank(.98f),
    Form(2.45f),
    Inline(2.45f),
    List(2.45f),
    Clear(.6f),
    Route(1.6f),
    Nav(.85f),
    Tray(16f),
    Icon(12f),
    Paper(14f),
}

@Composable
internal fun Glass(
    modifier: Modifier = Modifier,
    radius: Dp = 31.dp,
    finish: Finish = Finish.Form,
    content: @Composable BoxScope.() -> Unit,
) {
    when (finish) {
        Finish.Clear, Finish.Tray, Finish.Icon, Finish.Paper -> GlassSurface(modifier, radius, finish, content)
        else -> AdaptiveInk { probe -> GlassSurface(modifier.then(probe), radius, finish, content) }
    }
}

@Composable
private fun GlassSurface(
    modifier: Modifier,
    radius: Dp,
    finish: Finish,
    content: @Composable BoxScope.() -> Unit,
) {
    val bg = scene
    val shape = RoundedCornerShape(radius)
    val polished = finish == Finish.Start || finish == Finish.Nav || finish == Finish.Inline || finish == Finish.Route
    val tint =
        when {
            finish == Finish.Icon -> Color(0xcf062e37)
            finish == Finish.Paper -> if (bg.dark) Color(0x9e001738) else Color(0x70c5dfed)
            finish == Finish.Tray -> if (bg.dark) Color(0x9c04213f) else Color(0x8fc9e3f4)
            finish == Finish.Clear -> Color(0x10deffff)
            polished -> Color.Transparent
            bg.light -> Color(0x12062634)
            bg.contrast.mixed -> Color(0x12d2eeff)
            else -> Color(0x04ecffff)
        }
    val shadow =
        when {
            finish == Finish.Clear -> SurfaceShadow(4.dp, Color(0x2e123047), offset = DpOffset(0.dp, 2.dp))
            polished -> SurfaceShadow(16.dp, Color(0x66031f3f), (-9).dp, DpOffset(0.dp, 10.dp))
            else -> SurfaceShadow(11.dp, if (bg.dark) Color(0x5c000917) else Color(0x3e0b2b49), (-5).dp, DpOffset(0.dp, 6.dp))
        }
    val reduced = LocalReducedMotion.current
    var shine by remember(reduced) { mutableStateOf<Offset?>(null) }
    Box(
        modifier
            .dropShadow(shape, shadow)
            .dropShadow(shape, SurfaceShadow(3.dp, Color(0x44031f3f), (-1).dp, DpOffset(0.dp, 2.dp)))
            .clip(shape)
            .pointerInput(reduced) {
                if (reduced) return@pointerInput
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        shine = event.changes.firstOrNull { it.pressed }?.position
                    }
                }
            },
    ) {
        Backdrop(Modifier.matchParentSize(), radius, finish.soften, clear = finish == Finish.Clear)
        Canvas(Modifier.matchParentSize()) {
            if (tint != Color.Transparent) drawRect(tint)
            if (finish == Finish.Icon) {
                drawRect(Brush.radialGradient(listOf(Color(0xaa1269c4), Color.Transparent), Offset(size.width, 0f), size.width))
                drawRect(Brush.radialGradient(listOf(Color(0xb5599d3f), Color.Transparent), Offset(0f, size.height), size.width * .8f))
            }
        }
        content()
        // Reflection stays sharp above the moving water, outside the photo blur.
        Canvas(Modifier.matchParentSize()) {
            reflection(min(radius.toPx(), size.minDimension / 2), finish == Finish.Clear, polished, shine)
        }
    }
}

internal fun DrawScope.highlight(
    center: Offset,
    rx: Float,
    ry: Float,
    color: Color,
    stop: Float? = null,
    middle: Color = Color.Transparent,
) {
    if (rx <= 0 || ry <= 0) return
    scale(1f, ry / rx, center) {
        val end = color.copy(alpha = 0f)
        val brush =
            if (stop == null) {
                Brush.radialGradient(listOf(color, end), center, rx)
            } else {
                Brush.radialGradient(0f to color, stop to middle, 1f to end, center = center, radius = rx)
            }
        drawCircle(brush, rx, center)
    }
}

private fun DrawScope.reflection(
    radius: Float,
    circle: Boolean,
    polished: Boolean,
    shine: Offset?,
) {
    val w = size.width
    val h = size.height
    val corner =
        androidx.compose.ui.geometry
            .CornerRadius(radius)

    // Only the inner half of each stroke is visible through the rounded clip.
    fun rim(
        width: Float,
        top: Color,
        side: Color,
        bottom: Color,
    ) {
        drawRoundRect(
            Brush.verticalGradient(0f to top, .23f to side, .79f to side, 1f to bottom),
            cornerRadius = corner,
            style = Stroke(width * 2 * density),
        )
    }
    if (circle) {
        drawRect(Brush.linearGradient(0f to Color(0xefffffff), .36f to Color.Transparent, .7f to Color(0x23e4fdff), 1f to Color.White))
        rim(1.25f, Color(0xcaffffff), Color(0x51eeffff), Color(0xbbdbffff))
        return
    }
    rim(7f, Color(0x0f012641), Color(0x07002e4b), Color(0x12cdecff))
    rim(4f, Color(0x1a012641), Color(0x11002e4b), Color(0x20cdecff))
    rim(2.4f, Color(0x40faffff), Color(0x18f9ffff), Color(0x3cd9ffff))
    rim(1.55f, Color(0xbefaffff), Color(0x65f9ffff), Color(0xadd9ffff))
    if (polished) {
        highlight(Offset(.12f * w, 2 * density), 28 * density, 2 * density, Color(0xefffffff))
        highlight(Offset(.86f * w, h - 2 * density), 32 * density, 2 * density, Color(0xddffffff))
        // Preserve both stops in the narrow upper and lower caustics.
        highlight(Offset(.16f * w, 0f), .357f * w, 6.8f * density, Color(0xc1ffffff), .4f, Color(0x38ffffff))
        highlight(Offset(.81f * w, h), .348f * w, 8.7f * density, Color(0xc7f0ffff), .402f, Color(0x47ecffff))
    } else {
        highlight(Offset(.2f * w, 0f), .374f * w, 5.22f * density, Color(0xe6ffffff))
        highlight(Offset(.77f * w, h), .374f * w, 7.65f * density, Color(0xbce5ffff))
    }
    highlight(Offset(0f, .27f * h), 7 * density, .37f * h, Color(0x77ffffff))
    highlight(Offset(w, .75f * h), 6 * density, .29f * h, Color(0x77fbffff))
    highlight(shine ?: Offset(.21f * w, 0f), .37f * w, .21f * h, Color(0x21ffffff))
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
            drawPath(
                path,
                color,
                style =
                    Stroke(
                        when (glyph) {
                            Glyph.More -> 3.5f
                            Glyph.Tailscale -> 5.5f
                            else -> stroke
                        },
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
            )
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
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    val bg = scene
    val lift =
        when {
            color == Color.White -> Shadow(Color(0xa3073882), Offset(0f, density), 3 * density)
            bg.light -> Shadow(Color(0xde00142d), Offset(0f, density), 2.5f * density)
            bg.contrast.mixed -> Shadow(Color(0xcdffffff), Offset.Zero, 2 * density)
            else -> Shadow(Color(0x85ffffff), Offset(0f, .5f * density), density)
        }
    Text(
        text,
        modifier,
        color,
        fontSize = size.sp,
        fontWeight = FontWeight(weight),
        letterSpacing = tracking.sp,
        maxLines = lines,
        overflow = TextOverflow.Ellipsis,
        style = TextStyle(shadow = shadow ?: lift, lineHeight = (size * 1.35f).sp),
    )
}

internal fun Modifier.tap(
    label: String? = null,
    scale: Float = .955f,
    hold: (() -> Unit)? = null,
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
            .combinedClickable(source, indication = null, role = Role.Button, onLongClick = hold, onClick = action)
    }

@Composable
internal fun RoundAction(
    icon: Glyph,
    label: String,
    size: Int = if (layout.tablet) 48 else 42,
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
            .dropShadow(CircleShape, SurfaceShadow(10.dp, Color(0x8000388d), (-5).dp, DpOffset(0.dp, 5.dp)))
            .clip(CircleShape)
            .drawBehind {
                val rise = size.height + size.width * .325f
                val axis = Offset(.325f, 1f) * (rise / (1f + .325f * .325f))
                drawRect(
                    Brush.linearGradient(
                        0f to Color(0xeb3290fd),
                        .46f to Color(0xdd0667f2),
                        .84f to Color(0xde0054e2),
                        1f to Color(0xda1085fe),
                        end = axis,
                    ),
                )
                drawRoundRect(
                    Brush.verticalGradient(
                        0f to Color(0x43ddfaff),
                        .35f to Color.Transparent,
                        .76f to Color.Transparent,
                        1f to Color(0x4469bdff),
                    ),
                    cornerRadius =
                        androidx.compose.ui.geometry
                            .CornerRadius(size.height / 2),
                    style = Stroke(6.dp.toPx()),
                )
                drawRect(
                    Brush.verticalGradient(
                        0f to Color(0x8addfaff),
                        .08f to Color.Transparent,
                        .84f to Color.Transparent,
                        1f to Color(0x8269bdff),
                    ),
                )
            }.border(1.5.dp, Brush.verticalGradient(listOf(Color(0xb0ffffff), Color(0x33ffffff), Color(0x5effffff))), CircleShape),
        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (glyph == Glyph.Plus) Mark(glyph, 21, Color.White, 2.2f)
        Label(title, 16, Color.White, 600)
        if (glyph == Glyph.External) Mark(glyph, 19, Color.White)
    }
}
