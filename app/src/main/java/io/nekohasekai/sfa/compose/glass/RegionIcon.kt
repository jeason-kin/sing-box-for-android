package io.nekohasekai.sfa.compose.glass

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.core.graphics.PathParser

// Original 40 × 40 paths from the design. Render inside the node's circular clip.
internal val prototypeFlags = setOf("🇭🇰", "🇯🇵", "🇸🇬", "🇺🇸", "🇬🇧")
private val petal = PathParser.createPathFromPathData("M20 20C13 17 15 7 24 7c-6 4 3 7-4 13Z").asComposePath()
private val crescent =
    PathParser
        .createPathFromPathData(
            "M16 5a7 7 0 1 0 0 13 7.4 7.4 0 0 1 0-13M18 7h2v2h-2zm-3 3h2v2h-2zm6 0h2v2h-2zm-5 4h2v2h-2zm4 0h2v2h-2z",
        ).asComposePath()

@Composable
internal fun RegionIcon(region: String) {
    Canvas(Modifier.fillMaxSize()) {
        val white = Color.White
        val pivot = Offset(20f, 20f)
        drawRect(white)
        scale(size.width / 40f, pivot = Offset.Zero) {
            when (region) {
                "🇭🇰" -> {
                    drawRect(Color(0xffef2739), size = Size(40f, 40f))
                    repeat(5) { rotate(it * 72f, pivot) { drawPath(petal, white) } }
                }

                "🇯🇵" -> {
                    drawCircle(Color(0xffe6364c), 9.5f, pivot)
                }

                "🇸🇬" -> {
                    drawRect(Color(0xfff63343), size = Size(40f, 20f))
                    drawPath(crescent, white)
                }

                "🇺🇸" -> {
                    repeat(7) {
                        val y = 2f + it * 6f
                        drawLine(Color(0xffec4452), Offset(0f, y), Offset(40f, y), 3f)
                    }
                    drawRect(Color(0xff284998), size = Size(21f, 21f))
                    repeat(16) { drawCircle(white, 1f, Offset(3f + it % 4 * 5, 3f + it / 4 * 5)) }
                }

                "🇬🇧" -> {
                    val red = Color(0xffee3045)
                    drawRect(Color(0xff214495), size = Size(40f, 40f))

                    fun cross(
                        color: Color,
                        stroke: Float,
                        angle: Float,
                    ) {
                        repeat(2) {
                            rotate(angle + it * 90f, pivot) {
                                drawLine(color, Offset(-10f, 20f), Offset(50f, 20f), stroke)
                            }
                        }
                    }
                    cross(white, 7f, 45f)
                    cross(red, 3f, 45f)
                    cross(white, 12f, 0f)
                    cross(red, 7f, 0f)
                }
            }
        }
    }
}
