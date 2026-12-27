package io.nekohasekai.sfa.compose.glass

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.nekohasekai.sfa.bg.CrashReportManager
import io.nekohasekai.sfa.bg.OOMReportManager
import io.nekohasekai.sfa.bg.PowerReportManager
import io.nekohasekai.sfa.compose.screen.dashboard.CardGroup
import io.nekohasekai.sfa.compose.util.icons.MaterialIconsLibrary
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

internal data class DeviceLink(
    val title: String,
    val kind: String,
    val tag: String,
    val suffix: String = "",
) {
    val route get() = "tools/$kind/${Uri.encode(tag)}$suffix"
}

@Composable
internal fun DetailPage(
    page: Page,
    ui: Controls,
    model: Model,
    actions: Actions,
) {
    val context = LocalContext.current

    fun launch(intent: Intent) {
        runCatching { context.startActivity(intent) }.onFailure { ui.notice("无法打开，请检查系统设置或默认浏览器后重试。") }
    }
    when (page) {
        Page.Tools -> {
            Tools(ui, model, actions)
        }

        Page.Logs -> {
            Box(Modifier.fillMaxSize().pageInsets().padding(bottom = layout.foot)) { LogList(ui, model) }
        }

        else -> {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = (layout.width * .04f).coerceIn(16.dp, 40.dp))
                    .padding(top = 8.dp, bottom = 36.dp),
            ) {
                when (page) {
                    Page.Profiles -> {
                        Profiles(ui, model, actions)
                    }

                    Page.Imports -> {
                        ImportSources(ui, actions)
                    }

                    Page.Options -> {
                        SubscriptionForm(ui)
                    }

                    Page.Create -> {
                        LocalForm(ui, model, actions)
                    }

                    Page.Groups -> {
                        GroupList(ui, model, actions)
                    }

                    Page.Status -> {
                        ServiceInfo(ui, model, actions)
                    }

                    Page.Reports -> {
                        Reports(actions)
                    }

                    Page.Connection -> {
                        ConnectionDetails(ui, model)
                    }

                    Page.Remote -> {
                        Remote(ui, model, actions)
                    }

                    Page.Cards -> {
                        Cards(model, actions)
                    }

                    Page.Permissions -> {
                        Permissions()
                    }

                    Page.About -> {
                        Summary(Glyph.Info, "KinRoute", "Android 客户端 · 基于 sing-box")
                        if (model.remoteName == null) {
                            GroupTitle("应用信息")
                            Section {
                                Option("应用与更新", Glyph.Refresh) { actions.openRoute("settings/app") }
                                Rule(50)
                                Option("诊断报告", Glyph.File) { ui.open(Page.Reports) }
                            }
                        }
                        GroupTitle("sing-box")
                        Section {
                            Option("文档", Glyph.File) { launch(Intent(Intent.ACTION_VIEW, Uri.parse("https://sing-box.sagernet.org/"))) }
                            Rule(50)
                            Option(
                                "Android 上游源码",
                                Glyph.External,
                            ) { launch(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/SagerNet/sing-box-for-android"))) }
                            Rule(50)
                            Option("赞助", Glyph.External) { launch(Intent(Intent.ACTION_VIEW, Uri.parse("https://sekai.icu/sponsors/"))) }
                        }
                    }

                    else -> {
                        error("Unexpected detail page $page")
                    }
                }
            }
        }
    }
}

@Composable
internal fun Summary(
    icon: Glyph,
    title: String,
    subtitle: String,
    action: (@Composable () -> Unit)? = null,
) {
    Glass(Modifier.fillMaxWidth(), 28.dp, Finish.List) {
        Row(
            Modifier.padding(horizontal = (layout.width * .03f).coerceIn(15.dp, 25.dp), vertical = 21.dp),
            Arrangement.spacedBy(16.dp),
            Alignment.CenterVertically,
        ) {
            Box(Modifier.size(56.dp).background(scene.milk, RoundedCornerShape(19.dp)), contentAlignment = Alignment.Center) {
                Mark(icon, 28, scene.blue)
            }
            Column(Modifier.weight(1f)) {
                Label(title, 20, weight = 600)
                Label(subtitle, 13, scene.sub, 400, lines = 4)
            }
            action?.invoke()
        }
    }
}

@Composable
private fun Profiles(
    ui: Controls,
    model: Model,
    actions: Actions,
) {
    val profiles = model.dash.profiles
    if (profiles.isEmpty()) {
        Summary(Glyph.File, "还没有配置", "添加订阅，或导入本地配置文件。")
    } else {
        GroupTitle("全部配置 · ${profiles.size}", initial = true)
        Section {
            profiles.forEachIndexed { i, profile ->
                if (i > 0) Rule()
                Row(Modifier.fillMaxWidth().heightIn(min = 66.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) {
                    val icon =
                        remember(profile.icon) {
                            profile.icon?.let { id ->
                                MaterialIconsLibrary.getAllIcons().find { it.id == id }
                            }
                        }
                    if (icon != null) {
                        androidx.compose.material3.Icon(icon.icon, icon.label, Modifier.size(21.dp), tint = scene.blue)
                    } else {
                        Mark(Glyph.File, 20, scene.blue)
                    }
                    Column(
                        Modifier
                            .weight(1f)
                            .tap(hold = {
                                if (!ui.sample) ui.profileMenu(profile.id)
                            }) { actions.profile(profile) }
                            .padding(vertical = 12.dp),
                    ) {
                        Label(profile.name, 16, weight = 600)
                        Label(
                            if (profile.typed.canRefresh) "远程订阅 · " + if (profile.typed.autoUpdate) "自动更新" else "手动更新" else "本地文件",
                            12,
                            scene.sub,
                        )
                        profile.typed.subscriptionInformation.forEach { Label(it, 13, scene.sub, lines = 4) }
                    }
                    if (profile.id == model.dash.selectedProfileId) Mark(Glyph.Check, 21, scene.blue)
                    if (!ui.sample) {
                        if (profile.typed.canRefresh) {
                            if (model.dash.updatingProfileId == profile.id) {
                                Label("更新中", 13)
                            } else {
                                Mark(
                                    if (model.dash.updatedProfileId == profile.id) Glyph.Check else Glyph.Refresh,
                                    20,
                                    scene.blue,
                                    modifier = Modifier.tap("刷新订阅") { actions.refresh(profile) }.padding(10.dp),
                                )
                            }
                        }
                        Link("编辑", null) { actions.edit(profile) }
                        RoundAction(Glyph.More, "配置操作", 34) { ui.profileMenu(profile.id) }
                    }
                }
            }
        }
    }
    GroupTitle("新增配置")
    Section {
        if (ui.sample) {
            Option("退出示例", Glyph.Back) {
                ui.sample = false
                ui.navigate(0)
            }
        } else {
            Option("添加订阅", Glyph.Plus) { ui.add() }
            Rule(50)
            Option("导入或新建", Glyph.File, "文件 · 扫码") { ui.open(Page.Imports) }
        }
        Rule(50)
        TailscaleRow(model, 65, ui::auth)
    }
    if (profiles.isNotEmpty()) {
        GroupTitle("当前配置")
        Section {
            Option("服务模式", Glyph.Shield, if (model.vpn) "VPN" else "仅代理") { ui.show(Panel.Service) }
            Rule(50)
            Option("配置覆写", Glyph.Tools) { actions.openRoute("settings/profile_override") }
        }
    }
}

@Composable
internal fun ProfileMenu(
    ui: Controls,
    model: Model,
    actions: Actions,
) {
    val index = model.dash.profiles.indexOfFirst { it.id == ui.menuProfileId }
    val profile = model.dash.profiles.getOrNull(index)
    if (profile == null) {
        Label("配置已不存在", 16)
        return
    }
    Label(profile.name, 16, weight = 600)
    if (ui.panel == Panel.DeleteProfile) {
        Label("删除后无法恢复。", 14, scene.sub)
        Option("取消", Glyph.Back, tray = true, action = ui::back)
        Option("确认删除", Glyph.Trash, tray = true) {
            ui.dismissAll()
            actions.delete(profile)
        }
        return
    }

    fun finish(action: () -> Unit) {
        ui.dismissAll()
        action()
    }
    Option("编辑", Glyph.Settings, tray = true) { finish { actions.edit(profile) } }
    if (index > 0) Option("上移", Glyph.Up, tray = true) { finish { actions.move(index, index - 1) } }
    if (index < model.dash.profiles.lastIndex) Option("下移", Glyph.Down, tray = true) { finish { actions.move(index, index + 1) } }
    actions.transfers?.let {
        Option("导出配置文件", Glyph.File, tray = true) { finish(it.onSaveFile) }
        Option("导出 JSON", Glyph.File, tray = true) { finish(it.onSaveJson) }
        Option("分享配置文件", Glyph.External, tray = true) { finish(it.onShareFile) }
        Option("分享 JSON", Glyph.External, tray = true) { finish(it.onShareJson) }
        Option("二维码分享", Glyph.Grid, tray = true) { finish(it.onShareQRS) }
        if (profile.typed.canRefresh) {
            Option("分享订阅地址", Glyph.Chain, tray = true) { finish(it.onShareURL) }
        }
    }
    Option("删除", Glyph.Trash, tray = true) { ui.show(Panel.DeleteProfile) }
}

@Composable
private fun Reports(actions: Actions) {
    val crash by CrashReportManager.reports.collectAsState()
    val oom by OOMReportManager.reports.collectAsState()
    val power by PowerReportManager.reports.collectAsState()
    ReportRows(crash.size, oom.size, power.size, actions.openRoute)
}

@Composable
internal fun ReportRows(
    crash: Int,
    oom: Int,
    power: Int,
    open: (String) -> Unit,
) {
    Summary(Glyph.Info, "设备诊断", "本机报告与采集设置")
    GroupTitle("报告类型")
    Section {
        Option("崩溃报告", Glyph.Info, "$crash 份") { open("tools/crash_report") }
        Rule(50)
        Option("内存溢出报告", Glyph.Grid, "$oom 份") { open("tools/oom_report") }
        Rule(50)
        Option("耗电报告", Glyph.Power, "$power 份") { open("tools/power_report") }
    }
}

@Composable
private fun Remote(
    ui: Controls,
    model: Model,
    actions: Actions,
) {
    if (ui.sample) {
        Summary(Glyph.Nodes, "远程控制", "退出示例后可管理远程设备。")
        return
    }
    ServerList(actions.openRoute) { ui.navigate(0) }
}

@Composable
private fun Cards(
    model: Model,
    actions: Actions,
) {
    val order = model.dash.cardOrder
    GroupTitle("首页卡片", initial = true)
    Section {
        order.forEachIndexed { i, card ->
            val title =
                when (card) {
                    CardGroup.ClashMode -> "节点与 Clash 模式"
                    CardGroup.Chart -> "实时流量"
                    CardGroup.Connections -> "连接"
                    CardGroup.UploadTraffic -> "上传"
                    CardGroup.DownloadTraffic -> "下载"
                    CardGroup.Debug -> "调试"
                    CardGroup.SystemProxy -> "系统 HTTP 代理"
                    CardGroup.Profiles -> "配置文件"
                }

            fun move(to: Int) = actions.reorder(order.toMutableList().apply { add(to, removeAt(i)) })
            if (i > 0) Rule()
            var offset by remember(order) { mutableFloatStateOf(0f) }
            Row(
                Modifier.height(65.dp).zIndex(if (offset == 0f) 0f else 1f).graphicsLayer { translationY = offset }.pointerInput(order) {
                    val step = 65.dp.toPx()
                    detectDragGesturesAfterLongPress(
                        onDragEnd = {
                            val destination = i + (offset / step).roundToInt()
                            offset = 0f
                            if (destination != i) move(destination)
                        },
                        onDragCancel = { offset = 0f },
                    ) { change, amount ->
                        change.consume()
                        offset = (offset + amount.y).coerceIn(-i * step, (order.lastIndex - i) * step)
                    }
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(Modifier.weight(1f).tap("切换显示") { actions.toggleCard(card) }, verticalAlignment = Alignment.CenterVertically) {
                    Label(title, 16, modifier = Modifier.weight(1f), lines = 2)
                    Toggle(card in model.dash.visibleCards)
                }
                if (i > 0) {
                    Spacer(Modifier.width(6.dp))
                    RoundAction(Glyph.Up, "上移", 32) { move(i - 1) }
                }
                if (i < order.lastIndex) {
                    Spacer(Modifier.width(6.dp))
                    RoundAction(Glyph.Down, "下移", 32) { move(i + 1) }
                }
            }
        }
    }
    Caption("按住拖动卡片，或使用箭头调整顺序。")
    Glass(Modifier.fillMaxWidth().height(50.dp).tap(action = actions.resetOrder), 25.dp, Finish.Clear) {
        Label("恢复默认", 16, scene.blue, 600, Modifier.align(Alignment.Center))
    }
}

@Composable
private fun Tools(
    ui: Controls,
    model: Model,
    actions: Actions,
) {
    val local = model.remoteName == null
    Hub(tools = true, first = {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
            ToolTile("网络质量", "延迟与上下行带宽", Glyph.Speed) { actions.openRoute("tools/network_quality") }
            ToolTile("STUN 测试", "查看 NAT 映射", Glyph.Nodes) { actions.openRoute("tools/stun_test") }
        }
        GroupTitle("连接与流量")
        Section {
            Option("节点测速", Glyph.Speed, if (model.testing) "测速中" else "", action = actions.test)
            Rule(50)
            Option("出站选择", Glyph.Nodes, ui.outbound.ifEmpty { "自动选择" }) {
                if (model.online && !ui.sample) ui.show(Panel.Outbound) else ui.notice("请先启动真实连接。")
            }
            Rule(50)
            Option("实时流量", Glyph.Activity) { ui.navigate(2, 0) }
            Rule(50)
            Option("运行日志", Glyph.File) { ui.open(Page.Logs) }
            if (local) {
                Rule(50)
                Option("诊断报告", Glyph.Info) { ui.open(Page.Reports) }
            }
        }
    }) {
        GroupTitle("设备与隧道", initial = layout.split)
        Section {
            val kinds =
                listOf(
                    "Tailscale" to Glyph.Chain,
                    "Taildrop" to Glyph.File,
                    "OpenVPN" to Glyph.Shield,
                    "OpenConnect" to Glyph.Smart,
                    "USB/IP" to Glyph.Grid,
                )
            kinds.forEachIndexed { i, (title, icon) ->
                if (i > 0) Rule(50)
                val devices = model.devices.filter { it.title == title }
                if (devices.isEmpty()) {
                    val subtitle =
                        when (title) {
                            "Tailscale" -> "设备与网络"
                            "Taildrop" -> "收件箱"
                            else -> ""
                        }
                    Option(title, icon, subtitle) {
                        if (local && title == "Tailscale") ui.auth() else ui.notice("当前没有可用的 $title 设备。请检查服务和配置后重试。")
                    }
                } else {
                    devices.forEachIndexed { n, device ->
                        if (n > 0) Rule(50)
                        Option(title, icon, device.tag) { actions.openRoute(device.route) }
                    }
                }
            }
        }
        GroupTitle("管理")
        Section {
            Option("远程控制", Glyph.Nodes, model.remoteName ?: "本机") { ui.open(Page.Remote) }
            Rule(50)
            Option("终端设置", Glyph.Tools) { actions.openRoute("settings/tailscale/terminal_config") }
        }
    }
}

@Composable
private fun RowScope.ToolTile(
    title: String,
    hint: String,
    icon: Glyph,
    action: () -> Unit,
) {
    val narrow = layout.width <= 375.dp
    Glass(Modifier.weight(1f).tap(action = action), 28.dp, Finish.List) {
        Column(Modifier.fillMaxWidth().heightIn(min = 130.dp).padding(if (narrow) 15.dp else 19.dp)) {
            Mark(icon, 26, scene.blue)
            Spacer(Modifier.height(14.dp))
            Label(title, if (narrow) 15 else 17, weight = 600)
            Spacer(Modifier.height(6.dp))
            Label(hint, 12, scene.sub, 400, lines = 2)
        }
    }
}

internal data class ReportEntry(
    val id: String,
    val date: Date,
    val read: Boolean,
)

@Composable
internal fun ReportListRows(
    title: String,
    entries: List<ReportEntry>,
    loading: Boolean,
    view: (String) -> Unit,
    clear: () -> Unit,
) {
    var ask by remember { mutableStateOf(false) }
    val formatter = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    GroupTitle("报告 · " + entries.size)
    Section {
        if (entries.isEmpty()) Caption(if (loading) "正在读取…" else "暂无报告")
        entries.forEachIndexed { i, item ->
            if (i > 0) Rule(50)
            Option("$title · ${i + 1}", Glyph.File, (if (item.read) "" else "未读 · ") + formatter.format(item.date)) { view(item.id) }
        }
    }
    if (entries.isNotEmpty()) SimpleAction("全部删除", true) { ask = true }
    if (ask) {
        Confirm("全部删除？", "将永久删除此设备上的所有$title，无法撤销。", "删除", { ask = false }) {
            ask = false
            clear()
        }
    }
}
