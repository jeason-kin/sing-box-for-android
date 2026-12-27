package io.nekohasekai.sfa.compose.glass

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.*

/** Use the current window, including multi-window changes, rather than device categories. */
@Immutable
internal data class RouteLayout(
    val width: Dp,
    val height: Dp,
) {
    val tablet = width >= 600.dp
    val rail = tablet && width > height
    val portrait = tablet && !rail
    val split = rail && width >= 840.dp
    val inlineForm = portrait || (rail && width >= 740.dp)
    val short = !tablet && height <= 780.dp
    val low = rail && height <= 620.dp
    val tiny = rail && height <= 480.dp
    val compactPortrait = portrait && height <= 875.dp
    val mediumPortrait = portrait && height <= 1024.dp
    val gutter =
        when {
            portrait -> (width * .05f).coerceIn(26.dp, 74.dp)
            rail -> (width * .0325f).coerceIn(20.dp, 60.dp)
            width <= 360.dp -> 12.dp
            else -> 18.dp
        }
    val header =
        when {
            portrait -> (height * .085f).coerceIn(80.dp, 112.dp)
            low -> 70.dp
            split -> (height * .115f).coerceIn(78.dp, 116.dp)
            rail -> 92.dp
            short -> 62.dp
            else -> 72.dp
        }
    val railSpace =
        when {
            split -> (width * .09f).coerceIn(100.dp, 166.dp)
            rail -> 100.dp
            else -> 0.dp
        }
    val navHeight =
        when {
            portrait -> (height * .068f).coerceIn(72.dp, 84.dp)
            tiny -> (height - 78.dp).coerceIn(100.dp, 290.dp)
            low -> (height * .68f).coerceIn(232.dp, 310.dp)
            rail -> (height * .48f).coerceIn(308.dp, 374.dp)
            else -> 74.dp
        }
    val lift = if (portrait) (height * .027f).coerceIn(16.dp, 40.dp) else 13.dp
    val bottom =
        when {
            portrait -> navHeight + lift + 6.dp
            rail -> 0.dp
            else -> 98.dp
        }
    val top =
        when {
            low -> 6.dp
            split -> 24.dp
            portrait -> 12.dp
            rail -> 14.dp
            else -> 10.dp
        }
    val foot =
        when {
            portrait -> (height * .03f).coerceIn(22.dp, 46.dp)
            rail -> 32.dp
            else -> 26.dp
        }
    val item =
        when {
            portrait -> (height * .068f).coerceIn(72.dp, 92.dp)
            split -> 76.dp
            else -> 72.dp
        }
    val reach =
        when {
            portrait -> 754.dp + gutter * 2
            split -> 1300.dp
            rail -> 640.dp + gutter * 2
            else -> 510.dp
        }

    fun contentLimit(dest: Destination): Dp =
        when {
            split && dest.page == Page.Tools -> {
                1120.dp
            }

            split && dest.page == Page.Auth -> {
                932.dp
            }

            dest.page == Page.Add || dest.page == Page.Auth -> {
                if (portrait) {
                    706.dp
                } else if (tablet) {
                    650.dp
                } else {
                    reach
                }
            }

            dest.page != Page.Main -> {
                772.dp
            }

            split && dest.tab == 3 -> {
                1090.dp + gutter * 2
            }

            !split && rail && dest.tab == 0 -> {
                654.dp
            }

            else -> {
                reach
            }
        }

    val navigation: Modifier
        get() {
            if (rail) {
                val start =
                    if (tiny) {
                        14.dp
                    } else if (split) {
                        gutter * .75f
                    } else {
                        18.dp
                    }
                val offset =
                    if (tiny) {
                        27.dp
                    } else if (low) {
                        18.dp
                    } else {
                        0.dp
                    }
                return Modifier.padding(start = start).offset(y = offset).size(78.dp, navHeight)
            }
            val dock = Modifier.padding(bottom = lift)
            if (portrait) {
                val span = if (width <= 690.dp) width * .8f else (width * .71f).coerceAtMost(540.dp)
                return dock.size(span, navHeight)
            }
            val inset = if (width <= 360.dp) 13.dp else 21.dp
            return dock
                .padding(horizontal = inset)
                .widthIn(max = 440.dp)
                .fillMaxWidth()
                .height(navHeight)
        }
}

internal val LocalLayout = staticCompositionLocalOf<RouteLayout> { error("No KinRoute window") }
internal val layout: RouteLayout @Composable get() = LocalLayout.current

@Composable
internal fun Modifier.pageInsets() = padding(horizontal = layout.gutter).padding(top = layout.top)
