package io.nekohasekai.sfa.compose.glass

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.nekohasekai.sfa.BuildConfig
import io.nekohasekai.sfa.R
import io.nekohasekai.sfa.compose.screen.dashboard.ImportPrompt
import io.nekohasekai.sfa.compose.screen.tools.OutboundPickerViewModel

@Composable
internal fun Option(
    label: String,
    icon: Glyph?,
    value: String = "",
    toggle: Boolean? = null,
    tray: Boolean = false,
    iconId: String? = null,
    hold: (() -> Unit)? = null,
    action: () -> Unit,
) {
    val w = layout
    val bg = scene
    val colors =
        when (label) {
            "终端设置", "Tailscale 终端", "网络工具", "诊断报告", "终端设置", "运行日志" -> listOf(Color(0xffaa88ff), Color(0xff6455ed))
            "配置文件", "添加订阅", "订阅链接", "导入或新建", "应用设置" -> listOf(Color(0xffffd05e), Color(0xfff68224))
            "远程控制", "内核与数据", "配置覆写", "开机恢复连接" -> listOf(Color(0xff24d4c2), Color(0xff009986))
            else -> listOf(Color(0xff418bff), Color(0xff0061e8))
        }
    Row(
        Modifier
            .fillMaxWidth()
            .height(if (tray) 60.dp else 64.dp)
            .tap(hold = hold, action = action),
        Arrangement.spacedBy(if (w.width <= 375.dp) 8.dp else 12.dp),
        Alignment.CenterVertically,
    ) {
        val size = if (tray) 38.dp else 35.dp
        val custom =
            androidx.compose.runtime.remember(iconId) {
                iconId?.let { id ->
                    io.nekohasekai.sfa.compose.util.icons.MaterialIconsLibrary.getAllIcons().find {
                        it.id ==
                            id
                    }
                }
            }
        if (custom != null) {
            androidx.compose.material3.Icon(custom.icon, custom.label, Modifier.size(size), tint = bg.blue)
        } else if (icon == null) {
            Brand(size)
        } else {
            Box(
                Modifier
                    .size(
                        size,
                    ).background(Brush.linearGradient(colors), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Mark(icon, 21, Color.White)
            }
        }
        Label(label, if (w.width <= 375.dp && !tray) 14 else 16, weight = 600, modifier = Modifier.weight(1f))
        if (toggle != null) {
            Toggle(toggle)
        } else {
            if (value.isNotEmpty()) Label(value, 13, bg.sub, 400, Modifier.widthIn(max = if (w.width <= 360.dp) 78.dp else 112.dp))
            Mark(Glyph.Next, 16, bg.sub)
        }
    }
}

@Composable
internal fun GroupTitle(
    label: String,
    initial: Boolean = false,
) = AdaptiveInk { ink ->
    Label(
        label,
        14,
        weight = 600,
        modifier =
            ink.fillMaxWidth().padding(
                start = 10.dp,
                top = if (initial) 0.dp else 16.dp,
                bottom = 8.dp,
            ),
    )
}

@Composable
internal fun Section(content: @Composable ColumnScope.() -> Unit) {
    Glass(Modifier.fillMaxWidth(), 28.dp, Finish.List) {
        Column(Modifier.padding(horizontal = (layout.width * .03f).coerceIn(15.dp, 25.dp), vertical = 3.dp), content = content)
    }
}

@Composable
internal fun SettingsPage(
    ui: Controls,
    model: Model,
    theme: () -> Unit,
    actions: Actions,
) {
    val local = model.remoteName == null
    var boot by remember(ui.sample, local) { mutableStateOf(ui.sample || (local && actions.loadBoot())) }
    val w = layout
    Hub(tools = false, first = {
        GroupTitle("网络与配置", initial = true)
        Section {
            if (local) {
                Option("配置文件", Glyph.File, model.profile?.name ?: "未添加") { ui.open(Page.Profiles) }
                Rule(50)
                TailscaleRow(model, 64, ui::auth, w.width <= 375.dp)
                Rule(50)
                Option("服务模式", Glyph.Shield, if (model.vpn) "VPN" else "仅代理") { ui.show(Panel.Service) }
                Rule(50)
                Option("配置覆写", Glyph.Tools, "分应用代理") { actions.openRoute("settings/profile_override") }
                Rule(50)
            }
            Option("远程控制", Glyph.Nodes, model.remoteName ?: "本机") { ui.open(Page.Remote) }
        }
        if (local) {
            GroupTitle("服务与系统")
            Section {
                Option("开机恢复连接", Glyph.Power, toggle = boot) {
                    boot = !boot
                    if (!ui.sample) actions.saveBoot(boot)
                }
                Rule(50)
                Option("服务设置", Glyph.Shield) { actions.openRoute("settings/service") }
                Rule(50)
                Option("系统权限", Glyph.Shield) { ui.open(Page.Permissions) }
                Rule(50)
                Option("内核与数据", Glyph.Grid) { actions.openRoute("settings/core") }
                Rule(50)
                Option("特权设置", Glyph.Smart) { actions.openRoute("settings/privilege") }
            }
        }
    }) {
        GroupTitle("外观与应用", initial = w.split)
        Section {
            Option("背景图片", Glyph.Picture, wallNames[scene.paper.id]) { ui.show(Panel.Paper) }
            Rule(50)
            Option("图标与快捷开关", null) { ui.show(Panel.Icons) }
            Rule(50)
            Option("深色模式", Glyph.Moon, toggle = scene.dark, action = theme)
            if (local) {
                Rule(50)
                Option("首页卡片", Glyph.Home) { ui.open(Page.Cards) }
                Rule(50)
                Option("应用设置", Glyph.Settings) { actions.openRoute("settings/app") }
            }
        }
        GroupTitle("工具与诊断")
        Section {
            Option("网络工具", Glyph.Tools) { ui.open(Page.Tools) }
            Rule(50)
            Option("运行日志", Glyph.Activity) { ui.open(Page.Logs) }
            if (local) {
                Rule(50)
                Option("诊断报告", Glyph.File) { ui.open(Page.Reports) }
            }
        }
        GroupTitle("关于")
        Section {
            Option("KinRoute", Glyph.Info, BuildConfig.VERSION_NAME) { ui.open(Page.About) }
        }
    }
}

@Composable
internal fun Hub(
    tools: Boolean,
    first: @Composable () -> Unit,
    second: @Composable () -> Unit,
) {
    val w = layout
    val inset = if (tools) (w.width * .04f).coerceIn(16.dp, 40.dp) else w.gutter
    val top = if (tools) 8.dp else w.top
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = inset)
            .padding(top = top, bottom = w.foot),
    ) {
        if (w.split) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(24.dp)) {
                Column(Modifier.weight(1f)) { first() }
                Column(Modifier.weight(1f)) { second() }
            }
        } else {
            first()
            second()
        }
    }
}

internal val ranges = listOf("1 分钟", "5 分钟", "1 小时")

@Composable
internal fun Sheet(
    panel: Panel,
    ui: Controls,
    model: Model,
    actions: Actions,
    prompt: ImportPrompt?,
) {
    val dismiss = prompt?.cancel ?: ui::back
    val bg = scene
    Tray(if (panel == Panel.ConfirmImport) prompt?.title ?: panel.title else panel.title, dismiss, panel == Panel.Icons) {
        when (panel) {
            Panel.Source -> {
                listOf("普通节点订阅", "远程配置").forEachIndexed { i, title ->
                    Choice(title, ui.optionDraft.ordinary == (i == 0)) {
                        ui.optionDraft = ui.optionDraft.copy(ordinary = i == 0)
                        ui.back()
                    }
                }
            }

            Panel.Filter, Panel.Sort, Panel.CloseOne, Panel.CloseAll -> {
                ConnectionMenu(panel, ui, model)
            }

            Panel.Level, Panel.LogMenu, Panel.ClearLogs -> {
                LogMenu(panel, ui, model)
            }

            Panel.More -> {
                Option("背景图片", Glyph.Picture, wallNames[bg.paper.id], tray = true) { ui.show(Panel.Paper) }
                Option("图标与快捷开关", null, tray = true) { ui.show(Panel.Icons) }
                if (model.remoteName == null) {
                    Option("配置文件", Glyph.File, model.profile?.name ?: "未添加", tray = true) { ui.open(Page.Profiles) }
                }
                Option("网络工具", Glyph.Tools, tray = true) { ui.open(Page.Tools) }
                Option("运行日志", Glyph.Activity, tray = true) { ui.open(Page.Logs) }
                Option("远程控制", Glyph.Nodes, model.remoteName ?: "本机", tray = true) { ui.open(Page.Remote) }
                Option("关于 KinRoute", Glyph.Info, tray = true) { ui.open(Page.About) }
                if (ui.sample) {
                    Option("退出示例", Glyph.Back, tray = true) {
                        ui.sample = false
                        ui.navigate(0)
                    }
                }
            }

            Panel.Icons -> {
                IconPair(model.online)
            }

            Panel.Discard -> {
                Option("继续编辑", Glyph.Back, tray = true, action = ui::back)
                Option("放弃修改", Glyph.Trash, tray = true, action = ui::discard)
            }

            Panel.ConfirmImport -> {
                requireNotNull(prompt)
                Label(prompt.message, 16, lines = Int.MAX_VALUE)
                Option("取消", Glyph.Back, tray = true, action = prompt.cancel)
                Option("确认导入", Glyph.Check, tray = true, action = prompt.confirm)
            }

            Panel.Message -> {
                Label(ui.message, 16, lines = Int.MAX_VALUE)
                Option("知道了", Glyph.Check, tray = true, action = ui::back)
            }

            Panel.ProfileMenu, Panel.DeleteProfile -> {
                ProfileMenu(ui, model, actions)
            }

            Panel.Outbound -> {
                val vm: OutboundPickerViewModel = viewModel(key = "outbound-" + model.remoteName)
                DisposableEffect(vm) {
                    vm.connect()
                    onDispose { vm.disconnect() }
                }
                val rows by vm.outbounds.collectAsState()

                fun pick(tag: String) {
                    ui.outbound = tag
                    ui.back()
                }
                Choice("自动选择", ui.outbound.isEmpty()) { pick("") }
                rows.forEach { row -> Choice(row.tag, ui.outbound == row.tag) { pick(row.tag) } }
            }

            Panel.Range -> {
                ranges.forEachIndexed { i, text ->
                    Choice(text, ui.range == i) {
                        ui.range = i
                        ui.back()
                    }
                }
            }

            Panel.Service -> {
                listOf("VPN", "仅代理").forEachIndexed { i, text ->
                    Choice(text, model.vpn == (i == 0)) {
                        ui.back()
                        if (ui.sample) {
                            ui.demoVpn = i == 0
                        } else if (model.vpn != (i == 0)) {
                            model.profile?.let(actions.edit) ?: ui.add()
                        }
                    }
                }
                if (!ui.sample) Label("服务模式由当前配置决定。包含 TUN 入站时使用 VPN。选择另一模式可打开配置编辑器。", 14, bg.sub, lines = 5)
            }

            Panel.Paper -> {}
        }
    }
}

@Composable
internal fun Tray(
    title: String,
    dismiss: () -> Unit,
    icons: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val bg = scene
    val tablet = layout.tablet
    val scroll = key(title) { rememberScrollState() }
    val enter = remember(title) { Animatable(0f) }
    LaunchedEffect(title) { enter.animateTo(1f, tween(500, easing = panelCurve)) }
    Box(Modifier.fillMaxSize().background(Color(0x4203152d)).tap("关闭", 1f) { dismiss() })
    BoxWithConstraints(
        Modifier.fillMaxSize().safeDrawingPadding().padding(if (tablet) 24.dp else 0.dp),
        contentAlignment = if (tablet) Alignment.Center else Alignment.BottomCenter,
    ) {
        Glass(
            Modifier
                .widthIn(max = if (tablet) 460.dp else 600.dp)
                .fillMaxWidth()
                .heightIn(max = if (tablet) maxHeight else (maxHeight - 32.dp).coerceAtLeast(0.dp))
                .graphicsLayer {
                    val t = enter.value
                    translationY = (1 - t) * if (tablet) 52.dp.toPx() else size.height
                    if (tablet) {
                        alpha = t
                        scaleX = .975f + .025f * t
                        scaleY = scaleX
                    }
                }.offset(y = if (tablet) 0.dp else 34.dp)
                .pointerInput(title) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
            if (tablet) 34.dp else 38.dp,
            if (icons) Finish.Icon else Finish.Tray,
        ) {
            Column(
                Modifier
                    .verticalScroll(scroll)
                    .padding(horizontal = if (tablet) 26.dp else 23.dp)
                    .padding(top = if (tablet) 8.dp else 10.dp, bottom = if (tablet) 23.dp else 62.dp),
            ) {
                if (!tablet) Box(Modifier.align(Alignment.CenterHorizontally).size(38.dp, 4.dp).background(bg.ink.copy(.2f), CircleShape))
                Row(Modifier.fillMaxWidth().padding(top = 15.dp, bottom = 12.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Label(title, if (icons) 20 else 22, if (icons) Color.White else bg.ink, 600)
                    RoundAction(Glyph.Close, "关闭", if (tablet) 43 else 34) { dismiss() }
                }
                content()
            }
        }
    }
}

@Composable
internal fun Choice(
    text: String,
    selected: Boolean,
    click: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().height(58.dp).tap(action = click), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Label(text, 16)
        if (selected) Mark(Glyph.Check, 22, scene.blue)
    }
}

@Composable
private fun IconPair(online: Boolean) {
    var on by remember { mutableStateOf(online) }
    Row(Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 22.dp), Arrangement.SpaceEvenly) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Brand(94.dp)
            Label("KinRoute", 15, Color.White, modifier = Modifier.padding(top = 16.dp))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(94.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .size(76.dp)
                        .tap("预览开关") { on = !on }
                        .background(
                            if (on) Color.White else Color.White.copy(.16f),
                            CircleShape,
                        ).border(1.dp, Color.White.copy(.3f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painterResource(R.drawable.ic_kinroute_tile),
                        null,
                        Modifier.size(24.dp),
                        colorFilter = ColorFilter.tint(if (on) Color(0xff3080ff) else Color.White),
                    )
                }
            }
            Label("快捷开关", 15, Color.White, modifier = Modifier.padding(top = 16.dp))
        }
    }
    Label("轻触圆形按钮预览开关，不会改变实际连接。", 13, Color.White, modifier = Modifier.padding(horizontal = 12.dp), lines = 2)
}
