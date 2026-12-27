package io.nekohasekai.sfa.compose.screen.tools

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.navigation.NavController
import io.nekohasekai.sfa.compose.glass.*

internal fun TailscaleEndpointData.exitCandidates(query: String) =
    userGroups
        .flatMap { it.peers }
        .filter { it.exitNodeOption && it.stableID.isNotBlank() && it.stableID != selfPeer?.stableID }
        .distinctBy { it.stableID }
        .filter { peer ->
            listOf(peer.displayName, peer.hostName, peer.dnsName, *peer.tailscaleIPs.toTypedArray()).any { it.contains(query.trim(), true) }
        }

@Composable
fun TailscaleExitNodePickerScreen(
    navController: NavController,
    viewModel: TailscaleStatusViewModel,
    endpointTag: String,
) {
    val state by viewModel.uiState.collectAsState()
    val endpoint = state.endpoints.find { it.endpointTag == endpointTag }
    DetailHeader("出口节点") { navController.navigateUp() }
    if (endpoint == null) {
        MissingDevice(state) {
            viewModel.cancel()
            viewModel.subscribe()
        }
        return
    }
    var search by rememberSaveable { mutableStateOf("") }
    DetailBody {
        ExitRows(search, endpoint.exitCandidates(search), endpoint.exitNode?.stableID, { search = it }) {
            viewModel.setExitNode(endpointTag, it)
            navController.navigateUp()
        }
    }
}

@Composable
internal fun ExitRows(
    search: String,
    peers: List<TailscalePeerData>,
    selected: String?,
    filter: (String) -> Unit,
    choose: (String) -> Unit,
) {
    GroupTitle("使用出口节点", initial = true)
    Section {
        FormLine("搜索", search, "设备名称", change = filter)
        Rule()
        Option("不使用", Glyph.Nodes, if (selected == null) "已选" else "") { choose("") }
        peers.forEach { peer ->
            Rule(50)
            Option(
                peer.displayName,
                Glyph.Nodes,
                when {
                    selected == peer.stableID -> "已选"
                    !peer.online -> "离线"
                    else -> ""
                },
            ) { choose(peer.stableID) }
        }
        if (peers.isEmpty()) Caption("没有匹配的设备")
    }
}
