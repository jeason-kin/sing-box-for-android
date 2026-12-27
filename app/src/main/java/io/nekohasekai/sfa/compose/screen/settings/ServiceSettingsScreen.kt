package io.nekohasekai.sfa.compose.screen.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavController
import io.nekohasekai.sfa.bg.ServiceConnection
import io.nekohasekai.sfa.compose.base.UiEvent
import io.nekohasekai.sfa.compose.base.rememberApplyServiceChangeNotifier
import io.nekohasekai.sfa.compose.glass.*
import io.nekohasekai.sfa.constant.Status
import io.nekohasekai.sfa.database.Settings
import io.nekohasekai.sfa.ktx.launchCustomTab
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServiceSettingsScreen(
    navController: NavController,
    serviceConnection: ServiceConnection? = null,
    serviceStatus: Status = Status.Stopped,
) {
    DetailHeader("服务设置") { navController.navigateUp() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isBatteryOptimizationIgnored by remember { mutableStateOf(false) }
    var allowBypass by remember { mutableStateOf(Settings.allowBypass) }
    val notifyApplyChange = rememberApplyServiceChangeNotifier(serviceStatus)
    val requestBatteryOptimizationLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.StartActivityForResult(),
        ) { _ ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val pm = context.getSystemService(PowerManager::class.java)
                isBatteryOptimizationIgnored =
                    pm?.isIgnoringBatteryOptimizations(context.packageName) == true
            }
        }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val pm = context.getSystemService(PowerManager::class.java)
            isBatteryOptimizationIgnored =
                pm?.isIgnoringBatteryOptimizations(context.packageName) == true
        } else {
            isBatteryOptimizationIgnored = true
        }
    }

    var vpn by remember { mutableStateOf(true) }
    var boot by remember { mutableStateOf(Settings.resumeOnBoot) }
    var proxy by remember { mutableStateOf(Settings.systemProxyEnabled) }
    var message by remember { mutableStateOf("") }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        scope.launch {
            vpn = withContext(Dispatchers.IO) { Settings.detectServiceMode() == io.nekohasekai.sfa.constant.ServiceMode.VPN }
            isBatteryOptimizationIgnored = batteryAllowed(context)
        }
    }

    fun safe(block: () -> Unit) {
        runCatching(block).onFailure { message = "无法打开此页面，请检查系统设置。" }
    }
    DetailBody {
        ServiceRows(
            vpn,
            allowBypass,
            proxy,
            boot,
            isBatteryOptimizationIgnored,
            edit = {
                val id = Settings.selectedProfile
                if (id <= 0) message = "请先选择需要编辑的配置。" else navController.navigate("profile/edit/$id")
            },
            bypass = {
                allowBypass = !allowBypass
                Settings.allowBypass = allowBypass
                notifyApplyChange(UiEvent.ApplyServiceChange.Mode.Reload)
            },
            docs = { safe { context.launchCustomTab(ALLOW_BYPASS_DOC_URL) } },
            system = {
                proxy = !proxy
                Settings.systemProxyEnabled = proxy
                notifyApplyChange(UiEvent.ApplyServiceChange.Mode.Reload)
            },
            start = {
                boot = !boot
                Settings.resumeOnBoot = boot
            },
            permissions = { navController.navigate("settings/permissions") },
            optimize = {
                safe {
                    if (isBatteryOptimizationIgnored) {
                        context.startActivity(Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                    } else {
                        requestBatteryOptimizationLauncher.launch(
                            Intent(
                                android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                Uri.parse("package:${context.packageName}"),
                            ),
                        )
                    }
                }
            },
            more = { safe { context.launchCustomTab("https://dontkillmyapp.com/") } },
            status = { navController.navigate("settings/status") },
        )
    }
    if (message.isNotEmpty()) Notice(message) { message = "" }
}

private const val ALLOW_BYPASS_DOC_URL =
    "https://developer.android.com/reference/android/net/VpnService.Builder#allowBypass()"
