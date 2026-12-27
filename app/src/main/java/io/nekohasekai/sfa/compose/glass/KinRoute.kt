package io.nekohasekai.sfa.compose.glass

import android.app.Activity
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.*
import androidx.core.content.edit
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import io.nekohasekai.sfa.R
import io.nekohasekai.sfa.compose.model.Group
import io.nekohasekai.sfa.compose.model.GroupItem
import io.nekohasekai.sfa.compose.navigation.NewProfileArgs
import io.nekohasekai.sfa.compose.screen.configuration.NewProfileViewModel
import io.nekohasekai.sfa.compose.screen.configuration.ProfileType
import io.nekohasekai.sfa.compose.screen.connections.ConnectionsViewModel
import io.nekohasekai.sfa.compose.screen.dashboard.CardGroup
import io.nekohasekai.sfa.compose.screen.dashboard.DashboardUiState
import io.nekohasekai.sfa.compose.screen.dashboard.DashboardViewModel
import io.nekohasekai.sfa.compose.screen.dashboard.ImportPrompt
import io.nekohasekai.sfa.compose.screen.dashboard.ProfileTransfers
import io.nekohasekai.sfa.compose.screen.dashboard.groups.GroupsViewModel
import io.nekohasekai.sfa.compose.screen.dashboard.rememberProfileTransfers
import io.nekohasekai.sfa.compose.screen.log.LogViewModel
import io.nekohasekai.sfa.compose.screen.tools.TailscaleEndpointData
import io.nekohasekai.sfa.constant.ServiceMode
import io.nekohasekai.sfa.constant.Status
import io.nekohasekai.sfa.database.Profile
import io.nekohasekai.sfa.database.Settings
import io.nekohasekai.sfa.utils.RemoteControlManager
import kotlinx.coroutines.*
import org.json.JSONObject
import java.io.File

internal const val EXAMPLE = "https://example.com/kinroute.json"
internal val modes = listOf("规则", "全局", "直连")

internal fun modeIndex(mode: String) =
    when (mode.lowercase()) {
        "rule", "规则" -> 0
        "global", "全局" -> 1
        "direct", "直连" -> 2
        else -> -1
    }

internal data class Model(
    val dash: DashboardUiState,
    val group: Group? = null,
    val testing: Boolean = false,
    val endpoint: TailscaleEndpointData? = null,
    val saving: Boolean = false,
    val vpn: Boolean = true,
    val remoteName: String? = null,
    val devices: List<DeviceLink> = emptyList(),
    val history: List<Pair<Float, Float>> = emptyList(),
    val groups: List<Group> = listOfNotNull(group),
    val expanded: Set<String> = emptySet(),
    val connections: ConnectionsViewModel? = null,
    val logs: io.nekohasekai.sfa.compose.screen.log.BaseLogViewModel? = null,
) {
    val empty get() = remoteName == null && dash.profiles.isEmpty()
    val profile = dash.profiles.firstOrNull { it.id == dash.selectedProfileId }
    val node = group?.items?.find { it.tag == group.selected }
    val online = dash.serviceStatus == Status.Started
    val mode = modeIndex(dash.selectedClashMode).coerceAtLeast(0)
}

internal data class Actions(
    val power: () -> Unit,
    val select: (String) -> Unit,
    val test: () -> Unit,
    val mode: (Int) -> Unit,
    val save: (String, String, Boolean) -> Unit,
    val profile: (Profile) -> Unit,
    val edit: (Profile) -> Unit,
    val refresh: (Profile) -> Unit,
    val openRoute: (String) -> Unit,
    val delete: (Profile) -> Unit = {},
    val move: (Int, Int) -> Unit = { _, _ -> },
    val transfers: ProfileTransfers? = null,
    val create: () -> Unit = {},
    val createLocal: () -> Unit = {},
    val pickInGroup: (String, String) -> Unit = { _, _ -> },
    val testNode: (String) -> Unit = {},
    val testGroup: (String) -> Unit = {},
    val expand: (String) -> Unit = {},
    val proxy: (Boolean) -> Unit = {},
    val toggleCard: (CardGroup) -> Unit = {},
    val reorder: (List<CardGroup>) -> Unit = {},
    val resetOrder: () -> Unit = {},
    val loadBoot: () -> Boolean = { true },
    val saveBoot: (Boolean) -> Unit = {},
)

// Only read display fields. Never expose credentials or server addresses as node labels.
private fun offlineGroups(profile: Profile): List<Group> =
    runCatching {
        val array = JSONObject(File(profile.typed.path).readText()).getJSONArray("outbounds")
        val objects = (0 until array.length()).mapNotNull { array.optJSONObject(it) }
        val types = objects.associate { it.optString("tag") to it.optString("type") }
        objects.mapNotNull { selector ->
            val kind = selector.optString("type")
            val tag = selector.optString("tag")
            if (kind !in setOf("selector", "urltest") || tag.isBlank()) return@mapNotNull null
            val names = selector.optJSONArray("outbounds") ?: return@mapNotNull null
            val items =
                (0 until names.length()).mapNotNull { i ->
                    val name = names.optString(i)
                    val type = types[name].orEmpty()
                    if (name.isBlank()) null else GroupItem(name, type, type.uppercase(), 0, 0)
                }
            if (items.isEmpty()) {
                null
            } else {
                Group(
                    tag,
                    kind,
                    kind,
                    kind == "selector",
                    selector.optString("default").ifEmpty { items.first().tag },
                    false,
                    items,
                )
            }
        }
    }.getOrDefault(emptyList())

@Composable
internal fun KinRoute(
    dashboard: DashboardViewModel,
    endpoints: List<TailscaleEndpointData>,
    ui: Controls,
    devices: List<DeviceLink>,
    openRoute: (String) -> Unit,
    openNewProfile: (NewProfileArgs) -> Unit,
    externalImport: ImportPrompt? = null,
) {
    val creator: NewProfileViewModel = viewModel()
    val groups: GroupsViewModel = viewModel { GroupsViewModel(dashboard.commandClient) }
    val local by dashboard.uiState.collectAsState()
    val remote by RemoteControlManager.remoteServer.collectAsState()
    val connected by RemoteControlManager.isConnected.collectAsState()
    val startedAt by RemoteControlManager.startedAt.collectAsState()
    val dash =
        if (remote == null) {
            local
        } else {
            local.copy(
                profiles = emptyList(),
                selectedProfileId = -1L,
                selectedProfileName = null,
                serviceStatus = if (connected) Status.Started else Status.Stopped,
                serviceStartTime = startedAt,
            )
        }
    val transfers =
        if (remote == null && !ui.sample) {
            rememberProfileTransfers(
                dash.profiles,
                ui.menuProfileId ?: dash.selectedProfileId,
                dashboard::editProfile,
                openNewProfile,
                ui::notice,
            )
        } else {
            null
        }
    val groupState by groups.uiState.collectAsState()
    val form by creator.uiState.collectAsState()
    val profile = dash.profiles.find { it.id == dash.selectedProfileId }
    val context = LocalContext.current

    fun notify(message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    var vpn by remember { mutableStateOf(true) }
    val offlineGroups by produceState<List<Group>>(emptyList(), profile, dash.serviceStatus) {
        value = emptyList()
        if (profile != null) {
            vpn = withContext(Dispatchers.IO) { Settings.detectServiceMode() == ServiceMode.VPN }
            if (dash.serviceStatus != Status.Started) value = withContext(Dispatchers.IO) { offlineGroups(profile) }
        }
    }
    DisposableEffect(groups) {
        onDispose { groups.updateServiceStatus(Status.Stopped) }
    }
    LaunchedEffect(dash.serviceStatus) {
        groups.updateServiceStatus(dash.serviceStatus)
        if (dash.serviceStatus == Status.Stopped) {
            ui.outbound = ""
            if (ui.panel == Panel.Outbound) ui.back()
        }
        if (dash.serviceStatus != Status.Stopped && ui.sample) {
            ui.sample = false
            ui.navigate(0)
        }
    }
    val connections: ConnectionsViewModel = viewModel()
    val logs: LogViewModel = viewModel()
    val watching = !ui.sample && ((ui.tab == 2 && ui.section != 2) || ui.page == Page.Connection || ui.page == Page.Groups)
    DisposableEffect(watching, dash.serviceStatus) {
        connections.updateServiceStatus(dash.serviceStatus)
        if (watching) connections.setVisible(true)
        logs.updateServiceStatus(dash.serviceStatus)
        onDispose { if (watching) connections.setVisible(false) }
    }
    LaunchedEffect(groupState.showCloseConnectionsSnackbar) {
        if (groupState.showCloseConnectionsSnackbar) {
            groups.dismissCloseConnectionsSnackbar()
            if (!ui.sample && dash.serviceStatus == Status.Started) ui.show(Panel.CloseAll)
        }
    }
    val available = if (dash.serviceStatus == Status.Started) groupState.groups else offlineGroups
    val offline =
        offlineGroups.find { it.tag == ui.selectedGroup }
            ?: offlineGroups.find { it.tag == profile?.typed?.subscriptionTarget }
            ?: offlineGroups.firstOrNull { it.selectable } ?: offlineGroups.firstOrNull()
    val active = available.filter { it.selectable && dash.serviceStatus == Status.Started }
    val live =
        available.find { it.tag == ui.selectedGroup && dash.serviceStatus == Status.Started }
            ?: active.find { it.tag == profile?.typed?.subscriptionTarget } ?: active.firstOrNull()
            ?: available.firstOrNull { dash.serviceStatus == Status.Started }
    LaunchedEffect(profile?.id) {
        if (profile != null && ui.pendingNode?.first != profile.id) ui.pendingNode = null
    }
    val pending = ui.pendingNode?.takeIf { it.first == profile?.id }?.second
    LaunchedEffect(live, pending, profile?.id, dash.serviceStatus) {
        if (pending != null && live != null && live.selectable && dash.serviceStatus == Status.Started) {
            if (live.items.any { it.tag == pending }) groups.selectGroupItem(live.tag, pending)
            ui.pendingNode = null
        }
    }
    LaunchedEffect(form.isSuccess, form.errorMessage, remote?.id) {
        if (remote != null) return@LaunchedEffect
        if (form.isSuccess) {
            val created = form.createdProfile
            created?.let { dashboard.selectProfile(it.id) }
            creator.resetAfterCreation()
            ui.sample = false
            if (form.profileType == ProfileType.Local && created != null) {
                ui.localCreated()
                dashboard.editProfile(created)
            } else {
                ui.saved()
            }
        } else if (form.errorMessage != null) {
            ui.error = if (form.profileType == ProfileType.Local) "创建失败，请检查配置文件。" else "订阅下载或校验失败，请检查地址、网络和订阅格式。"
            creator.clearError()
        }
    }
    val data =
        Model(
            dash,
            live ?: offline?.let { it.copy(selected = pending ?: it.selected) },
            groupState.testingGroups.isNotEmpty(),
            endpoints.firstOrNull { it.backendState == "Running" } ?: endpoints.firstOrNull(),
            form.isSaving,
            vpn,
            remote?.displayName,
            devices,
            dashboard.trafficSamples(if (ui.tab == 2) ui.range else 0),
            groups = available,
            expanded = groupState.expandedGroups,
            connections = connections,
            logs = logs,
        )

    fun chooseMode(index: Int) {
        val mode = dash.clashModes.find { modeIndex(it) == index }
        when {
            !data.online -> notify("请先启动连接")
            mode != null -> dashboard.selectClashMode(mode)
            else -> notify("当前配置未启用该分流模式")
        }
    }
    val actions =
        Actions(
            power = {
                when {
                    RemoteControlManager.remoteServer.value != null -> ui.open(Page.Remote)
                    profile != null -> dashboard.toggleService()
                    else -> ui.open(Page.Profiles)
                }
            },
            select = { tag ->
                if (data.group?.selectable == false) {
                    ui.notice("这个策略组由内核自动选择节点。")
                    return@Actions
                }
                if (live != null) {
                    groups.selectGroupItem(live.tag, tag)
                    if (data.mode == 2) chooseMode(0)
                } else if (profile != null) {
                    ui.selectedGroup = offline?.tag
                    ui.pendingNode = profile.id to tag
                    notify("将在连接后切换至 $tag")
                }
                ui.navigate(0)
            },
            test = { if (live != null) groups.urlTestGroup(live.tag) else notify("请先连接具有节点选择组的配置") },
            mode = ::chooseMode,
            save = { name, url, auto ->
                if (RemoteControlManager.remoteServer.value == null && !creator.uiState.value.isSaving) {
                    creator.resetAfterCreation()
                    creator.updateProfileType(ProfileType.Remote)
                    creator.updateOrdinarySubscription(ui.source.ordinary)
                    creator.updateSubscriptionUserAgent(ui.source.agent.trim())
                    creator.updateName(name)
                    creator.updateRemoteUrl(url)
                    creator.updateAutoUpdate(auto)
                    creator.updateAutoUpdateInterval(ui.source.minutes)
                    creator.validateAndCreateProfile()
                }
            },
            pickInGroup = { group, node ->
                ui.selectedGroup = group
                if (data.online) {
                    groups.selectGroupItem(group, node)
                } else if (profile != null) {
                    ui.pendingNode = profile.id to node
                }
            },
            testNode = { if (data.online) groups.urlTest(it) else ui.notice("请先启动连接") },
            testGroup = { if (data.online) groups.urlTestGroup(it) else ui.notice("请先启动连接") },
            expand = groups::toggleGroupExpand,
            proxy = { if (remote == null && dash.systemProxyVisible) dashboard.toggleSystemProxy(it) else ui.notice("当前服务不支持系统代理。") },
            createLocal = {
                if (remote == null && !form.isSaving && ui.localName.isNotBlank()) {
                    creator.resetAfterCreation()
                    creator.updateName(ui.localName.trim())
                    ui.importData?.let { creator.initializeFromQRSImport(ui.localName.trim(), it) }
                    creator.validateAndCreateProfile()
                }
            },
            profile = { dashboard.selectProfile(it.id) },
            edit = dashboard::editProfile,
            refresh = dashboard::updateProfile,
            openRoute = openRoute,
            move = dashboard::moveProfile,
            toggleCard = dashboard::toggleCardVisibility,
            reorder = dashboard::reorderCards,
            resetOrder = dashboard::resetCardOrder,
            loadBoot = { Settings.resumeOnBoot },
            saveBoot = { Settings.resumeOnBoot = it },
            delete = {
                dashboard.deleteProfile(it)
                if (dash.profiles.size == 1) ui.navigate(0)
            },
            transfers = transfers,
            create = { openNewProfile(NewProfileArgs()) },
        )
    val example = if (ui.sample) exampleState(ui, actions) else null
    RouteSurface(ui, example?.first ?: data, example?.second ?: actions, externalImport ?: transfers?.prompt)
}

@Composable
internal fun RouteSurface(
    ui: Controls,
    model: Model,
    actions: Actions,
    prompt: ImportPrompt? = null,
) {
    val panel = if (prompt != null) Panel.ConfirmImport else ui.panel
    BackHandler(prompt != null || ui.handlesBack) {
        if (prompt != null) {
            prompt.cancel()
        } else if (ui.panel == null && ui.selectingLogs &&
            (ui.page == Page.Logs || (ui.tab == 2 && ui.section == 2 && ui.page == Page.Main))
        ) {
            ui.clearSelection()
        } else if (!model.saving || ui.panel != null) {
            ui.back()
        }
    }
    val focus = LocalFocusManager.current
    LaunchedEffect(ui.tab, ui.page, panel) { focus.clearFocus(force = true) }
    val stateHolder = rememberSaveableStateHolder()
    val sub = ui.page != Page.Main || ui.tab != 0
    GlassFrame(ui.previewPaper, sub) { saved, theme, applyPaper ->
        val window = layout
        val paper = scene.paper
        val editing = panel == Panel.Paper

        fun closePaper(apply: Boolean) {
            if (apply) applyPaper(paper)
            ui.back()
        }
        if (!editing || (!sub && !paper.custom)) {
            Box(
                Modifier
                    .matchParentSize()
                    .then(if (panel != null && !editing) Modifier.blur(5.dp).clearAndSetSemantics {} else Modifier)
                    .safeDrawingPadding(),
                contentAlignment = Alignment.TopCenter,
            ) {
                val depth = ui.depth
                var previousDepth by remember { mutableIntStateOf(depth) }
                SideEffect { previousDepth = depth }
                val target = Destination(ui.page, ui.tab, depth, model.empty)
                SlidingPages(target, window.rail, Destination::directionTo, Destination::durationTo) { dest, old ->
                    // Retain the previous data while a saved profile replaces the form.
                    val previous = remember { mutableStateOf(model) }
                    if (dest == target && !old) SideEffect { previous.value = model }
                    val data = if (old || dest != target) previous.value else model
                    val main = dest.page == Page.Main
                    val mainInsets = if (main) Modifier.padding(bottom = window.bottom) else Modifier
                    stateHolder.SaveableStateProvider("${dest.page}-${dest.tab}-${dest.depth}-${dest.empty}") {
                        Column(Modifier.fillMaxSize().then(mainInsets)) {
                            AdaptiveInk { ink -> Header(ui, data, theme, actions.test, dest, ink) }
                            val align = if (main && window.rail && dest.tab != 0) Alignment.TopStart else Alignment.TopCenter
                            Box(
                                Modifier.weight(1f).fillMaxWidth().padding(start = if (main) window.railSpace else 0.dp),
                                contentAlignment = align,
                            ) {
                                Box(Modifier.widthIn(max = window.contentLimit(dest)).fillMaxSize()) {
                                    when (dest.page) {
                                        Page.Add -> {
                                            AddPage(ui, data, actions)
                                        }

                                        Page.Auth -> {
                                            AuthPage(ui, data)
                                        }

                                        Page.Main -> {
                                            when (dest.tab) {
                                                0 -> Home(ui, data, actions)
                                                1 -> Nodes(ui, data, actions)
                                                2 -> ActivityPage(ui, data)
                                                else -> SettingsPage(ui, data, theme, actions)
                                            }
                                        }

                                        else -> {
                                            DetailPage(dest.page, ui, data, actions)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (ui.page == Page.Main && !editing) {
                    val fade = remember { Animatable(if (previousDepth > 0) 0f else 1f) }
                    LaunchedEffect(Unit) {
                        fade.animateTo(1f, tween(330, 140, CubicBezierEasing(.22f, .72f, .21f, 1f)))
                    }
                    Glass(
                        Modifier
                            .align(if (window.rail) Alignment.CenterStart else Alignment.BottomCenter)
                            .then(window.navigation)
                            .graphicsLayer { alpha = fade.value },
                        45.dp,
                        Finish.Nav,
                    ) {
                        Selector(listOf("首页", "节点", "活动", "设置"), ui.tab, true, ui::selectTab)
                    }
                }
            }
        }
        if (editing) {
            WallpaperEditor(saved, { ui.previewPaper = it }, ::closePaper)
        } else {
            panel?.let { Sheet(it, ui, model, actions, prompt) }
        }
    }
}

// One wallpaper texture and appearance per Activity, shared by both sides of a slide.
private class FrameState(
    val paper: Paper,
    val texture: Pair<android.graphics.Bitmap, LightMap>,
    val dark: Boolean,
    val toggle: () -> Unit,
    val save: (Paper) -> Unit,
)

internal val LocalReducedMotion = compositionLocalOf { false }
private val LocalFrame = staticCompositionLocalOf<FrameState?> { null }

@Composable
internal fun GlassFrame(
    preview: Paper? = null,
    sub: Boolean = true,
    host: Boolean = false,
    content: @Composable BoxScope.(Paper, () -> Unit, (Paper) -> Unit) -> Unit,
) {
    val context = LocalContext.current
    val parent = LocalFrame.current
    var night by remember { mutableStateOf(context.prefs().getBoolean("dark", false)) }
    val dark = parent?.dark ?: night
    var stored by remember { mutableStateOf<Paper?>(null) }
    if (parent == null) LaunchedEffect(Unit) { stored = context.readPaper() }
    val saved = parent?.paper ?: stored
    val paper = preview ?: saved
    val shared = parent?.takeIf { it.paper.id == paper?.id && (!it.paper.custom || it.paper.photo === paper.photo) }?.texture
    val image =
        shared ?: produceState<Pair<android.graphics.Bitmap, LightMap>?>(null, paper?.id, paper?.photo) {
            if (paper == null) return@produceState
            value =
                withContext(Dispatchers.IO) {
                    val bitmap = if (paper.custom) paper.photo else BitmapFactory.decodeResource(context.resources, walls[paper.id])
                    bitmap?.let {
                        it.setHasMipMap(true)
                        it to LightMap.from(it)
                    }
                }
        }.value
    val view = LocalView.current
    if (parent == null) {
        DisposableEffect(dark, view) {
            val bars = (context as? Activity)?.let { WindowCompat.getInsetsController(it.window, view) }
            val wasLight = bars?.isAppearanceLightStatusBars
            val navLight = bars?.isAppearanceLightNavigationBars
            bars?.isAppearanceLightStatusBars = !dark
            bars?.isAppearanceLightNavigationBars = !dark
            onDispose {
                if (wasLight != null) bars.isAppearanceLightStatusBars = wasLight
                if (navLight != null) bars.isAppearanceLightNavigationBars = navLight
            }
        }
    }

    fun theme() {
        if (parent != null) {
            parent.toggle()
            return
        }
        night = !night
        context.prefs().edit { putBoolean("dark", night) }
    }

    var origin by remember { mutableStateOf(Offset.Zero) }
    val loading = if (dark) Color(0xff081e37) else Color(0xffa1ccf4)
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .then(if (parent == null) Modifier.background(loading) else Modifier)
            .onGloballyPositioned { origin = it.positionInRoot() },
    ) {
        if (paper == null) return@BoxWithConstraints
        val (bitmap, lightMap) = image ?: return@BoxWithConstraints
        val viewport = IntSize(constraints.maxWidth, constraints.maxHeight)
        // A NavHost entry moves relative to the window. Its lenses must stay
        // registered to the host's wallpaper, not to the sliding entry.
        val fixed = parent != null && paper == parent.paper
        val anchor = if (fixed) scene.origin else origin
        val tablet = maxWidth >= 600.dp
        val bg =
            remember(bitmap, viewport, anchor, paper, dark, sub, tablet) {
                Scene(bitmap, viewport, anchor, paper, dark, sub, tablet, lightMap)
            }
        val window = remember(maxWidth, maxHeight) { RouteLayout(maxWidth, maxHeight) }
        // Compose initializes its system scale observer on first read. Do this
        // outside snapshotFlow, whose read-only snapshot forbids initialization.
        val reduced =
            if (parent != null) {
                LocalReducedMotion.current
            } else {
                val scope = rememberCoroutineScope()
                val motion = scope.coroutineContext[androidx.compose.ui.MotionDurationScale]
                motion?.scaleFactor == 0f
            }
        CompositionLocalProvider(
            LocalScene provides bg,
            LocalLayout provides window,
            LocalShort provides window.short,
            LocalReducedMotion provides reduced,
        ) {
            if (fixed) {
                Canvas(Modifier.matchParentSize()) {
                    val delta = anchor - origin
                    translate(delta.x, delta.y) { drawRect(bg.veil, size = bg.viewport.toSize()) }
                }
            } else {
                Backdrop(Modifier.matchParentSize(), underlay = host)
            }
            val update: (Paper) -> Unit = parent?.save ?: { stored = it }
            if (host) {
                val frame = remember(paper, image, dark) { FrameState(paper, image, dark, ::theme, update) }
                CompositionLocalProvider(LocalFrame provides frame) { content(paper, ::theme, update) }
            } else {
                content(saved ?: paper, ::theme, update)
            }
        }
    }
}

@Composable
internal fun Brand(size: Dp) {
    Image(
        ImageBitmap.imageResource(R.drawable.kin_brand),
        null,
        Modifier.size(size),
        filterQuality = FilterQuality.Medium,
    )
}

@Composable
private fun Header(
    ui: Controls,
    model: Model,
    theme: () -> Unit,
    test: () -> Unit,
    dest: Destination,
    modifier: Modifier,
) {
    val w = layout
    val narrow = w.width <= 370.dp
    val setup = dest.page != Page.Main
    val bg = scene

    fun toggle() = theme()
    Row(
        modifier
            .fillMaxWidth()
            .height(w.header)
            .padding(
                start =
                    if (w.tablet) {
                        w.gutter
                    } else if (narrow) {
                        13.dp
                    } else {
                        25.dp
                    },
                end =
                    if (w.tablet) {
                        w.gutter
                    } else if (narrow) {
                        13.dp
                    } else {
                        22.dp
                    },
            ),
        Arrangement.SpaceBetween,
        Alignment.CenterVertically,
    ) {
        when {
            setup -> {
                RoundAction(Glyph.Back, "返回") {
                    if (dest.page == Page.Logs &&
                        ui.selectingLogs
                    ) {
                        ui.clearSelection()
                    } else if (!model.saving) {
                        ui.back()
                    }
                }
                Label(dest.page.title, 18, weight = 600)
            }

            model.remoteName != null -> {
                Column(Modifier.weight(1f).tap("远程控制") { ui.open(Page.Remote) }.padding(end = 8.dp)) {
                    Label(listOf("KinRoute", "节点", "网络活动", "设置")[dest.tab], if (w.tablet) 28 else 23, weight = 600)
                    Label((if (model.online) "远程 · " else "中断 · ") + model.remoteName, 13, bg.blue, 600)
                }
            }

            dest.tab == 0 -> {
                Row(
                    Modifier.tap("图标与快捷开关") { ui.show(Panel.Icons) },
                    Arrangement.spacedBy(
                        if (w.tablet) {
                            12.dp
                        } else if (narrow) {
                            5.dp
                        } else {
                            9.dp
                        },
                    ),
                    Alignment.CenterVertically,
                ) {
                    Brand(
                        if (w.tablet) {
                            40.dp
                        } else if (narrow) {
                            30.dp
                        } else {
                            35.dp
                        },
                    )
                    Label(
                        "KinRoute",
                        if (w.tablet) {
                            29
                        } else if (narrow) {
                            21
                        } else {
                            26
                        },
                        weight = 700,
                        tracking = -.65f,
                    )
                    if (ui.sample) Label("示例", 12, bg.blue, 600)
                }
            }

            else -> {
                Label(listOf("首页", "节点", "网络活动", "设置")[dest.tab], if (w.tablet) 30 else 29, weight = 600, tracking = -.8f)
            }
        }
        Row(
            horizontalArrangement =
                Arrangement.spacedBy(
                    if (w.tablet) {
                        13.dp
                    } else if (narrow) {
                        6.dp
                    } else {
                        9.dp
                    },
                ),
        ) {
            if (!setup && dest.tab == 0) RoundAction(Glyph.Picture, "更换背景") { ui.show(Panel.Paper) }
            RoundAction(if (bg.dark) Glyph.Sun else Glyph.Moon, "切换外观", action = ::toggle)
            if (!setup) {
                if (dest.tab == 1 && !model.empty) {
                    RoundAction(Glyph.Speed, "全部测速", action = test)
                } else {
                    RoundAction(Glyph.More, "更多") { ui.show(Panel.More) }
                }
            }
        }
    }
}
