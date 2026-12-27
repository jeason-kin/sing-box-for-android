package io.nekohasekai.sfa.compose.screen.tools

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import io.nekohasekai.sfa.compose.glass.*
import io.nekohasekai.sfa.compose.model.GroupItem
import io.nekohasekai.sfa.utils.CommandClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class OutboundPickerViewModel :
    ViewModel(),
    CommandClient.Handler {
    private val _outbounds = MutableStateFlow<List<GroupItem>>(emptyList())
    val outbounds: StateFlow<List<GroupItem>> = _outbounds.asStateFlow()

    private var commandClient: CommandClient? = null

    fun connect() {
        disconnect()
        commandClient =
            CommandClient(
                viewModelScope,
                CommandClient.ConnectionType.Outbounds,
                this,
            )
        commandClient?.connect()
    }

    fun disconnect() {
        commandClient?.disconnect()
        commandClient = null
    }

    override fun updateOutbounds(outbounds: List<io.nekohasekai.libbox.OutboundGroupItem>) {
        _outbounds.value = outbounds.map { GroupItem(it) }
    }

    override fun onCleared() {
        disconnect()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OutboundPickerScreen(
    navController: NavController,
    selectedOutbound: String,
) {
    val viewModel: OutboundPickerViewModel = viewModel()
    val outbounds by viewModel.outbounds.collectAsState()
    var searchText by rememberSaveable { mutableStateOf("") }

    DisposableEffect(Unit) {
        viewModel.connect()
        onDispose {
            viewModel.disconnect()
        }
    }

    val filteredOutbounds =
        if (searchText.isEmpty()) {
            outbounds
        } else {
            outbounds.filter { it.tag.contains(searchText, ignoreCase = true) }
        }

    fun selectOutbound(tag: String) {
        navController.previousBackStackEntry?.savedStateHandle?.set("selected_outbound", tag)
        navController.navigateUp()
    }

    DetailHeader("出站选择") { navController.navigateUp() }
    OutboundRows(searchText, filteredOutbounds, selectedOutbound, { searchText = it }, ::selectOutbound)
}

@Composable
internal fun OutboundRows(
    searchText: String,
    filteredOutbounds: List<GroupItem>,
    selectedOutbound: String,
    search: (String) -> Unit,
    selectOutbound: (String) -> Unit,
) {
    DetailBody {
        GroupTitle("用于网络检测", initial = true)
        Section {
            FormLine("搜索", searchText, "出站名称", change = search)
            if ("自动选择".contains(searchText)) {
                Rule()
                Option("自动选择", Glyph.Nodes, if (selectedOutbound.isEmpty()) "已选" else "") { selectOutbound("") }
            }
            filteredOutbounds.forEach { row ->
                Rule(50)
                Option(
                    row.tag,
                    Glyph.Nodes,
                    when {
                        row.tag == selectedOutbound -> "已选"
                        row.urlTestDelay > 0 -> "${row.urlTestDelay} ms"
                        else -> ""
                    },
                ) { selectOutbound(row.tag) }
            }
        }
        if (filteredOutbounds.isEmpty() &&
            (searchText.isBlank() || !"自动选择".contains(searchText))
        ) {
            Caption(if (searchText.isBlank()) "暂无可用出站" else "没有匹配的出站")
        }
    }
}
