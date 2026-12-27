package io.nekohasekai.sfa.compose

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.os.ConfigurationCompat
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import dev.jeziellago.compose.markdowntext.MarkdownText
import io.nekohasekai.libbox.Libbox
import io.nekohasekai.sfa.Application
import io.nekohasekai.sfa.BuildConfig
import io.nekohasekai.sfa.R
import io.nekohasekai.sfa.bg.BoxService
import io.nekohasekai.sfa.bg.CrashReportManager
import io.nekohasekai.sfa.bg.OOMReportManager
import io.nekohasekai.sfa.bg.PowerReportManager
import io.nekohasekai.sfa.bg.ServiceConnection
import io.nekohasekai.sfa.bg.ServiceNotification
import io.nekohasekai.sfa.compose.base.GlobalEventBus
import io.nekohasekai.sfa.compose.base.SelectableMessageDialog
import io.nekohasekai.sfa.compose.base.UiEvent
import io.nekohasekai.sfa.compose.component.SnackbarHost
import io.nekohasekai.sfa.compose.component.UpdateAvailableDialog
import io.nekohasekai.sfa.compose.glass.Controls
import io.nekohasekai.sfa.compose.glass.DetailDialog
import io.nekohasekai.sfa.compose.glass.DeviceLink
import io.nekohasekai.sfa.compose.glass.KinRoute
import io.nekohasekai.sfa.compose.glass.Page
import io.nekohasekai.sfa.compose.navigation.NavHost
import io.nekohasekai.sfa.compose.navigation.NewProfileArgs
import io.nekohasekai.sfa.compose.navigation.ProfileRoutes
import io.nekohasekai.sfa.compose.navigation.Screen
import io.nekohasekai.sfa.compose.screen.configuration.ProfileImportHandler
import io.nekohasekai.sfa.compose.screen.dashboard.DashboardViewModel
import io.nekohasekai.sfa.compose.screen.dashboard.ImportPrompt
import io.nekohasekai.sfa.compose.screen.tools.OpenConnectStatusViewModel
import io.nekohasekai.sfa.compose.screen.tools.OpenVPNStatusViewModel
import io.nekohasekai.sfa.compose.screen.tools.TailscaleSSHSharedViewModel
import io.nekohasekai.sfa.compose.screen.tools.TailscaleStatusViewModel
import io.nekohasekai.sfa.compose.screen.usbip.USBIPStatusViewModel
import io.nekohasekai.sfa.compose.theme.Theme
import io.nekohasekai.sfa.compose.topbar.LocalScaffoldPadding
import io.nekohasekai.sfa.compose.topbar.LocalTopBarController
import io.nekohasekai.sfa.compose.topbar.TopBarController
import io.nekohasekai.sfa.compose.topbar.TopBarEntry
import io.nekohasekai.sfa.constant.Action
import io.nekohasekai.sfa.constant.Alert
import io.nekohasekai.sfa.constant.ServiceMode
import io.nekohasekai.sfa.constant.Status
import io.nekohasekai.sfa.database.Settings
import io.nekohasekai.sfa.ktx.hasPermission
import io.nekohasekai.sfa.ktx.launchCustomTab
import io.nekohasekai.sfa.update.UpdateState
import io.nekohasekai.sfa.utils.RemoteControlManager
import io.nekohasekai.sfa.vendor.Vendor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity :
    AppCompatActivity(),
    ServiceConnection.Callback {
    private val connection = ServiceConnection(this, this)
    private lateinit var dashboardViewModel: DashboardViewModel
    private var currentServiceStatus by mutableStateOf(Status.Stopped)
    private var currentAlert by mutableStateOf<Pair<Alert, String?>?>(null)
    private var showLocationPermissionDialog by mutableStateOf(false)
    private var showBackgroundLocationDialog by mutableStateOf(false)
    private var showLocalNetworkPermissionDialog by mutableStateOf(false)
    private var notificationPermissionRequested = false
    private var showImportProfileDialog by mutableStateOf(false)
    private var pendingImportProfile by mutableStateOf<Triple<String, String, String>?>(null)
    private var showImportLocalProfileDialog by mutableStateOf(false)
    private var pendingImportLocalProfileName by mutableStateOf<String?>(null)
    private var pendingImportLocalProfileUri by mutableStateOf<Uri?>(null)
    private var parseImportLocalProfileJob: Job? = null
    private var pendingIntentErrorMessage by mutableStateOf<String?>(null)

    private val notificationPermissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission(),
        ) {
            startService()
        }

    private val locationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
            if (grants[Manifest.permission.ACCESS_FINE_LOCATION] == true) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    requestBackgroundLocationPermission()
                } else {
                    startService()
                }
            } else {
                pendingIntentErrorMessage = "位置权限未授予，请在系统权限中允许精确位置后重试。"
            }
        }

    private val backgroundLocationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            if (it) {
                startService()
            } else {
                pendingIntentErrorMessage = "后台位置未授权，请在系统设置中选择始终允许。"
            }
        }

    private val localNetworkPermissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission(),
        ) { if (!it) pendingIntentErrorMessage = "局域网权限未授予，可在系统权限中重试。" }

    private val prepareLauncher =
        registerForActivityResult(
            ActivityResultContracts.StartActivityForResult(),
        ) { result ->
            if (result.resultCode == RESULT_OK) {
                startService0()
            } else {
                onServiceAlert(Alert.RequestVPNPermission, null)
            }
        }
    private val pendingNavigationRoute = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ConfigurationCompat.getLocales(resources.configuration)[0]?.let { locale ->
            runCatching {
                Libbox.setLocale(locale.toLanguageTag())
            }.onFailure {
                Log.d("MainActivity", "set locale: ${it.message}")
            }
        }
        enableEdgeToEdge()

        if (savedInstanceState == null &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN &&
            !hasPermission(Manifest.permission.ACCESS_LOCAL_NETWORK)
        ) {
            if (ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.ACCESS_LOCAL_NETWORK)) {
                showLocalNetworkPermissionDialog = true
            } else {
                localNetworkPermissionLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
            }
        }

        lifecycleScope.launch {
            Settings.dataStore.initialize()
            connection.reconnect()
            RemoteControlManager.restore()

            UpdateState.loadFromCache()
            if (Settings.checkUpdateEnabled) {
                lifecycleScope.launch(Dispatchers.IO) {
                    try {
                        val updateInfo = Vendor.checkUpdateAsync()
                        UpdateState.setUpdate(updateInfo)
                    } catch (_: Exception) {
                        UpdateState.setUpdate(null)
                    }
                }
            }

            if (savedInstanceState == null) handleIntent(intent)

            setContent {
                Theme {
                    io.nekohasekai.sfa.compose.glass
                        .GlassFrame(host = true) { _, _, _ -> App() }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun openBrowser(link: String) {
        runCatching {
            val uri = Uri.parse(link)
            require(uri.scheme in listOf("http", "https") && !uri.host.isNullOrBlank())
            launchCustomTab(link)
        }.onFailure { pendingIntentErrorMessage = "无法打开链接，请检查地址和浏览器设置。" }
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) {
            return
        }
        if (intent.categories?.contains("de.robv.android.xposed.category.MODULE_SETTINGS") == true) {
            pendingNavigationRoute.value = "settings/privilege"
            return
        }
        val uri = intent.data ?: return
        val target = kinRouteTarget(uri)
        if (target?.host == "taildrop") {
            val endpointTag = target.getQueryParameter("endpoint")
            if (!endpointTag.isNullOrBlank()) {
                pendingNavigationRoute.value = "tools/tailscale/" + Uri.encode(endpointTag) + "/taildrop"
            } else {
                pendingIntentErrorMessage = "Taildrop 链接缺少设备标识，请从收件箱重新打开。"
            }
            return
        }
        if (target?.host == "import-remote-profile") {
            parseImportLocalProfileJob?.cancel()
            try {
                val profile =
                    Libbox.parseRemoteProfileImportLink(
                        target
                            .buildUpon()
                            .scheme("sing-box")
                            .build()
                            .toString(),
                    )
                pendingImportProfile = Triple(profile.name, profile.host, profile.url)
                showImportProfileDialog = true
            } catch (_: Exception) {
                pendingIntentErrorMessage = getString(R.string.error_parse_profile_link)
            }
            return
        }
        if (intent.action == Action.OPEN_URL) {
            openBrowser(uri.toString())
            return
        }

        if (intent.action == Intent.ACTION_VIEW &&
            (uri.scheme == ContentResolver.SCHEME_CONTENT || uri.scheme == ContentResolver.SCHEME_FILE)
        ) {
            parseImportLocalProfileJob?.cancel()
            parseImportLocalProfileJob =
                lifecycleScope.launch(Dispatchers.IO) {
                    val importHandler = ProfileImportHandler(this@MainActivity)
                    when (val result = importHandler.parseUri(uri)) {
                        is ProfileImportHandler.UriParseResult.Success -> {
                            withContext(Dispatchers.Main) {
                                pendingImportLocalProfileName = result.name
                                pendingImportLocalProfileUri = uri
                                showImportLocalProfileDialog = true
                            }
                        }

                        is ProfileImportHandler.UriParseResult.Error -> {
                            withContext(Dispatchers.Main) {
                                pendingIntentErrorMessage = result.message
                            }
                        }
                    }
                }
        }
    }

    @SuppressLint("NewApi")
    fun startService() {
        lifecycleScope.launch {
            Settings.dataStore.initialize()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !ServiceNotification.checkPermission()) {
                if (!notificationPermissionRequested) {
                    notificationPermissionRequested = true
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    return@launch
                }
                if (Settings.dynamicNotification) {
                    onServiceAlert(Alert.RequestNotificationPermission, null)
                    return@launch
                }
            }
            startService0()
        }
    }

    private fun startService0() {
        lifecycleScope.launch(Dispatchers.IO) {
            Settings.rebuildServiceMode()
            if (Settings.serviceMode == ServiceMode.VPN) {
                if (prepare()) {
                    return@launch
                }
            }
            val intent = Intent(Application.application, Settings.serviceClass())
            withContext(Dispatchers.Main) {
                ContextCompat.startForegroundService(this@MainActivity, intent)
            }
            Settings.startedByUser = true
        }
    }

    private suspend fun prepare() =
        withContext(Dispatchers.Main) {
            try {
                val intent = VpnService.prepare(this@MainActivity)
                if (intent != null) {
                    prepareLauncher.launch(intent)
                    true
                } else {
                    false
                }
            } catch (e: Exception) {
                onServiceAlert(Alert.RequestVPNPermission, e.message)
                true
            }
        }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun App() {
        val navController = rememberNavController()
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentDestination = navBackStackEntry?.destination
        val currentRoute = currentDestination?.route
        val remoteServer by RemoteControlManager.remoteServer.collectAsState()
        val remoteConnected by RemoteControlManager.isConnected.collectAsState()
        val glassHome = currentRoute == Screen.Dashboard.route || currentRoute == null
        val displayStatus =
            when {
                remoteServer == null -> currentServiceStatus
                remoteConnected -> Status.Started
                else -> Status.Stopped
            }
        val session = "kinroute-" + (remoteServer?.id ?: "local")
        val ui: Controls = viewModel(key = session) { Controls(createSavedStateHandle()) }
        val scope = rememberCoroutineScope()
        val importHandler = remember { ProfileImportHandler(this@MainActivity) }

        // Snackbar state
        val snackbarHostState = remember { SnackbarHostState() }
        // Error dialog state for UiEvent.ShowError
        var showErrorDialog by remember { mutableStateOf(false) }
        var errorMessage by remember { mutableStateOf("") }
        var pendingApplyServiceChangeMode by remember { mutableStateOf<UiEvent.ApplyServiceChange.Mode?>(null) }
        var activeApplyServiceChangeMode by remember { mutableStateOf<UiEvent.ApplyServiceChange.Mode?>(null) }
        var applyServiceChangeJob by remember { mutableStateOf<Job?>(null) }

        fun mergeApplyServiceChangeMode(
            current: UiEvent.ApplyServiceChange.Mode?,
            incoming: UiEvent.ApplyServiceChange.Mode,
        ): UiEvent.ApplyServiceChange.Mode =
            when {
                current == UiEvent.ApplyServiceChange.Mode.Restart ||
                    incoming == UiEvent.ApplyServiceChange.Mode.Restart -> {
                    UiEvent.ApplyServiceChange.Mode.Restart
                }

                else -> {
                    incoming
                }
            }

        fun enqueueApplyServiceChange(mode: UiEvent.ApplyServiceChange.Mode) {
            if (currentServiceStatus != Status.Started) {
                return
            }

            pendingApplyServiceChangeMode = mergeApplyServiceChangeMode(pendingApplyServiceChangeMode, mode)

            val activeMode = activeApplyServiceChangeMode
            if (activeMode != null &&
                mergeApplyServiceChangeMode(activeMode, mode) != activeMode
            ) {
                snackbarHostState.currentSnackbarData?.dismiss()
            }

            if (applyServiceChangeJob?.isActive == true) {
                return
            }

            applyServiceChangeJob =
                scope.launch {
                    while (true) {
                        val modeToShow = pendingApplyServiceChangeMode ?: break
                        pendingApplyServiceChangeMode = null
                        activeApplyServiceChangeMode = modeToShow
                        val (message, actionLabel) =
                            when (modeToShow) {
                                UiEvent.ApplyServiceChange.Mode.Reload -> {
                                    getString(R.string.service_reload_required) to
                                        getString(R.string.action_reload)
                                }

                                UiEvent.ApplyServiceChange.Mode.Restart -> {
                                    getString(R.string.service_restart_required) to
                                        getString(R.string.action_restart)
                                }
                            }
                        val result =
                            snackbarHostState.showSnackbar(
                                message = message,
                                actionLabel = actionLabel,
                                duration = androidx.compose.material3.SnackbarDuration.Short,
                            )
                        activeApplyServiceChangeMode = null
                        if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                            try {
                                when (modeToShow) {
                                    UiEvent.ApplyServiceChange.Mode.Reload -> {
                                        withContext(Dispatchers.IO) {
                                            Libbox.newStandaloneCommandClient().serviceReload()
                                        }
                                    }

                                    UiEvent.ApplyServiceChange.Mode.Restart -> {
                                        restartServiceForApplyChange()
                                    }
                                }
                            } catch (e: Exception) {
                                errorMessage = e.message ?: e.toString()
                                showErrorDialog = true
                            }
                        }
                    }
                }
        }

        // Error dialog state for UiEvent.ShowError
        val pendingIntentError = pendingIntentErrorMessage
        LaunchedEffect(pendingIntentError) {
            if (pendingIntentError != null) {
                errorMessage = pendingIntentError
                showErrorDialog = true
                pendingIntentErrorMessage = null
            }
        }
        val topBarState = remember { mutableStateOf(emptyList<TopBarEntry>()) }
        val topBarController = remember { TopBarController(topBarState) }
        val topBarOverride = topBarState.value.lastOrNull()?.content

        fun openRoute(route: String) {
            if (Screen.entries.any { it.route == route }) {
                navController.popBackStack(Screen.Dashboard.route, false)
                ui.openRoot(route)
                return
            }
            try {
                navController.navigate(route) { launchSingleTop = true }
            } catch (_: IllegalArgumentException) {
                errorMessage = "无法打开此页面，请检查链接或更新应用。"
                showErrorDialog = true
            }
        }
        val openNewProfile: (NewProfileArgs) -> Unit = { args ->
            if (remoteServer == null) {
                if (!glassHome) navController.popBackStack(Screen.Dashboard.route, false)
                ui.sample = false
                ui.beginImport(args)
            } else {
                errorMessage = "请先返回本机再导入配置。"
                showErrorDialog = true
            }
        }

        // Handle service alerts
        currentAlert?.let { (alertType, message) ->
            ServiceAlertDialog(
                alertType = alertType,
                message = message,
                onDismiss = { currentAlert = null },
            )
        }

        // Handle UiEvent.ShowError dialog
        LaunchedEffect(showErrorDialog, glassHome, session) {
            if (showErrorDialog && glassHome) {
                ui.notice(errorMessage)
                showErrorDialog = false
            }
        }
        if (showErrorDialog && !glassHome) {
            SelectableMessageDialog(
                title = stringResource(R.string.error_title),
                message = errorMessage,
                onDismiss = { showErrorDialog = false },
            )
        }

        // Handle location permission dialogs
        if (showLocationPermissionDialog) {
            LocationPermissionDialog(onConfirm = {
                showLocationPermissionDialog = false
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    locationPermissionLauncher.launch(
                        arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION),
                    )
                }
            }, onDismiss = { showLocationPermissionDialog = false })
        }

        if (showBackgroundLocationDialog) {
            BackgroundLocationPermissionDialog(onConfirm = {
                showBackgroundLocationDialog = false
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    backgroundLocationPermissionLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                }
            }, onDismiss = { showBackgroundLocationDialog = false })
        }

        if (showLocalNetworkPermissionDialog) {
            LocalNetworkPermissionDialog(onConfirm = {
                showLocalNetworkPermissionDialog = false
                localNetworkPermissionLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
            }, onDismiss = { showLocalNetworkPermissionDialog = false })
        }

        val importPrompt =
            when {
                showImportProfileDialog && pendingImportProfile != null -> {
                    val (name, host, url) = pendingImportProfile!!

                    fun clear() {
                        showImportProfileDialog = false
                        pendingImportProfile = null
                    }
                    ImportPrompt(
                        title = stringResource(R.string.import_remote_profile),
                        message = stringResource(R.string.import_remote_profile_message, name, host),
                        cancel = ::clear,
                        confirm = {
                            clear()
                            openNewProfile(NewProfileArgs(importName = name, importUrl = url))
                        },
                    )
                }

                showImportLocalProfileDialog && pendingImportLocalProfileUri != null && pendingImportLocalProfileName != null -> {
                    val importName = pendingImportLocalProfileName!!
                    val importUri = pendingImportLocalProfileUri!!

                    fun clear() {
                        showImportLocalProfileDialog = false
                        pendingImportLocalProfileName = null
                        pendingImportLocalProfileUri = null
                    }
                    ImportPrompt(
                        title = stringResource(R.string.import_profile_confirm_title),
                        message = stringResource(R.string.import_profile_confirm_message, importName),
                        cancel = ::clear,
                        confirm = {
                            clear()
                            if (RemoteControlManager.remoteServer.value != null) {
                                errorMessage = "请先返回本机再导入配置。"
                                showErrorDialog = true
                            } else {
                                scope.launch {
                                    ui.sample = false
                                    when (val result = importHandler.importFromUri(importUri)) {
                                        is ProfileImportHandler.ImportResult.Success -> {
                                            openRoute(ProfileRoutes.editProfile(result.profile.id))
                                        }

                                        is ProfileImportHandler.ImportResult.Error -> {
                                            errorMessage = result.message
                                            showErrorDialog = true
                                        }
                                    }
                                }
                            }
                        },
                    )
                }

                else -> {
                    null
                }
            }
        if (!glassHome && importPrompt != null) {
            DetailDialog(
                onDismissRequest = importPrompt.cancel,
                title = { Text(importPrompt.title) },
                text = { Text(importPrompt.message) },
                confirmButton = { TextButton(onClick = importPrompt.confirm) { Text(stringResource(R.string.import_action)) } },
                dismissButton = { TextButton(onClick = importPrompt.cancel) { Text(stringResource(R.string.cancel)) } },
            )
        }

        // Handle update check prompt dialog (shown only once on first launch)
        var showUpdateCheckPrompt by remember { mutableStateOf(!Settings.updateCheckPrompted) }
        if (showUpdateCheckPrompt) {
            DetailDialog(
                onDismissRequest = {
                    Settings.updateCheckPrompted = true
                    showUpdateCheckPrompt = false
                },
                title = { Text(stringResource(R.string.check_update)) },
                text = {
                    MarkdownText(
                        markdown =
                            stringResource(
                                if (BuildConfig.FLAVOR == "play") {
                                    R.string.check_update_prompt_play
                                } else {
                                    R.string.check_update_prompt_github
                                },
                            ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        Settings.updateCheckPrompted = true
                        Settings.checkUpdateEnabled = true
                        showUpdateCheckPrompt = false
                        scope.launch(Dispatchers.IO) {
                            try {
                                val result = Vendor.checkUpdateAsync()
                                UpdateState.setUpdate(result)
                            } catch (_: Exception) {
                                UpdateState.setUpdate(null)
                            }
                        }
                    }) {
                        Text(stringResource(R.string.ok))
                    }
                },
                dismissButton = {
                    TextButton(onClick = {
                        Settings.updateCheckPrompted = true
                        showUpdateCheckPrompt = false
                    }) {
                        Text(stringResource(R.string.no_thanks))
                    }
                },
            )
        }

        // Handle update available dialog
        val updateInfo by UpdateState.updateInfo
        val shouldShowUpdateDialog =
            updateInfo != null &&
                updateInfo!!.versionCode > Settings.lastShownUpdateVersion
        var showUpdateDialog by remember { mutableStateOf(true) }

        // Download dialog state
        var showDownloadDialog by remember { mutableStateOf(false) }
        var downloadJob by remember { mutableStateOf<Job?>(null) }
        var downloadError by remember { mutableStateOf<String?>(null) }

        if (showUpdateDialog && shouldShowUpdateDialog) {
            UpdateAvailableDialog(
                updateInfo = updateInfo!!,
                onDismiss = {
                    Settings.lastShownUpdateVersion = updateInfo!!.versionCode
                    showUpdateDialog = false
                },
                onUpdate = {
                    showDownloadDialog = true
                    downloadError = null
                    downloadJob =
                        scope.launch {
                            try {
                                withContext(Dispatchers.IO) {
                                    Vendor.downloadAndInstall(
                                        this@MainActivity,
                                        updateInfo!!.downloadUrl,
                                    )
                                }
                                showDownloadDialog = false
                            } catch (e: Exception) {
                                downloadError = e.message
                            }
                        }
                },
            )
        }

        // Download progress dialog
        if (showDownloadDialog) {
            DetailDialog(
                onDismissRequest = {},
                title = { Text(stringResource(R.string.update)) },
                text = {
                    Column {
                        if (downloadError != null) {
                            Text(
                                downloadError!!,
                                color = MaterialTheme.colorScheme.error,
                            )
                        } else {
                            val progress by UpdateState.downloadProgress
                            val progressValue = progress
                            Column {
                                if (progressValue != null) {
                                    Text("${stringResource(R.string.downloading)} ${(progressValue * 100).toInt()}%")
                                } else {
                                    Text(stringResource(R.string.downloading))
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                if (progressValue != null) {
                                    LinearProgressIndicator(
                                        progress = { progressValue },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                } else {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            downloadJob?.cancel()
                            downloadJob = null
                            showDownloadDialog = false
                            downloadError = null
                            UpdateState.downloadProgress.value = null
                        },
                    ) {
                        Text(stringResource(if (downloadError != null) R.string.ok else android.R.string.cancel))
                    }
                },
            )
        }

        // Initialize the dashboard view model and store reference
        val dashboardViewModel: DashboardViewModel = viewModel()
        if (!::dashboardViewModel.isInitialized) {
            this.dashboardViewModel = dashboardViewModel
        }
        val dashboardUiState by dashboardViewModel.uiState.collectAsState()

        LaunchedEffect(currentServiceStatus) {
            dashboardViewModel.updateServiceStatus(currentServiceStatus)
        }

        if (dashboardUiState.showDeprecatedDialog && dashboardUiState.deprecatedNotes.isNotEmpty()) {
            val note = dashboardUiState.deprecatedNotes.first()
            DetailDialog(
                onDismissRequest = { },
                title = { Text(stringResource(R.string.error_deprecated_warning)) },
                text = { Text(note.message) },
                confirmButton = {
                    TextButton(onClick = { dashboardViewModel.dismissDeprecatedNote() }) {
                        Text(stringResource(R.string.ok))
                    }
                },
                dismissButton =
                    if (!note.migrationLink.isNullOrBlank()) {
                        {
                            TextButton(onClick = {
                                dashboardViewModel.sendGlobalEvent(UiEvent.OpenUrl(note.migrationLink))
                                dashboardViewModel.dismissDeprecatedNote()
                            }) {
                                Text(stringResource(R.string.error_deprecated_documentation))
                            }
                        }
                    } else {
                        null
                    },
            )
        }

        val tailscaleSSHSharedViewModel: TailscaleSSHSharedViewModel = viewModel()

        val isToolsRoute = ui.page == Page.Tools || currentRoute?.startsWith("tools/") == true

        val tailscaleStatusViewModel: TailscaleStatusViewModel = viewModel()
        val tailscaleState by tailscaleStatusViewModel.uiState.collectAsState()
        val usbIPStatusViewModel: USBIPStatusViewModel? =
            if (isToolsRoute) {
                viewModel()
            } else {
                null
            }

        val openConnectStatusViewModel: OpenConnectStatusViewModel? =
            if (isToolsRoute) {
                viewModel()
            } else {
                null
            }

        val openVPNStatusViewModel: OpenVPNStatusViewModel? =
            if (isToolsRoute) {
                viewModel()
            } else {
                null
            }

        val statusTargetActive = if (remoteServer == null) currentServiceStatus == Status.Started else remoteConnected
        DisposableEffect(statusTargetActive, session, isToolsRoute) {
            if (statusTargetActive) {
                tailscaleStatusViewModel.subscribe()
                usbIPStatusViewModel?.subscribe()
                openConnectStatusViewModel?.subscribe()
                openVPNStatusViewModel?.subscribe()
            }
            onDispose {
                tailscaleStatusViewModel.cancel()
                usbIPStatusViewModel?.cancel()
                openConnectStatusViewModel?.cancel()
                openVPNStatusViewModel?.cancel()
            }
        }

        val pendingRoute = pendingNavigationRoute.value
        if (pendingRoute != null && navBackStackEntry != null) {
            LaunchedEffect(pendingRoute) {
                openRoute(pendingRoute)
                pendingNavigationRoute.value = null
            }
        }

        // Collect all UI events from GlobalEventBus
        LaunchedEffect(ui) {
            GlobalEventBus.events.collect { event ->
                when (event) {
                    is UiEvent.ErrorMessage -> {
                        errorMessage = event.message
                        showErrorDialog = true
                    }

                    is UiEvent.OpenUrl -> {
                        openBrowser(event.url)
                    }

                    is UiEvent.RequestStartService -> {
                        startService()
                    }

                    is UiEvent.EditProfile -> {
                        openRoute(ProfileRoutes.editProfile(event.profileId))
                    }

                    is UiEvent.Navigate -> {
                        openRoute(event.route)
                    }

                    is UiEvent.ApplyServiceChange -> {
                        enqueueApplyServiceChange(event.mode)
                    }
                }
            }
        }

        LaunchedEffect(Unit) {
            withContext(Dispatchers.IO) {
                CrashReportManager.refresh()
                OOMReportManager.refresh()
                PowerReportManager.refresh()
            }
        }

        CompositionLocalProvider(LocalTopBarController provides topBarController) {
            Scaffold(
                containerColor = androidx.compose.ui.graphics.Color.Transparent,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = { if (!glassHome) topBarOverride?.invoke() },
            ) { padding ->
                CompositionLocalProvider(LocalScaffoldPadding provides padding) {
                    NavHost(
                        navController = navController,
                        modifier = Modifier.fillMaxSize(),
                        serviceStatus = displayStatus,
                        tailscaleStatusViewModel = tailscaleStatusViewModel,
                        tailscaleSSHSharedViewModel = tailscaleSSHSharedViewModel,
                        usbIPStatusViewModel = usbIPStatusViewModel,
                        openConnectStatusViewModel = openConnectStatusViewModel,
                        openVPNStatusViewModel = openVPNStatusViewModel,
                        dashboardState = dashboardUiState,
                        onDelete = { profile ->
                            dashboardViewModel.deleteProfile(profile)
                            if (dashboardUiState.profiles.size == 1) ui.navigate(0)
                        },
                        onRoot = ui::openRoot,
                        home = {
                            key(session) {
                                val devices =
                                    buildList {
                                        tailscaleState.endpoints.forEach {
                                            add(DeviceLink("Tailscale", "tailscale", it.endpointTag))
                                            add(DeviceLink("Taildrop", "tailscale", it.endpointTag, "/taildrop"))
                                        }
                                        openVPNStatusViewModel?.uiState?.collectAsState()?.value?.endpoints?.forEach {
                                            add(DeviceLink("OpenVPN", "openvpn", it.endpointTag))
                                        }
                                        openConnectStatusViewModel?.uiState?.collectAsState()?.value?.endpoints?.forEach {
                                            add(DeviceLink("OpenConnect", "openconnect", it.endpointTag))
                                        }
                                        usbIPStatusViewModel?.uiState?.collectAsState()?.value?.servers?.forEach {
                                            add(DeviceLink("USB/IP", "usbip", it.serverTag))
                                        }
                                    }
                                KinRoute(dashboardViewModel, tailscaleState.endpoints, ui, devices, { route ->
                                    openRoute(route)
                                    if (route == "tools/network_quality" || route == "tools/stun_test") {
                                        navController.currentBackStackEntry?.savedStateHandle?.set("selected_outbound", ui.outbound)
                                    }
                                }, openNewProfile, if (glassHome) importPrompt else null)
                            }
                        },
                    )
                }
            }
        }
    }

    override fun onServiceStatusChanged(status: Status) {
        currentServiceStatus = status
    }

    fun reconnect() {
        connection.reconnect()
    }

    override fun onServiceAlert(
        type: Alert,
        message: String?,
    ) {
        when (type) {
            Alert.RequestLocationPermission -> {
                return requestLocationPermission()
            }

            else -> {
                currentAlert = Pair(type, message)
            }
        }
    }

    private fun requestLocationPermission() {
        if (!hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)) {
            requestFineLocationPermission()
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            requestBackgroundLocationPermission()
        }
    }

    private fun requestFineLocationPermission() {
        // Show location permission dialog in Compose UI
        showLocationPermissionDialog = true
    }

    private fun requestBackgroundLocationPermission() {
        // Show background location permission dialog in Compose UI
        showBackgroundLocationDialog = true
    }

    private suspend fun restartServiceForApplyChange() {
        if (currentServiceStatus != Status.Started) {
            return
        }

        BoxService.stop()
        while (true) {
            when (currentServiceStatus) {
                Status.Stopped -> {
                    startService()
                    return
                }

                Status.Starting -> {
                    return
                }

                Status.Started, Status.Stopping -> {
                    delay(100L)
                }
            }
        }
    }

    override fun onDestroy() {
        connection.disconnect()
        super.onDestroy()
    }

    @Composable
    private fun ServiceAlertDialog(
        alertType: Alert,
        message: String?,
        onDismiss: () -> Unit,
    ) {
        val title =
            when (alertType) {
                Alert.RequestNotificationPermission -> stringResource(R.string.notification_permission_title)
                Alert.StartCommandServer -> stringResource(R.string.error_start_command_server)
                Alert.CreateService -> stringResource(R.string.error_create_service)
                Alert.StartService -> stringResource(R.string.error_start_service)
                else -> null
            }

        val dialogMessage =
            when (alertType) {
                Alert.RequestVPNPermission -> stringResource(R.string.error_missing_vpn_permission)
                Alert.RequestNotificationPermission -> stringResource(R.string.notification_permission_required_description)
                Alert.EmptyConfiguration -> stringResource(R.string.error_empty_configuration)
                else -> message
            }

        DetailDialog(
            onDismissRequest = onDismiss,
            title = title?.let { { Text(text = it) } },
            text = dialogMessage?.let { { Text(text = it) } },
            confirmButton = {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.ok))
                }
            },
        )
    }

    @Composable
    private fun LocationPermissionDialog(
        onConfirm: () -> Unit,
        onDismiss: () -> Unit,
    ) {
        DetailDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.location_permission_title)) },
            text = { Text(AnnotatedString.fromHtml(stringResource(R.string.location_permission_description))) },
            confirmButton = {
                TextButton(onClick = onConfirm) {
                    Text(stringResource(R.string.ok))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.no_thanks))
                }
            },
        )
    }

    @Composable
    private fun BackgroundLocationPermissionDialog(
        onConfirm: () -> Unit,
        onDismiss: () -> Unit,
    ) {
        DetailDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.location_permission_title)) },
            text = { Text(AnnotatedString.fromHtml(stringResource(R.string.location_permission_background_description))) },
            confirmButton = {
                TextButton(onClick = onConfirm) {
                    Text(stringResource(R.string.ok))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.no_thanks))
                }
            },
        )
    }

    @Composable
    private fun LocalNetworkPermissionDialog(
        onConfirm: () -> Unit,
        onDismiss: () -> Unit,
    ) {
        DetailDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.local_network_permission_title)) },
            text = { Text(stringResource(R.string.local_network_permission_description)) },
            confirmButton = {
                TextButton(onClick = onConfirm) {
                    Text(stringResource(R.string.ok))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.no_thanks))
                }
            },
        )
    }
}

internal fun kinRouteTarget(uri: Uri): Uri? {
    if (uri.scheme !in setOf("kinroute", "sing-box")) return null
    // Keep percent escapes intact until getQueryParameter decodes each value exactly once.
    return if (uri.isOpaque) Uri.parse("kinroute://" + uri.encodedSchemeSpecificPart) else uri
}
