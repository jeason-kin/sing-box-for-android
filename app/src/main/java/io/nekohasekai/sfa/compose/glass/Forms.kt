package io.nekohasekai.sfa.compose.glass

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import io.nekohasekai.sfa.compose.navigation.NewProfileArgs
import io.nekohasekai.sfa.compose.screen.configuration.ProfileImportHandler
import kotlinx.coroutines.launch

internal data class SubscriptionOptions(
    val ordinary: Boolean = true,
    val agent: String = "",
    val minutes: String = "1440",
) {
    val error get() =
        when {
            minutes.any { it !in '0'..'9' } || minutes.toIntOrNull()?.let { it >= 15 } != true -> "更新间隔至少为 15 分钟"
            agent.length > 256 || agent.any { it == '\r' || it == '\n' } -> "User-Agent 不能换行或超过 256 个字符"
            else -> null
        }
    val intervalLabel get() = minutes.toIntOrNull()?.let { if (it % 60 == 0) "每 ${it / 60} 小时" else "每 $it 分钟" }.orEmpty()
}

@Composable
internal fun TextInput(
    value: String,
    hint: String,
    modifier: Modifier,
    end: Boolean = false,
    keyboard: KeyboardType = KeyboardType.Text,
    change: (String) -> Unit,
) {
    val bg = scene
    BasicTextField(
        value,
        change,
        modifier,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, autoCorrectEnabled = false),
        cursorBrush = SolidColor(bg.blue),
        textStyle = TextStyle(color = bg.ink, fontSize = 15.sp, textAlign = if (end) TextAlign.End else TextAlign.Start),
    ) { input ->
        Box(Modifier.fillMaxWidth().heightIn(min = 44.dp), contentAlignment = if (end) Alignment.CenterEnd else Alignment.CenterStart) {
            if (value.isEmpty()) Label(hint, 15, bg.sub.copy(.8f), 400)
            input()
        }
    }
}

@Composable
internal fun FormLine(
    title: String,
    value: String,
    hint: String = "",
    keyboard: KeyboardType = KeyboardType.Text,
    change: (String) -> Unit,
) {
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Label(title, 15)
        TextInput(value, hint, Modifier.weight(1f), true, keyboard, change)
    }
}

@Composable
internal fun PairLine(
    title: String,
    value: String,
    action: (() -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = if (action == null) 52.dp else 64.dp)
            .then(if (action != null) Modifier.tap(action = action) else Modifier)
            .padding(vertical = 9.dp),
        Arrangement.spacedBy(10.dp),
        Alignment.CenterVertically,
    ) {
        Label(title, 15, scene.sub)
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            Label(value.ifBlank { "—" }, 15, lines = if (action == null) Int.MAX_VALUE else 2)
        }
        if (action != null) Mark(Glyph.Chev, 15)
    }
}

@Composable
internal fun Caption(text: String) {
    if (text.isNotBlank()) {
        AdaptiveInk { ink ->
            Label(text, 13, scene.sub, 400, ink.fillMaxWidth().padding(horizontal = 10.dp, vertical = 15.dp), lines = Int.MAX_VALUE)
        }
    }
}

@Composable
internal fun SubscriptionForm(ui: Controls) {
    val options = ui.optionDraft
    GroupTitle("节点来源", initial = true)
    Section {
        PairLine("配置类型", if (options.ordinary) "普通节点订阅" else "远程配置") { ui.show(Panel.Source) }
        Rule()
        FormLine("User-Agent", options.agent, "使用默认值") {
            ui.optionDraft = options.copy(agent = it)
            ui.optionError = ""
        }
        Rule()
        FormLine("更新间隔（分钟）", options.minutes, "至少 15", KeyboardType.Number) {
            ui.optionDraft = options.copy(minutes = it)
            ui.optionError = ""
        }
    }
    Caption(ui.optionError.ifEmpty { "普通节点订阅支持 SS / VLESS。需要保留原配置时，在配置文件中编辑目标配置并关联策略组。" })
    Primary("完成") { ui.acceptOptions() }
}

@Composable
internal fun ImportSources(
    ui: Controls,
    actions: Actions,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    Summary(Glyph.File, "添加配置", "导入本地文件、扫描二维码或使用订阅链接。导入前请确认来源可信。")
    GroupTitle("来源")
    Section {
        Option("订阅链接", Glyph.Chain) { ui.add() }
        Rule(50)
        Option("新建本地配置", Glyph.Plus, action = actions.create)
        Rule(50)
        Option("选择 JSON 文件", Glyph.File) { actions.transfers?.fromFile?.invoke() }
        Rule(50)
        Option("扫码导入", Glyph.Grid) { actions.transfers?.scan?.invoke() }
        Rule(50)
        Option("链接导入", Glyph.External, "从剪贴板") {
            val clip = context.getSystemService(android.content.ClipboardManager::class.java)?.primaryClip
            val raw =
                if (clip != null && clip.itemCount > 0) {
                    clip
                        .getItemAt(0)
                        .text
                        ?.toString()
                        ?.trim()
                        .orEmpty()
                } else {
                    ""
                }
            if (subscriptionHost(raw) != null) {
                ui.beginImport(NewProfileArgs(importUrl = raw))
            } else if (raw.startsWith("sing-box://import-remote-profile") || raw.startsWith("kinroute://import-remote-profile")) {
                scope.launch {
                    val result = ProfileImportHandler(context).parseQRCode(raw.replaceFirst("kinroute://", "sing-box://"))
                    if (result is ProfileImportHandler.QRCodeParseResult.RemoteProfile) {
                        ui.beginImport(NewProfileArgs(result.name, result.url))
                    } else {
                        ui.notice("无法识别导入链接。")
                    }
                }
            } else {
                ui.notice("请先复制 HTTPS 订阅地址或配置导入链接。")
            }
        }
    }
}

@Composable
internal fun LocalForm(
    ui: Controls,
    data: Model,
    actions: Actions,
) {
    GroupTitle("基本信息", initial = true)
    Section {
        FormLine("配置名称", ui.localName, "必填") {
            ui.localName = it.take(100)
            ui.error = ""
        }
    }
    Caption(ui.error.ifEmpty { "创建后可以编辑 JSON、选择图标或关联订阅。" })
    Primary(if (data.saving) "正在创建…" else "创建配置") {
        if (ui.localName.isBlank()) {
            ui.error = "请输入配置名称"
        } else if (!data.saving) {
            actions.createLocal()
        }
    }
}

@Composable
internal fun ServiceInfo(
    ui: Controls,
    data: Model,
    actions: Actions,
) {
    val d = data.dash
    Summary(Glyph.Power, if (data.online) "已连接" else "未连接", data.remoteName ?: data.profile?.name ?: "本机")
    GroupTitle("运行状态")
    Section {
        if (data.remoteName == null) {
            PairLine("服务模式", if (data.vpn) "VPN" else "仅代理")
            Rule()
        }
        PairLine("活动连接", d.connectionsCount.toString())
        Rule()
        PairLine("内存占用", d.memory)
        Rule()
        PairLine("协程", d.goroutines)
        Rule()
        PairLine("入站 / 出站", "${d.connectionsIn} / ${d.connectionsOut}")
        if (data.remoteName == null && d.systemProxyVisible) {
            Rule()
            Option("系统代理", Glyph.Nodes, toggle = d.systemProxyEnabled) { if (!d.systemProxySwitching) actions.proxy(!d.systemProxyEnabled) }
        }
    }
    GroupTitle("诊断")
    Section {
        Option("运行日志", Glyph.File) { ui.open(Page.Logs) }
        if (data.remoteName == null) {
            Rule(50)
            Option("诊断报告", Glyph.Info) { ui.open(Page.Reports) }
        }
    }
}

@Composable
internal fun GroupList(
    ui: Controls,
    data: Model,
    actions: Actions,
) {
    val groups = data.groups
    var localExpanded by remember { mutableStateOf(groups.filter { it.isExpand }.map { it.tag }.toSet()) }
    val local = ui.sample || !data.online
    val open = if (local) localExpanded else data.expanded

    fun expand(tag: String) {
        if (local) localExpanded = if (tag in localExpanded) localExpanded - tag else localExpanded + tag else actions.expand(tag)
    }
    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), Arrangement.SpaceBetween) {
        Pill("全部展开") { groups.filterNot { it.tag in open }.forEach { expand(it.tag) } }
        Pill("全部收起") { groups.filter { it.tag in open }.forEach { expand(it.tag) } }
    }
    if (groups.isEmpty()) Caption("当前配置没有可用的策略组")
    groups.forEach { group ->
        val expanded = group.tag in open
        Spacer(Modifier.height(12.dp))
        Section {
            Option(group.tag, Glyph.Nodes, if (expanded) "收起" else "展开") { expand(group.tag) }
            if (expanded) {
                Rule()
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), Arrangement.SpaceBetween) {
                    Pill(if (data.group?.tag == group.tag) "已选中" else "使用此组") {
                        ui.selectedGroup = group.tag
                        ui.back()
                    }
                    Pill("测试延迟") { actions.testGroup(group.tag) }
                }
                group.items.forEach { item ->
                    Rule()
                    val latency = if (item.urlTestDelay > 0) "${item.urlTestDelay} ms" else "—"
                    if (group.selectable) {
                        Option(item.tag, Glyph.Nodes, if (item.tag == group.selected) "当前节点" else latency) {
                            actions.pickInGroup(group.tag, item.tag)
                        }
                    } else {
                        PairLine(item.tag, latency)
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(18.dp))
    if (data.online) {
        Glass(Modifier.fillMaxWidth().height(50.dp).tap { ui.show(Panel.CloseAll) }, 25.dp) {
            Label(
                "关闭所有连接",
                16,
                androidx.compose.ui.graphics
                    .Color(0xffde2626),
                600,
                Modifier.align(Alignment.Center),
            )
        }
    }
}
