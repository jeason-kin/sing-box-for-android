package io.nekohasekai.sfa.compose.screen.tools

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.navigation.NavController
import io.nekohasekai.libbox.Libbox
import io.nekohasekai.sfa.Application
import io.nekohasekai.sfa.bg.OOMReportManager
import io.nekohasekai.sfa.compose.base.UiEvent
import io.nekohasekai.sfa.compose.base.rememberApplyServiceChangeNotifier
import io.nekohasekai.sfa.compose.glass.*
import io.nekohasekai.sfa.constant.Status
import io.nekohasekai.sfa.database.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val memoryLimitOptions = listOf(50, 64, 100, 128, 200, 256, 300, 500, 512, 750, 1024)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OOMReportListScreen(
    navController: NavController,
    serviceStatus: Status = Status.Stopped,
) {
    val reports by OOMReportManager.reports.collectAsState()
    var isLoading by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val notifyApplyChange = rememberApplyServiceChangeNotifier(serviceStatus)

    var oomKillerEnabled by remember { mutableStateOf(Settings.oomKillerEnabled) }
    var oomMemoryLimitMB by remember { mutableIntStateOf(Settings.oomMemoryLimitMB) }
    var oomKillerKillConnections by remember { mutableStateOf(!Settings.oomKillerDisabled) }
    var showMemoryLimitDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        OOMReportManager.refresh()
        isLoading = false
    }

    DetailHeader("内存溢出报告") { navController.navigateUp() }

    fun update(change: () -> Unit) {
        scope.launch {
            withContext(Dispatchers.IO) {
                change()
                Application.application.reloadSetupOptions()
            }
            notifyApplyChange(UiEvent.ApplyServiceChange.Mode.Restart)
        }
    }

    var capturing by remember { mutableStateOf(false) }
    errorMessage?.let { Notice(it) { errorMessage = null } }
    DetailBody {
        GroupTitle("内存管理")
        Section {
            Option(
                "获取内存报告",
                Glyph.Activity,
                when {
                    capturing -> "正在获取…"
                    serviceStatus != Status.Started -> "服务未启动"
                    else -> ""
                },
            ) {
                if (serviceStatus != Status.Started) {
                    errorMessage = "请先启动服务。"
                } else if (!capturing) {
                    capturing = true
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) { Libbox.newStandaloneCommandClient().triggerOOMReport() }
                            delay(1000)
                            OOMReportManager.refresh()
                        } catch (
                            e: kotlinx.coroutines.CancellationException,
                        ) {
                            throw e
                        } catch (e: Exception) {
                            errorMessage = e.message ?: "获取报告失败。"
                        } finally {
                            capturing = false
                        }
                    }
                }
            }
            Rule(50)
            Option("启用内存限制", Glyph.Shield, toggle = oomKillerEnabled) {
                val enabled = !oomKillerEnabled
                oomKillerEnabled = enabled
                update { Settings.oomKillerEnabled = enabled }
            }
            if (oomKillerEnabled) {
                Rule()
                PairLine("内存限制", "$oomMemoryLimitMB MB") { showMemoryLimitDialog = true }
                Rule()
                Option("超限时终止连接", Glyph.Close, toggle = oomKillerKillConnections) {
                    val enabled = !oomKillerKillConnections
                    oomKillerKillConnections = enabled
                    update { Settings.oomKillerDisabled = !enabled }
                }
            }
        }

        ReportListRows(
            "内存溢出报告",
            reports.map { ReportEntry(it.id, it.date, it.isRead) },
            isLoading,
            view = { navController.navigate("tools/oom_report/" + android.net.Uri.encode(it)) },
            clear = { scope.launch { OOMReportManager.deleteAll() } },
        )
    }
    androidx.activity.compose.BackHandler(showMemoryLimitDialog) { showMemoryLimitDialog = false }
    if (showMemoryLimitDialog) {
        Tray("内存限制", { showMemoryLimitDialog = false }) {
            memoryLimitOptions.forEach { value ->
                Choice("$value MB", oomMemoryLimitMB == value) {
                    showMemoryLimitDialog = false
                    if (oomMemoryLimitMB != value) {
                        oomMemoryLimitMB = value
                        update { Settings.oomMemoryLimitMB = value }
                    }
                }
            }
        }
    }
}
