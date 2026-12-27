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
import io.nekohasekai.sfa.BuildConfig
import io.nekohasekai.sfa.R
import io.nekohasekai.sfa.database.Settings

@Composable
private fun Option(
    label: String,
    icon: Glyph?,
    value: String = "",
    toggle: Boolean? = null,
    tray: Boolean = false,
    action: () -> Unit,
) {
    val bg = scene
    val color =
        when (icon) {
            Glyph.File -> Color(0xffff8c22)
            Glyph.Tools -> Color(0xff6549f6)
            Glyph.Activity -> Color(0xff009688)
            Glyph.Info -> Color(0xff5b7195)
            else -> Color(0xff1468ff)
        }
    Row(
        Modifier.fillMaxWidth().height(if (tray) 60.dp else 70.dp).tap(action = action),
        Arrangement.spacedBy(13.dp),
        Alignment.CenterVertically,
    ) {
        val size = if (tray) 38.dp else 35.dp
        if (icon == null) {
            Brand(size)
        } else {
            Box(
                Modifier.size(size).background(if (tray) color else bg.milk, RoundedCornerShape(13.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Mark(icon, 21, if (tray) Color.White else bg.blue)
            }
        }
        Label(label, 16, weight = 600, modifier = Modifier.weight(1f))
        if (toggle != null) {
            Toggle(toggle)
        } else {
            if (value.isNotEmpty()) Label(value, 13, bg.sub, 400, Modifier.widthIn(max = 112.dp))
            Mark(Glyph.Next, 16, bg.sub)
        }
    }
}

@Composable
internal fun GroupTitle(label: String) =
    Label(label, 14, modifier = Modifier.fillMaxWidth().padding(start = 10.dp, top = 20.dp, bottom = 10.dp))

@Composable
private fun Section(content: @Composable ColumnScope.() -> Unit) {
    Glass(Modifier.fillMaxWidth(), finish = Finish.List) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 2.dp), content = content)
    }
}

@Composable
internal fun SettingsPage(
    ui: Controls,
    model: Model,
    theme: () -> Unit,
) {
    var boot by remember(ui.sample) { mutableStateOf(ui.sample || Settings.resumeOnBoot) }
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp)
            .padding(bottom = 98.dp)
            .verticalScroll(rememberScrollState())
            .padding(top = 10.dp, bottom = 20.dp),
    ) {
        Section {
            Option("配置文件", Glyph.File, model.profile?.name ?: "未添加") { ui.panel = Panel.Profiles }
            Rule(50)
            TailscaleRow(model, 71, ui::auth)
            Rule(50)
            Option("服务模式", Glyph.Shield, if (model.vpn) "VPN" else "仅代理") { ui.panel = Panel.Service }
            Rule(50)
            Option("开机自动启动", Glyph.Power, toggle = boot) {
                boot = !boot
                if (!ui.sample) Settings.resumeOnBoot = boot
            }
        }
        GroupTitle("显示与工具")
        Section {
            Option("背景图片", Glyph.Picture, wallNames[scene.paper.id]) { ui.panel = Panel.Paper }
            Rule(50)
            Option("图标与快捷开关", null) { ui.panel = Panel.Icons }
            Rule(50)
            Option("深色模式", Glyph.Moon, toggle = scene.dark, action = theme)
            Rule(50)
            Option("网络工具", Glyph.Tools) { ui.panel = Panel.Tools }
            Rule(50)
            Option("运行日志", Glyph.Activity) { ui.navigate(2, 2) }
        }
        GroupTitle("关于")
        Section {
            Option("KinRoute", Glyph.Grid, BuildConfig.VERSION_NAME) { ui.panel = Panel.About }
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
) {
    val bg = scene
    val icons = panel == Panel.Icons
    val enter = remember(panel) { Animatable(0f) }
    LaunchedEffect(panel) { enter.animateTo(1f, tween(350, easing = CubicBezierEasing(.18f, .8f, .2f, 1f))) }
    Box(Modifier.fillMaxSize().background(Color(0x4203152d)).tap("关闭", 1f) { ui.panel = null })
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Glass(
            Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .heightIn(max = maxHeight * .85f)
                .graphicsLayer { translationY = (1 - enter.value) * size.height * .9f }
                .offset(y = 34.dp)
                .pointerInput(panel) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
            38.dp,
            if (icons) Finish.Icon else Finish.Tray,
        ) {
            Column(
                Modifier
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 23.dp)
                    .padding(top = 10.dp, bottom = 73.dp),
            ) {
                Box(Modifier.align(Alignment.CenterHorizontally).size(38.dp, 4.dp).background(bg.ink.copy(.2f), CircleShape))
                Row(Modifier.fillMaxWidth().padding(top = 15.dp, bottom = 12.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Label(panel.title, if (icons) 20 else 22, if (icons) Color.White else bg.ink, 600)
                    RoundAction(Glyph.Close, "关闭", 34) { ui.panel = null }
                }
                when (panel) {
                    Panel.More -> {
                        Option("背景图片", Glyph.Picture, wallNames[bg.paper.id], tray = true) { ui.panel = Panel.Paper }
                        Option("图标与快捷开关", null, tray = true) { ui.panel = Panel.Icons }
                        Option("配置文件", Glyph.File, model.profile?.name ?: "未添加", tray = true) { ui.panel = Panel.Profiles }
                        Option("网络工具", Glyph.Tools, tray = true) { ui.panel = Panel.Tools }
                        Option("运行日志", Glyph.Activity, tray = true) { ui.navigate(2, 2) }
                        Option("关于 KinRoute", Glyph.Info, tray = true) { ui.panel = Panel.About }
                        Advanced(ui, actions)
                    }

                    Panel.Tools -> {
                        Option("节点测速", Glyph.Speed, tray = true) {
                            ui.panel = null
                            actions.test()
                        }
                        Option("实时流量", Glyph.Activity, tray = true) { ui.navigate(2) }
                        Option("运行日志", Glyph.File, tray = true) { ui.navigate(2, 2) }
                        Advanced(ui, actions)
                    }

                    Panel.Icons -> {
                        IconPair(model.online)
                    }

                    Panel.Profiles -> {
                        model.dash.profiles.forEach { profile ->
                            Row(Modifier.fillMaxWidth().heightIn(min = 58.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                                Label(
                                    profile.name,
                                    16,
                                    modifier =
                                        Modifier
                                            .weight(1f)
                                            .tap {
                                                ui.panel = null
                                                actions.profile(profile)
                                            }.padding(vertical = 16.dp),
                                )
                                if (profile == model.profile) Mark(Glyph.Check, 21, bg.blue)
                                if (!ui.sample) {
                                    if (profile.typed.canRefresh) {
                                        if (model.dash.updatingProfileId == profile.id) {
                                            Label("更新中", 13)
                                        } else {
                                            Mark(
                                                if (model.dash.updatedProfileId == profile.id) Glyph.Check else Glyph.Refresh,
                                                20,
                                                bg.blue,
                                                modifier = Modifier.tap("刷新订阅") { actions.refresh(profile) }.padding(8.dp),
                                            )
                                        }
                                    }
                                    Link("编辑", null) {
                                        ui.panel = null
                                        actions.edit(profile)
                                    }
                                }
                            }
                            profile.typed.subscriptionInformation.forEach { Label(it, 13, bg.sub, lines = 4) }
                            Rule()
                        }
                        if (ui.sample) {
                            Option("退出示例", Glyph.Back, tray = true) {
                                ui.sample = false
                                ui.navigate(0)
                            }
                        } else {
                            Option("添加订阅", Glyph.Plus, tray = true) { ui.add() }
                        }
                        TailscaleRow(model, 78, ui::auth)
                        Advanced(ui, actions)
                    }

                    Panel.Range -> {
                        ranges.forEachIndexed { i, text ->
                            Choice(text, ui.range == i) {
                                ui.range = i
                                ui.panel = null
                            }
                        }
                    }

                    Panel.Service -> {
                        listOf("VPN", "仅代理").forEachIndexed { i, text ->
                            Choice(text, model.vpn == (i == 0)) {
                                ui.panel = null
                                if (ui.sample) {
                                    ui.demoVpn = i == 0
                                } else if (model.vpn != (i == 0)) {
                                    model.profile?.let(actions.edit) ?: ui.add()
                                }
                            }
                        }
                        if (!ui.sample) Label("服务模式由当前配置决定。包含 TUN 入站时使用 VPN。选择另一模式可打开配置编辑器。", 14, bg.sub, lines = 5)
                    }

                    Panel.About -> {
                        Label("KinRoute  ${BuildConfig.VERSION_NAME}", 17, weight = 600)
                        Label("基于 sing-box 的独立 Android 客户端。", 14, bg.sub, modifier = Modifier.padding(vertical = 16.dp), lines = 3)
                        Advanced(ui, actions)
                    }

                    Panel.Connection -> {
                        ui.detail.forEach { (key, value) ->
                            Row(Modifier.padding(vertical = 12.dp)) {
                                Label(key, 14, bg.sub, modifier = Modifier.width(94.dp))
                                Label(value, 15, lines = 6)
                            }
                        }
                    }

                    Panel.Paper -> {}
                }
            }
        }
    }
}

@Composable
private fun Advanced(
    ui: Controls,
    actions: Actions,
) {
    Option(if (ui.sample) "返回真实配置" else "高级管理", Glyph.Settings, tray = true) {
        if (ui.sample) {
            ui.sample = false
            ui.navigate(0)
        } else {
            ui.panel = null
            actions.advanced()
        }
    }
}

@Composable
private fun Choice(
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
