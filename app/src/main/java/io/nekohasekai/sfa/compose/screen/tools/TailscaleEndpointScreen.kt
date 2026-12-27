package io.nekohasekai.sfa.compose.screen.tools

import android.content.Intent
import android.net.Uri
import android.text.format.DateUtils
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import io.nekohasekai.libbox.Libbox
import io.nekohasekai.sfa.compose.component.qr.QRCodeDialog
import io.nekohasekai.sfa.compose.glass.*
import io.nekohasekai.sfa.compose.util.QRCodeGenerator
import io.nekohasekai.sfa.database.Settings
import io.nekohasekai.sfa.utils.RemoteControlManager

internal val TailscalePeerData.sshReady get() = online && sshHostKeys.isNotEmpty() && tailscaleIPs.isNotEmpty() && !expired

internal fun TailscalePeerData.expiryLabel(): String =
    when {
        expired -> "已过期"
        keyExpiry <= 0 -> "已禁用"
        else -> DateUtils.getRelativeTimeSpanString(keyExpiry * 1000).toString()
    }

internal fun TailscaleEndpointData.findPeer(id: String) =
    selfPeer?.takeIf { it.id == id } ?: userGroups.firstNotNullOfOrNull { group -> group.peers.find { it.id == id } }

@Composable
internal fun MissingDevice(
    state: TailscaleStatusState,
    retry: () -> Unit,
) {
    DetailBody {
        val loading = !state.hasUpdate && state.isSubscribed
        Summary(Glyph.Info, "设备与网络", if (loading) "正在读取…" else "设备或端点不可用，请检查服务和配置。")
        if (!loading) {
            Spacer(Modifier.height(16.dp))
            Primary("重试", onClick = retry)
        }
    }
}

@Composable
fun TailscaleEndpointScreen(
    navController: NavController,
    viewModel: TailscaleStatusViewModel,
    sshSharedViewModel: TailscaleSSHSharedViewModel,
    endpointTag: String,
) {
    val state by viewModel.uiState.collectAsState()
    val endpoint = state.endpoints.find { it.endpointTag == endpointTag }
    val ctx = LocalContext.current
    val sends by TaildropSendManager.sessions.collectAsState()
    val remote by RemoteControlManager.remoteServer.collectAsState()
    var qr by remember { mutableStateOf(false) }
    var logout by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    DetailHeader("Tailscale") { navController.navigateUp() }
    if (endpoint == null) {
        MissingDevice(state) {
            viewModel.cancel()
            viewModel.subscribe()
        }
        return
    }
    val base = "tools/tailscale/" + Uri.encode(endpointTag)
    val tasks = sends.filter { it.endpointTag == endpointTag }
    val transfer =
        when {
            tasks.any { it.errorMessage != null } -> "发送失败"
            tasks.any { !it.finished } -> "发送中"
            endpoint.unreadFileCount > 0 -> "${endpoint.unreadFileCount} 未读"
            endpoint.receivingFileCount > 0 -> "接收中"
            endpoint.taildropFileCount > 0 -> "${endpoint.taildropFileCount} 个文件"
            else -> ""
        }
    DetailBody {
        EndpointRows(endpoint, transfer, {
            if (endpoint.authURL.isBlank()) {
                error = "当前没有认证链接，请检查端点状态。"
            } else {
                runCatching {
                    val uri = Uri.parse(endpoint.authURL)
                    require(uri.scheme in listOf("http", "https") && !uri.host.isNullOrBlank())
                    ctx.startActivity(Intent(Intent.ACTION_VIEW, uri))
                }.onFailure { error = "无法打开认证链接，请检查浏览器或使用二维码。" }
            }
        }, { qr = true }, { logout = true }, { suffix ->
            if (suffix in listOf("taildrop", "exit_node") && endpoint.backendState != "Running") {
                error = "请先完成设备认证。"
            } else if (suffix == "terminal" && remote != null) {
                error = "请先断开远程控制，再更改本机终端设置。"
            } else {
                navController.navigate(
                    if (suffix ==
                        "terminal"
                    ) {
                        "settings/tailscale/terminal_config"
                    } else {
                        "$base/$suffix"
                    },
                ) { launchSingleTop = true }
            }
        }, { peer -> handleSSHNavigation(navController, sshSharedViewModel, peer, endpointTag) })
    }
    if (qr && endpoint.authURL.isNotBlank()) QRCodeDialog(QRCodeGenerator.rememberBitmap(endpoint.authURL)) { qr = false }
    if (logout) {
        Confirm("退出登录？", "将断开 " + endpointTag + " 与当前网络的连接。", "退出", { logout = false }) {
            logout = false
            viewModel.logout(endpointTag)
        }
    }
    if (error.isNotBlank()) Notice(error) { error = "" }
}

@Composable
internal fun EndpointRows(
    ep: TailscaleEndpointData,
    transfer: String,
    login: () -> Unit,
    qr: () -> Unit,
    logout: () -> Unit,
    open: (String) -> Unit,
    ssh: (TailscalePeerData) -> Unit,
) {
    val self = ep.selfPeer
    val running = ep.backendState == "Running"
    val tag = ep.endpointTag
    Summary(
        Glyph.Tailscale,
        if (running) self?.displayName ?: tag else "设备认证",
        listOfNotNull(ep.stateText.ifBlank { ep.backendState }, self?.tailscaleIPs?.firstOrNull()).joinToString(" · "),
    ) {
        if (ep.authURL.isNotEmpty()) {
            Link("登录", null, login)
        } else if (self != null) {
            Link("认证详情", null) { open("peer/" + Uri.encode(self.id)) }
        }
    }
    GroupTitle("此设备")
    Section {
        PairLine("主机名", self?.hostName?.ifBlank { tag } ?: tag)
        Rule()
        PairLine("接收 / 发送", if (self != null) Libbox.formatBytes(self.rxBytes) + " / " + Libbox.formatBytes(self.txBytes) else "—")
        Rule()
        PairLine("密钥过期", self?.expiryLabel() ?: "—")
        if (ep.authURL.isNotBlank()) {
            Rule()
            Option("显示认证二维码", Glyph.Grid, action = qr)
        }
    }
    GroupTitle("网络")
    Section {
        if (ep.networkName.isNotBlank()) {
            PairLine("网络", ep.networkName)
            Rule()
        }
        if (ep.magicDNSSuffix.isNotBlank()) {
            PairLine("MagicDNS", ep.magicDNSSuffix)
            Rule()
        }
        Option("出口节点", Glyph.Nodes, if (running) ep.exitNode?.displayName ?: "不使用" else "待认证") { open("exit_node") }
        Rule(50)
        Option("Taildrop", Glyph.File, if (running) transfer else "待认证") { open("taildrop") }
        Rule(50)
        Option("终端设置", Glyph.Tools) { open("terminal") }
    }
    if (ep.userGroups.isEmpty()) {
        GroupTitle("设备")
        Section { Caption(if (running) "暂无其他设备" else "完成认证后显示网络中的设备。") }
    }
    ep.userGroups.forEach { group ->
        val peers = group.peers.filter { it.id != self?.id }
        if (peers.isNotEmpty()) {
            GroupTitle(group.displayName.ifBlank { group.loginName.ifBlank { "设备" } })
            Section {
                peers.forEachIndexed { i, peer ->
                    if (i > 0) Rule(50)
                    val hint =
                        when {
                            peer.expired -> "已过期"
                            !peer.online -> "离线"
                            peer.exitNode -> "出口节点"
                            else -> peer.tailscaleIPs.firstOrNull() ?: "在线"
                        }
                    Option(
                        peer.displayName,
                        Glyph.Grid,
                        hint,
                        hold = if (peer.sshReady) ({ ssh(peer) }) else null,
                    ) { open("peer/" + Uri.encode(peer.id)) }
                    if (peer.sshReady) {
                        Rule(50)
                        Option(
                            if (Settings.tailscaleSSHQuickConnectPeers.contains(peer.stableID)) "快速连接 SSH" else "通过 SSH 连接",
                            Glyph.Tools,
                            peer.displayName,
                        ) {
                            ssh(peer)
                        }
                    }
                }
            }
        }
    }
    if (running && !ep.keyAuth) {
        Spacer(Modifier.height(16.dp))
        SimpleAction("退出登录", true, logout)
    }
}
