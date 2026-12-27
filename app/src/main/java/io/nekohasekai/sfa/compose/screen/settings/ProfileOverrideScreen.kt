package io.nekohasekai.sfa.compose.screen.settings

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.navigation.NavController
import io.nekohasekai.sfa.R
import io.nekohasekai.sfa.bg.RootClient
import io.nekohasekai.sfa.compose.base.UiEvent
import io.nekohasekai.sfa.compose.base.rememberApplyServiceChangeNotifier
import io.nekohasekai.sfa.compose.glass.*
import io.nekohasekai.sfa.compose.glass.DetailDialog
import io.nekohasekai.sfa.compose.glass.DetailItem
import io.nekohasekai.sfa.compose.screen.profileoverride.PerAppProxyScanner
import io.nekohasekai.sfa.constant.Status
import io.nekohasekai.sfa.database.Settings
import io.nekohasekai.sfa.vendor.PackageQueryManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileOverrideScreen(
    navController: NavController,
    serviceStatus: Status = Status.Stopped,
) {
    DetailHeader("配置覆写") { navController.navigateUp() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var autoRedirect by remember { mutableStateOf(Settings.autoRedirect) }
    var perAppProxyEnabled by remember { mutableStateOf(Settings.perAppProxyEnabled) }
    var managedModeEnabled by remember { mutableStateOf(Settings.perAppProxyManagedMode) }
    var isScanning by remember { mutableStateOf(false) }
    val notifyApplyChange = rememberApplyServiceChangeNotifier(serviceStatus)

    var packages by remember { mutableStateOf(Settings.perAppProxyManagedList) }

    fun scanAndSaveManagedList(
        shouldNotify: Boolean = false,
        enable: Boolean = false,
    ) {
        if (isScanning) return
        isScanning = true
        scope.launch {
            try {
                val chinaApps = PerAppProxyScanner.scanAllChinaApps()
                withContext(Dispatchers.IO) {
                    Settings.perAppProxyManagedList = chinaApps
                }
                packages = chinaApps
                if (enable) {
                    Settings.perAppProxyManagedMode = true
                    managedModeEnabled = true
                }
                if (shouldNotify) notifyApplyChange(UiEvent.ApplyServiceChange.Mode.Reload)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Toast.makeText(context, e.message, Toast.LENGTH_LONG).show()
            } finally {
                isScanning = false
            }
        }
    }

    var showShizukuDialog by remember { mutableStateOf(false) }
    var showRootDialog by remember { mutableStateOf(false) }
    var showModeDialog by remember { mutableStateOf(false) }

    val showModeSelector = PackageQueryManager.showModeSelector
    var packageQueryMode by remember { mutableStateOf(Settings.perAppProxyPackageQueryMode) }
    val useRootMode = packageQueryMode == Settings.PACKAGE_QUERY_MODE_ROOT

    val isShizukuInstalled by PackageQueryManager.shizukuInstalled.collectAsState()
    val isShizukuBinderReady by PackageQueryManager.shizukuBinderReady.collectAsState()
    val isShizukuPermissionGranted by PackageQueryManager.shizukuPermissionGranted.collectAsState()
    val isShizukuAvailable = isShizukuBinderReady && isShizukuPermissionGranted
    var isShizukuStateInitialized by remember(showModeSelector) { mutableStateOf(!showModeSelector) }

    DisposableEffect(showModeSelector) {
        if (showModeSelector) {
            isShizukuStateInitialized = false
            PackageQueryManager.refreshShizukuState()
            isShizukuStateInitialized = true
        }
        onDispose {
            if (showModeSelector) {
                isShizukuStateInitialized = false
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, showModeSelector) {
        if (!showModeSelector) return@DisposableEffect onDispose { }
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    PackageQueryManager.refreshShizukuState()
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Auto-disable per-app proxy if Shizuku authorization is revoked (only when using Shizuku mode)
    LaunchedEffect(isShizukuAvailable, useRootMode, isShizukuStateInitialized, perAppProxyEnabled, showModeSelector) {
        if (
            showModeSelector &&
            !useRootMode &&
            isShizukuStateInitialized &&
            perAppProxyEnabled &&
            !PackageQueryManager.isShizukuAvailable()
        ) {
            perAppProxyEnabled = false
            withContext(Dispatchers.IO) {
                Settings.perAppProxyEnabled = false
            }
        }
    }

    // Auto-close dialog and enable feature when Shizuku becomes available
    LaunchedEffect(isShizukuAvailable) {
        if (showModeSelector && isShizukuAvailable && showShizukuDialog) {
            showShizukuDialog = false
            perAppProxyEnabled = true
            withContext(Dispatchers.IO) {
                Settings.perAppProxyEnabled = true
            }
            if (managedModeEnabled) {
                scanAndSaveManagedList(shouldNotify = true)
            } else {
                notifyApplyChange(UiEvent.ApplyServiceChange.Mode.Reload)
            }
        }
    }

    var exclude by remember { mutableStateOf(Settings.perAppProxyMode == Settings.PER_APP_PROXY_EXCLUDE) }
    var mode by remember { mutableStateOf(false) }
    var count by remember { mutableStateOf(Settings.perAppProxyList.size) }
    androidx.lifecycle.compose.LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        exclude = Settings.perAppProxyMode == Settings.PER_APP_PROXY_EXCLUDE
        count = Settings.perAppProxyList.size
        packages = Settings.perAppProxyManagedList
    }
    if (mode) {
        androidx.activity.compose.BackHandler { mode = false }
    }
    DetailBody {
        OverrideRows(
            autoRedirect,
            perAppProxyEnabled,
            managedModeEnabled,
            isScanning,
            !showModeSelector || useRootMode || isShizukuAvailable,
            exclude,
            count,
            if (!showModeSelector) {
                "系统"
            } else if (useRootMode) {
                "Root"
            } else {
                "Shizuku"
            },
            packages,
            toggleRedirect = {
                scope.launch {
                    if (autoRedirect || RootClient.checkRootAvailable()) {
                        autoRedirect = !autoRedirect
                        Settings.autoRedirect = autoRedirect
                        notifyApplyChange(UiEvent.ApplyServiceChange.Mode.Reload)
                    } else {
                        Toast.makeText(context, R.string.root_access_required, Toast.LENGTH_LONG).show()
                    }
                }
            },
            toggleEnabled = {
                if (!perAppProxyEnabled && showModeSelector) {
                    if (useRootMode) showRootDialog = true else showShizukuDialog = true
                } else {
                    perAppProxyEnabled = !perAppProxyEnabled
                    Settings.perAppProxyEnabled = perAppProxyEnabled
                    if (perAppProxyEnabled && managedModeEnabled) {
                        scanAndSaveManagedList(true)
                    } else {
                        notifyApplyChange(UiEvent.ApplyServiceChange.Mode.Reload)
                    }
                }
            },
            toggleManaged = {
                if (!managedModeEnabled) {
                    scanAndSaveManagedList(true, enable = true)
                } else if (!isScanning) {
                    managedModeEnabled = false
                    Settings.perAppProxyManagedMode = false
                    notifyApplyChange(UiEvent.ApplyServiceChange.Mode.Reload)
                }
            },
            proxyMode = { mode = true },
            manage = { navController.navigate("settings/profile_override/manage") },
            query = {
                when {
                    perAppProxyEnabled -> Toast.makeText(context, "请先关闭分应用代理。", Toast.LENGTH_SHORT).show()
                    showModeSelector -> showModeDialog = true
                    else -> Toast.makeText(context, "当前安装版本使用系统查询。", Toast.LENGTH_SHORT).show()
                }
            },
        )
    }
    if (mode) {
        Tray("代理模式", { mode = false }) {
            listOf("仅代理所选应用", "绕过所选应用").forEachIndexed { i, item ->
                Choice(item, exclude == (i == 1)) {
                    exclude = i == 1
                    Settings.perAppProxyMode = if (exclude) Settings.PER_APP_PROXY_EXCLUDE else Settings.PER_APP_PROXY_INCLUDE
                    mode = false
                    notifyApplyChange(UiEvent.ApplyServiceChange.Mode.Reload)
                }
            }
        }
    }
    androidx.compose.runtime.key(packageQueryMode) {
        // Shizuku dialog
        if (showShizukuDialog) {
            DetailDialog(
                onDismissRequest = { showShizukuDialog = false },
                title = {
                    Text(stringResource(R.string.per_app_proxy))
                },
                text = {
                    Text(stringResource(R.string.per_app_proxy_shizuku_required))
                },
                confirmButton = {
                    when {
                        isShizukuAvailable -> {
                            TextButton(
                                onClick = {
                                    showShizukuDialog = false
                                    perAppProxyEnabled = true
                                    scope.launch(Dispatchers.IO) {
                                        Settings.perAppProxyEnabled = true
                                        if (!managedModeEnabled) {
                                            withContext(Dispatchers.Main) {
                                                notifyApplyChange(UiEvent.ApplyServiceChange.Mode.Reload)
                                            }
                                        }
                                    }
                                    if (managedModeEnabled) {
                                        scanAndSaveManagedList(shouldNotify = true)
                                    }
                                },
                            ) {
                                Text(stringResource(R.string.ok))
                            }
                        }

                        isShizukuBinderReady -> {
                            TextButton(
                                onClick = {
                                    PackageQueryManager.requestShizukuPermission()
                                },
                            ) {
                                Text(stringResource(R.string.request_shizuku))
                            }
                        }

                        isShizukuInstalled -> {
                            TextButton(
                                onClick = {
                                    showShizukuDialog = false
                                    val intent = context.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
                                    if (intent != null) {
                                        context.startActivity(intent)
                                    }
                                },
                            ) {
                                Text(stringResource(R.string.start_shizuku))
                            }
                        }

                        else -> {
                            TextButton(
                                onClick = {
                                    showShizukuDialog = false
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/"))
                                    context.startActivity(intent)
                                },
                            ) {
                                Text(stringResource(R.string.get_shizuku))
                            }
                        }
                    }
                },
                dismissButton = {
                    if (!isShizukuAvailable) {
                        TextButton(
                            onClick = { showShizukuDialog = false },
                        ) {
                            Text(stringResource(R.string.cancel))
                        }
                    }
                },
            )
        }

        // ROOT dialog
        if (showRootDialog) {
            DetailDialog(
                onDismissRequest = { showRootDialog = false },
                title = {
                    Text(stringResource(R.string.per_app_proxy))
                },
                text = {
                    Text(stringResource(R.string.per_app_proxy_root_required))
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            scope.launch {
                                val hasRoot = PackageQueryManager.checkRootAvailable()
                                if (hasRoot) {
                                    showRootDialog = false
                                    perAppProxyEnabled = true
                                    withContext(Dispatchers.IO) {
                                        Settings.perAppProxyEnabled = true
                                    }
                                    if (managedModeEnabled) {
                                        scanAndSaveManagedList(shouldNotify = true)
                                    } else {
                                        notifyApplyChange(UiEvent.ApplyServiceChange.Mode.Reload)
                                    }
                                } else {
                                    showRootDialog = false
                                    Toast
                                        .makeText(
                                            context,
                                            R.string.root_access_denied,
                                            Toast.LENGTH_LONG,
                                        ).show()
                                }
                            }
                        },
                    ) {
                        Text(stringResource(R.string.ok))
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { showRootDialog = false },
                    ) {
                        Text(stringResource(R.string.cancel))
                    }
                },
            )
        }

        // Mode selection dialog
        if (showModeDialog) {
            DetailDialog(
                onDismissRequest = { showModeDialog = false },
                title = {
                    Text(stringResource(R.string.per_app_proxy_package_query_mode))
                },
                text = {
                    Column {
                        DetailItem(
                            headlineContent = { Text("Shizuku") },
                            leadingContent = {
                                RadioButton(
                                    selected = packageQueryMode == Settings.PACKAGE_QUERY_MODE_SHIZUKU,
                                    onClick = null,
                                )
                            },
                            modifier =
                                Modifier.clickable {
                                    packageQueryMode = Settings.PACKAGE_QUERY_MODE_SHIZUKU
                                    PackageQueryManager.setQueryMode(Settings.PACKAGE_QUERY_MODE_SHIZUKU)
                                    scope.launch(Dispatchers.IO) {
                                        Settings.perAppProxyPackageQueryMode = Settings.PACKAGE_QUERY_MODE_SHIZUKU
                                    }
                                    if (
                                        perAppProxyEnabled &&
                                        isShizukuStateInitialized &&
                                        !PackageQueryManager.isShizukuAvailable()
                                    ) {
                                        perAppProxyEnabled = false
                                        scope.launch(Dispatchers.IO) {
                                            Settings.perAppProxyEnabled = false
                                        }
                                    }
                                    notifyApplyChange(UiEvent.ApplyServiceChange.Mode.Reload)
                                    showModeDialog = false
                                },
                            colors =
                                ListItemDefaults.colors(
                                    containerColor = Color.Transparent,
                                ),
                        )
                        DetailItem(
                            headlineContent = { Text("ROOT") },
                            leadingContent = {
                                RadioButton(
                                    selected = packageQueryMode == Settings.PACKAGE_QUERY_MODE_ROOT,
                                    onClick = null,
                                )
                            },
                            modifier =
                                Modifier.clickable {
                                    packageQueryMode = Settings.PACKAGE_QUERY_MODE_ROOT
                                    PackageQueryManager.setQueryMode(Settings.PACKAGE_QUERY_MODE_ROOT)
                                    scope.launch(Dispatchers.IO) {
                                        Settings.perAppProxyPackageQueryMode = Settings.PACKAGE_QUERY_MODE_ROOT
                                        RootClient.checkRootAvailable()
                                    }
                                    notifyApplyChange(UiEvent.ApplyServiceChange.Mode.Reload)
                                    showModeDialog = false
                                },
                            colors =
                                ListItemDefaults.colors(
                                    containerColor = Color.Transparent,
                                ),
                        )
                    }
                },
                confirmButton = {},
            )
        }
    }
}
