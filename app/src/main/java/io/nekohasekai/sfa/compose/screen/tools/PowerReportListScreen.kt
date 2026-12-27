package io.nekohasekai.sfa.compose.screen.tools

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.navigation.NavController
import io.nekohasekai.sfa.Application
import io.nekohasekai.sfa.bg.PowerReportManager
import io.nekohasekai.sfa.compose.base.UiEvent
import io.nekohasekai.sfa.compose.base.rememberApplyServiceChangeNotifier
import io.nekohasekai.sfa.compose.glass.*
import io.nekohasekai.sfa.constant.Status
import io.nekohasekai.sfa.database.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PowerReportListScreen(
    navController: NavController,
    serviceStatus: Status = Status.Stopped,
) {
    val reports by PowerReportManager.reports.collectAsState()
    var isLoading by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()
    val notifyApplyChange = rememberApplyServiceChangeNotifier(serviceStatus)

    var powerReportEnabled by remember { mutableStateOf(Settings.powerReportEnabled) }

    LaunchedEffect(Unit) {
        PowerReportManager.refresh()
        isLoading = false
    }

    DetailHeader("耗电报告") { navController.navigateUp() }

    fun update(change: () -> Unit) {
        scope.launch {
            withContext(Dispatchers.IO) {
                change()
                Application.application.reloadSetupOptions()
            }
            notifyApplyChange(UiEvent.ApplyServiceChange.Mode.Restart)
        }
    }

    DetailBody {
        GroupTitle("电源设置")
        Section {
            Option("启用电源报告", Glyph.Power, toggle = powerReportEnabled) {
                val enabled = !powerReportEnabled
                powerReportEnabled = enabled
                update { Settings.powerReportEnabled = enabled }
            }
        }

        ReportListRows(
            "耗电报告",
            reports.map { ReportEntry(it.id, it.date, it.isRead) },
            isLoading,
            view = { navController.navigate("tools/power_report/" + android.net.Uri.encode(it)) },
            clear = { scope.launch { PowerReportManager.deleteAll() } },
        )
    }
}

internal fun formatPowerReportDate(date: Date): String = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(date)
