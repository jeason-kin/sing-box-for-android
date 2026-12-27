package io.nekohasekai.sfa.compose.glass

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.viewmodel.compose.viewModel
import io.nekohasekai.libbox.Libbox
import io.nekohasekai.sfa.compose.screen.connections.ConnectionsViewModel
import io.nekohasekai.sfa.compose.screen.log.LogViewModel
import io.nekohasekai.sfa.constant.Status
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
internal fun Rates(
    data: Model,
    big: Boolean,
) {
    val bg = scene
    val w = layout
    val font =
        when {
            w.portrait && big -> 35
            w.portrait -> (w.width.value * .04f).coerceIn(28f, 36f).roundToInt()
            w.split && big -> (w.width.value * .025f).coerceIn(25f, 34f).roundToInt()
            w.split -> 31
            big -> 29
            else -> 28
        }
    Row(Modifier.fillMaxWidth()) {
        listOf(data.dash.downlink, data.dash.uplink).forEachIndexed { i, rate ->
            val number = rate.takeWhile { it.isDigit() || it == '.' || it == ',' }
            if (i == 1 && (big || w.portrait)) Box(Modifier.width(1.dp).height(59.dp).background(bg.line))
            Column(
                Modifier.weight(1f).padding(
                    start =
                        if (i == 0) {
                            0.dp
                        } else if (w.portrait) {
                            20.dp
                        } else {
                            14.dp
                        },
                ),
            ) {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
                    Mark(if (i == 0) Glyph.Down else Glyph.Up, 17, if (i == 0) bg.blue else bg.cyan, 2.3f)
                    Label(if (i == 0) "下载" else "上传", if (w.tablet && !big) 15 else 13, bg.sub, 400, Modifier.weight(1f))
                    if (i == 1 && !big) Mark(Glyph.Next, 17, bg.sub)
                }
                Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Label(number, font, weight = 400, modifier = Modifier.alignByBaseline(), tracking = -.7f)
                    Label(rate.removePrefix(number).trim(), 13, bg.sub, 400, Modifier.alignByBaseline())
                }
            }
        }
    }
}

@Composable
internal fun Graph(
    data: Model,
    height: Int,
    range: Int? = null,
) {
    val bg = scene
    val samples = data.history
    val peak = (samples.maxOfOrNull { maxOf(it.first, it.second) } ?: 1f).coerceAtLeast(1f)
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(data.online, range) {
        reveal.snapTo(0f)
        reveal.animateTo(1f, tween(780, 130, CubicBezierEasing(.22f, .72f, .21f, 1f)))
    }
    Canvas(
        Modifier.fillMaxWidth().height(height.dp).drawWithContent {
            clipRect(right = size.width * reveal.value) { this@drawWithContent.drawContent() }
        },
    ) {
        // Match the prototype's non-uniform SVG viewBox, including its strokes
        // and grid dashes. A fixed dp stroke looks too thin on large tablets.
        val width = 320f
        val h = if (range == null) 52f else 102f
        scale(size.width / width, size.height / h, Offset.Zero) {
            if (range != null) {
                val dash = PathEffect.dashPathEffect(floatArrayOf(4f, 4f))
                repeat(5) { i ->
                    val y = h * i / 4
                    drawLine(bg.line, Offset(0f, y), Offset(width, y), 1f, pathEffect = dash)
                }
            }
            if (samples.size < 2) return@scale
            val dx = width / (samples.size - 1)
            val bend = minOf(2f, dx / 2)
            val stroke = Stroke(if (range == null) 1.8f else 2f, cap = StrokeCap.Round)
            listOf(bg.blue, bg.cyan).forEachIndexed { i, color ->
                val line = Path()
                var last = 0f
                var top = h - 1f
                samples.forEachIndexed { j, pair ->
                    val value = if (i == 0) pair.first else pair.second
                    val x = dx * j
                    val y = h - 1f - if (data.online) h * .95f * value / peak else 0f
                    if (j == 0) line.moveTo(0f, y) else line.cubicTo(x - bend, last, x - bend, y, x, y)
                    top = minOf(top, y)
                    last = y
                }
                val fill =
                    Path().apply {
                        addPath(line)
                        lineTo(width, h)
                        lineTo(0f, h)
                        close()
                    }
                drawPath(fill, Brush.verticalGradient(listOf(color.copy(.41f), color.copy(.01f)), top, h))
                drawPath(line, color, style = stroke)
            }
        }
    }
}

@Composable
internal fun ActivityPage(
    ui: Controls,
    data: Model,
) {
    if (data.empty && ui.section != 2) return Empty(ui, false)
    val w = layout
    val bg = scene
    Column(Modifier.fillMaxSize().pageInsets()) {
        val segment =
            when {
                w.split -> (w.width * .38f).coerceIn(350.dp, 490.dp)
                w.portrait -> 450.dp
                else -> Dp.Infinity
            }
        Box(Modifier.widthIn(max = segment).fillMaxWidth().align(if (w.split) Alignment.Start else Alignment.CenterHorizontally)) {
            Selector(listOf("流量", "连接", "日志"), ui.section) { ui.section = it }
        }
        Spacer(Modifier.height(if (w.tablet) 24.dp else 17.dp))
        val apps =
            when {
                !data.online || ui.section != 0 -> emptyList()
                ui.sample -> exampleApps
                else -> currentApps(data.connections)
            }
        val segments =
            androidx.compose.runtime.saveable
                .rememberSaveableStateHolder()
        SlidingPages(ui.section, false, { from, to -> to.compareTo(from) }, { _, _ -> 510 }) { section, old ->
            segments.SaveableStateProvider(section) {
                val prior = remember { mutableStateOf(apps) }
                if (!old && section == ui.section) SideEffect { prior.value = apps }
                val rows = if (old || section != ui.section) prior.value else apps
                if (section == 2) {
                    LogList(ui, data)
                } else if (!data.online) {
                    Glass(Modifier.fillMaxWidth()) {
                        Label("服务未运行，连接后查看网络活动", 14, bg.sub, modifier = Modifier.padding(vertical = 38.dp).align(Alignment.Center))
                    }
                } else if (section == 1) {
                    ConnectionList(ui, data)
                } else {
                    val split = w.split && section == 0
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = w.foot)) {
                        if (split) {
                            item {
                                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(22.dp)) {
                                    Box(Modifier.weight(1.15f)) { TrafficCard(ui, data) }
                                    Column(Modifier.weight(1f)) {
                                        AppHeading(ui, true)
                                        AppList(ui, rows.take(10), true)
                                    }
                                }
                            }
                        } else {
                            if (section == 0) item { TrafficCard(ui, data) }
                            item { AppHeading(ui, section == 0) }
                            if (rows.isEmpty()) item { AppList(ui, emptyList(), false) }
                        }
                        items((if (split) rows.drop(10) else rows).chunked(10)) { batch ->
                            if (split) {
                                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(22.dp)) {
                                    Spacer(Modifier.weight(1.15f))
                                    Box(Modifier.weight(1f)) { AppList(ui, batch, true) }
                                }
                            } else {
                                AppList(ui, batch, false, section == 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppHeading(
    ui: Controls,
    traffic: Boolean,
) {
    val w = layout
    val h =
        when {
            w.split && traffic -> 80.dp
            w.tablet -> 64.dp
            else -> 47.dp
        }
    Row(Modifier.fillMaxWidth().height(h).padding(horizontal = 10.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        if (traffic) {
            Label("应用流量", 18, weight = 600)
            Link("查看连接") { ui.section = 1 }
        } else {
            Label("活动连接 · 按应用分组", 14)
        }
    }
}

@Composable
private fun AppList(
    ui: Controls,
    apps: List<AppFlow>,
    split: Boolean,
    showHost: Boolean = false,
) {
    val w = layout
    val rowHeight =
        when {
            split -> (w.height * .14f).coerceIn(92.dp, 127.dp)
            w.portrait -> w.item
            w.rail -> 74.dp
            else -> 58.dp
        }
    Glass(Modifier.fillMaxWidth().padding(bottom = 6.dp), finish = Finish.List) {
        Column(Modifier.padding(horizontal = if (w.portrait) 24.dp else 18.dp, vertical = 2.dp)) {
            if (apps.isEmpty()) Label("暂无活动连接", 14, scene.sub, modifier = Modifier.padding(16.dp))
            apps.forEachIndexed { i, app ->
                if (i > 0) Rule(50)
                AppRow(app, ui, rowHeight, showHost)
            }
        }
    }
}

@Composable
private fun TrafficCard(
    ui: Controls,
    data: Model,
) {
    val w = layout
    val padding =
        when {
            w.portrait -> 29.dp
            w.split -> 21.dp
            else -> 24.dp
        }
    val chartHeight =
        when {
            w.portrait -> (w.height * .21f).coerceIn(156.dp, 320.dp)
            w.split -> (w.height * .2f).coerceIn(126.dp, 240.dp)
            w.rail -> (w.height * .18f).coerceIn(130.dp, 220.dp)
            else -> 102.dp
        }
    Glass(Modifier.fillMaxWidth(), finish = Finish.List) {
        val bg = scene
        Column(
            Modifier
                .padding(
                    horizontal = if (w.portrait) 29.dp else 20.dp,
                ).padding(top = if (w.tablet) padding else 19.dp, bottom = if (w.tablet) padding else 16.dp),
        ) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Label("实时流量", 18, weight = 600)
                Link(ranges[ui.range], Glyph.Chev) { ui.show(Panel.Range) }
            }
            Spacer(Modifier.height(if (w.tablet) 21.dp else 16.dp))
            Rates(data, true)
            Spacer(Modifier.height(if (w.tablet) 21.dp else 16.dp))
            Graph(data, chartHeight.value.roundToInt(), ui.range)
            Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 13.dp), Arrangement.SpaceBetween) {
                Label(listOf("60 秒前", "5 分钟前", "1 小时前")[ui.range], 12, bg.sub)
                Label(listOf("30 秒前", "2.5 分钟前", "30 分钟前")[ui.range], 12, bg.sub)
                Label("现在", 12, bg.sub)
            }
            Rule()
            Row(Modifier.padding(top = if (w.tablet) 24.dp else 13.dp)) {
                listOf(
                    "总下载" to data.dash.downlinkTotal,
                    "总上传" to data.dash.uplinkTotal,
                    "活动连接" to data.dash.connectionsIn,
                ).forEach { (title, value) ->
                    Column(Modifier.weight(1f)) {
                        Label(title, 13, bg.sub, 400)
                        Label(
                            value,
                            if (w.split) (w.width.value * .02f).coerceIn(18f, 26f).toInt() else 18,
                            modifier = Modifier.padding(top = 5.dp),
                        )
                    }
                }
            }
        }
    }
}

internal data class AppFlow(
    val name: String,
    val host: String,
    val protocol: String,
    val outbound: String,
    val amount: String,
    val connection: io.nekohasekai.sfa.compose.model.Connection? = null,
)

@Composable
private fun currentApps(vm: ConnectionsViewModel?): List<AppFlow> {
    if (vm == null) return emptyList()
    val state by vm.uiState.collectAsState()
    return remember(state.allConnections) {
        state.allConnections
            .filter { it.isActive }
            .groupBy { it.processInfo?.packageNames?.firstOrNull() ?: it.displayDestination }
            .entries
            .sortedByDescending { it.value.sumOf { c -> c.uploadTotal + c.downloadTotal } }
            .map { (name, items) ->
                AppFlow(
                    name,
                    items
                        .map { it.displayDestination }
                        .distinct()
                        .take(6)
                        .joinToString(),
                    items.map { it.network }.distinct().joinToString(),
                    items.map { it.outbound }.distinct().joinToString(),
                    Libbox.formatBytes(items.sumOf { it.uploadTotal + it.downloadTotal }),
                )
            }
    }
}

@Composable
internal fun AppRow(
    app: AppFlow,
    ui: Controls,
    height: Dp,
    showHost: Boolean,
) {
    val pm = LocalContext.current.packageManager
    val info by produceState<Pair<String, ImageBitmap>?>(null, app.name, ui.sample) {
        value = null
        if (ui.sample) return@produceState
        value =
            withContext(Dispatchers.IO) {
                runCatching {
                    val item = pm.getApplicationInfo(app.name, 0)
                    item.loadLabel(pm).toString() to item.loadIcon(pm).toBitmap(96, 96).asImageBitmap()
                }.getOrNull()
            }
    }
    Row(
        Modifier.fillMaxWidth().height(height).tap(
            hold =
                if (ui.sample &&
                    showHost
                ) {
                    (
                        {
                            ui.connectionToClose = app.name
                            ui.show(Panel.CloseOne)
                        }
                    )
                } else {
                    app.connection?.takeIf { it.isActive }?.let { c ->
                        {
                            ui.connectionToClose = c.id
                            ui.show(Panel.CloseOne)
                        }
                    }
                },
        ) {
            if (ui.sample) {
                ui.connection(app.name)
                return@tap
            }
            val connection = app.connection
            if (connection != null) {
                ui.connection(connection.id, connection)
                return@tap
            }
            ui.connectionId = null
            ui.connectionSnapshot = null
            ui.detail =
                listOf(
                    "应用" to (info?.first ?: app.name),
                    "目标地址" to app.host,
                    "传输协议" to app.protocol,
                    "出站" to app.outbound,
                    "累计流量" to app.amount,
                )
            ui.open(Page.Connection)
        },
        Arrangement.spacedBy(13.dp),
        Alignment.CenterVertically,
    ) {
        val shape = if (ui.sample && app.name == "Telegram") CircleShape else RoundedCornerShape(12.dp)
        Box(Modifier.size(36.dp).background(Color.White, shape), contentAlignment = Alignment.Center) {
            if (ui.sample) {
                ExampleIcon(app.name)
            } else {
                info?.second?.let { Image(it, null, Modifier.fillMaxSize()) } ?: Label(app.name.take(1), 18, Color(0xff1477f6), 600)
            }
        }
        Column(Modifier.weight(1f)) {
            Label(info?.first ?: app.name, if (layout.tablet) 17 else 16, weight = 600)
            if (showHost) Label(app.host, 12, scene.sub, 400)
        }
        Label(app.amount)
        Mark(Glyph.Next, 16, scene.sub)
    }
}
