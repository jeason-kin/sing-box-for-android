package io.nekohasekai.sfa.compose.glass

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.nekohasekai.sfa.compose.topbar.*

private val LocalAppearance = staticCompositionLocalOf<() -> Unit> { {} }

@Composable
private fun DestinationPalette(content: @Composable () -> Unit) {
    val bg = scene
    val palette = if (bg.light) darkColorScheme() else lightColorScheme()
    MaterialTheme(
        colorScheme =
            palette.copy(
                primary = bg.blue,
                onSurface = bg.ink,
                onBackground = bg.ink,
                onSurfaceVariant = bg.sub,
                surfaceContainer = bg.milk,
                surfaceVariant = bg.milk,
                outlineVariant = bg.line,
                primaryContainer = bg.milk,
                onPrimaryContainer = bg.ink,
                outline = bg.edge,
            ),
    ) {
        CompositionLocalProvider(LocalContentColor provides bg.ink, content = content)
    }
}

// Each back stack entry owns its header, including during the two overlapping slide animations.
@Composable
internal fun GlassDestination(
    fullWidth: Boolean = false,
    content: @Composable () -> Unit,
) {
    val bars = remember { TopBarController(mutableStateOf(emptyList())) }
    GlassFrame { _, theme, _ ->
        CompositionLocalProvider(
            LocalTopBarController provides bars,
            LocalScaffoldPadding provides PaddingValues(),
            LocalAppearance provides theme,
        ) {
            DestinationPalette {
                Column(Modifier.fillMaxSize().safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().height(layout.header), contentAlignment = Alignment.Center) {
                        bars.current?.invoke()
                    }
                    Box(Modifier.widthIn(max = if (fullWidth) Dp.Infinity else 772.dp).fillMaxSize()) {
                        content()
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DetailHeader(
    title: String,
    back: () -> Unit,
) {
    OverrideTopBar {
        DetailTopBar(title = {
            Label(title, 18, weight = 600)
        }, navigationIcon = { Mark(Glyph.Back, modifier = Modifier.tap("返回", action = back).padding(9.dp)) })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DetailTopBar(
    title: @Composable () -> Unit,
    navigationIcon: @Composable () -> Unit,
    actions: (@Composable RowScope.() -> Unit)? = null,
    @Suppress("UNUSED_PARAMETER") colors: TopAppBarColors? = null,
) {
    val w = layout
    val size = if (w.tablet) 48 else 42
    AdaptiveInk { ink ->
        Row(ink.fillMaxWidth().padding(horizontal = if (w.tablet) w.gutter else 22.dp), verticalAlignment = Alignment.CenterVertically) {
            Glass(Modifier.size(size.dp), 50.dp, Finish.Clear) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { navigationIcon() }
            }
            Box(Modifier.weight(1f).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                ProvideTextStyle(MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold)) { title() }
            }
            if (actions == null) {
                RoundAction(if (scene.dark) Glyph.Sun else Glyph.Moon, "切换外观", action = LocalAppearance.current)
            } else {
                Glass(Modifier.heightIn(min = size.dp), 50.dp, Finish.Clear) {
                    Row(verticalAlignment = Alignment.CenterVertically, content = actions)
                }
            }
        }
    }
}

@Composable
internal fun DetailBody(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = (layout.width * .04f).coerceIn(16.dp, 40.dp))
            .padding(top = 8.dp, bottom = 36.dp),
        content = content,
    )
}

@Composable
internal fun DetailCard(
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") colors: CardColors? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Glass(modifier, 28.dp, Finish.List) {
        DestinationPalette { Column(Modifier.fillMaxWidth().padding(vertical = 3.dp), content = content) }
    }
}

@Composable
internal fun DetailItem(
    headlineContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    supportingContent: (@Composable () -> Unit)? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    @Suppress("UNUSED_PARAMETER") colors: ListItemColors? = null,
) {
    val bg = scene
    Row(
        modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        if (leadingContent != null) {
            Box(
                Modifier
                    .size(
                        35.dp,
                    ).background(Brush.linearGradient(listOf(Color(0xff418bff), Color(0xff0061e8))), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                MaterialTheme(colorScheme = MaterialTheme.colorScheme.copy(primary = Color.White, onSurfaceVariant = Color.White)) {
                    CompositionLocalProvider(LocalContentColor provides Color.White) { Box(Modifier.size(21.dp)) { leadingContent() } }
                }
            }
        }
        Column(Modifier.weight(1f)) {
            ProvideTextStyle(MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)) { headlineContent() }
            if (supportingContent != null) {
                CompositionLocalProvider(LocalContentColor provides bg.sub) {
                    ProvideTextStyle(MaterialTheme.typography.bodySmall) { supportingContent() }
                }
            }
        }
        trailingContent?.invoke()
    }
}

@Composable
internal fun DetailSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    enabled: Boolean = true,
) {
    Box(
        Modifier.alpha(if (enabled) 1f else .45f).then(
            if (enabled && onCheckedChange != null) Modifier.tap { onCheckedChange(!checked) } else Modifier,
        ),
    ) { Toggle(checked) }
}

@Composable
internal fun DetailButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val fill = colors?.containerColor ?: Color(0xff106feb)
    Row(
        modifier
            .heightIn(min = 50.dp)
            .alpha(if (enabled) 1f else .45f)
            .background(Brush.verticalGradient(listOf(lerp(fill, Color.White, .19f), fill)), CircleShape)
            .border(1.dp, scene.edge, CircleShape)
            .then(if (enabled) Modifier.tap(action = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        Arrangement.Center,
        Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalContentColor provides Color.White) { content() }
    }
}

@Composable
internal fun DetailDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(Modifier.fillMaxSize().safeDrawingPadding().padding(18.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.matchParentSize().tap(action = onDismissRequest))
            Glass(Modifier.widthIn(max = 460.dp).fillMaxWidth(), 32.dp, Finish.Tray) {
                DestinationPalette {
                    Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        if (title != null) ProvideTextStyle(MaterialTheme.typography.titleMedium) { title() }
                        if (text != null) Box(Modifier.weight(1f, fill = false)) { text() }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            dismissButton?.invoke()
                            confirmButton()
                        }
                    }
                }
            }
        }
    }
}
