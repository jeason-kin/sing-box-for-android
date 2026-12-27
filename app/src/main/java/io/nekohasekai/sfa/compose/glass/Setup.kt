package io.nekohasekai.sfa.compose.glass

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.*
import io.nekohasekai.sfa.constant.Status
import io.nekohasekai.sfa.ktx.launchCustomTab
import kotlinx.coroutines.delay
import java.net.URI

@Composable
internal fun Link(
    title: String,
    glyph: Glyph? = Glyph.Next,
    click: () -> Unit,
) {
    Row(Modifier.tap(action = click), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        Label(title, 14, scene.blue, 600)
        if (glyph != null) Mark(glyph, 15, scene.blue)
    }
}

@Composable
internal fun Toggle(on: Boolean) {
    val x by animateDpAsState(if (on) 20.dp else 0.dp, spring(.59f, 420f))
    Box(
        Modifier
            .size(47.dp, 27.dp)
            .semantics {
                role = Role.Switch
                stateDescription = if (on) "开启" else "关闭"
            }.background(if (on) Color(0xff2181ff) else scene.soft, CircleShape)
            .padding(3.dp),
    ) {
        Box(Modifier.offset(x = x).size(21.dp).background(Color.White, CircleShape))
    }
}

@Composable
private fun TailscaleLogo(side: Int = 36) {
    val ink = scene.ink
    Canvas(Modifier.size(side.dp)) {
        val step = size.width * .29f
        for (i in 0..8) {
            val p = center + Offset((i % 3 - 1) * step, (i / 3 - 1) * step)
            drawCircle(if (i in 3..5 || i == 7) ink else ink.copy(.27f), size.width * .103f, p)
        }
    }
}

@Composable
private fun Badge(state: String) {
    val color =
        when (state) {
            "已认证", "已认证 · 演示" -> scene.green
            "等待认证" -> if (scene.dark) Color(0xffffce69) else Color(0xff914f02)
            else -> scene.sub
        }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(7.dp).background(color, CircleShape))
        Label(state, 13, color, 400)
    }
}

private fun Model.authState() =
    when {
        endpoint?.backendState == "Running" -> "已认证"
        !endpoint?.authURL.isNullOrBlank() -> "等待认证"
        else -> "未登录"
    }

@Composable
internal fun TailscaleRow(
    data: Model,
    height: Int,
    click: () -> Unit,
) {
    val state = data.authState()
    Row(Modifier.fillMaxWidth().height(height.dp).tap(action = click), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) {
        TailscaleLogo()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Label("Tailscale", 17, weight = 600)
            Badge(state)
        }
        Link(if (state == "已认证") "查看" else "去认证", click = click)
    }
}

@Composable
private fun Field(
    title: String,
    hint: String,
    value: String,
    url: Boolean = true,
    change: (String) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 10.dp)) {
        Label(title, 14, weight = 600, modifier = Modifier.height(22.dp))
        BasicTextField(
            value,
            change,
            Modifier.fillMaxWidth().height(40.dp).semantics { contentDescription = title },
            textStyle = TextStyle(color = scene.ink, fontSize = 16.sp),
            keyboardOptions = KeyboardOptions(keyboardType = if (url) KeyboardType.Uri else KeyboardType.Text),
            cursorBrush = SolidColor(scene.blue),
            singleLine = true,
        ) { input ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) Label(hint, 16, scene.sub.copy(.84f), 400)
                input()
            }
        }
    }
}

@Composable
private fun SetupBody(content: @Composable ColumnScope.() -> Unit) {
    val short = LocalShort.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(horizontal = if (short) 16.dp else 20.dp)
                .padding(top = if (short) 8.dp else 18.dp, bottom = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
    }
}

internal fun subscriptionHost(url: String): String? =
    runCatching {
        val uri = URI(url)
        require(uri.scheme.equals("https", true) && uri.userInfo == null && !uri.host.isNullOrBlank())
        uri.host
    }.getOrNull()

@Composable
internal fun AddPage(
    ui: Controls,
    model: Model,
    actions: Actions,
) = SetupBody {
    val bg = scene
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 6.dp).padding(top = 3.dp, bottom = 19.dp),
        Arrangement.SpaceBetween,
        Alignment.CenterVertically,
    ) {
        Label("添加订阅", 29, weight = 600, tracking = -.8f)
        Label(
            "填入示例",
            14,
            bg.blue,
            600,
            Modifier
                .background(bg.milk, CircleShape)
                .border(1.dp, bg.edge, CircleShape)
                .tap { ui.add(true) }
                .padding(12.dp, 7.dp),
        )
    }
    Glass(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 1.dp)) {
            Field("配置名称", "选填，例如日常订阅", ui.name, false) { ui.name = it.take(40) }
            Rule()
            Field("订阅地址", "https://…", ui.url) {
                ui.url = it
                ui.error = ""
            }
            if (ui.error.isNotBlank()) Label(ui.error, 13, if (bg.dark) Color(0xffffb8bd) else Color(0xff9d1424), lines = 3)
            Rule()
            Row(Modifier.fillMaxWidth().height(66.dp).tap { ui.auto = !ui.auto }, Arrangement.spacedBy(13.dp), Alignment.CenterVertically) {
                Label("自动更新", 14, modifier = Modifier.weight(1f))
                Label(if (ui.auto) "每 24 小时" else "手动", 13, bg.sub, 400)
                Toggle(ui.auto)
            }
        }
    }
    Label(
        "设备认证 · 可选",
        14,
        modifier = Modifier.fillMaxWidth().padding(start = 10.dp, top = if (LocalShort.current) 16.dp else 26.dp, bottom = 10.dp),
    )
    Glass(Modifier.fillMaxWidth()) {
        Box(Modifier.padding(horizontal = 20.dp, vertical = 1.dp)) { TailscaleRow(model, 78, ui::auth) }
    }
    Label(
        "普通订阅可直接保存。使用 Tailscale 时，可在这里登录并认证设备。",
        13,
        bg.sub,
        400,
        Modifier
            .fillMaxWidth()
            .padding(
                top = 10.dp,
            ).background(if (bg.dark) Color.Transparent else Color(0x6bf1f9ff), RoundedCornerShape(19.dp))
            .padding(14.dp, 12.dp),
        lines = 4,
    )
    Spacer(Modifier.weight(1f).heightIn(min = 16.dp))
    Primary(if (model.saving) "正在保存…" else "保存配置") {
        val url = ui.url.trim()
        val host = subscriptionHost(url)
        when {
            model.saving -> {}

            url == EXAMPLE && model.dash.serviceStatus != Status.Stopped && !ui.sample -> {
                ui.error = "请先断开真实连接再试用示例。"
            }

            url == EXAMPLE -> {
                ui.demoStatus = Status.Stopped
                ui.demoMode = 0
                ui.demoSelected = 0
                ui.demoTest = false
                ui.sample = true
                ui.saved()
            }

            host == null -> {
                ui.error = "请输入完整的 HTTPS 订阅地址。"
            }

            else -> {
                actions.save(ui.name.trim().ifEmpty { host }, url, ui.auto)
            }
        }
    }
    Label("订阅由本机下载。示例只供预览，不会保存。", 12, bg.sub, 400, Modifier.padding(top = 11.dp), 2)
}

internal fun validLogin(url: String) = Regex("https://login[.]tailscale[.]com/(a/[A-Za-z0-9_-]+/?)?").matches(url)

@Composable
internal fun AuthPage(
    ui: Controls,
    model: Model,
) = SetupBody {
    val bg = scene
    val context = LocalContext.current
    var error by remember { mutableStateOf("") }
    var demo by remember { mutableIntStateOf(0) }
    val status = model.authState()
    val verified = status == "已认证"
    LaunchedEffect(demo) {
        if (demo == 1) {
            delay(1050)
            demo = 2
        }
    }
    Spacer(Modifier.height(if (LocalShort.current) 5.dp else 18.dp))
    Glass(Modifier.size(if (LocalShort.current) 78.dp else 94.dp), 32.dp) {
        Box(Modifier.align(Alignment.Center)) { TailscaleLogo(62) }
    }
    Label("设备认证", 29, weight = 600, modifier = Modifier.padding(top = 17.dp, bottom = 10.dp))
    val pill = Modifier.background(if (bg.dark) Color(0x66061532) else Color(0xa3f4fbff), CircleShape).border(1.dp, bg.edge, CircleShape)
    Box(pill.padding(17.dp, 10.dp)) {
        Badge(
            when {
                verified -> status
                demo == 1 -> "演示认证中"
                demo == 2 -> "已认证 · 演示"
                ui.waiting -> "等待认证"
                else -> status
            },
        )
    }
    Spacer(Modifier.height(if (LocalShort.current) 20.dp else 35.dp))
    Glass(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(21.dp)) {
            Label(
                when {
                    verified -> "设备已认证"
                    demo == 2 -> "已完成模拟认证"
                    demo == 1 -> "正在模拟设备授权"
                    ui.waiting -> "等待浏览器认证"
                    else -> "登录 Tailscale"
                },
                18,
                weight = 600,
            )
            Label(
                when {
                    verified -> model.endpoint?.networkName.orEmpty()
                    demo != 0 -> "这是演示状态，没有登录真实账号或将设备加入网络。"
                    ui.waiting -> "请在浏览器中完成登录。启动含 Tailscale 的配置后，将从内核读取设备状态。"
                    else -> "可直接打开官网登录。要授权具体设备，请填入该设备生成的认证链接。"
                },
                14,
                bg.sub,
                400,
                Modifier.padding(top = 10.dp, bottom = 20.dp),
                5,
            )
            if (verified || demo == 2) {
                Primary("返回配置") { ui.back() }
            } else if (demo == 0) {
                Rule()
                val deviceUrl = model.endpoint?.authURL.orEmpty()
                Field("设备认证链接  选填", if (deviceUrl.isNotBlank()) "使用内核提供的认证链接" else "https://login.tailscale.com/a/…", ui.device) {
                    ui.device = it
                    error = ""
                }
                if (error.isNotEmpty()) Label(error, 13, Color(0xffa33228), lines = 2)
                Spacer(Modifier.height(8.dp))
                Primary(
                    if (ui.waiting) {
                        "重新打开认证页"
                    } else if (ui.device.isBlank() &&
                        deviceUrl.isEmpty()
                    ) {
                        "前往官网登录"
                    } else {
                        "跳转设备认证"
                    },
                    Glyph.External,
                ) {
                    val url = ui.device.trim().ifEmpty { deviceUrl.ifEmpty { "https://login.tailscale.com/" } }
                    if (!validLogin(url)) {
                        error = "请填写有效的 Tailscale 设备认证链接。"
                    } else {
                        runCatching {
                            context.launchCustomTab(url)
                            ui.waiting = true
                            ui.device = ""
                        }.onFailure { error = "无法打开浏览器" }
                    }
                }
            }
        }
    }
    Spacer(Modifier.weight(1f).heightIn(min = 16.dp))
    if (!verified) {
        Box(
            pill.fillMaxWidth().height(52.dp).tap {
                if (demo > 0 || ui.waiting) {
                    demo = 0
                    ui.waiting = false
                } else {
                    demo = 1
                }
            },
            contentAlignment = Alignment.Center,
        ) {
            Label(
                if (demo == 2) {
                    "重置演示状态"
                } else if (demo == 1 || ui.waiting) {
                    "取消等待"
                } else {
                    "演示认证流程"
                },
                16,
                bg.blue,
                600,
            )
        }
    }
}
