package io.nekohasekai.sfa.compose.screen.log

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import io.nekohasekai.sfa.compose.glass.*
import io.nekohasekai.sfa.compose.screen.dashboard.DashboardUiState

@Composable
fun HookLogScreen(onBack: () -> Unit) {
    val viewModel: HookLogViewModel = viewModel()
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        viewModel.loadLogs(context)
    }

    val ui: Controls = viewModel()
    val data = Model(DashboardUiState(), logs = viewModel)

    fun back() {
        when {
            ui.panel != null -> ui.back()
            ui.selectingLogs -> ui.clearSelection()
            else -> onBack()
        }
    }
    DetailHeader("模块日志", ::back)
    androidx.activity.compose.BackHandler(onBack = ::back)
    Column(Modifier.fillMaxSize().pageInsets()) {
        viewModel.uiState
            .collectAsState()
            .value.errorMessage
            ?.let { Caption(it) }
        LogList(ui, data)
    }
    ui.panel?.let { panel ->
        Tray(panel.title, ui::back) {
            if (panel == Panel.Message) {
                Label(ui.message, 15, lines = Int.MAX_VALUE)
            } else {
                LogMenu(panel, ui, data)
            }
        }
    }
}
