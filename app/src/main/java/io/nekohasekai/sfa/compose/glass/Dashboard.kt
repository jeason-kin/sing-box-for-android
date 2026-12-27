package io.nekohasekai.sfa.compose.glass

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.*
import io.nekohasekai.sfa.compose.model.GroupItem
import io.nekohasekai.sfa.constant.Status
import io.nekohasekai.sfa.subscription.SubscriptionConfig
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
internal fun Home(
    ui: Controls,
    data: Model,
    actions: Actions,
) {
    val welcome = data.dash.profiles.isEmpty()
    val short = LocalShort.current
    val narrow = LocalConfiguration.current.screenWidthDp <= 360
    val busy = data.dash.serviceStatus in listOf(Status.Starting, Status.Stopping)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val h = maxHeight + (if (short) 62.dp else 72.dp)
        val compact = h <= 707.dp
        val ball = (h * .18f).coerceIn(126.dp, 175.dp)
        val minHero = if (welcome) ball + (if (short) 125.dp else 165.dp) else ball + (if (short) 90.dp else 111.dp)
        val cardHeight =
            if (welcome) {
                if (compact) {
                    160.dp
                } else if (short) {
                    192.dp
                } else {
                    221.dp
                }
            } else if (short) {
                270.dp
            } else {
                303.dp
            }
        val gap = if (short) 11.dp else 14.dp
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = if (narrow) 12.dp else 18.dp)
                .padding(bottom = 102.dp),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            val hero = (this@BoxWithConstraints.maxHeight - cardHeight - 102.dp - gap).coerceAtLeast(minHero)
            Column(
                Modifier
                    .fillMaxWidth()
                    .height(hero)
                    .drawBehind {
                        val radius = size.width / 2 + 18.dp.toPx()
                        val focus = Offset(center.x, size.height * .814f)
                        val shade = Brush.radialGradient(listOf(Color(0x4d002e60), Color.Transparent), focus, radius)
                        scale(1f, .336f * size.height / radius, focus) { drawCircle(shade, radius, focus) }
                    }.padding(
                        top =
                            if (!welcome) {
                                4.dp
                            } else if (compact) {
                                10.dp
                            } else if (short) {
                                34.dp
                            } else {
                                (h * .07f).coerceIn(22.dp, 65.dp) + 4.dp
                            },
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement =
                    Arrangement.spacedBy(
                        if (welcome) {
                            (
                                if (compact) {
                                    13.dp
                                } else if (short) {
                                    19.dp
                                } else {
                                    25.dp
                                }
                            )
                        } else if (short) {
                            10.dp
                        } else {
                            24.dp
                        },
                        if (welcome) Alignment.Top else Alignment.CenterVertically,
                    ),
            ) {
                Orb(welcome, data.online, busy, ball) { if (welcome) ui.add() else actions.power() }
                val shadow = Shadow(Color(0xb5002e65), Offset(0f, 3f), 11f)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!welcome) {
                            Box(
                                Modifier.size(9.dp).background(
                                    when {
                                        busy -> Color(0xffffdb8c)
                                        data.online -> Color(0xff68ffcd)
                                        else -> Color(0xffe1e8f8)
                                    },
                                    CircleShape,
                                ),
                            )
                        }
                        Label(
                            if (welcome) {
                                "尚未添加配置"
                            } else {
                                when (data.dash.serviceStatus) {
                                    Status.Started -> "已连接"
                                    Status.Starting -> "连接中"
                                    Status.Stopping -> "断开中"
                                    Status.Stopped -> "未连接"
                                }
                            },
                            if (short) 22 else 26,
                            Color.White,
                            600,
                            tracking = 1f,
                            shadow = shadow,
                        )
                    }
                    Spacer(Modifier.height(if (welcome) 4.dp else 3.dp))
                    if (welcome) {
                        Label("添加订阅后即可选择节点", 14, Color.White, 450, tracking = .35f, shadow = shadow)
                    } else {
                        Clock(if (data.online) data.dash.serviceStartTime else null, shadow)
                    }
                }
            }
            if (welcome) {
                Glass(Modifier.fillMaxWidth()) {
                    Column(
                        Modifier
                            .padding(horizontal = if (short) 17.dp else 21.dp)
                            .padding(top = if (short) 14.dp else 18.dp, bottom = if (short) 4.dp else 9.dp),
                    ) {
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                            Label("配置文件", 18, weight = 600)
                            Link("试用示例") { ui.add(true) }
                        }
                        val space =
                            if (compact) {
                                9.dp
                            } else if (short) {
                                12.dp
                            } else {
                                18.dp
                            }
                        Spacer(Modifier.height(space))
                        Primary("添加订阅", Glyph.Plus, if (compact) 44 else 52) { ui.add() }
                        Spacer(Modifier.height(space))
                        Rule()
                        TailscaleRow(
                            data,
                            if (compact) {
                                60
                            } else if (short) {
                                70
                            } else {
                                78
                            },
                            ui::auth,
                        )
                    }
                }
            } else {
                Glass(Modifier.fillMaxWidth(), finish = Finish.Route) {
                    Column(Modifier.padding(horizontal = 15.dp).padding(top = 3.dp, bottom = if (short) 11.dp else 15.dp)) {
                        val direct = data.mode == 2
                        val node = data.node
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .height(if (short) 66.dp else 76.dp)
                                .tap { ui.navigate(1) }
                                .padding(horizontal = 4.dp),
                            Arrangement.spacedBy(13.dp),
                            Alignment.CenterVertically,
                        ) {
                            Flag(if (direct) null else node)
                            Column(Modifier.weight(1f)) {
                                Label(if (direct) "直连" else node?.title ?: data.profile?.name ?: "选择配置", 16, weight = 600)
                                Label(
                                    (data.profile?.name ?: "未选择") + " · " +
                                        when {
                                            direct -> "不使用代理"
                                            node == null -> "查看节点"
                                            node.auto -> "自动选择"
                                            else -> "手动选择"
                                        },
                                    13,
                                    scene.sub,
                                    400,
                                )
                            }
                            if (!direct && node != null) Latency(node.urlTestDelay, data.testing)
                            Mark(Glyph.Next, 17, scene.sub)
                        }
                        Selector(modes, data.mode, onSelect = actions.mode)
                    }
                }
                Glass(Modifier.fillMaxWidth().height(if (short) 134.dp else 150.dp).tap("实时流量") { ui.navigate(2) }, finish = Finish.Route) {
                    Column(Modifier.fillMaxSize().padding(horizontal = 22.dp).padding(top = if (short) 13.dp else 18.dp)) {
                        Rates(data, false)
                        Spacer(Modifier.height(7.dp))
                        Graph(data, if (short) 40 else 52)
                    }
                }
            }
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
        17,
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
) {
    val color = if (delay > 120 || delay < 0) (if (scene.dark) Color(0xffffd990) else Color(0xff8f4008)) else scene.green
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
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
        Label(
            when {
                testing -> "测速中"
                delay < 0 -> "超时"
                delay == 0 -> "—"
                else -> "$delay ms"
            },
            13,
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
    if (data.dash.profiles.isEmpty()) return Empty(ui, true)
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

    @Composable fun node(item: GroupItem) {
        val selected = group?.selected == item.tag
        Row(
            Modifier.fillMaxWidth().height(72.dp).tap { actions.select(item.tag) },
            Arrangement.spacedBy(13.dp),
            Alignment.CenterVertically,
        ) {
            Flag(item, 36)
            Column(Modifier.weight(1f)) {
                Label(item.title, 16, if (selected) bg.blue else bg.ink, 600)
                Label(if (item.auto) "优先使用低延迟节点" else item.displayType, 12, bg.sub, 400)
            }
            Latency(item.urlTestDelay, data.testing)
            if (selected) Mark(Glyph.Check, 19, bg.blue, 2.5f)
        }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp).padding(top = 10.dp, bottom = 98.dp)) {
        Glass(Modifier.fillMaxWidth().height(48.dp), 29.dp) {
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
        Spacer(Modifier.height(17.dp))
        if (query.isEmpty()) {
            group?.items?.firstOrNull { it.auto }?.let {
                Glass(
                    Modifier.fillMaxWidth(),
                    finish = Finish.List,
                ) { Box(Modifier.padding(horizontal = 18.dp, vertical = 2.dp)) { node(it) } }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 10.dp, end = 6.dp, top = 15.dp, bottom = 5.dp),
            Arrangement.SpaceBetween,
            Alignment.CenterVertically,
        ) {
            Label("全部节点 · ${all.size}", 14)
            Row(
                Modifier.background(bg.milk, CircleShape).tap { ui.sorted = !ui.sorted }.padding(10.dp, 5.dp),
                Arrangement.spacedBy(4.dp),
                Alignment.CenterVertically,
            ) {
                Mark(Glyph.Sort, 16, bg.blue)
                Label(if (ui.sorted) "按延迟" else "默认排序", 14, bg.blue, 600)
            }
        }
        Glass(Modifier.fillMaxWidth(), finish = Finish.List) {
            LazyColumn(Modifier.padding(horizontal = 18.dp), contentPadding = PaddingValues(vertical = 2.dp)) {
                if (all.isEmpty()) {
                    item {
                        Box(Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
                            Label(if (group == null) "当前配置没有可用的选择组" else "没有匹配的节点", 14, bg.sub)
                        }
                    }
                }
                itemsIndexed(all, key = { _, item -> item.tag }) { i, item ->
                    if (i > 0) Rule(50)
                    node(item)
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
    Glass(Modifier.padding(horizontal = 18.dp).padding(top = 95.dp).fillMaxWidth()) {
        Column(Modifier.padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(60.dp).background(scene.blue, CircleShape), contentAlignment = Alignment.Center) {
                Mark(if (nodes) Glyph.Nodes else Glyph.Activity, 30, Color.White)
            }
            Label(if (nodes) "暂无节点" else "暂无网络活动", 18, weight = 600, modifier = Modifier.padding(top = 14.dp))
            Label(if (nodes) "添加订阅后，可以在这里选择节点。" else "请先添加配置并启动连接。", 14, scene.sub, 400, Modifier.padding(vertical = 14.dp), 2)
            Primary("添加订阅", Glyph.Plus) { ui.add() }
        }
    }
}
