package io.nekohasekai.sfa.compose.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import io.nekohasekai.sfa.compose.glass.DetailBody
import io.nekohasekai.sfa.compose.glass.DetailHeader
import io.nekohasekai.sfa.compose.glass.GlassDestination
import io.nekohasekai.sfa.compose.glass.ProfileEditor
import io.nekohasekai.sfa.compose.glass.slideCurve
import io.nekohasekai.sfa.compose.screen.log.HookLogScreen
import io.nekohasekai.sfa.compose.screen.privilegesettings.PrivilegeSettingsManageScreen
import io.nekohasekai.sfa.compose.screen.profileoverride.PerAppProxyScreen
import io.nekohasekai.sfa.compose.screen.settings.AppSettingsScreen
import io.nekohasekai.sfa.compose.screen.settings.CoreSettingsScreen
import io.nekohasekai.sfa.compose.screen.settings.EditRemoteServerScreen
import io.nekohasekai.sfa.compose.screen.settings.FDroidMirrorScreen
import io.nekohasekai.sfa.compose.screen.settings.PrivilegeSettingsScreen
import io.nekohasekai.sfa.compose.screen.settings.ProfileOverrideScreen
import io.nekohasekai.sfa.compose.screen.settings.RemoteControlScreen
import io.nekohasekai.sfa.compose.screen.settings.ServiceSettingsScreen
import io.nekohasekai.sfa.compose.screen.settings.TailscaleFontPickerScreen
import io.nekohasekai.sfa.compose.screen.settings.TailscaleGhosttyConfigEditorScreen
import io.nekohasekai.sfa.compose.screen.settings.TailscaleTerminalConfigScreen
import io.nekohasekai.sfa.compose.screen.settings.TailscaleThemePickerScreen
import io.nekohasekai.sfa.compose.screen.tools.CrashReportDetailScreen
import io.nekohasekai.sfa.compose.screen.tools.CrashReportFileContentScreen
import io.nekohasekai.sfa.compose.screen.tools.CrashReportListScreen
import io.nekohasekai.sfa.compose.screen.tools.CrashReportMetadataScreen
import io.nekohasekai.sfa.compose.screen.tools.NetworkQualityScreen
import io.nekohasekai.sfa.compose.screen.tools.OOMReportDetailScreen
import io.nekohasekai.sfa.compose.screen.tools.OOMReportFileContentScreen
import io.nekohasekai.sfa.compose.screen.tools.OOMReportListScreen
import io.nekohasekai.sfa.compose.screen.tools.OOMReportMetadataScreen
import io.nekohasekai.sfa.compose.screen.tools.OpenConnectEndpointScreen
import io.nekohasekai.sfa.compose.screen.tools.OpenConnectStatusViewModel
import io.nekohasekai.sfa.compose.screen.tools.OpenVPNEndpointScreen
import io.nekohasekai.sfa.compose.screen.tools.OpenVPNStatusViewModel
import io.nekohasekai.sfa.compose.screen.tools.OutboundPickerScreen
import io.nekohasekai.sfa.compose.screen.tools.PowerReportDetailScreen
import io.nekohasekai.sfa.compose.screen.tools.PowerReportFileContentScreen
import io.nekohasekai.sfa.compose.screen.tools.PowerReportListScreen
import io.nekohasekai.sfa.compose.screen.tools.PowerReportMetadataScreen
import io.nekohasekai.sfa.compose.screen.tools.STUNTestScreen
import io.nekohasekai.sfa.compose.screen.tools.TaildropInboxScreen
import io.nekohasekai.sfa.compose.screen.tools.TaildropViewModel
import io.nekohasekai.sfa.compose.screen.tools.TailscaleEndpointScreen
import io.nekohasekai.sfa.compose.screen.tools.TailscaleExitNodePickerScreen
import io.nekohasekai.sfa.compose.screen.tools.TailscalePeerScreen
import io.nekohasekai.sfa.compose.screen.tools.TailscaleSSHPromptScreen
import io.nekohasekai.sfa.compose.screen.tools.TailscaleSSHSharedViewModel
import io.nekohasekai.sfa.compose.screen.tools.TailscaleSSHTerminalScreen
import io.nekohasekai.sfa.compose.screen.tools.TailscaleStatusViewModel
import io.nekohasekai.sfa.compose.screen.usbip.USBIPDeviceDetailScreen
import io.nekohasekai.sfa.compose.screen.usbip.USBIPServerScreen
import io.nekohasekai.sfa.compose.screen.usbip.USBIPStatusViewModel
import io.nekohasekai.sfa.constant.Status

@Composable
fun NavHost(
    navController: NavHostController,
    serviceStatus: Status = Status.Stopped,
    tailscaleStatusViewModel: TailscaleStatusViewModel? = null,
    tailscaleSSHSharedViewModel: TailscaleSSHSharedViewModel? = null,
    usbIPStatusViewModel: USBIPStatusViewModel? = null,
    openConnectStatusViewModel: OpenConnectStatusViewModel? = null,
    openVPNStatusViewModel: OpenVPNStatusViewModel? = null,
    modifier: Modifier = Modifier,
    dashboardState: io.nekohasekai.sfa.compose.screen.dashboard.DashboardUiState =
        io.nekohasekai.sfa.compose.screen.dashboard
            .DashboardUiState(),
    onDelete: (io.nekohasekai.sfa.database.Profile) -> Unit,
    onRoot: (String) -> Unit,
    home: @Composable () -> Unit,
) {
    val dash = rememberUpdatedState(dashboardState)
    val currentHome = rememberUpdatedState(home)
    val delete = rememberUpdatedState(onDelete)
    val currentRoot = rememberUpdatedState(onRoot)
    val status = rememberUpdatedState(serviceStatus)
    val usb = rememberUpdatedState(usbIPStatusViewModel)
    val openConnect = rememberUpdatedState(openConnectStatusViewModel)
    val openVPN = rememberUpdatedState(openVPNStatusViewModel)
    val config = LocalConfiguration.current
    val rail = config.screenWidthDp >= 600 && config.screenWidthDp > config.screenHeightDp
    val forward = if (rail) AnimatedContentTransitionScope.SlideDirection.Up else AnimatedContentTransitionScope.SlideDirection.Left
    val backward = if (rail) AnimatedContentTransitionScope.SlideDirection.Down else AnimatedContentTransitionScope.SlideDirection.Right
    androidx.navigation.compose.NavHost(
        navController = navController,
        startDestination = Screen.Dashboard.route,
        modifier = modifier,
        enterTransition = { slideIntoContainer(forward, tween(585, easing = slideCurve)) },
        exitTransition = { slideOutOfContainer(forward, tween(585, easing = slideCurve)) },
        popEnterTransition = { slideIntoContainer(backward, tween(585, easing = slideCurve)) },
        popExitTransition = { slideOutOfContainer(backward, tween(585, easing = slideCurve)) },
    ) {
        composable(Screen.Dashboard.route) { currentHome.value() }

        // Older notifications and restored destinations resolve into the single KinRoute root.
        Screen.entries.filterNot { it == Screen.Dashboard }.forEach { screen ->
            composable(screen.route) {
                LaunchedEffect(Unit) {
                    navController.popBackStack(Screen.Dashboard.route, false)
                    currentRoot.value(screen.route)
                }
            }
        }

        composable(ProfileRoutes.NewProfile) {
            LaunchedEffect(Unit) {
                navController.popBackStack(Screen.Dashboard.route, false)
                currentRoot.value(ProfileRoutes.NewProfile)
            }
        }

        composable(
            route = ProfileRoutes.EditProfile,
            arguments =
                listOf(
                    navArgument("profileId") {
                        type = NavType.LongType
                    },
                ),
        ) { backStackEntry ->
            val profileId = backStackEntry.arguments?.getLong("profileId") ?: -1L
            ProfileEditor(profileId, delete.value) { navController.navigateUp() }
        }

        composable("connections/detail/{connectionId}") { entry ->
            val id = entry.arguments?.getString("connectionId").orEmpty()
            LaunchedEffect(id) {
                navController.popBackStack(Screen.Dashboard.route, false)
                currentRoot.value("connections/detail/$id")
            }
        }

        detail(
            route = "tools/network_quality",
        ) {
            NetworkQualityScreen(navController = navController, serviceStatus = status.value)
        }

        detail(
            route = "tools/stun_test",
        ) {
            STUNTestScreen(navController = navController, serviceStatus = status.value)
        }

        detail(
            route = "tools/usbip/{serverTag}",
            arguments = listOf(navArgument("serverTag") { type = NavType.StringType }),
        ) { backStackEntry ->
            val serverTag = backStackEntry.arguments?.getString("serverTag") ?: return@detail
            val usbIPViewModel: USBIPStatusViewModel = usb.value ?: viewModel()
            USBIPServerScreen(navController = navController, viewModel = usbIPViewModel, serverTag = serverTag)
        }

        detail(
            route = "tools/usbip/{serverTag}/device/{deviceKey}",
            arguments =
                listOf(
                    navArgument("serverTag") { type = NavType.StringType },
                    navArgument("deviceKey") { type = NavType.StringType },
                ),
        ) { backStackEntry ->
            val serverTag = backStackEntry.arguments?.getString("serverTag") ?: return@detail
            val deviceKey = backStackEntry.arguments?.getString("deviceKey") ?: return@detail
            val usbIPViewModel: USBIPStatusViewModel = usb.value ?: viewModel()
            USBIPDeviceDetailScreen(navController = navController, viewModel = usbIPViewModel, serverTag = serverTag, deviceKey = deviceKey)
        }

        detail(
            route = "tools/outbound_picker/{selectedOutbound}",
            arguments = listOf(navArgument("selectedOutbound") { type = NavType.StringType }),
        ) { backStackEntry ->
            val selectedOutbound = backStackEntry.arguments?.getString("selectedOutbound").orEmpty()
            OutboundPickerScreen(navController = navController, selectedOutbound = selectedOutbound)
        }

        detail(
            route = "tools/outbound_picker?selectedOutbound={selectedOutbound}",
            arguments =
                listOf(
                    navArgument("selectedOutbound") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                ),
        ) { backStackEntry ->
            val selectedOutbound = backStackEntry.arguments?.getString("selectedOutbound").orEmpty()
            OutboundPickerScreen(navController = navController, selectedOutbound = selectedOutbound)
        }

        detail(
            route = "tools/openconnect/{endpointTag}",
            arguments = listOf(navArgument("endpointTag") { type = NavType.StringType }),
        ) { backStackEntry ->
            val endpointTag = backStackEntry.arguments?.getString("endpointTag") ?: return@detail
            val openConnectViewModel: OpenConnectStatusViewModel = openConnect.value ?: viewModel()
            OpenConnectEndpointScreen(navController = navController, viewModel = openConnectViewModel, endpointTag = endpointTag)
        }

        detail(
            route = "tools/openvpn/{endpointTag}",
            arguments = listOf(navArgument("endpointTag") { type = NavType.StringType }),
        ) { backStackEntry ->
            val endpointTag = backStackEntry.arguments?.getString("endpointTag") ?: return@detail
            val openVPNViewModel: OpenVPNStatusViewModel = openVPN.value ?: viewModel()
            OpenVPNEndpointScreen(navController = navController, viewModel = openVPNViewModel, endpointTag = endpointTag)
        }

        detail(
            route = "tools/tailscale/{endpointTag}",
            arguments = listOf(navArgument("endpointTag") { type = NavType.StringType }),
        ) { backStackEntry ->
            val endpointTag = backStackEntry.arguments?.getString("endpointTag") ?: return@detail
            val tailscaleViewModel: TailscaleStatusViewModel = tailscaleStatusViewModel ?: viewModel()
            val sshSharedViewModel: TailscaleSSHSharedViewModel = tailscaleSSHSharedViewModel ?: viewModel()
            TailscaleEndpointScreen(
                navController = navController,
                viewModel = tailscaleViewModel,
                sshSharedViewModel = sshSharedViewModel,
                endpointTag = endpointTag,
            )
        }

        detail(
            route = "tools/tailscale/{endpointTag}/taildrop",
            arguments = listOf(navArgument("endpointTag") { type = NavType.StringType }),
        ) { backStackEntry ->
            val endpointTag = backStackEntry.arguments?.getString("endpointTag") ?: return@detail
            val taildropViewModel: TaildropViewModel = viewModel()
            TaildropInboxScreen(
                navController = navController,
                viewModel = taildropViewModel,
                endpointTag = endpointTag,
            )
        }

        detail(
            "tools/tailscale/{endpointTag}/taildrop/file/{fileName}",
            arguments =
                listOf(
                    navArgument("endpointTag") { type = NavType.StringType },
                    navArgument("fileName") { type = NavType.StringType },
                ),
        ) { entry ->
            TaildropInboxScreen(
                navController,
                viewModel(),
                entry.arguments?.getString("endpointTag") ?: return@detail,
                entry.arguments?.getString("fileName") ?: return@detail,
            )
        }
        detail(
            route = "tools/tailscale/{endpointTag}/send?peer={peer}",
            arguments =
                listOf(
                    navArgument("endpointTag") { type = NavType.StringType },
                    navArgument("peer") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue =
                            null
                    },
                ),
        ) { entry ->
            io.nekohasekai.sfa.compose.glass.SendFiles(
                tailscaleStatusViewModel ?: viewModel(),
                status.value,
                initialTag = entry.arguments?.getString("endpointTag"),
                initialPeer = entry.arguments?.getString("peer"),
                dropped = entry.savedStateHandle["dropped"],
            ) { navController.navigateUp() }
        }

        detail(
            route = "tools/tailscale/{endpointTag}/exit_node",
            arguments = listOf(navArgument("endpointTag") { type = NavType.StringType }),
        ) { backStackEntry ->
            val endpointTag = backStackEntry.arguments?.getString("endpointTag") ?: return@detail
            val tailscaleViewModel: TailscaleStatusViewModel = tailscaleStatusViewModel ?: viewModel()
            TailscaleExitNodePickerScreen(navController = navController, viewModel = tailscaleViewModel, endpointTag = endpointTag)
        }

        detail(
            "tools/tailscale/{endpointTag}/peer/{peerId}/ping",
            arguments =
                listOf(
                    navArgument("endpointTag") { type = NavType.StringType },
                    navArgument("peerId") { type = NavType.StringType },
                ),
        ) { entry ->
            TailscalePeerScreen(
                navController,
                tailscaleStatusViewModel ?: viewModel(),
                entry.arguments?.getString("endpointTag") ?: return@detail,
                entry.arguments?.getString("peerId") ?: return@detail,
                ping = true,
            )
        }
        detail(
            route = "tools/tailscale/{endpointTag}/peer/{peerId}",
            arguments =
                listOf(
                    navArgument("endpointTag") { type = NavType.StringType },
                    navArgument("peerId") { type = NavType.StringType },
                ),
        ) { backStackEntry ->
            val endpointTag = backStackEntry.arguments?.getString("endpointTag") ?: return@detail
            val peerId = backStackEntry.arguments?.getString("peerId") ?: return@detail
            val tailscaleViewModel: TailscaleStatusViewModel = tailscaleStatusViewModel ?: viewModel()
            TailscalePeerScreen(navController = navController, viewModel = tailscaleViewModel, endpointTag = endpointTag, peerId = peerId)
        }

        detail(
            route = "tools/tailscale/{endpointTag}/peer/{peerId}/ssh",
            arguments =
                listOf(
                    navArgument("endpointTag") { type = NavType.StringType },
                    navArgument("peerId") { type = NavType.StringType },
                ),
        ) { backStackEntry ->
            val endpointTag = backStackEntry.arguments?.getString("endpointTag") ?: return@detail
            val peerId = backStackEntry.arguments?.getString("peerId") ?: return@detail
            val tailscaleViewModel: TailscaleStatusViewModel = tailscaleStatusViewModel ?: viewModel()
            val sshSharedViewModel: TailscaleSSHSharedViewModel = tailscaleSSHSharedViewModel ?: viewModel()
            TailscaleSSHPromptScreen(
                navController = navController,
                sharedViewModel = sshSharedViewModel,
                viewModel = tailscaleViewModel,
                endpointTag = endpointTag,
                peerId = peerId,
            )
        }

        detail(
            route = "tools/tailscale/{endpointTag}/peer/{peerId}/terminal",
            arguments =
                listOf(
                    navArgument("endpointTag") { type = NavType.StringType },
                    navArgument("peerId") { type = NavType.StringType },
                ),
        ) { backStackEntry ->
            val sshSharedViewModel: TailscaleSSHSharedViewModel = tailscaleSSHSharedViewModel ?: viewModel()
            val tailscaleViewModel: TailscaleStatusViewModel = tailscaleStatusViewModel ?: viewModel()
            TailscaleSSHTerminalScreen(
                navController = navController,
                sharedViewModel = sshSharedViewModel,
                tailscaleViewModel = tailscaleViewModel,
            )
        }

        detail(
            route = "tools/crash_report",
        ) {
            CrashReportListScreen(navController = navController)
        }

        detail(
            route = "tools/crash_report/{reportId}",
            arguments = listOf(navArgument("reportId") { type = NavType.StringType }),
        ) { backStackEntry ->
            val reportId = backStackEntry.arguments?.getString("reportId") ?: return@detail
            CrashReportDetailScreen(navController = navController, reportId = reportId)
        }

        detail(
            route = "tools/crash_report/{reportId}/metadata",
            arguments = listOf(navArgument("reportId") { type = NavType.StringType }),
        ) { backStackEntry ->
            val reportId = backStackEntry.arguments?.getString("reportId") ?: return@detail
            CrashReportMetadataScreen(navController = navController, reportId = reportId)
        }

        detail(
            route = "tools/crash_report/{reportId}/file/{fileKind}",
            arguments =
                listOf(
                    navArgument("reportId") { type = NavType.StringType },
                    navArgument("fileKind") { type = NavType.StringType },
                ),
        ) { backStackEntry ->
            val reportId = backStackEntry.arguments?.getString("reportId") ?: return@detail
            val fileKind = backStackEntry.arguments?.getString("fileKind") ?: return@detail
            CrashReportFileContentScreen(navController = navController, reportId = reportId, fileKind = fileKind)
        }

        detail(
            route = "tools/oom_report",
        ) {
            OOMReportListScreen(navController = navController, serviceStatus = status.value)
        }

        detail(
            route = "tools/oom_report/{reportId}",
            arguments = listOf(navArgument("reportId") { type = NavType.StringType }),
        ) { backStackEntry ->
            val reportId = backStackEntry.arguments?.getString("reportId") ?: return@detail
            OOMReportDetailScreen(navController = navController, reportId = reportId)
        }

        detail(
            route = "tools/oom_report/{reportId}/metadata",
            arguments = listOf(navArgument("reportId") { type = NavType.StringType }),
        ) { backStackEntry ->
            val reportId = backStackEntry.arguments?.getString("reportId") ?: return@detail
            OOMReportMetadataScreen(navController = navController, reportId = reportId)
        }

        detail(
            route = "tools/oom_report/{reportId}/file/{fileKind}",
            arguments =
                listOf(
                    navArgument("reportId") { type = NavType.StringType },
                    navArgument("fileKind") { type = NavType.StringType },
                ),
        ) { backStackEntry ->
            val reportId = backStackEntry.arguments?.getString("reportId") ?: return@detail
            val fileKind = backStackEntry.arguments?.getString("fileKind") ?: return@detail
            OOMReportFileContentScreen(navController = navController, reportId = reportId, fileKind = fileKind)
        }

        detail(
            route = "tools/power_report",
        ) {
            PowerReportListScreen(navController = navController, serviceStatus = status.value)
        }

        detail(
            route = "tools/power_report/{reportId}",
            arguments = listOf(navArgument("reportId") { type = NavType.StringType }),
        ) { backStackEntry ->
            val reportId = backStackEntry.arguments?.getString("reportId") ?: return@detail
            PowerReportDetailScreen(navController = navController, reportId = reportId)
        }

        detail(
            route = "tools/power_report/{reportId}/metadata",
            arguments = listOf(navArgument("reportId") { type = NavType.StringType }),
        ) { backStackEntry ->
            val reportId = backStackEntry.arguments?.getString("reportId") ?: return@detail
            PowerReportMetadataScreen(navController = navController, reportId = reportId)
        }

        detail(
            route = "tools/power_report/{reportId}/file/{fileKind}",
            arguments =
                listOf(
                    navArgument("reportId") { type = NavType.StringType },
                    navArgument("fileKind") { type = NavType.StringType },
                ),
        ) { backStackEntry ->
            val reportId = backStackEntry.arguments?.getString("reportId") ?: return@detail
            val fileKind = backStackEntry.arguments?.getString("fileKind") ?: return@detail
            PowerReportFileContentScreen(navController = navController, reportId = reportId, fileKind = fileKind)
        }

        // Settings subscreens with slide animations
        detail(
            route = "settings/app",
        ) {
            AppSettingsScreen(navController = navController, serviceStatus = status.value)
        }

        detail(
            route = "settings/fdroid_mirror",
        ) {
            FDroidMirrorScreen(navController = navController)
        }

        detail(
            route = "settings/core",
        ) {
            CoreSettingsScreen(navController = navController)
        }

        detail("settings/permissions") {
            DetailHeader("系统权限") { navController.navigateUp() }
            DetailBody {
                io.nekohasekai.sfa.compose.glass
                    .Permissions()
            }
        }
        detail("settings/status") {
            DetailHeader("服务状态") { navController.navigateUp() }
            val current = dash.value
            DetailBody {
                io.nekohasekai.sfa.compose.glass.Summary(
                    io.nekohasekai.sfa.compose.glass.Glyph.Power,
                    if (status.value ==
                        Status.Started
                    ) {
                        "已连接"
                    } else {
                        "未连接"
                    },
                    current.selectedProfileName ?: "本机",
                )
                io.nekohasekai.sfa.compose.glass.Readout(
                    "运行状态",
                    listOf(
                        "活动连接" to current.connectionsCount.toString(),
                        "内存占用" to current.memory,
                        "协程" to current.goroutines,
                        "入站 / 出站" to "${current.connectionsIn} / ${current.connectionsOut}",
                    ),
                )
            }
        }
        detail(
            route = "settings/service",
        ) {
            ServiceSettingsScreen(navController = navController, serviceStatus = status.value)
        }

        detail(
            route = "settings/profile_override",
        ) {
            ProfileOverrideScreen(navController = navController, serviceStatus = status.value)
        }

        detail(
            route = "settings/profile_override/manage",
        ) {
            PerAppProxyScreen(onBack = { navController.navigateUp() }, serviceStatus = status.value)
        }

        detail(
            route = "settings/remote_control",
        ) {
            RemoteControlScreen(navController)
        }

        detail(
            route = "settings/remote_control/new",
        ) {
            EditRemoteServerScreen(navController)
        }
        detail("settings/remote_control/example") {
            EditRemoteServerScreen(navController, example = true)
        }

        detail(
            route = "settings/remote_control/edit/{serverId}",
            arguments = listOf(navArgument("serverId") { type = NavType.LongType }),
        ) { backStackEntry ->
            val serverId = backStackEntry.arguments?.getLong("serverId") ?: -1L
            EditRemoteServerScreen(navController, serverId)
        }

        detail(
            route = "settings/privilege",
        ) {
            PrivilegeSettingsScreen(navController = navController, serviceStatus = status.value)
        }

        detail(
            route = "settings/privilege/manage",
        ) {
            PrivilegeSettingsManageScreen(onBack = { navController.navigateUp() }, serviceStatus = status.value)
        }

        detail(
            route = "settings/tailscale/terminal_config",
        ) {
            TailscaleTerminalConfigScreen(navController = navController)
        }

        detail(
            route = "settings/tailscale/theme_picker/{isDark}",
            arguments = listOf(navArgument("isDark") { type = NavType.StringType }),
        ) { backStackEntry ->
            val isDarkStr = backStackEntry.arguments?.getString("isDark") ?: "false"
            TailscaleThemePickerScreen(navController = navController, isDark = isDarkStr == "true")
        }

        detail(
            route = "settings/tailscale/config_editor/{isDark}",
            arguments = listOf(navArgument("isDark") { type = NavType.StringType }),
        ) { backStackEntry ->
            val isDarkStr = backStackEntry.arguments?.getString("isDark") ?: "false"
            TailscaleGhosttyConfigEditorScreen(navController = navController, isDark = isDarkStr == "true")
        }

        detail(
            route = "settings/tailscale/font_picker",
        ) {
            TailscaleFontPickerScreen(navController = navController)
        }

        detail(
            route = "settings/privilege/logs",
        ) {
            HookLogScreen(onBack = { navController.navigateUp() })
        }
    }
}

private fun NavGraphBuilder.detail(
    route: String,
    arguments: List<NamedNavArgument> = emptyList(),
    content: @Composable (NavBackStackEntry) -> Unit,
) {
    composable(route, arguments = arguments) { entry ->
        val remote =
            io.nekohasekai.sfa.utils.RemoteControlManager.remoteServer
                .collectAsState()
                .value
        val localOnly = (route.startsWith("settings/") && !route.startsWith("settings/remote_control")) || route.contains("_report")
        GlassDestination(fullWidth = route.endsWith("/terminal")) {
            if (localOnly && remote != null) {
                val dispatcher =
                    androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current
                        ?.onBackPressedDispatcher
                DetailHeader("本机功能") { dispatcher?.onBackPressed() }
                DetailBody {
                    io.nekohasekai.sfa.compose.glass.Section {
                        io.nekohasekai.sfa.compose.glass
                            .Caption("当前正在控制 " + remote.displayName + "。请断开远程连接后再访问本机设置或诊断报告。")
                    }
                }
            } else {
                content(entry)
            }
        }
    }
}
