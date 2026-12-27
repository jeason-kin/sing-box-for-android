package io.nekohasekai.sfa.compose.glass

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.*
import androidx.core.content.FileProvider
import io.nekohasekai.libbox.Libbox
import io.nekohasekai.sfa.compose.model.*
import io.nekohasekai.sfa.compose.screen.log.*
import kotlinx.coroutines.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

@Composable
internal fun Pill(
    text: String,
    action: () -> Unit,
) {
    Box(
        Modifier
            .background(
                scene.milk,
                CircleShape,
            ).border(1.dp, scene.edge, CircleShape)
            .tap(action = action)
            .heightIn(min = 36.dp)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Label(text, 14, scene.blue, 600)
    }
}

@Composable
private fun ControlsBox(
    query: String,
    placeholder: String,
    change: (String) -> Unit,
    buttons: @Composable () -> Unit,
) {
    Glass(Modifier.fillMaxWidth(), 28.dp, Finish.List) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
            TextInput(query, placeholder, Modifier.fillMaxWidth(), change = change)
            Spacer(Modifier.height(6.dp))
            buttons()
        }
    }
    Spacer(Modifier.height(12.dp))
}

private val filters = listOf("全部", "活动中", "已关闭")
private val orders = listOf("日期", "流量", "总流量")

@Composable
internal fun ConnectionList(
    ui: Controls,
    data: Model,
) {
    val vm = data.connections
    val state = vm?.uiState?.collectAsState()?.value
    val query = state?.searchText ?: ui.sampleSearch
    val filter = state?.stateFilter?.ordinal ?: ui.sampleFilter
    val order = state?.sort?.ordinal ?: ui.sampleSort
    Column {
        ControlsBox(query, "搜索应用、域名或端口", { if (vm != null) vm.setSearchText(it) else ui.sampleSearch = it }) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Pill(filters[filter] + " ▾") { ui.show(Panel.Filter) }
                Pill(orders[order] + " ▾") { ui.show(Panel.Sort) }
                Pill("全部关闭") { ui.show(Panel.CloseAll) }
            }
        }
        val rows =
            remember(state?.connections, query, filter, order, ui.sample, ui.closedExamples) {
                if (ui.sample) {
                    val ordered = if (order == 1) exampleApps.takeLast(1) + exampleApps.dropLast(1) else exampleApps
                    ordered
                        .filter { app ->
                            val closed = app.name in ui.closedExamples
                            (filter == 0 || (filter == 2) == closed) && (app.name + " " + app.host).contains(query, true)
                        }.map { it.copy(host = it.host + if (it.name in ui.closedExamples) " · 已关闭" else " · 活动中") }
                } else {
                    state?.connections.orEmpty().map { c ->
                        AppFlow(
                            c.processInfo?.packageNames?.firstOrNull() ?: c.domain.ifEmpty { c.displayDestination },
                            c.displayDestination + if (c.isActive) " · 活动中" else " · 已关闭",
                            c.network,
                            c.outbound,
                            Libbox.formatBytes(c.uploadTotal + c.downloadTotal),
                            c,
                        )
                    }
                }
            }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = layout.foot)) {
            if (rows.isEmpty()) item { Section { Caption("没有匹配的连接") } }
            items(rows.chunked(10)) { batch ->
                Section {
                    batch.forEachIndexed { index, app ->
                        if (index > 0) Rule(50)
                        AppRow(app, ui, if (layout.tablet) 69.dp else 56.dp, true)
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
internal fun ConnectionMenu(
    panel: Panel,
    ui: Controls,
    data: Model,
) {
    val vm = data.connections
    val state = vm?.uiState?.collectAsState()?.value
    when (panel) {
        Panel.Filter -> {
            filters.forEachIndexed { i, label ->
                Choice(label, (state?.stateFilter?.ordinal ?: ui.sampleFilter) == i) {
                    if (vm != null) vm.setStateFilter(ConnectionStateFilter.entries[i]) else ui.sampleFilter = i
                    ui.back()
                }
            }
        }

        Panel.Sort -> {
            orders.forEachIndexed { i, label ->
                Choice(label, (state?.sort?.ordinal ?: ui.sampleSort) == i) {
                    if (vm != null) vm.setSort(ConnectionSort.entries[i]) else ui.sampleSort = i
                    ui.back()
                }
            }
        }

        else -> {
            val all = panel == Panel.CloseAll
            Option("取消", Glyph.Back, tray = true, action = ui::back)
            Option(if (all) "关闭所有连接" else "关闭连接", Glyph.Close, tray = true) {
                val id = ui.connectionToClose
                ui.back()
                when {
                    ui.sample -> ui.closedExamples = if (all) exampleApps.map { it.name }.toSet() else ui.closedExamples + listOfNotNull(id)
                    !data.online -> ui.notice("连接已断开。")
                    all -> vm?.closeAllConnections()
                    id != null -> vm?.closeConnection(id)
                }
            }
        }
    }
}

@Composable
internal fun ConnectionDetails(
    ui: Controls,
    data: Model,
) {
    val state =
        data.connections
            ?.uiState
            ?.collectAsState()
            ?.value
    val demo = if (ui.sample) remember(ui.connectionId, ui.closedExamples, data.mode, data.group) { exampleConnection(ui, data) } else null
    val live = demo?.record ?: state?.allConnections?.find { it.id == ui.connectionId }
    if (live != null) SideEffect { ui.connectionSnapshot = live }
    val c = live ?: ui.connectionSnapshot
    if (c == null) {
        if (ui.connectionId != null) {
            Caption(if (state?.isLoading == true) "正在读取连接…" else "这条连接已不可用。")
        } else {
            Readout("基本信息", ui.detail)
        }
        return
    }
    val format = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
    val closed = c.closedAt?.takeIf { it > 0 }
    val seconds =
        if (demo !=
            null
        ) {
            if (closed == null) 81L else 66L
        } else {
            ((closed ?: System.currentTimeMillis()) - c.createdAt).coerceAtLeast(0) / 1000
        }
    val duration = if (seconds < 60) "$seconds 秒" else "${seconds / 60} 分 ${(seconds % 60).toString().padStart(2, '0')} 秒"
    Summary(
        Glyph.Activity,
        demo?.record?.id ?: c.processInfo?.packageNames?.firstOrNull() ?: c.displayDestination,
        if (!c.isActive) {
            "已关闭"
        } else {
            c.network.uppercase() + " · " + c.domain.ifBlank { c.displayDestination }
        },
    )
    SelectionContainer {
        Column {
            Readout(
                "基本信息",
                listOf(
                    "状态" to
                        when {
                            live == null -> "最后记录"
                            c.isActive -> "活动中"
                            else -> "已关闭"
                        },
                    "创建时间" to format.format(Date(c.createdAt)),
                    "关闭时间" to (closed?.let { format.format(Date(it)) } ?: "—"),
                    "时长" to duration,
                    "上行" to (demo?.sent ?: Libbox.formatBytes(c.uploadTotal)),
                    "下行" to (demo?.received ?: Libbox.formatBytes(c.downloadTotal)),
                    "总流量" to (demo?.total ?: Libbox.formatBytes(c.uploadTotal + c.downloadTotal)),
                ),
            )
            Readout(
                "元数据",
                listOf(
                    "入站" to c.inbound,
                    "入站类型" to c.inboundType,
                    "IP 版本" to "IPv${c.ipVersion}",
                    "网络" to c.network,
                    "来源" to c.source,
                    "目标" to c.destination,
                    "域名" to c.domain,
                    "协议" to c.protocolName,
                    "用户" to c.user,
                    "来自出站" to c.fromOutbound,
                    "匹配规则" to c.rule,
                    "出站" to c.outbound,
                    "出站类型" to c.outboundType,
                    "链" to c.chain.joinToString(" → "),
                ),
            )
            c.processInfo?.let { p ->
                Readout(
                    "进程信息",
                    listOf(
                        "进程 ID" to p.processId.toString(),
                        "用户 ID" to p.userId.toString(),
                        "用户名" to p.userName,
                        "进程路径" to p.processPath,
                        "包名" to p.packageNames.joinToString("\n"),
                    ),
                )
            }
        }
    }
    if (live?.isActive == true && data.online) {
        Spacer(Modifier.height(16.dp))
        Glass(
            Modifier.fillMaxWidth().height(50.dp).tap {
                ui.connectionToClose = c.id
                ui.show(Panel.CloseOne)
            },
            25.dp,
            Finish.Clear,
        ) {
            Label(
                "关闭连接",
                16,
                androidx.compose.ui.graphics
                    .Color(0xffde2626),
                600,
                Modifier.align(androidx.compose.ui.Alignment.Center),
            )
        }
    }
}

@Composable
internal fun Readout(
    title: String,
    rows: List<Pair<String, String>>,
) {
    GroupTitle(title)
    Section {
        rows.forEachIndexed { i, (label, value) ->
            if (i > 0) Rule()
            PairLine(label, value)
        }
    }
}

internal fun selectedText(
    rows: List<ProcessedLogEntry>,
    selection: Set<Long>,
) = rows.filter { selection.isEmpty() || it.id in selection }.joinToString("\n") { it.annotatedString.text }

private fun copyLogs(
    context: Context,
    ui: Controls,
    text: String,
) {
    if (text.isEmpty()) return ui.notice("没有可复制的日志")
    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("KinRoute", text))
    ui.clearSelection()
}

@Composable
private fun displayedLogs(
    ui: Controls,
    data: Model,
): LogUiState {
    val state =
        data.logs
            ?.uiState
            ?.collectAsState()
            ?.value
    if (state != null) return state
    val example = if (ui.sample && !ui.sampleCleared) exampleLogs else emptyList()
    return LogUiState(
        logs =
            example.filter {
                (ui.sampleLevel == LogLevel.Default || it.entry.level == ui.sampleLevel) &&
                    it.entry.message.contains(ui.logSearch, true)
            },
        searchQuery = ui.logSearch,
        isPaused = ui.samplePaused,
        filterLogLevel = ui.sampleLevel,
    )
}

@Composable
internal fun LogList(
    ui: Controls,
    data: Model,
) {
    val state = displayedLogs(ui, data)
    val context = LocalContext.current
    val vm = data.logs
    val rows = state.logs
    val list = rememberLazyListState()
    val time = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
    LaunchedEffect(ui.logJump) {
        if (ui.logJump > 0 && rows.isNotEmpty()) list.scrollToItem(rows.lastIndex / 12 + 1)
        ui.logJump = 0
    }
    LaunchedEffect(rows, ui.selectingLogs) {
        if (ui.selectingLogs && ui.logSelection.isNotEmpty()) {
            ui.logSelection = ui.logSelection.intersect(rows.map { it.id }.toSet())
        }
    }
    Column {
        ControlsBox(state.searchQuery, "搜索日志", { if (vm != null) vm.updateSearchQuery(it) else ui.logSearch = it }) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Pill(if (state.filterLogLevel == LogLevel.Default) "全部" else state.filterLogLevel.label) { ui.show(Panel.Level) }
                if (vm is io.nekohasekai.sfa.compose.screen.log.HookLogViewModel) {
                    Pill("刷新") { vm.loadLogs(context) }
                } else {
                    Pill(if (state.isPaused) "继续" else "暂停") { if (vm != null) vm.togglePause() else ui.samplePaused = !ui.samplePaused }
                }
                Pill("更多") { ui.show(Panel.LogMenu) }
                if (ui.selectingLogs) {
                    Pill("退出选择", ui::clearSelection)
                    Pill("复制选中") {
                        if (ui.logSelection.isEmpty()) ui.notice("请先选择日志") else copyLogs(context, ui, selectedText(rows, ui.logSelection))
                    }
                }
            }
        }
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = layout.foot)) {
            if (rows.isEmpty()) item { Section { Caption(if (ui.sampleCleared) "日志已清空" else "没有匹配的日志") } }
            items(rows.chunked(12)) { batch ->
                Section {
                    Spacer(Modifier.height(if (layout.tablet) 12.dp else 6.dp))
                    batch.forEachIndexed { i, row ->
                        if (i > 0) Rule()
                        val selected = row.id in ui.logSelection

                        fun toggle() {
                            ui.selectingLogs = true
                            ui.logSelection = if (selected) ui.logSelection - row.id else ui.logSelection + row.id
                        }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .tap(
                                    hold = ::toggle,
                                    action = ::toggle,
                                ).padding(vertical = if (layout.portrait) 14.dp else 16.dp),
                            Arrangement.spacedBy(9.dp),
                        ) {
                            val stamp = remember(row.id) { time.format(Date(row.receivedAt)) }
                            Label(
                                (
                                    if (ui.selectingLogs) {
                                        if (selected) {
                                            "✓ "
                                        } else {
                                            "○ "
                                        }
                                    } else {
                                        ""
                                    }
                                ) + stamp,
                                12,
                                scene.sub,
                                400,
                            )
                            BasicText(
                                row.annotatedString.text,
                                Modifier.weight(1f),
                                style =
                                    TextStyle(
                                        color = if (selected) scene.blue else scene.ink,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = if (layout.portrait) 15.sp else 13.sp,
                                        lineHeight = if (layout.portrait) 23.sp else 20.sp,
                                    ),
                            )
                        }
                    }
                    Spacer(Modifier.height(if (layout.tablet) 12.dp else 6.dp))
                }
                Spacer(Modifier.height(8.dp))
            }
            item { Spacer(Modifier.height(1.dp)) }
        }
    }
}

@Composable
internal fun LogMenu(
    panel: Panel,
    ui: Controls,
    data: Model,
) {
    val context = LocalContext.current
    val state = displayedLogs(ui, data)
    val scope = rememberCoroutineScope()
    val vm = data.logs
    val module = vm is io.nekohasekai.sfa.compose.screen.log.HookLogViewModel
    val text =
        remember(state.logs, ui.logSelection, ui.selectingLogs) {
            if (ui.selectingLogs &&
                ui.logSelection.isEmpty()
            ) {
                ""
            } else {
                selectedText(state.logs, ui.logSelection)
            }
        }
    val save =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
            val export = ui.pendingLogExport
            ui.pendingLogExport = null
            if (uri != null && export != null) {
                scope.launch {
                    runCatching {
                        withContext(
                            Dispatchers.IO,
                        ) { requireNotNull(context.contentResolver.openOutputStream(uri)).bufferedWriter().use { it.write(export) } }
                    }.onSuccess {
                        ui.back()
                        ui.notice("日志已保存")
                    }.onFailure { ui.notice("保存失败，请重新选择文件。") }
                }
            }
        }
    when (panel) {
        Panel.Level -> {
            LogLevel.entries.forEach { level ->
                Choice(if (level == LogLevel.Default) "全部" else level.label, state.filterLogLevel == level) {
                    if (vm != null) vm.setLogLevel(level) else ui.sampleLevel = level
                    ui.clearSelection()
                    ui.back()
                }
            }
        }

        Panel.ClearLogs -> {
            if (module) Caption("仅清空本页，刷新后将重新读取模块日志。")
            Option("取消", Glyph.Back, tray = true, action = ui::back)
            Option(if (module) "清空本页" else "清除日志", Glyph.Trash, tray = true) {
                if (ui.sample) ui.sampleCleared = true else vm?.requestClearLogs()
                ui.clearSelection()
                ui.dismissAll()
            }
        }

        else -> {
            Option(if (ui.selectingLogs) "退出选择" else "选择日志", Glyph.Check, tray = true) {
                if (ui.selectingLogs) ui.clearSelection() else ui.selectingLogs = true
                ui.back()
            }
            Option(if (ui.logSelection.isEmpty()) "复制到剪贴板" else "复制选中 · ${ui.logSelection.size}", Glyph.File, tray = true) {
                ui.back()
                copyLogs(context, ui, text)
            }
            Option("保存到文件", Glyph.Down, tray = true) {
                if (text.isEmpty()) {
                    ui.notice("没有可保存的日志")
                } else {
                    ui.pendingLogExport = text
                    runCatching { save.launch("KinRoute-${System.currentTimeMillis()}.txt") }.onFailure {
                        ui.pendingLogExport = null
                        ui.notice("无法打开文件选择器")
                    }
                }
            }
            Option("分享日志", Glyph.Up, tray = true) {
                if (text.isEmpty()) {
                    ui.notice("没有可分享的日志")
                } else {
                    scope.launch {
                        runCatching {
                            val uri =
                                withContext(Dispatchers.IO) {
                                    val file =
                                        File(
                                            File(context.cacheDir, "logs").also { it.mkdirs() },
                                            "KinRoute-${System.currentTimeMillis()}.txt",
                                        )
                                    file.writeText(text)
                                    FileProvider.getUriForFile(context, "${context.packageName}.cache", file)
                                }
                            val send =
                                Intent(
                                    Intent.ACTION_SEND,
                                ).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            context.startActivity(Intent.createChooser(send, "分享日志"))
                            ui.back()
                        }.onFailure { ui.notice("无法分享日志，请重试。") }
                    }
                }
            }
            Option("滚动到底部", Glyph.Down, tray = true) {
                ui.logJump++
                ui.back()
            }
            Option(if (module) "清空本页" else "清除日志", Glyph.Trash, tray = true) { ui.show(Panel.ClearLogs) }
        }
    }
}
