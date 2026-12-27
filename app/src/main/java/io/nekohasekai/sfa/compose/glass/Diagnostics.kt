package io.nekohasekai.sfa.compose.glass

import android.net.ConnectivityManager
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import io.nekohasekai.libbox.Libbox
import io.nekohasekai.sfa.compose.screen.tools.*
import io.nekohasekai.sfa.constant.Status
import io.nekohasekai.sfa.utils.RemoteControlManager
import java.net.URI

internal fun validTestAddress(value: String): Boolean =
    runCatching {
        val uri = URI(value.trim())
        uri.scheme?.lowercase() in setOf("http", "https") && !uri.host.isNullOrEmpty() && uri.port != 0 && uri.port <= 65535 &&
            !uri.rawAuthority.endsWith(":")
    }.getOrDefault(false)

internal fun outboundPath(tag: String) = "tools/outbound_picker?selectedOutbound=" + Uri.encode(tag)

@Composable
internal fun NetworkTest(
    nav: NavController,
    status: Status,
    quality: Boolean,
) {
    DetailHeader(if (quality) "网络质量" else "STUN 测试") { nav.navigateUp() }
    val server by RemoteControlManager.remoteServer.collectAsState()
    val connected by RemoteControlManager.isConnected.collectAsState()
    val available = if (server == null) status == Status.Started else connected
    val entry = remember(nav) { requireNotNull(nav.currentBackStackEntry) }
    val selected by entry.savedStateHandle.getStateFlow("selected_outbound", "").collectAsState()
    val ctx = LocalContext.current
    var message by remember { mutableStateOf("") }

    fun pick(tag: String) {
        if (!available) message = "启动连接后可选择出站。" else nav.navigate(outboundPath(tag))
    }

    fun checkRemote(): Boolean {
        if (server != null && !connected) {
            message = "远程连接已中断，请重新连接。"
            return false
        }
        return true
    }
    if (quality) {
        val vm: NetworkQualityViewModel = viewModel()
        val s by vm.uiState.collectAsState()
        LaunchedEffect(available, selected) {
            if (available) vm.selectOutbound(selected) else vm.onVpnDisconnected()
        }
        DisposableEffect(vm) { onDispose { vm.cancelTest() } }
        val done = s.phase >= 0 && s.phase == Libbox.NetworkQualityPhaseDone.toInt()
        val connectivity = remember(ctx) { ctx.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as ConnectivityManager }
        var metered by remember(connectivity) { mutableStateOf(connectivity.isActiveNetworkMetered) }
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { metered = connectivity.isActiveNetworkMetered }
        QualityForm(s, done, metered, vm::updateConfigURL, vm::setMaxRuntime, vm::setHttp3, vm::setSerial, { pick(s.selectedOutbound) }) {
            when {
                s.isRunning -> {
                    vm.cancelTest()
                }

                !validTestAddress(s.configURL) -> {
                    message = "请输入有效的 HTTP 或 HTTPS 测试地址。"
                }

                checkRemote() -> {
                    metered = connectivity.isActiveNetworkMetered
                    vm.requestStartTest(ctx, available)
                }
            }
        }
        if (s.showMeteredWarning) {
            Confirm("按流量计费的网络", "网络质量检测会传输大量数据，是否继续？", "继续检测", vm::dismissMeteredWarning) {
                if (checkRemote()) vm.confirmMeteredStart(available) else vm.dismissMeteredWarning()
            }
        }
    } else {
        val vm: STUNTestViewModel = viewModel()
        val s by vm.uiState.collectAsState()
        LaunchedEffect(available, selected) { if (available) vm.selectOutbound(selected) else vm.onVpnDisconnected() }
        DisposableEffect(vm) { onDispose { vm.cancelTest() } }
        val done = s.phase >= 0 && s.phase == Libbox.STUNPhaseDone.toInt()
        StunForm(s, done, vm::updateServer, { pick(s.selectedOutbound) }) {
            when {
                s.isRunning -> {
                    vm.cancelTest()
                }

                checkRemote() -> {
                    vm.startTest(available)
                }
            }
        }
    }
    if (message.isNotEmpty()) Notice(message) { message = "" }
}

@Composable
internal fun Notice(
    text: String,
    dismiss: () -> Unit,
) {
    DetailDialog(
        dismiss,
        title = { Label("提示", 18, weight = 600) },
        text = { Label(text, 15, lines = Int.MAX_VALUE) },
        confirmButton = { Pill("知道了", dismiss) },
    )
}

@Composable
internal fun Confirm(
    title: String,
    message: String,
    accept: String,
    dismiss: () -> Unit,
    action: () -> Unit,
) {
    DetailDialog(
        dismiss,
        title = { Label(title, 18, weight = 600) },
        text = { Label(message, 15, lines = Int.MAX_VALUE) },
        dismissButton = {
            Pill("取消", dismiss)
            Spacer(Modifier.width(12.dp))
        },
        confirmButton = { Pill(accept, action) },
    )
}

@Composable
private fun TestIntro(
    icon: Glyph,
    running: Boolean,
    done: Boolean,
    description: String,
) {
    Summary(
        icon,
        when {
            running -> "检测中"
            done -> "检测完成"
            else -> "准备检测"
        },
        description,
    )
    if (running) androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 14.dp))
    GroupTitle("检测参数")
}

@Composable
private fun StartTest(
    running: Boolean,
    done: Boolean,
    action: () -> Unit,
) {
    Spacer(Modifier.height(16.dp))
    Primary(
        when {
            running -> "取消检测"
            done -> "重新检测"
            else -> "开始检测"
        },
        onClick = action,
    )
}

@Composable
internal fun QualityForm(
    s: NetworkQualityState,
    done: Boolean,
    metered: Boolean,
    url: (String) -> Unit,
    duration: (MaxRuntimeOption) -> Unit,
    http3: (Boolean) -> Unit,
    serial: (Boolean) -> Unit,
    pick: () -> Unit,
    start: () -> Unit,
) {
    var meterInfo by remember { mutableStateOf(false) }
    if (meterInfo) Notice("计费状态由 Android 提供。使用按流量计费的网络时，开始检测前会再次确认。") { meterInfo = false }
    var options by remember { mutableStateOf(false) }
    DetailBody {
        TestIntro(Glyph.Speed, s.isRunning, done, "检测延迟、上下行带宽和网络响应速度。")
        Section {
            if (s.isRunning) {
                PairLine("测试地址", s.configURL)
            } else {
                FormLine("测试地址", s.configURL, "https://…", change = { url(it.trim()) })
            }
            Rule()
            PairLine("时长", "${s.maxRuntime.seconds} 秒") { if (!s.isRunning) options = true }
            Rule()
            Option("HTTP/3", Glyph.Smart, toggle = s.http3) { if (!s.isRunning) http3(!s.http3) }
            Rule(50)
            Option("串行测试", Glyph.Activity, toggle = s.serial) { if (!s.isRunning) serial(!s.serial) }
            Rule(50)
            Option("按流量计费", Glyph.Nodes, toggle = metered) { meterInfo = true }
            Rule(50)
            Option("出站选择", Glyph.Nodes, s.selectedOutbound.ifBlank { "自动选择" }) { if (!s.isRunning) pick() }
        }
        if (s.phase >= 0) {
            fun result(
                value: String,
                accuracy: Int,
            ): String {
                if (!done) return value
                val label =
                    when (accuracy) {
                        Libbox.NetworkQualityAccuracyHigh.toInt() -> "高"
                        Libbox.NetworkQualityAccuracyMedium.toInt() -> "中"
                        else -> "低"
                    }
                return "$value · 置信度$label"
            }
            Readout(
                "检测结果",
                listOf(
                    "空闲延迟" to "${s.idleLatencyMs} ms",
                    "下行带宽" to result(Libbox.formatBitrate(s.downloadCapacity), s.downloadCapacityAccuracy),
                    "下行 RPM" to result(s.downloadRPM.toString(), s.downloadRPMAccuracy),
                    "上行带宽" to result(Libbox.formatBitrate(s.uploadCapacity), s.uploadCapacityAccuracy),
                    "上行 RPM" to result(s.uploadRPM.toString(), s.uploadRPMAccuracy),
                ),
            )
        }
        StartTest(s.isRunning, done, start)
    }
    if (options) {
        Tray("时长", { options = false }) {
            MaxRuntimeOption.entries.forEach { t ->
                Choice("${t.seconds} 秒", s.maxRuntime == t) {
                    duration(t)
                    options = false
                }
            }
        }
    }
    androidx.activity.compose.BackHandler(options) { options = false }
}

@Composable
internal fun StunForm(
    s: STUNTestState,
    done: Boolean,
    server: (String) -> Unit,
    pick: () -> Unit,
    start: () -> Unit,
) {
    var explain by remember { mutableStateOf(false) }
    if (explain) Notice("检测完成后会显示 NAT 映射和过滤结果。部分服务器仅支持公网地址检测。") { explain = false }
    DetailBody {
        TestIntro(Glyph.Nodes, s.isRunning, done, "检测公网地址、延迟和 NAT 类型。")
        Section {
            if (s.isRunning) {
                PairLine("STUN 服务器", s.server)
            } else {
                FormLine("STUN 服务器", s.server, "默认服务器", change = { server(it.trim()) })
            }
            Rule()
            Option(
                "NAT 检测",
                Glyph.Info,
                when {
                    !done -> "自动识别"
                    s.natTypeSupported -> "支持"
                    else -> "不支持"
                },
            ) { explain = true }
            Rule(50)
            Option("出站选择", Glyph.Nodes, s.selectedOutbound.ifBlank { "自动选择" }) { if (!s.isRunning) pick() }
        }
        if (s.phase >= 0) {
            Readout(
                "检测结果",
                buildList {
                    add("公网地址" to s.externalAddr)
                    add("延迟" to "${s.latencyMs} ms")
                    if (done && !s.natTypeSupported) {
                        add("NAT 类型" to "服务器不支持")
                    } else {
                        add("NAT 映射" to if (s.natMapping > 0) Libbox.formatNATMapping(s.natMapping) else "—")
                        add("NAT 过滤" to if (s.natFiltering > 0) Libbox.formatNATFiltering(s.natFiltering) else "—")
                    }
                },
            )
        }
        StartTest(s.isRunning, done, start)
    }
}
