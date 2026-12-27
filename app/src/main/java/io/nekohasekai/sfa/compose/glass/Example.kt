package io.nekohasekai.sfa.compose.glass

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.AnnotatedString
import androidx.core.graphics.PathParser
import io.nekohasekai.sfa.compose.model.Connection
import io.nekohasekai.sfa.compose.model.Group
import io.nekohasekai.sfa.compose.model.GroupItem
import io.nekohasekai.sfa.compose.model.ProcessInfo
import io.nekohasekai.sfa.compose.screen.dashboard.DashboardUiState
import io.nekohasekai.sfa.compose.screen.dashboard.defaultOrder
import io.nekohasekai.sfa.compose.screen.dashboard.defaultVisible
import io.nekohasekai.sfa.compose.screen.log.LogEntryData
import io.nekohasekai.sfa.compose.screen.log.LogLevel
import io.nekohasekai.sfa.compose.screen.log.ProcessedLogEntry
import io.nekohasekai.sfa.constant.Status
import io.nekohasekai.sfa.database.Profile
import kotlinx.coroutines.delay

internal val exampleApps =
    listOf(
        AppFlow("YouTube", "youtube.com:443", "TCP", "香港 01", "1.26 GB"),
        AppFlow("Telegram", "telegram.org:443", "TCP", "香港 01", "426 MB"),
        AppFlow("Chrome", "google.com:443", "TCP", "香港 01", "153 MB"),
    )

internal data class ExampleConnection(
    val record: Connection,
    val sent: String,
    val received: String,
    val total: String,
)

internal fun exampleConnection(
    ui: Controls,
    data: Model,
): ExampleConnection? {
    val i = exampleApps.indexOfFirst { it.name == ui.connectionId }
    if (i < 0) return null
    val app = exampleApps[i]
    val pkg = listOf("com.google.android.youtube", "org.telegram.messenger", "com.android.chrome")[i]
    val uid = 10128 + i * 7 % 17
    val out = if (data.mode == 2) "直连" else data.group?.selected ?: app.outbound
    val start =
        java.util.Calendar
            .getInstance()
            .apply {
                set(java.util.Calendar.HOUR_OF_DAY, 9)
                set(java.util.Calendar.MINUTE, 40)
                set(java.util.Calendar.SECOND, 1)
            }.timeInMillis
    val connection =
        Connection(
            id = app.name,
            inbound = "tun-in",
            inboundType = "tun",
            ipVersion = 4,
            network = "TCP",
            source = "192.0.2.8:51204",
            destination = "198.51.100.7:443",
            domain = app.host.substringBefore(":"),
            displayDestination = app.host,
            protocolName = "TLS",
            user = "",
            fromOutbound = "",
            createdAt = start,
            closedAt = if (app.name in ui.closedExamples) start + 66000L else null,
            upload = 0,
            download = 0,
            uploadTotal = 0,
            downloadTotal = 0,
            rule = "默认路由",
            outbound = out,
            outboundType = if (data.mode == 2) "direct" else "selector",
            chain = listOfNotNull(data.group?.tag, out),
            processInfo = ProcessInfo(2115L + i, uid, "u0_a${uid - 10000}", "/data/app/$pkg", listOf(pkg)),
        )
    return ExampleConnection(connection, listOf("18 MB", "12 MB", "9 MB")[i], listOf("1.24 GB", "414 MB", "144 MB")[i], app.amount)
}

// The example URL never reaches the HTTP client. These controls are independent
// of the service and cannot change a profile, start a VPN, or run a network test.
@Composable
internal fun exampleState(
    ui: Controls,
    real: Actions,
): Pair<Model, Actions> {
    val profile = remember { Profile(1, name = "日常订阅") }
    var delta by remember { mutableIntStateOf(0) }
    val group =
        remember(ui.demoSelected, delta) {
            val names = listOf("香港 01", "香港 02", "日本 · 东京", "新加坡 01", "美国 · 洛杉矶", "英国 · 伦敦", "日本 · 大阪", "新加坡 02", "自动选择")
            val cities = listOf("Hong Kong", "Hong Kong", "Tokyo", "Singapore", "Los Angeles", "London", "Osaka", "Singapore", "Auto")
            val ms = listOf(26, 32, 48, 65, 156, 205, 58, 78, 26)
            val items =
                names.mapIndexed { i, name ->
                    val type = listOf("VLESS", "Trojan", "Hysteria 2")[i % 3]
                    GroupItem(name, if (i == 8) "urltest" else type, cities[i] + " · " + type, 0, ms[i] + delta)
                }
            Group("手动选择", "selector", "Selector", true, names[ui.demoSelected], false, items)
        }
    LaunchedEffect(ui.demoStatus) {
        when (ui.demoStatus) {
            Status.Starting -> {
                delay(750)
                ui.demoStart = System.currentTimeMillis()
                ui.demoStatus = Status.Started
            }

            Status.Stopping -> {
                delay(750)
                ui.demoStatus = Status.Stopped
            }

            else -> {}
        }
    }
    LaunchedEffect(ui.demoTest) {
        if (ui.demoTest) {
            delay(950)
            delta = (delta + 3) % 7
            ui.demoTest = false
        }
    }
    val active = ui.demoStatus == Status.Started
    var cardOrder by remember { mutableStateOf(defaultOrder) }
    var visible by remember { mutableStateOf(defaultVisible) }
    var proxy by remember { mutableStateOf(false) }
    val dash =
        DashboardUiState(
            serviceStatus = ui.demoStatus,
            profiles = listOf(profile),
            selectedProfileId = 1,
            serviceStartTime = ui.demoStart,
            selectedClashMode = modes[ui.demoMode],
            downlink = if (active) "6.82 MB/s" else "0 MB/s",
            uplink = if (active) "328 KB/s" else "0 KB/s",
            downlinkTotal = "1.84 GB",
            uplinkTotal = "126 MB",
            connectionsIn = "3",
            connectionsOut = "4",
            connectionsCount = 3,
            memory = "43 MB",
            goroutines = "86",
            cardOrder = cardOrder,
            visibleCards = visible,
            systemProxyVisible = active,
            systemProxyEnabled = proxy,
        )
    val range = if (ui.tab == 2) ui.range else 0
    val history =
        remember(range) {
            exampleHistory.indices.map { i -> exampleHistory[(i * (range + 1) + range * 11) % exampleHistory.size] }
        }
    val automatic = group.copy(tag = "自动选择", type = "urltest", selectable = false, isExpand = true, items = group.items.take(8))
    val model =
        Model(
            dash,
            if (ui.selectedGroup ==
                automatic.tag
            ) {
                automatic
            } else {
                group
            },
            ui.demoTest,
            vpn = ui.demoVpn,
            history = history,
            groups = listOf(automatic, group),
        )
    return Pair(
        model,
        real.copy(
            power = { ui.demoStatus = if (active) Status.Stopping else Status.Starting },
            mode = { ui.demoMode = it },
            test = { ui.demoTest = true },
            select = { tag ->
                if (ui.selectedGroup == automatic.tag) {
                    ui.notice("这个策略组由内核自动选择节点。")
                } else {
                    ui.demoSelected = group.items.indexOfFirst { it.tag == tag }
                    if (ui.demoMode == 2) ui.demoMode = 0
                    ui.navigate(0)
                }
            },
            profile = {},
            edit = {},
            pickInGroup = { _, tag -> ui.demoSelected = group.items.indexOfFirst { it.tag == tag }.coerceAtLeast(0) },
            testNode = { ui.demoTest = true },
            testGroup = { ui.demoTest = true },
            expand = {},
            proxy = { proxy = it },
            createLocal = {},
            openRoute = { ui.notice("退出示例后可使用此功能") },
            delete = {},
            toggleCard = { visible = if (it in visible) visible - it else visible + it },
            reorder = { cardOrder = it },
            resetOrder = {
                cardOrder = defaultOrder
                visible = defaultVisible
            },
            move = { _, _ -> },
            create = {},
            transfers = null,
            refresh = {},
        ),
    )
}

private val exampleHistory =
    listOf(
        12f to 5f,
        17f to 8f,
        14f to 9f,
        20f to 8f,
        18f to 14f,
        38f to 9f,
        22f to 15f,
        28f to 11f,
        24f to 8f,
        33f to 18f,
        31f to 9f,
        64f to 15f,
        54f to 20f,
        78f to 13f,
        33f to 8f,
        25f to 8f,
        29f to 12f,
        20f to 9f,
        39f to 18f,
        26f to 10f,
        22f to 14f,
        29f to 12f,
        35f to 19f,
        69f to 15f,
        48f to 23f,
        55f to 17f,
        34f to 14f,
        41f to 27f,
        37f to 18f,
        80f to 13f,
        95f to 15f,
        66f to 18f,
        72f to 25f,
        32f to 18f,
        27f to 9f,
        34f to 12f,
        22f to 16f,
        24f to 22f,
        40f to 15f,
        48f to 9f,
        46f to 17f,
        36f to 10f,
        44f to 16f,
        29f to 21f,
        38f to 13f,
        31f to 22f,
        59f to 17f,
        70f to 28f,
        42f to 18f,
        57f to 22f,
        35f to 15f,
        34f to 14f,
        24f to 8f,
        29f to 14f,
        25f to 8f,
        38f to 17f,
        51f to 14f,
        28f to 12f,
        39f to 9f,
        26f to 8f,
        33f to 18f,
        70f to 15f,
        48f to 28f,
        58f to 19f,
        37f to 16f,
        34f to 13f,
        43f to 9f,
        31f to 17f,
        25f to 13f,
        28f to 17f,
        22f to 14f,
        38f to 12f,
        30f to 15f,
        35f to 14f,
        52f to 19f,
        39f to 24f,
        45f to 14f,
        31f to 16f,
        35f to 14f,
        33f to 15f,
    )

// These 36 × 36 marks belong only to the three fixtures in the prototype.
// Live rows resolve the installed app through PackageManager.
@Composable
internal fun ExampleIcon(name: String) {
    val paths =
        remember(name) {
            when (name) {
                "YouTube" -> listOf("M15 13v10l9-5Z")
                "Telegram" -> listOf("M7 17 28 9l-4 19-8-6 8-9-11 8Z")
                else -> listOf("M18 18h16A16 16 0 0 1 11 32Z", "M18 18 11 32A16 16 0 0 1 4 10L13 24Z")
            }.map { PathParser.createPathFromPathData(it).asComposePath() }
        }
    Canvas(Modifier.fillMaxSize()) {
        scale(size.width / 36f, pivot = Offset.Zero) {
            val pivot = Offset(18f, 18f)
            when (name) {
                "YouTube" -> {
                    drawRoundRect(Color.Red, Offset(3f, 8f), Size(30f, 20f), CornerRadius(6f))
                    drawPath(paths.first(), Color.White)
                }

                "Telegram" -> {
                    drawCircle(Color(0xff29a7e3), 18f, pivot)
                    drawPath(paths.first(), Color.White)
                }

                else -> {
                    drawCircle(Color(0xffef443b), 16f, pivot)
                    drawPath(paths.first(), Color(0xfff9be16))
                    drawPath(paths.last(), Color(0xff1ba865))
                    drawCircle(Color.White, 8f, pivot)
                    drawCircle(Color(0xff388af5), 6f, pivot)
                }
            }
        }
    }
}

internal val exampleLogs by lazy {
    val clock =
        java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 9)
            set(java.util.Calendar.MINUTE, 40)
            set(java.util.Calendar.SECOND, 59)
        }
    listOf(
        "INFO  outbound · youtube.com:443",
        "DEBUG  dns · google.com A 192.0.2.10",
        "INFO  router · telegram.org",
        "INFO  inbound · tun",
        "DEBUG  dns · cache hit",
        "INFO  network · wlan0",
        "INFO  KinRoute started",
    ).mapIndexed { index, message ->
        ProcessedLogEntry(
            index.toLong(),
            LogEntryData(LogLevel.valueOf(message.substringBefore(" ")), message),
            AnnotatedString(message),
            clock.timeInMillis - index * 7000L,
        )
    }
}
