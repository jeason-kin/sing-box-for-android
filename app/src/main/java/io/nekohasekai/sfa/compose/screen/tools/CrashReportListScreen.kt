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
import io.nekohasekai.libbox.Libbox
import io.nekohasekai.sfa.BuildConfig
import io.nekohasekai.sfa.bg.CrashReportManager
import io.nekohasekai.sfa.compose.glass.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CrashReportListScreen(navController: NavController) {
    val reports by CrashReportManager.reports.collectAsState()
    var isLoading by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        CrashReportManager.refresh()
        isLoading = false
    }

    DetailHeader("崩溃报告") { navController.navigateUp() }

    var trigger by remember { mutableStateOf("") }
    if (BuildConfig.DEBUG && trigger.isNotEmpty()) {
        Confirm("触发 $trigger 崩溃？", "将强制终止应用，未保存的内容会丢失。", "触发", { trigger = "" }) {
            if (trigger == "Go") {
                Libbox.triggerGoPanic()
            } else {
                Thread {
                    Thread.sleep(200)
                    throw RuntimeException("debug native crash")
                }.start()
            }
            trigger = ""
        }
    }
    DetailBody {
        if (BuildConfig.DEBUG) {
            GroupTitle("仅调试版")
            Section {
                Option("生成 Go 崩溃报告", Glyph.Info) { trigger = "Go" }
                Rule(50)
                Option("生成 Native 崩溃报告", Glyph.Info) { trigger = "Native" }
            }
        }

        ReportListRows(
            "崩溃报告",
            reports.map { ReportEntry(it.id, it.date, it.isRead) },
            isLoading,
            view = { navController.navigate("tools/crash_report/" + android.net.Uri.encode(it)) },
            clear = { scope.launch { CrashReportManager.deleteAll() } },
        )
    }
}
