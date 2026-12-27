package io.nekohasekai.sfa.compose.glass

import android.graphics.Bitmap
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntSize

internal data class Contrast(
    val light: Boolean,
    val mixed: Boolean = false,
)

/** One small luminance map per photo. Keep it independent of crop, orientation and theme. */
internal class LightMap(
    private val pixels: IntArray,
) {
    companion object {
        const val SIDE = 84

        fun from(bitmap: Bitmap): LightMap {
            val reduced = Bitmap.createScaledBitmap(bitmap, SIDE, SIDE, true)
            val values = IntArray(SIDE * SIDE)
            reduced.getPixels(values, 0, SIDE, 0, 0, SIDE, SIDE)
            if (reduced !== bitmap) reduced.recycle()
            for (i in values.indices) {
                val c = values[i]
                values[i] = (26 * (c shr 16 and 255) + 65 * (c shr 8 and 255) + 9 * (c and 255)) / 100
            }
            return LightMap(values)
        }
    }

    /** Sample 8 × 5 points in normalized wallpaper coordinates, as in alignWater(). */
    fun contrast(
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        dark: Boolean,
        wasLight: Boolean,
    ): Contrast {
        var sum = 0
        var low = 255
        var high = 0
        repeat(5) { j ->
            val row = ((y + h * ((j + .5f) / 5)) * SIDE).toInt().coerceIn(0, SIDE - 1)
            repeat(8) { k ->
                val col = ((x + w * ((k + .5f) / 8)) * SIDE).toInt().coerceIn(0, SIDE - 1)
                val l = pixels[row * SIDE + col]
                low = minOf(l, low)
                high = maxOf(l, high)
                sum += l
            }
        }
        // Separate enter/exit thresholds avoid flashing when a list moves slowly.
        val light = dark || sum < 40 * (if (wasLight) 152 else 133)
        return Contrast(light, if (light) high > 161 else low < 103)
    }
}

internal fun Scene.contrastAt(
    offset: Offset,
    size: IntSize,
    wasLight: Boolean,
): Contrast {
    val point = offset - origin - start
    val w = photo.width * scale
    val h = photo.height * scale
    return lightMap.contrast(point.x / w, point.y / h, size.width / w, size.height / h, dark, wasLight)
}

private class InkProbe {
    private var offset = Offset.Zero
    private var size = IntSize.Zero
    var contrast by mutableStateOf(Contrast(false))
        private set

    fun update(
        base: Scene,
        position: Offset = offset,
        bounds: IntSize = size,
    ) {
        offset = position
        size = bounds
        if (size != IntSize.Zero) contrast = base.contrastAt(offset, size, contrast.light)
    }
}

/** Only recompose the content if its contrast class changes, not on every scroll pixel. */
@Composable
internal fun AdaptiveInk(content: @Composable (Modifier) -> Unit) {
    val base = scene
    val probe = remember { InkProbe() }
    // A crop or theme change may not trigger a new layout.
    LaunchedEffect(base) { probe.update(base) }
    val local = remember(base, probe.contrast) { base.copy(contrast = probe.contrast) }
    CompositionLocalProvider(LocalScene provides local) {
        content(
            Modifier.onGloballyPositioned {
                probe.update(base, it.positionInRoot(), it.size)
            },
        )
    }
}
