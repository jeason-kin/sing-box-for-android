package io.nekohasekai.sfa.compose.glass

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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

@Composable
internal fun Rates(
    data: Model,
    big: Boolean,
) {
    val bg = scene
    Row(Modifier.fillMaxWidth()) {
        listOf(data.dash.downlink, data.dash.uplink).forEachIndexed { i, rate ->
            val number = rate.takeWhile { it.isDigit() || it == '.' || it == ',' }
            if (i == 1 && big) Box(Modifier.width(1.dp).height(59.dp).background(bg.line))
            Column(Modifier.weight(1f).padding(start = if (i == 0) 0.dp else 14.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
                    Mark(if (i == 0) Glyph.Down else Glyph.Up, 17, if (i == 0) bg.blue else bg.cyan, 2.3f)
                    Label(if (i == 0) "下载" else "上传", 13, bg.sub, 400, Modifier.weight(1f))
                    if (i == 1 && !big) Mark(Glyph.Next, 17, bg.sub)
                }
                Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Label(number, if (big) 29 else 28, weight = 400, modifier = Modifier.alignByBaseline(), tracking = -.7f)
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
) {
    val bg = scene
    val samples = data.history
    val peak = (samples.maxOfOrNull { maxOf(it.first, it.second) } ?: 1f).coerceAtLeast(1f)
    Canvas(Modifier.fillMaxWidth().height(height.dp)) {
        if (height > 60) {
            repeat(5) { i ->
                val y = size.height * i / 4
                drawLine(
                    bg.line,
                    Offset(0f, y),
                    Offset(size.width, y),
                    1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)),
                )
            }
        }
        if (samples.size < 2) return@Canvas
        val dx = size.width / (samples.size - 1)
        listOf(bg.blue, bg.cyan).forEachIndexed { i, color ->
            val line = Path()
            var last = 0f
            samples.forEachIndexed { j, pair ->
                val value =
                    if (!data.online) {
                        0f
                    } else if (i == 0) {
                        pair.first
                    } else {
                        pair.second
                    }
                val x = dx * j
                val y = size.height * (1 - .95f * value / peak) - 1.dp.toPx()
                if (j == 0) line.moveTo(0f, y) else line.cubicTo(x - dx / 2, last, x - dx / 2, y, x, y)
                last = y
            }
            drawPath(line, color, style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round))
            line.lineTo(size.width, size.height)
            line.lineTo(0f, size.height)
            line.close()
            drawPath(line, Brush.verticalGradient(listOf(color.copy(.41f), color.copy(.01f))))
        }
    }
}

@Composable
internal fun ActivityPage(
    ui: Controls,
    data: Model,
) {
    if (data.dash.profiles.isEmpty()) return Empty(ui, false)
    val bg = scene
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp).padding(top = 10.dp, bottom = 98.dp)) {
        Selector(listOf("流量", "连接", "日志"), ui.section) { ui.section = it }
        Spacer(Modifier.height(17.dp))
        if (!data.online) {
            Glass(Modifier.fillMaxWidth()) {
                Label("服务未运行，连接后查看网络活动", 14, bg.sub, modifier = Modifier.padding(vertical = 38.dp).align(Alignment.Center))
            }
        } else if (ui.section == 2) {
            Logs(ui.sample)
        } else {
            val apps = if (ui.sample) exampleApps else currentApps()
            LazyColumn(Modifier.fillMaxWidth(), state = key(ui.section) { rememberLazyListState() }) {
                if (ui.section == 0) {
                    item {
                        Glass(Modifier.fillMaxWidth(), finish = Finish.Route) {
                            Column(Modifier.padding(horizontal = 20.dp).padding(top = 19.dp, bottom = 16.dp)) {
                                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                                    Label("实时流量", 18, weight = 600)
                                    Link(ranges[ui.range], Glyph.Chev) { ui.panel = Panel.Range }
                                }
                                Spacer(Modifier.height(16.dp))
                                Rates(data, true)
                                Spacer(Modifier.height(16.dp))
                                Graph(data, 102)
                                Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 13.dp), Arrangement.SpaceBetween) {
                                    Label(listOf("60 秒前", "5 分钟前", "1 小时前")[ui.range], 12, bg.sub)
                                    Label(listOf("30 秒前", "2.5 分钟前", "30 分钟前")[ui.range], 12, bg.sub)
                                    Label("现在", 12, bg.sub)
                                }
                                Rule()
                                Row(Modifier.padding(top = 13.dp)) {
                                    listOf(
                                        "总下载" to data.dash.downlinkTotal,
                                        "总上传" to data.dash.uplinkTotal,
                                        "活动连接" to data.dash.connectionsIn,
                                    ).forEach { (title, value) ->
                                        Column(Modifier.weight(1f)) {
                                            Label(title, 13, bg.sub, 400)
                                            Label(value, 18, modifier = Modifier.padding(top = 5.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 12.dp),
                        Arrangement.SpaceBetween,
                        Alignment.CenterVertically,
                    ) {
                        if (ui.section == 0) {
                            Label("应用流量", 18, weight = 600)
                            Link("查看连接") { ui.section = 1 }
                        } else {
                            Label("活动连接 · 按应用分组", 14)
                        }
                    }
                }
                if (apps.isEmpty()) item { Label("暂无活动连接", 14, bg.sub, modifier = Modifier.padding(16.dp)) }
                items(apps.chunked(10)) { batch ->
                    Glass(Modifier.fillMaxWidth().padding(bottom = 6.dp), finish = Finish.List) {
                        Column(Modifier.padding(horizontal = 18.dp, vertical = 2.dp)) {
                            batch.forEachIndexed { i, app ->
                                if (i > 0) Rule(50)
                                AppRow(app, ui)
                            }
                        }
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
)

@Composable
private fun currentApps(): List<AppFlow> {
    val vm: ConnectionsViewModel = viewModel()
    DisposableEffect(vm) {
        vm.updateServiceStatus(Status.Started)
        vm.setVisible(true)
        onDispose { vm.setVisible(false) }
    }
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
private fun AppRow(
    app: AppFlow,
    ui: Controls,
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
        Modifier.fillMaxWidth().height(58.dp).tap {
            ui.detail =
                listOf(
                    "应用" to (info?.first ?: app.name),
                    "目标地址" to app.host,
                    "传输协议" to app.protocol,
                    "出站" to app.outbound,
                    "累计流量" to app.amount,
                )
            ui.panel = Panel.Connection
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
            Label(info?.first ?: app.name, 16, weight = 600)
            if (ui.section == 1) Label(app.host, 12, scene.sub, 400)
        }
        Label(app.amount)
        Mark(Glyph.Next, 16, scene.sub)
    }
}

@Composable
private fun Logs(sample: Boolean) {
    val rows =
        if (sample) {
            listOf("INFO" to "KinRoute · 示例连接已启动")
        } else {
            val vm: LogViewModel = viewModel()
            DisposableEffect(vm) {
                vm.updateServiceStatus(Status.Started)
                onDispose { vm.updateServiceStatus(Status.Stopped) }
            }
            val state by vm.uiState.collectAsState()
            remember(state.logs) { state.logs.asReversed().map { it.entry.level.label to it.annotatedString.text } }
        }
    Glass(Modifier.fillMaxWidth(), finish = Finish.List) {
        LazyColumn(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            if (rows.isEmpty()) item { Label("暂无日志", 14, scene.sub) }
            itemsIndexed(rows) { i, row ->
                if (i > 0) Rule()
                Label(row.first, 12, scene.cyan, modifier = Modifier.padding(top = 13.dp))
                Label(row.second, 13, weight = 400, modifier = Modifier.padding(bottom = 13.dp), lines = Int.MAX_VALUE)
            }
        }
    }
}
