package io.nekohasekai.sfa.compose.screen.tools

import android.net.Uri
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import io.nekohasekai.sfa.compose.glass.*
import io.nekohasekai.sfa.database.Settings
import io.nekohasekai.sfa.terminal.DEFAULT_SSH_TERMINAL_TYPE
import io.nekohasekai.sfa.terminal.TailscaleSSHPresentedSession

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TailscaleSSHPromptScreen(
    navController: NavController,
    sharedViewModel: TailscaleSSHSharedViewModel,
    viewModel: TailscaleStatusViewModel,
    endpointTag: String,
    peerId: String,
) {
    DetailHeader("SSH 连接") { navController.navigateUp() }
    val state by viewModel.uiState.collectAsState()
    val peer = state.endpoints.find { it.endpointTag == endpointTag }?.findPeer(peerId)
    if (peer == null || !peer.sshReady) {
        MissingDevice(state) {
            viewModel.cancel()
            viewModel.subscribe()
        }
        return
    }
    var username by rememberSaveable(peer.stableID) {
        mutableStateOf(Settings.tailscaleSSHRememberedUsernames[peer.stableID] ?: DEFAULT_SSH_USERNAME)
    }
    var terminalType by rememberSaveable(peer.stableID) {
        mutableStateOf(Settings.tailscaleSSHRememberedTerminalTypes[peer.stableID] ?: DEFAULT_SSH_TERMINAL_TYPE)
    }
    var quick by rememberSaveable(peer.stableID) { mutableStateOf(peer.stableID in Settings.tailscaleSSHQuickConnectPeers) }
    var invalid by remember { mutableStateOf(false) }
    if (invalid) Notice("请填写用户名。") { invalid = false }
    DetailBody {
        SshRows(peer, username, terminalType, quick, { username = it }, { terminalType = it }, {
            quick = !quick
            val peers = Settings.tailscaleSSHQuickConnectPeers.toMutableSet()
            if (quick) peers.add(peer.stableID) else peers.remove(peer.stableID)
            Settings.tailscaleSSHQuickConnectPeers = peers
        }) {
            if (username.isBlank()) {
                invalid = true
                return@SshRows
            }
            val trimmedUsername = username.trim()
            val usernames = Settings.tailscaleSSHRememberedUsernames.toMutableMap()
            if (trimmedUsername == "root") {
                usernames.remove(peer.stableID)
            } else {
                usernames[peer.stableID] = trimmedUsername
            }
            Settings.tailscaleSSHRememberedUsernames = usernames

            val trimmedTerminalType = terminalType.trim().ifEmpty { DEFAULT_SSH_TERMINAL_TYPE }
            val terminalTypes = Settings.tailscaleSSHRememberedTerminalTypes.toMutableMap()
            if (trimmedTerminalType == DEFAULT_SSH_TERMINAL_TYPE) {
                terminalTypes.remove(peer.stableID)
            } else {
                terminalTypes[peer.stableID] = trimmedTerminalType
            }
            Settings.tailscaleSSHRememberedTerminalTypes = terminalTypes

            sharedViewModel.setPendingSession(
                TailscaleSSHPresentedSession(
                    endpointTag = endpointTag,
                    peerHostName = peer.hostName,
                    peerAddress = peer.tailscaleIPs.first(),
                    username = trimmedUsername,
                    terminalType = trimmedTerminalType,
                    hostKeys = peer.sshHostKeys,
                ),
            )
            navController.navigate(
                "tools/tailscale/${android.net.Uri.encode(endpointTag)}/peer/${android.net.Uri.encode(peerId)}/terminal",
            ) {
                popUpTo(
                    "tools/tailscale/${android.net.Uri.encode(endpointTag)}/peer/${android.net.Uri.encode(peerId)}/ssh",
                ) {
                    inclusive = true
                }
            }
        }
    }
}

@Composable
internal fun SshRows(
    peer: TailscalePeerData,
    username: String,
    terminalType: String,
    quick: Boolean,
    user: (String) -> Unit,
    type: (String) -> Unit,
    toggle: () -> Unit,
    connect: () -> Unit,
) {
    Summary(Glyph.Tools, peer.displayName, "通过 Tailscale 建立 SSH 会话。")
    GroupTitle("SSH 选项")
    Section {
        FormLine("用户名", username, DEFAULT_SSH_USERNAME, change = user)
        Rule()
        FormLine("终端类型", terminalType, DEFAULT_SSH_TERMINAL_TYPE, change = type)
        Rule()
        PairLine("主机", peer.tailscaleIPs.firstOrNull().orEmpty())
        Rule()
        Option("记住 SSH 选项", Glyph.Tools, toggle = quick, action = toggle)
    }
    Spacer(Modifier.height(16.dp))
    Primary("打开终端", onClick = connect)
    Caption("记住选项后，在设备列表长按可快速连接。")
}

internal fun handleSSHNavigation(
    navController: NavController,
    sshSharedViewModel: TailscaleSSHSharedViewModel,
    peer: TailscalePeerData,
    endpointTag: String,
) {
    val quickConnectPeers = Settings.tailscaleSSHQuickConnectPeers
    if (quickConnectPeers.contains(peer.stableID)) {
        val usernames = Settings.tailscaleSSHRememberedUsernames
        val terminalTypes = Settings.tailscaleSSHRememberedTerminalTypes
        sshSharedViewModel.setPendingSession(
            TailscaleSSHPresentedSession(
                endpointTag = endpointTag,
                peerHostName = peer.hostName,
                peerAddress = peer.tailscaleIPs.first(),
                username = usernames[peer.stableID]?.takeIf { it.isNotBlank() } ?: DEFAULT_SSH_USERNAME,
                terminalType =
                    terminalTypes[peer.stableID]?.takeIf { it.isNotBlank() }
                        ?: DEFAULT_SSH_TERMINAL_TYPE,
                hostKeys = peer.sshHostKeys,
            ),
        )
        navController.navigate(
            "tools/tailscale/${Uri.encode(endpointTag)}/peer/${Uri.encode(peer.id)}/terminal",
        )
    } else {
        navController.navigate(
            "tools/tailscale/${Uri.encode(endpointTag)}/peer/${Uri.encode(peer.id)}/ssh",
        )
    }
}
