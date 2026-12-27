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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.*
import androidx.core.content.edit
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import io.nekohasekai.sfa.R
import io.nekohasekai.sfa.compose.model.Group
import io.nekohasekai.sfa.compose.model.GroupItem
import io.nekohasekai.sfa.compose.screen.configuration.NewProfileViewModel
import io.nekohasekai.sfa.compose.screen.configuration.ProfileType
import io.nekohasekai.sfa.compose.screen.dashboard.DashboardUiState
import io.nekohasekai.sfa.compose.screen.dashboard.DashboardViewModel
import io.nekohasekai.sfa.compose.screen.dashboard.groups.GroupsViewModel
import io.nekohasekai.sfa.compose.screen.tools.TailscaleEndpointData
import io.nekohasekai.sfa.constant.ServiceMode
import io.nekohasekai.sfa.constant.Status
import io.nekohasekai.sfa.database.Profile
import io.nekohasekai.sfa.database.Settings
import kotlinx.coroutines.*
import org.json.JSONObject
import java.io.File

internal enum class Panel(
    val title: String,
) {
    More("快捷操作"),
    Icons("图标与快捷开关"),
    Profiles("配置文件"),
    Tools("网络工具"),
    Service("服务模式"),
    Range("时间范围"),
    About("KinRoute · 液态玻璃"),
    Connection("连接详情"),
    Paper("更换背景"),
}

internal enum class Page { Main, Add, Auth }

internal class Controls : ViewModel() {
    var tab by mutableIntStateOf(0)
    var section by mutableIntStateOf(0)
    var page by mutableStateOf(Page.Main)
    var panel by mutableStateOf<Panel?>(null)
    var fromForm = false
    var range by mutableIntStateOf(0)
    var sample by mutableStateOf(false)
    var demoStatus by mutableStateOf(Status.Stopped)
    var demoStart by mutableLongStateOf(0L)
    var demoSelected by mutableIntStateOf(0)
    var demoMode by mutableIntStateOf(0)
    var demoVpn by mutableStateOf(true)
    var demoTest by mutableStateOf(false)
    var name by mutableStateOf("")
    var url by mutableStateOf("")
    var auto by mutableStateOf(true)
    var device by mutableStateOf("")
    var waiting by mutableStateOf(false)
    var error by mutableStateOf("")
    var query by mutableStateOf("")
    var sorted by mutableStateOf(false)
    var detail by mutableStateOf<List<Pair<String, String>>>(emptyList())
    var pendingNode by mutableStateOf<Pair<Long, String>?>(null)

    fun navigate(
        t: Int,
        sub: Int = 0,
    ) {
        panel = null
        page = Page.Main
        tab = t
        section = sub
        query = ""
    }

    fun add(example: Boolean = false) {
        panel = null
        page = Page.Add
        error = ""
        if (example) {
            name = "日常订阅"
            url = EXAMPLE
        }
    }

    fun auth() {
        panel = null
        fromForm = page == Page.Add
        page = Page.Auth
    }

    fun back() {
        when {
            panel != null -> panel = null
            page == Page.Auth && fromForm -> page = Page.Add
            page != Page.Main -> page = Page.Main
            tab != 0 -> navigate(0)
            sample -> sample = false
        }
    }

    fun saved() {
        name = ""
        url = ""
        auto = true
        error = ""
        navigate(0)
    }
}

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
    val history: List<Pair<Float, Float>> = emptyList(),
) {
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
    val advanced: () -> Unit,
)

// Only read display fields. Never expose credentials or server addresses as node labels.
private fun offlineGroup(profile: Profile): Group? =
    runCatching {
        val array = JSONObject(File(profile.typed.path).readText()).getJSONArray("outbounds")
        val objects = (0 until array.length()).map { array.getJSONObject(it) }
        val types = objects.associate { it.optString("tag") to it.optString("type") }
        val selectors = objects.filter { it.optString("type") == "selector" }
        val selector = selectors.find { it.optString("tag") == profile.typed.subscriptionTarget } ?: selectors.first()
        val names = selector.getJSONArray("outbounds")
        val items =
            (0 until names.length()).map {
                val tag = names.getString(it)
                val type = types[tag].orEmpty()
                GroupItem(tag, type, type.uppercase(), 0, 0)
            }
        Group(
            selector.getString("tag"),
            "selector",
            "Selector",
            true,
            selector.optString("default").ifEmpty { items.first().tag },
            false,
            items,
        )
    }.getOrNull()

@Composable
internal fun KinRoute(
    dashboard: DashboardViewModel,
    endpoints: List<TailscaleEndpointData>,
    advanced: () -> Unit,
) {
    val ui: Controls = viewModel()
    val creator: NewProfileViewModel = viewModel()
    val groups: GroupsViewModel = viewModel { GroupsViewModel(dashboard.commandClient) }
    val dash by dashboard.uiState.collectAsState()
    val groupState by groups.uiState.collectAsState()
    val form by creator.uiState.collectAsState()
    val profile = dash.profiles.find { it.id == dash.selectedProfileId }
    val context = LocalContext.current

    fun notify(message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    var vpn by remember { mutableStateOf(true) }
    val offline by produceState<Group?>(null, profile, dash.serviceStatus) {
        value = null
        if (profile != null) {
            vpn = withContext(Dispatchers.IO) { Settings.detectServiceMode() == ServiceMode.VPN }
            if (dash.serviceStatus != Status.Started) value = withContext(Dispatchers.IO) { offlineGroup(profile) }
        }
    }
    DisposableEffect(groups) {
        onDispose { groups.updateServiceStatus(Status.Stopped) }
    }
    LaunchedEffect(dash.serviceStatus) {
        groups.updateServiceStatus(dash.serviceStatus)
        if (dash.serviceStatus != Status.Stopped && ui.sample) {
            ui.sample = false
            ui.navigate(0)
        }
    }
    val active = groupState.groups.filter { it.selectable && dash.serviceStatus == Status.Started }
    val live = active.find { it.tag == profile?.typed?.subscriptionTarget } ?: active.firstOrNull()
    LaunchedEffect(profile?.id) {
        if (profile != null && ui.pendingNode?.first != profile.id) ui.pendingNode = null
    }
    val pending = ui.pendingNode?.takeIf { it.first == profile?.id }?.second
    LaunchedEffect(live, pending, profile?.id, dash.serviceStatus) {
        if (pending != null && live != null && dash.serviceStatus == Status.Started) {
            if (live.items.any { it.tag == pending }) groups.selectGroupItem(live.tag, pending)
            ui.pendingNode = null
        }
    }
    LaunchedEffect(form.isSuccess, form.errorMessage) {
        if (form.isSuccess) {
            form.createdProfile?.let { dashboard.selectProfile(it.id) }
            creator.resetAfterCreation()
            ui.sample = false
            ui.saved()
        } else if (form.errorMessage != null) {
            ui.error = "订阅下载或校验失败，请检查地址、网络和订阅格式。"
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
            dashboard.trafficSamples(if (ui.tab == 2) ui.range else 0),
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
            power = { if (profile != null) dashboard.toggleService() else ui.panel = Panel.Profiles },
            select = { tag ->
                if (live != null) {
                    groups.selectGroupItem(live.tag, tag)
                    if (data.mode == 2) chooseMode(0)
                } else if (profile != null) {
                    ui.pendingNode = profile.id to tag
                    notify("将在连接后切换至 $tag")
                }
                ui.navigate(0)
            },
            test = { if (live != null) groups.urlTestGroup(live.tag) else notify("请先连接具有节点选择组的配置") },
            mode = ::chooseMode,
            save = { name, url, auto ->
                if (!creator.uiState.value.isSaving) {
                    creator.updateProfileType(ProfileType.Remote)
                    creator.updateName(name)
                    creator.updateRemoteUrl(url)
                    creator.updateAutoUpdate(auto)
                    creator.updateAutoUpdateInterval("1440")
                    creator.validateAndCreateProfile()
                }
            },
            profile = { dashboard.selectProfile(it.id) },
            edit = dashboard::editProfile,
            refresh = dashboard::updateProfile,
            advanced = advanced,
        )
    if (ui.sample) Example(ui, actions) else RouteSurface(ui, data, actions)
}

@Composable
internal fun RouteSurface(
    ui: Controls,
    model: Model,
    actions: Actions,
) {
    val context = LocalContext.current
    var dark by remember { mutableStateOf(context.prefs().getBoolean("dark", false)) }
    var saved by remember { mutableStateOf(Paper()) }
    var paper by remember { mutableStateOf(saved) }
    LaunchedEffect(Unit) {
        saved = context.readPaper()
        paper = saved
    }
    val image by produceState<android.graphics.Bitmap?>(null, paper.id, paper.photo) {
        value =
            if (paper.custom) {
                paper.photo
            } else {
                withContext(Dispatchers.IO) {
                    BitmapFactory.decodeResource(context.resources, walls[paper.id])
                }
            }
    }
    val view = LocalView.current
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

    fun theme() {
        dark = !dark
        context.prefs().edit { putBoolean("dark", dark) }
    }

    fun closePaper(apply: Boolean) {
        if (apply) saved = paper else paper = saved
        ui.panel = null
    }
    BackHandler(ui.panel != null || ui.page != Page.Main || ui.tab != 0 || ui.sample) {
        if (ui.panel == Panel.Paper) {
            closePaper(false)
        } else if (!model.saving) {
            ui.back()
        }
    }
    var origin by remember { mutableStateOf(Offset.Zero) }
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(
                androidx.compose.ui.graphics
                    .Color(0xffa1ccf4),
            ).onGloballyPositioned { origin = it.positionInRoot() },
    ) {
        val bitmap = image ?: return@BoxWithConstraints
        val viewport = IntSize(constraints.maxWidth, constraints.maxHeight)
        val sub = ui.page != Page.Main || ui.tab != 0
        val bg = remember(bitmap, viewport, origin, paper, dark, sub) { Scene(bitmap, viewport, origin, paper, dark, sub) }
        val editing = ui.panel == Panel.Paper
        val short = maxHeight <= 780.dp
        CompositionLocalProvider(LocalScene provides bg, LocalShort provides short) {
            Backdrop(Modifier.matchParentSize())
            if (!editing || (!sub && !paper.custom)) {
                Box(
                    Modifier
                        .matchParentSize()
                        .then(if (ui.panel != null && !editing) Modifier.blur(5.dp) else Modifier)
                        .safeDrawingPadding(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Column(Modifier.widthIn(max = 600.dp).fillMaxSize()) {
                        Header(ui, model, ::theme, actions.test)
                        key(ui.page, ui.tab) {
                            val enter = remember { Animatable(0f) }
                            LaunchedEffect(Unit) { enter.animateTo(1f, tween(310)) }
                            Box(
                                Modifier.weight(1f).fillMaxWidth().graphicsLayer {
                                    alpha = .25f + .75f * enter.value
                                    translationY = (1 - enter.value) * (if (ui.page == Page.Main) 7.dp else 24.dp).toPx()
                                },
                            ) {
                                when (ui.page) {
                                    Page.Add -> {
                                        AddPage(ui, model, actions)
                                    }

                                    Page.Auth -> {
                                        AuthPage(ui, model)
                                    }

                                    Page.Main -> {
                                        when (ui.tab) {
                                            0 -> Home(ui, model, actions)
                                            1 -> Nodes(ui, model, actions)
                                            2 -> ActivityPage(ui, model)
                                            else -> SettingsPage(ui, model, ::theme)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (ui.page == Page.Main && !editing) {
                        Glass(
                            Modifier
                                .align(Alignment.BottomCenter)
                                .widthIn(max = 600.dp)
                                .padding(
                                    horizontal =
                                        if (this@BoxWithConstraints.maxWidth <=
                                            360.dp
                                        ) {
                                            13.dp
                                        } else {
                                            21.dp
                                        },
                                ).padding(bottom = 13.dp)
                                .fillMaxWidth(),
                            45.dp,
                            Finish.Nav,
                        ) {
                            Selector(listOf("首页", "节点", "活动", "设置"), ui.tab, true) { ui.navigate(it) }
                        }
                    }
                }
            }
            if (editing) {
                WallpaperEditor(saved, { paper = it }, ::closePaper)
            } else {
                ui.panel?.let { Sheet(it, ui, model, actions) }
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
) {
    val narrow = LocalConfiguration.current.screenWidthDp <= 370
    val setup = ui.page != Page.Main
    val bg = scene

    fun toggle() = theme()
    Row(
        Modifier
            .fillMaxWidth()
            .height(if (LocalShort.current) 62.dp else 72.dp)
            .padding(start = if (narrow) 13.dp else 25.dp, end = if (narrow) 13.dp else 22.dp),
        Arrangement.SpaceBetween,
        Alignment.CenterVertically,
    ) {
        when {
            setup -> {
                RoundAction(Glyph.Back, "返回") { if (!model.saving) ui.back() }
                Label(if (ui.page == Page.Add) "新增配置" else "Tailscale", 18, weight = 600)
            }

            ui.tab == 0 -> {
                Row(
                    Modifier.tap("图标与快捷开关") { ui.panel = Panel.Icons },
                    Arrangement.spacedBy(if (narrow) 5.dp else 9.dp),
                    Alignment.CenterVertically,
                ) {
                    Brand(if (narrow) 30.dp else 35.dp)
                    Label("KinRoute", if (narrow) 21 else 26, weight = 700, tracking = -.65f)
                    if (ui.sample) Label("示例", 12, bg.blue, 600)
                }
            }

            else -> {
                Label(listOf("首页", "节点", "网络活动", "设置")[ui.tab], 29, weight = 600, tracking = -.8f)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(if (narrow) 6.dp else 9.dp)) {
            if (!setup && ui.tab == 0) RoundAction(Glyph.Picture, "更换背景") { ui.panel = Panel.Paper }
            RoundAction(if (bg.dark) Glyph.Sun else Glyph.Moon, "切换外观", action = ::toggle)
            if (!setup) {
                if (ui.tab == 1 && model.profile != null) {
                    RoundAction(Glyph.Speed, "全部测速", action = test)
                } else {
                    RoundAction(Glyph.More, "更多") { ui.panel = Panel.More }
                }
            }
        }
    }
}
