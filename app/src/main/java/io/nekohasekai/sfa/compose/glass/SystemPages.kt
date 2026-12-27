package io.nekohasekai.sfa.compose.glass

import android.Manifest.permission
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.PowerManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.nekohasekai.sfa.bg.RootClient
import io.nekohasekai.sfa.vendor.PackageQueryManager
import kotlinx.coroutines.launch
import android.provider.Settings as AndroidSettings

internal enum class Grant(
    val title: String,
) {
    Vpn("VPN"),
    Notifications("通知"),
    Location("位置"),
    Background("后台位置"),
    Network("局域网"),
    Battery("忽略电池优化"),
    Install("安装应用"),
    Shizuku("Shizuku"),
    Root("Root"),
}

internal fun batteryAllowed(context: Context) =
    Build.VERSION.SDK_INT < 23 ||
        (context.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(context.packageName)

@Composable
internal fun Permissions() {
    val ctx = LocalContext.current
    val pkg = Uri.parse("package:" + ctx.packageName)
    var revision by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf("") }
    var root by remember { mutableStateOf("未检查") }
    val scope = rememberCoroutineScope()
    val intent = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { revision++ }
    val ask =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
            revision++
            if (results.values.any { !it }) error = "授权未完成，可重试或在系统设置中授权。"
        }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        revision++
        if (PackageQueryManager.showModeSelector) PackageQueryManager.refreshShizukuState()
    }

    fun granted(p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED
    val states =
        remember(revision, root) {
            Grant.entries.associateWith { item ->
                val ok =
                    when (item) {
                        Grant.Vpn -> {
                            runCatching { VpnService.prepare(ctx) == null }.getOrDefault(false)
                        }

                        Grant.Notifications -> {
                            NotificationManagerCompat.from(ctx).areNotificationsEnabled()
                        }

                        Grant.Location -> {
                            granted(permission.ACCESS_FINE_LOCATION)
                        }

                        Grant.Background -> {
                            if (Build.VERSION.SDK_INT >=
                                29
                            ) {
                                granted(permission.ACCESS_BACKGROUND_LOCATION)
                            } else {
                                granted(permission.ACCESS_FINE_LOCATION)
                            }
                        }

                        Grant.Network -> {
                            Build.VERSION.SDK_INT < 37 || granted(permission.ACCESS_LOCAL_NETWORK)
                        }

                        Grant.Battery -> {
                            batteryAllowed(ctx)
                        }

                        Grant.Install -> {
                            Build.VERSION.SDK_INT < 26 || runCatching { ctx.packageManager.canRequestPackageInstalls() }.getOrDefault(false)
                        }

                        Grant.Shizuku -> {
                            PackageQueryManager.isShizukuAvailable()
                        }

                        Grant.Root -> {
                            return@associateWith root
                        }
                    }
                if (ok) "已授权" else "未授权"
            }
        }

    fun appSettings() = intent.launch(Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg))

    fun request(item: Grant) {
        val ok = states[item] == "已授权"
        runCatching {
            when (item) {
                Grant.Vpn -> {
                    intent.launch(VpnService.prepare(ctx) ?: Intent(AndroidSettings.ACTION_VPN_SETTINGS))
                }

                Grant.Notifications -> {
                    if (Build.VERSION.SDK_INT >= 33 &&
                        !granted(permission.POST_NOTIFICATIONS)
                    ) {
                        ask.launch(arrayOf(permission.POST_NOTIFICATIONS))
                    } else if (Build.VERSION.SDK_INT >=
                        26
                    ) {
                        intent.launch(
                            Intent(
                                AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS,
                            ).putExtra(AndroidSettings.EXTRA_APP_PACKAGE, ctx.packageName),
                        )
                    } else {
                        appSettings()
                    }
                }

                Grant.Location -> {
                    if (ok) appSettings() else ask.launch(arrayOf(permission.ACCESS_COARSE_LOCATION, permission.ACCESS_FINE_LOCATION))
                }

                Grant.Background -> {
                    when {
                        !granted(permission.ACCESS_FINE_LOCATION) -> error = "请先授予位置权限，再开启后台位置。"
                        Build.VERSION.SDK_INT == 29 && !ok -> ask.launch(arrayOf(permission.ACCESS_BACKGROUND_LOCATION))
                        else -> appSettings()
                    }
                }

                Grant.Network -> {
                    if (Build.VERSION.SDK_INT >= 37 && !ok) ask.launch(arrayOf(permission.ACCESS_LOCAL_NETWORK)) else appSettings()
                }

                Grant.Battery -> {
                    if (Build.VERSION.SDK_INT >= 23 &&
                        !ok
                    ) {
                        intent.launch(Intent(AndroidSettings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg))
                    } else {
                        intent.launch(Intent(AndroidSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                    }
                }

                Grant.Install -> {
                    if (Build.VERSION.SDK_INT >=
                        26
                    ) {
                        intent.launch(Intent(AndroidSettings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, pkg))
                    } else {
                        appSettings()
                    }
                }

                Grant.Shizuku -> {
                    intent.launch(
                        ctx.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
                            ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/")),
                    )
                }

                Grant.Root -> {
                    scope.launch {
                        root = "检查中"
                        root = if (runCatching { RootClient.checkRootAvailable() }.getOrDefault(false)) "已授权" else "不可用"
                    }
                }
            }
        }.onFailure { error = "设备无法打开该授权页面，请检查系统设置。" }
    }
    PermissionRows(states, ::request)
    if (error.isNotEmpty()) {
        Confirm("系统权限", error, "应用设置", { error = "" }) {
            error = ""
            runCatching { appSettings() }.onFailure { error = "无法打开应用设置。" }
        }
    }
}

@Composable
internal fun PermissionRows(
    states: Map<Grant, String>,
    request: (Grant) -> Unit,
) {
    Summary(Glyph.Shield, "系统授权", "点按权限查看设置或请求授权。")
    listOf("服务权限" to Grant.entries.take(6), "应用管理" to Grant.entries.drop(6)).forEachIndexed { i, (title, entries) ->
        GroupTitle(title)
        Section {
            entries.forEachIndexed { n, item ->
                if (n > 0) Rule(50)
                Option(item.title, if (i == 0) Glyph.Shield else Glyph.Tools, states[item] ?: "未授权") { request(item) }
            }
        }
    }
}

@Composable
internal fun CoreRows(
    version: String,
    warning: Boolean,
    size: String,
    copy: () -> Unit,
    open: () -> Unit,
    toggle: () -> Unit,
    erase: () -> Unit,
) {
    GroupTitle("内核", initial = true)
    Section {
        Option("内核版本", Glyph.Info, version, action = copy)
        Rule(50)
        Option("浏览工作目录", Glyph.File, action = open)
        Rule(50)
        Option("关闭弃用警告", Glyph.Info, toggle = warning, action = toggle)
    }
    GroupTitle("数据")
    Section {
        PairLine("数据占用", size)
        Rule()
        Option("清除内核数据", Glyph.Trash, action = erase)
    }
}

@Composable
internal fun ServiceRows(
    vpn: Boolean,
    allow: Boolean,
    proxy: Boolean,
    boot: Boolean,
    battery: Boolean,
    edit: () -> Unit,
    bypass: () -> Unit,
    docs: () -> Unit,
    system: () -> Unit,
    start: () -> Unit,
    permissions: () -> Unit,
    optimize: () -> Unit,
    more: () -> Unit,
    status: () -> Unit,
) {
    GroupTitle("连接", initial = true)
    Section {
        Option("服务模式", Glyph.Shield, if (vpn) "VPN" else "仅代理", action = edit)
        Rule(50)
        Option("允许绕过 VPN", Glyph.Nodes, toggle = allow, action = bypass)
        Rule(50)
        Option("Android 文档", Glyph.External, action = docs)
        Rule(50)
        Option("系统 HTTP 代理", Glyph.Grid, toggle = proxy, action = system)
        Rule(50)
        Option("开机恢复连接", Glyph.Power, toggle = boot, action = start)
    }
    GroupTitle("后台运行")
    Section {
        Option("后台与系统权限", Glyph.Shield, action = permissions)
        Rule(50)
        Option("忽略电池优化", Glyph.Power, if (battery) "已授权" else "未授权", action = optimize)
        Rule(50)
        Option("阅读更多", Glyph.External, action = more)
        Rule(50)
        Option("服务状态", Glyph.Activity, action = status)
    }
}
