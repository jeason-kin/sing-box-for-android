package io.nekohasekai.sfa.compose.screen.tools

import android.net.Uri
import android.text.format.DateUtils
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import io.nekohasekai.sfa.compose.LineChart
import io.nekohasekai.sfa.compose.glass.*
import io.nekohasekai.sfa.ktx.clipboardText

@Composable
fun TailscalePeerScreen(
    navController: NavController,
    viewModel: TailscaleStatusViewModel,
    endpointTag: String,
    peerId: String,
    ping: Boolean = false,
) {
    val state by viewModel.uiState.collectAsState()
    val ep = state.endpoints.find { it.endpointTag == endpointTag }
    val peer = ep?.findPeer(peerId)
    val ctx = LocalContext.current
    val base = "tools/tailscale/" + Uri.encode(endpointTag)
    DetailHeader(if (ping) "Tailscale Ping" else "设备详情") { navController.navigateUp() }
    if (ep == null || peer == null) {
        MissingDevice(state) {
            viewModel.cancel()
            viewModel.subscribe()
        }
        return
    }
    val self = peer.id == ep.selfPeer?.id
    val canSend = peer.online && !self && peer.canReceiveFiles && ep.canShareFiles
    var logout by remember { mutableStateOf(false) }
    if (ping) {
        val vm: TailscalePingViewModel = viewModel()
        val result by vm.uiState.collectAsState()
        val ip = peer.tailscaleIPs.firstOrNull()
        DisposableEffect(ip, peer.online) { onDispose { vm.stopPing() } }
        DetailBody {
            if (ip == null || !peer.online || self) {
                Caption("目标设备当前不可用。")
            } else {
                PingRows(peer.displayName, result) { if (result.isRunning) vm.stopPing() else vm.startPing(endpointTag, ip) }
            }
        }
        return
    }

    fun send(uris: List<Uri>) {
        navController.navigate("$base/send?peer=" + Uri.encode(peer.stableID)) { launchSingleTop = true }
        if (uris.isNotEmpty()) navController.currentBackStackEntry?.savedStateHandle?.set("dropped", ArrayList(uris))
    }
    FileDrop(canSend, ::send) {
        DetailBody {
            PeerRows(peer, self, canSend, ep.networkName, ep.keyAuth, {
                clipboardText = it
                Toast.makeText(ctx, "已复制", Toast.LENGTH_SHORT).show()
            }, { logout = true }, { action ->
                if (action == "send") {
                    send(emptyList())
                } else {
                    navController.navigate("$base/peer/" + Uri.encode(peerId) + "/" + action) { launchSingleTop = true }
                }
            })
        }
    }
    if (logout) {
        Confirm("退出登录？", "将断开当前网络连接。", "退出", { logout = false }) {
            logout = false
            viewModel.logout(endpointTag)
        }
    }
}

@Composable
internal fun PeerRows(
    peer: TailscalePeerData,
    self: Boolean,
    canSend: Boolean,
    network: String,
    keyAuth: Boolean,
    copy: (String) -> Unit,
    logout: () -> Unit,
    open: (String) -> Unit,
) {
    Summary(Glyph.Grid, peer.displayName, listOf(peer.os, if (peer.online) "在线" else "离线").filter { it.isNotBlank() }.joinToString(" · "))
    GroupTitle("网络")
    Section {
        val addresses =
            buildList {
                if (self && network.isNotBlank()) add("网络" to network)
                peer.tailscaleIPs.forEach { add((if (':' in it) "IPv6" else "IPv4") to it) }
                if (peer.dnsName.isNotEmpty()) add("MagicDNS" to peer.dnsName.trimEnd('.'))
                if (peer.hostName.isNotEmpty()) add("主机名" to peer.hostName)
            }
        addresses.forEachIndexed { i, (label, address) ->
            if (i > 0) Rule()
            Box(Modifier.tap("复制" + label) { copy(address) }) { PairLine(label, address) }
        }
        if (addresses.isEmpty()) Caption("暂无地址")
    }
    if (!self && peer.online && (peer.tailscaleIPs.isNotEmpty() || canSend)) {
        GroupTitle("设备操作")
        Section {
            if (peer.tailscaleIPs.isNotEmpty()) {
                Option("Ping", Glyph.Activity) { open("ping") }
                if (peer.sshReady) {
                    Rule(50)
                    Option("SSH", Glyph.Tools) { open("ssh") }
                }
                if (canSend) Rule(50)
            }
            if (canSend) Option("发送文件", Glyph.File, "支持拖放") { open("send") }
        }
    }
    Readout(
        "详情",
        buildList {
            add("密钥过期" to peer.expiryLabel())
            if (peer.os.isNotEmpty()) add("OS" to peer.os)
            if (!peer.online && peer.lastSeen > 0) add("最后在线" to DateUtils.getRelativeTimeSpanString(peer.lastSeen * 1000).toString())
            if (peer.exitNode || peer.exitNodeOption) add("出口节点" to if (peer.exitNode) "活跃" else "可用")
            if (peer.shareeNode) add("共享至此" to "是")
            if (peer.sshHostKeys.isNotEmpty()) add("SSH" to if (peer.sshReady && !self) "可用" else "不可用")
        },
    )
    if (self && !keyAuth) {
        Spacer(Modifier.height(16.dp))
        SimpleAction("退出登录", true, logout)
    }
}

@Composable
internal fun PingRows(
    target: String,
    state: TailscalePingState,
    toggle: () -> Unit,
) {
    val mode =
        when {
            !state.hasResult -> "自动识别"
            state.isDirect -> "直接连接"
            state.peerRelay.isNotBlank() -> "对等中继"
            else -> "DERP 中继"
        }
    Summary(
        Glyph.Activity,
        when {
            state.isRunning -> "检测中"
            state.hasResult -> "检测完成"
            else -> "准备检测"
        },
        "使用 Tailscale 检测延迟与连接方式。",
    )
    Readout("检测参数", listOf("目标设备" to target, "连接方式" to mode))
    if (state.hasResult) {
        GroupTitle("检测结果")
        Section {
            PairLine("延迟", "${state.latencyMs.toInt()} ms")
            if (state.endpoint.isNotBlank()) PairLine("端点", state.endpoint)
            if (state.peerRelay.isNotBlank()) PairLine("对等中继", state.peerRelay)
            if (state.derpRegionCode.isNotBlank()) PairLine("DERP 区域", state.derpRegionCode)
            if (state.latencyHistory.size > 1) {
                LineChart(
                    state.latencyHistory,
                    Modifier.fillMaxWidth().height(80.dp),
                    scene.blue,
                    scene.line,
                    false,
                )
            }
        }
    }
    if (state.error.isNotBlank()) Caption(state.error)
    Spacer(Modifier.height(16.dp))
    Primary(
        when {
            state.isRunning -> "取消检测"
            state.error.isNotBlank() -> "重试"
            state.hasResult -> "重新检测"
            else -> "开始检测"
        },
        onClick = toggle,
    )
}
