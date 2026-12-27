package io.nekohasekai.sfa.compose.glass

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.*
import io.nekohasekai.sfa.compose.model.GroupItem
import io.nekohasekai.sfa.compose.screen.dashboard.CardGroup
import io.nekohasekai.sfa.compose.util.icons.MaterialIconsLibrary
import io.nekohasekai.sfa.constant.Status
import io.nekohasekai.sfa.subscription.SubscriptionConfig
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun Home(
    ui: Controls,
    data: Model,
    actions: Actions,
) {
    val w = layout
    val empty = data.empty
    val focus = remember { FocusRequester() }
    val gap =
        when {
            w.portrait -> (w.height * .017f).coerceIn(14.dp, 24.dp)
            w.rail -> if (w.low || (!w.split && w.height <= 780.dp)) 12.dp else 18.dp
            w.short -> 11.dp
            else -> 14.dp
        }
    val add: () -> Unit = { if (w.inlineForm) focus.requestFocus() else ui.add() }

    @Composable fun details() {
        if (empty) {
            if (w.inlineForm) InlineForm(ui, data, actions, focus) else StartCard(ui, data)
        } else {
            val dash = data.dash
            val visible = dash.cardOrder.filter { it in dash.visibleCards }
            val remote = data.remoteName != null
            if (visible.isEmpty()) Section { Option("添加首页卡片", Glyph.Plus) { ui.open(Page.Cards) } }
            visible.forEachIndexed { index, card ->
                if (index > 0) Spacer(Modifier.height(gap))
                when (card) {
                    CardGroup.ClashMode -> {
                        if (w.split && CardGroup.Profiles !in visible) {
                            Glass(Modifier.fillMaxWidth(), finish = Finish.Route) {
                                Box(Modifier.padding(horizontal = 22.dp)) {
                                    ProfileButton(ui, data, if (w.low) 66.dp else 84.dp)
                                }
                            }
                            Spacer(Modifier.height(gap))
                        }
                        RouteCard(ui, data, actions)
                    }

                    CardGroup.Chart -> {
                        MiniChart(data) { ui.navigate(2, 0) }
                    }

                    CardGroup.Debug -> {
                        Section {
                            Option(
                                "调试",
                                Glyph.Tools,
                                if (data.online) "${dash.memory} · ${dash.goroutines} 协程" else "未运行",
                            ) { ui.open(Page.Status) }
                        }
                    }

                    CardGroup.Connections -> {
                        Section {
                            Option(
                                "连接",
                                Glyph.Chain,
                                if (data.online) "入站 ${dash.connectionsIn} · 出站 ${dash.connectionsOut}" else "未运行",
                            ) { ui.navigate(2, 1) }
                        }
                    }

                    CardGroup.UploadTraffic -> {
                        Section { Option("上传", Glyph.Up, dash.uplinkTotal) { ui.navigate(2, 0) } }
                    }

                    CardGroup.DownloadTraffic -> {
                        Section { Option("下载", Glyph.Down, dash.downlinkTotal) { ui.navigate(2, 0) } }
                    }

                    CardGroup.Profiles -> {
                        Section {
                            Option(
                                if (remote) "远程控制" else "配置文件",
                                Glyph.File,
                                data.remoteName ?: data.profile?.name.orEmpty(),
                                iconId = if (remote) null else data.profile?.icon,
                            ) {
                                ui.open(if (remote) Page.Remote else Page.Profiles)
                            }
                        }
                    }

                    CardGroup.SystemProxy -> {
                        Section {
                            Option("系统 HTTP 代理", Glyph.Nodes, toggle = dash.systemProxyEnabled) {
                                if (!dash.systemProxyVisible) {
                                    ui.notice("当前服务未提供系统代理开关。")
                                } else if (!dash.systemProxySwitching) {
                                    actions.proxy(!dash.systemProxyEnabled)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (w.split) {
        Row(Modifier.fillMaxSize().padding(start = 12.dp), Arrangement.spacedBy(w.width * .04f - 16.dp)) {
            Box(
                Modifier.weight(1f).fillMaxHeight().padding(bottom = if (w.tiny) 0.dp else (w.height * .06f).coerceAtMost(68.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Hero(data, actions, add)
            }
            BoxWithConstraints(Modifier.width((w.width * .38f).coerceIn(350.dp, 500.dp) + w.gutter + 16.dp).fillMaxHeight()) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .heightIn(min = maxHeight)
                        .padding(
                            start = 16.dp,
                            end = w.gutter,
                            top = if (w.low) 12.dp else 24.dp,
                            bottom = if (w.low) 24.dp else w.header * .83f,
                        ),
                ) {
                    if (empty) Spacer(Modifier.weight(1f))
                    details()
                    if (empty) Spacer(Modifier.weight(1f))
                }
            }
        }
    } else {
        val bottom =
            when {
                w.portrait -> w.foot
                w.rail -> if (w.height <= 780.dp) 25.dp else (w.height * .06f).coerceIn(34.dp, 90.dp)
                else -> 18.dp
            }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight)
                    .padding(horizontal = w.gutter)
                    .padding(top = if (w.low) 8.dp else 0.dp, bottom = bottom),
            ) {
                val topAligned = !w.tablet && empty
                if (!topAligned) Spacer(Modifier.weight(1f))
                val extra = remember { mutableIntStateOf(0) }
                Hero(data, actions, add) { if (topAligned) extra.intValue else 0 }
                Spacer(Modifier.weight(1f).onSizeChanged { extra.intValue = it.height })
                Spacer(Modifier.height(gap))
                details()
            }
        }
    }
}

@Composable
private fun Hero(
    data: Model,
    actions: Actions,
    add: () -> Unit,
    extraHeight: () -> Int = { 0 },
) {
    val w = layout
    val h = w.height
    val welcome = data.empty
    val busy = data.dash.serviceStatus in listOf(Status.Starting, Status.Stopping)
    val compact = !w.tablet && h <= 707.dp
    val horizontal = w.compactPortrait || (w.split && h <= 280.dp)
    val ball =
        when {
            w.compactPortrait -> (h * .15f).coerceIn(98.dp, 132.dp)
            w.mediumPortrait -> (h * .175f).coerceIn(130.dp, 180.dp)
            w.portrait -> minOf(w.width * .31f, h * .2f).coerceIn(152.dp, 284.dp)
            w.tiny -> (h - 190.dp).coerceIn(76.dp, 150.dp)
            w.split -> minOf(w.width * .19f, h * .29f).coerceIn(165.dp, 260.dp)
            w.rail -> (h * .21f).coerceIn(158.dp, 236.dp)
            else -> (h * .18f).coerceIn(126.dp, 175.dp)
        }
    val gap =
        when {
            w.compactPortrait -> 28.dp
            w.mediumPortrait -> 20.dp
            w.portrait -> (h * .031f).coerceIn(20.dp, 46.dp)
            w.tiny -> 10.dp
            w.split -> (h * .04f).coerceIn(12.dp, 35.dp)
            w.rail -> if (h <= 780.dp) 14.dp else (h * .04f).coerceIn(24.dp, 46.dp)
            !welcome -> if (w.short) 10.dp else 24.dp
            compact -> 13.dp
            w.short -> 19.dp
            else -> 25.dp
        }
    val padding =
        when {
            w.compactPortrait -> 18.dp
            w.mediumPortrait -> 26.dp
            w.portrait -> (h * .04f).coerceIn(28.dp, 70.dp)
            else -> 0.dp
        }
    val inset =
        when {
            w.tablet || !welcome -> 0.dp
            compact -> 10.dp
            w.short -> 34.dp
            else -> (h * .07f).coerceIn(22.dp, 65.dp) + 4.dp
        }
    val body =
        Modifier
            .fillMaxWidth()
            .heightIn(
                min =
                    when {
                        !w.tablet -> 210.dp
                        w.rail && !w.split && !w.tiny -> 266.dp
                        else -> 0.dp
                    },
            ).drawBehind {
                val radius = size.width / 2 + if (w.portrait) 0f else 18.dp.toPx()
                val extent = size.height + extraHeight()
                val focus =
                    Offset(
                        if (horizontal) size.width * .64f else center.x,
                        if (horizontal) {
                            center.y
                        } else {
                            extent *
                                (if (w.tablet) .73f else .814f)
                        },
                    )
                val shade =
                    Brush.radialGradient(
                        listOf(if (w.tablet) Color(0x70022452) else Color(0x4d002e60), Color.Transparent),
                        focus,
                        radius,
                    )
                scale(1f, (if (horizontal) .5f else .336f) * extent / radius, focus) { drawCircle(shade, radius, focus) }
            }.padding(vertical = padding)
            .padding(top = inset)

    @Composable fun button() = Orb(welcome, data.online, busy, ball, if (welcome) add else actions.power)

    @Composable fun state() {
        val density = LocalDensity.current.density
        val shadow = Shadow(Color(0xff002849), Offset(0f, 1.5f * density), 3.6f * density)
        val title =
            when {
                w.compactPortrait -> 25
                w.portrait -> (w.width.value * .039f).coerceIn(27f, 36f).roundToInt()
                w.tiny || w.short -> 22
                w.split -> (w.width.value * .024f).coerceIn(26f, 35f).roundToInt()
                w.rail -> 29
                else -> 26
            }
        Column(
            Modifier.revealOnChange(busy, 440, 7),
            horizontalAlignment = if (horizontal) Alignment.Start else Alignment.CenterHorizontally,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!welcome) {
                    val color =
                        when {
                            busy -> Color(0xffffdb8c)
                            data.online -> Color(0xff68ffcd)
                            else -> Color(0xffe1e8f8)
                        }
                    Box(Modifier.size(9.dp).background(color, CircleShape))
                }
                val text =
                    if (welcome) {
                        "尚未添加配置"
                    } else {
                        when (data.dash.serviceStatus) {
                            Status.Started -> "已连接"
                            Status.Starting -> "连接中"
                            Status.Stopping -> "断开中"
                            Status.Stopped -> "未连接"
                        }
                    }
                Label(text, title, Color.White, 700, tracking = 1f, shadow = shadow)
            }
            Spacer(
                Modifier.height(
                    if (w.tablet) {
                        8.dp
                    } else if (welcome) {
                        4.dp
                    } else {
                        3.dp
                    },
                ),
            )
            if (welcome) {
                Label(
                    "添加订阅后即可选择节点",
                    if (w.portrait) {
                        17
                    } else if (w.rail) {
                        16
                    } else {
                        14
                    },
                    Color.White,
                    450,
                    tracking = .35f,
                    shadow = shadow,
                )
            } else {
                Clock(if (data.online) data.dash.serviceStartTime else null, shadow)
            }
        }
    }
    if (horizontal) {
        Row(body, Arrangement.spacedBy(gap, Alignment.CenterHorizontally), Alignment.CenterVertically) {
            button()
            state()
        }
    } else {
        val align = if (!w.tablet && welcome) Alignment.Top else Alignment.CenterVertically
        Column(body, Arrangement.spacedBy(gap, align), Alignment.CenterHorizontally) {
            button()
            state()
        }
    }
}

@Composable
private fun StartCard(
    ui: Controls,
    data: Model,
) {
    val w = layout
    val compact = w.short && w.height <= 707.dp
    Glass(Modifier.fillMaxWidth(), finish = Finish.Start) {
        Column(
            Modifier
                .padding(
                    horizontal =
                        if (w.tablet) {
                            25.dp
                        } else if (w.short) {
                            17.dp
                        } else {
                            21.dp
                        },
                ).padding(
                    top =
                        if (w.tablet) {
                            24.dp
                        } else if (w.short) {
                            14.dp
                        } else {
                            18.dp
                        },
                    bottom = if (w.short) 4.dp else 9.dp,
                ),
        ) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Label("配置文件", 18, weight = 600)
                if (io.nekohasekai.sfa.BuildConfig.DEBUG) Link("试用示例") { ui.add(true) }
            }
            val space =
                when {
                    compact -> 9.dp
                    w.short -> 12.dp
                    w.tablet -> 20.dp
                    else -> 18.dp
                }
            Spacer(Modifier.height(space))
            Primary("添加订阅", Glyph.Plus, if (compact) 44 else 52) { ui.add() }
            Spacer(Modifier.height(space))
            Rule()
            TailscaleRow(
                data,
                if (compact) {
                    60
                } else if (w.short) {
                    70
                } else {
                    78
                },
                ui::auth,
            )
        }
    }
}

@Composable
private fun ProfileButton(
    ui: Controls,
    data: Model,
    height: Dp,
) {
    val portrait = layout.portrait
    Row(
        Modifier
            .fillMaxWidth()
            .height(height)
            .tap { ui.open(if (data.remoteName == null) Page.Profiles else Page.Remote) }
            .padding(end = if (portrait) 20.dp else 0.dp),
        Arrangement.spacedBy(13.dp),
        Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(if (portrait) 40.dp else 35.dp).background(scene.milk, if (portrait) CircleShape else RoundedCornerShape(13.dp)),
            contentAlignment = Alignment.Center,
        ) {
            val iconId = if (data.remoteName == null) data.profile?.icon else null
            val selected = remember(iconId) { iconId?.let { id -> MaterialIconsLibrary.getAllIcons().find { it.id == id } } }
            if (selected == null) {
                Mark(Glyph.File, 21, scene.blue)
            } else {
                androidx.compose.material3.Icon(selected.icon, selected.label, Modifier.size(21.dp), tint = scene.blue)
            }
        }
        val name = data.remoteName ?: data.profile?.name ?: "未选择"
        if (portrait) {
            Column(Modifier.weight(1f)) {
                Label(if (data.remoteName != null) "远程控制" else "配置文件", 14, scene.sub, 400)
                Label(name, 18, weight = 600)
            }
        } else {
            Label(if (data.remoteName != null) "远程控制" else "配置文件", 17, weight = 600, modifier = Modifier.weight(1f))
            Label(name, 13, scene.sub, 400, Modifier.widthIn(max = 155.dp))
        }
        Mark(Glyph.Next, 17, scene.sub)
    }
}

@Composable
private fun RouteCard(
    ui: Controls,
    data: Model,
    actions: Actions,
) {
    val w = layout
    val h =
        when {
            w.portrait -> (w.height * .088f).coerceIn(82.dp, 112.dp)
            w.low -> 62.dp
            w.short -> 66.dp
            else -> 76.dp
        }
    val direct = data.mode == 2
    val node = data.node
    val side =
        when {
            w.portrait -> 24.dp
            w.rail -> 19.dp
            else -> 15.dp
        }
    val top =
        if (w.portrait) {
            7.dp
        } else if (w.rail) {
            6.dp
        } else {
            3.dp
        }
    val bottom =
        when {
            w.portrait -> 23.dp
            w.low -> 13.dp
            w.rail -> 19.dp
            w.short -> 11.dp
            else -> 15.dp
        }
    Glass(Modifier.fillMaxWidth(), if (w.portrait) 34.dp else 31.dp, Finish.Route) {
        Column(Modifier.padding(horizontal = side).padding(top = top, bottom = bottom)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (w.portrait && CardGroup.Profiles !in data.dash.visibleCards) {
                    Box(Modifier.weight(1f)) { ProfileButton(ui, data, h) }
                    Box(Modifier.width(1.dp).height(h / 2).background(scene.line))
                }
                Row(
                    Modifier
                        .weight(1f)
                        .height(h)
                        .revealOnChange(node?.tag to data.mode, 380, 6)
                        .tap { ui.navigate(1) }
                        .padding(start = if (w.portrait) 20.dp else 4.dp, end = if (w.portrait) 0.dp else 4.dp),
                    Arrangement.spacedBy(if (w.portrait && w.width <= 690.dp) 8.dp else 13.dp),
                    Alignment.CenterVertically,
                ) {
                    Flag(if (direct) null else node)
                    Column(Modifier.weight(1f)) {
                        if (w.portrait) Label("当前节点", 14, scene.sub, 400)
                        Label(
                            if (direct) "直连" else node?.title ?: data.remoteName ?: data.profile?.name ?: "选择配置",
                            if (w.portrait) 18 else 16,
                            weight = 600,
                        )
                        if (!w.portrait) {
                            val type =
                                when {
                                    direct -> "不使用代理"
                                    node == null -> "查看节点"
                                    node.auto -> "自动选择"
                                    else -> "手动选择"
                                }
                            Label((data.remoteName ?: data.profile?.name ?: "未选择") + " · " + type, 13, scene.sub, 400)
                        }
                    }
                    if (!direct && node != null) Latency(node.urlTestDelay, data.testing, w.portrait && w.width <= 690.dp)
                    Mark(Glyph.Next, 17, scene.sub)
                }
            }
            Selector(modes, data.mode, onSelect = actions.mode)
        }
    }
}

@Composable
private fun MiniChart(
    data: Model,
    open: () -> Unit,
) {
    val w = layout
    val height =
        when {
            w.portrait -> Dp.Unspecified
            w.low -> 145.dp
            w.split -> (w.height * .24f).coerceIn(175.dp, 234.dp)
            w.rail -> if (w.height <= 780.dp) 140.dp else 171.dp
            w.short -> 134.dp
            else -> 150.dp
        }
    val chart =
        when {
            w.mediumPortrait -> 64.dp
            w.portrait -> (w.height * .095f).coerceIn(68.dp, 150.dp)
            w.rail -> height - 111.dp
            w.short -> 40.dp
            else -> 52.dp
        }
    val fixed = if (w.portrait) Modifier else Modifier.height(height)
    Glass(Modifier.fillMaxWidth().then(fixed).tap("实时流量", action = open), if (w.portrait) 34.dp else 31.dp, Finish.Route) {
        val top =
            when {
                w.mediumPortrait -> 18.dp
                w.portrait -> 25.dp
                w.rail -> 22.dp
                w.short -> 13.dp
                else -> 18.dp
            }
        Column(
            Modifier
                .fillMaxWidth()
                .padding(
                    horizontal =
                        if (w.portrait) {
                            29.dp
                        } else if (w.rail) {
                            25.dp
                        } else {
                            22.dp
                        },
                ).padding(
                    top = top,
                    bottom =
                        if (w.mediumPortrait) {
                            18.dp
                        } else if (w.portrait) {
                            21.dp
                        } else {
                            0.dp
                        },
                ),
        ) {
            Rates(data, false)
            Spacer(Modifier.height(if (w.portrait) 14.dp else 7.dp))
            Graph(data, chart.value.roundToInt())
        }
    }
}

@Composable
private fun Clock(
    start: Long?,
    shadow: Shadow,
) {
    var seconds by remember(start) { mutableLongStateOf(0) }
    LaunchedEffect(start) {
        if (start != null) {
            while (true) {
                seconds = ((System.currentTimeMillis() - start) / 1000).coerceAtLeast(0)
                delay(1000)
            }
        }
    }
    Label(
        String.format(Locale.ROOT, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60),
        if (layout.portrait) {
            21
        } else if (layout.rail) {
            20
        } else {
            17
        },
        Color.White,
        tracking = 1.3f,
        shadow = shadow,
    )
}

private val GroupItem.auto get() = type == "urltest"
private val GroupItem.title get() = if (tag == SubscriptionConfig.AUTO) "自动选择" else tag.removePrefix("Sub · ")
private val regions =
    listOf(
        "香港|Hong Kong|🇭🇰|\\bHK" to "🇭🇰",
        "日本|东京|大阪|Japan|Tokyo|🇯🇵|\\bJP" to "🇯🇵",
        "新加坡|Singapore|🇸🇬|\\bSG" to "🇸🇬",
        "美国|洛杉矶|United States|🇺🇸|\\bUS" to "🇺🇸",
        "英国|伦敦|London|🇬🇧|\\bUK" to "🇬🇧",
        "台湾|台北|Taiwan|🇹🇼|\\bTW" to "🇹🇼",
        "韩国|首尔|Korea|🇰🇷|\\bKR" to "🇰🇷",
    ).map { Regex(it.first, RegexOption.IGNORE_CASE) to it.second }

@Composable
private fun Flag(
    item: GroupItem?,
    diameter: Int = 38,
) {
    val flag = remember(item?.tag) { regions.find { it.first.containsMatchIn(item?.tag.orEmpty()) }?.second }
    Box(
        Modifier.size(diameter.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Color(0xff63c2ff), Color(0xff2768ff)))),
        contentAlignment = Alignment.Center,
    ) {
        if (item?.auto == true || flag == null) {
            Mark(if (item?.auto == true) Glyph.Smart else Glyph.Nodes, 22, Color.White)
        } else if (flag in prototypeFlags) {
            RegionIcon(flag)
        } else {
            Box(Modifier.requiredSize(64.dp), contentAlignment = Alignment.Center) {
                Label(flag, 48, modifier = Modifier.graphicsLayer { scaleY = 1.3f })
            }
        }
    }
}

@Composable
private fun Latency(
    delay: Int,
    testing: Boolean,
    compact: Boolean = false,
) {
    val color = if (delay > 120 || delay < 0) (if (scene.light) Color(0xffffd990) else Color(0xff8f4008)) else scene.green
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        if (!compact) {
            Canvas(Modifier.size(16.dp, 15.dp)) {
                for (i in 0..3) {
                    val x = (i * 4.3f + 1.3f).dp.toPx()
                    drawLine(
                        color.copy(
                            alpha =
                                if (delay > 120 &&
                                    i == 3
                                ) {
                                    .25f
                                } else {
                                    1f
                                },
                        ),
                        Offset(x, (11 - 3 * i).dp.toPx()),
                        Offset(x, 14.dp.toPx()),
                        2.6.dp.toPx(),
                        StrokeCap.Round,
                    )
                }
            }
        }
        Label(
            when {
                testing -> "测速中"
                delay < 0 -> "超时"
                delay == 0 -> "—"
                else -> "$delay ms"
            },
            if (layout.tablet) 15 else 13,
            color,
            600,
        )
    }
}

@Composable
internal fun Nodes(
    ui: Controls,
    data: Model,
    actions: Actions,
) {
    if (data.empty) return Empty(ui, true)
    val bg = scene
    val group = data.group
    val query = ui.query.trim()
    val all =
        remember(group, query, ui.sorted) {
            val found =
                group?.items.orEmpty().filter {
                    (!it.auto || query.isNotEmpty()) && (it.title.contains(query, true) || it.displayType.contains(query, true))
                }
            if (ui.sorted) found.sortedBy { if (it.urlTestDelay <= 0) Int.MAX_VALUE else it.urlTestDelay } else found
        }

    val w = layout
    val pad = if (w.portrait) 24.dp else 18.dp

    @Composable fun node(
        item: GroupItem,
        grid: Boolean = false,
    ) {
        val bg = scene
        val selected = group?.selected == item.tag
        Row(
            Modifier
                .fillMaxWidth()
                .height(
                    if (grid) {
                        82.dp
                    } else if (w.rail) {
                        74.dp
                    } else {
                        w.item
                    },
                ).tap(hold = { actions.testNode(item.tag) }) { actions.select(item.tag) },
            Arrangement.spacedBy(13.dp),
            Alignment.CenterVertically,
        ) {
            Flag(item, 36)
            Column(Modifier.weight(1f)) {
                Label(item.title, if (w.tablet) 17 else 16, if (selected) bg.blue else bg.ink, 600)
                Label(if (item.auto) "优先使用低延迟节点" else item.displayType, if (w.tablet) 13 else 12, bg.sub, 400)
            }
            Latency(item.urlTestDelay, data.testing)
            if (selected) Mark(Glyph.Check, 19, bg.blue, 2.5f)
        }
    }
    val columns = if (w.split) 2 else 1
    val groups = remember(all, columns) { all.chunked(10 * columns) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = w.gutter, end = w.gutter, top = w.top, bottom = w.foot)) {
        item {
            Glass(Modifier.fillMaxWidth().height(if (w.portrait) 56.dp else 48.dp), 29.dp) {
                val bg = scene
                Row(Modifier.fillMaxSize().padding(horizontal = 17.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
                    Mark(Glyph.Search, 20, bg.sub)
                    BasicTextField(
                        ui.query,
                        { ui.query = it },
                        Modifier.weight(1f),
                        singleLine = true,
                        textStyle = TextStyle(color = bg.ink, fontSize = 15.sp),
                        cursorBrush = SolidColor(bg.blue),
                    ) { input ->
                        if (ui.query.isEmpty()) Label("搜索节点或地区", 15, bg.sub, 400)
                        input()
                    }
                    if (ui.query.isNotEmpty()) Mark(Glyph.Close, 18, bg.sub, modifier = Modifier.tap("清空搜索") { ui.query = "" })
                }
            }
            Spacer(Modifier.height(if (w.tablet) 23.dp else 20.dp))
            Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 10.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Label("策略组", 14)
                Link(data.group?.tag ?: "查看全部", Glyph.Chev) { ui.open(Page.Groups) }
            }
            if (query.isEmpty()) {
                group?.items?.firstOrNull { it.auto }?.let {
                    Glass(
                        Modifier.fillMaxWidth(),
                        finish = Finish.List,
                    ) { Box(Modifier.padding(horizontal = pad, vertical = 2.dp)) { node(it) } }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(
                    if (w.portrait) {
                        70.dp
                    } else if (w.split) {
                        62.dp
                    } else {
                        48.dp
                    },
                ),
                Arrangement.SpaceBetween,
                Alignment.CenterVertically,
            ) {
                Label("全部节点 · ${all.size}", 14)
                Row(
                    Modifier
                        .background(bg.milk, CircleShape)
                        .tap {
                            ui.sorted = !ui.sorted
                        }.padding(if (w.tablet) 14.dp else 10.dp, if (w.tablet) 8.dp else 5.dp),
                    Arrangement.spacedBy(4.dp),
                    Alignment.CenterVertically,
                ) {
                    Mark(Glyph.Sort, 16, bg.blue)
                    Label(if (ui.sorted) "按延迟" else "默认排序", 14, bg.blue, 600)
                }
            }
        }
        if (all.isEmpty()) {
            item {
                Glass(Modifier.fillMaxWidth(), finish = Finish.List) {
                    Box(Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
                        Label(if (group == null) "当前配置没有可用的选择组" else "没有匹配的节点", 14, bg.sub)
                    }
                }
            }
        }
        itemsIndexed(groups) { index, items ->
            Glass(Modifier.fillMaxWidth().padding(top = if (index > 0) 8.dp else 0.dp), finish = Finish.List) {
                Column(Modifier.padding(horizontal = if (w.split) 24.dp else pad, vertical = 2.dp)) {
                    items.chunked(columns).forEachIndexed { row, cells ->
                        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(36.dp)) {
                            repeat(columns) { column ->
                                Column(Modifier.weight(1f)) {
                                    cells.getOrNull(column)?.let {
                                        if (row > 0) Rule(50)
                                        node(it, w.split)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun Empty(
    ui: Controls,
    nodes: Boolean,
) {
    val w = layout
    val top =
        w.top +
            when {
                w.portrait -> (w.height * .18f).coerceIn(24.dp, 250.dp)
                w.rail -> (w.height * .18f).coerceIn(20.dp, 200.dp)
                else -> 85.dp
            }
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
        Glass(
            Modifier
                .padding(horizontal = w.gutter)
                .padding(top = top, bottom = w.foot)
                .widthIn(max = if (w.portrait) 480.dp else 430.dp)
                .fillMaxWidth(),
            finish = Finish.Blank,
        ) {
            Column(
                Modifier.padding(start = 22.dp, end = 22.dp, top = 32.dp, bottom = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val disk = Brush.linearGradient(listOf(Color(0xff63c2ff), Color(0xff2768ff)))
                Box(Modifier.size(60.dp).background(disk, CircleShape), contentAlignment = Alignment.Center) {
                    Mark(if (nodes) Glyph.Nodes else Glyph.Activity, 30, Color.White)
                }
                Label(if (nodes) "暂无节点" else "暂无网络活动", 18, weight = 600, modifier = Modifier.padding(top = 14.dp))
                Label(
                    if (nodes) "添加订阅后，可以在这里选择节点。" else "请先添加配置并启动连接。",
                    14,
                    scene.sub,
                    400,
                    Modifier.padding(top = 12.dp, bottom = 22.dp),
                    2,
                )
                Primary("添加订阅", Glyph.Plus) { ui.add() }
            }
        }
    }
}
