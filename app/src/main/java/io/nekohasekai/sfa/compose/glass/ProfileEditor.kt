package io.nekohasekai.sfa.compose.glass

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.viewmodel.compose.viewModel
import io.nekohasekai.libbox.Libbox
import io.nekohasekai.sfa.compat.ProfileCodeEditor
import io.nekohasekai.sfa.compat.ProfileEditorColors
import io.nekohasekai.sfa.compose.screen.dashboard.rememberProfileTransfers
import io.nekohasekai.sfa.compose.screen.profile.*
import io.nekohasekai.sfa.compose.util.icons.MaterialIconsLibrary
import io.nekohasekai.sfa.database.Profile
import io.nekohasekai.sfa.database.TypedProfile
import io.nekohasekai.sfa.utils.RemoteControlManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat

private enum class EditPage(
    val title: String,
) {
    Form("编辑配置"),
    Icons("配置图标"),
    Code("配置内容"),
    Quota("订阅信息"),
}

private enum class EditDialog(
    val title: String,
) {
    Discard("放弃未保存的修改？"),
    Delete("删除配置？"),
    Target("目标策略组"),
    Share("分享与导出"),
    Message("提示"),
}

@Composable
internal fun ProfileEditor(
    id: Long,
    delete: (Profile) -> Unit,
    exit: () -> Unit,
) {
    val vm: EditProfileViewModel = viewModel()
    val state by vm.uiState.collectAsState()
    val profile = state.profile
    val remote by RemoteControlManager.remoteServer.collectAsState()
    val readOnly = state.profileType == TypedProfile.Type.Remote
    val code: EditProfileContentViewModel =
        viewModel(key = "config-$id-$readOnly", factory = EditProfileContentViewModel.Factory(id, readOnly))
    val json by code.uiState.collectAsState()
    var page by rememberSaveable { mutableStateOf(EditPage.Form) }
    var dialog by remember { mutableStateOf<EditDialog?>(null) }
    var message by remember { mutableStateOf("") }
    var minutes by rememberSaveable { mutableStateOf<String?>(null) }
    val interval = minutes ?: state.autoUpdateInterval.toString()
    val busy = state.isSaving || state.isUpdating || (page == EditPage.Code && json.isLoading)
    val changed = state.hasChanges || interval != state.originalAutoUpdateInterval.toString()
    val focus = LocalFocusManager.current
    val store = rememberSaveableStateHolder()
    var revision by remember { mutableIntStateOf(0) }
    val vpn by produceState<Boolean?>(null, profile, revision) {
        if (profile !=
            null
        ) {
            value =
                withContext(Dispatchers.IO) { runCatching { Libbox.hasTunInbound(File(profile.typed.path).readText()) }.getOrNull() }
        }
    }

    fun notice(text: String) {
        message = text
        dialog = EditDialog.Message
    }

    fun leave() {
        if (page == EditPage.Form) exit() else page = EditPage.Form
    }

    fun back() {
        when {
            dialog != null -> dialog = null
            busy -> Unit
            (page == EditPage.Code && json.hasUnsavedChanges) || (page == EditPage.Form && changed) -> dialog = EditDialog.Discard
            else -> leave()
        }
    }

    fun save() {
        if (busy) return
        val options = SubscriptionOptions(agent = state.subscriptionUserAgent, minutes = interval)
        when {
            state.name.isBlank() -> {
                notice("请输入配置名称")
            }

            (readOnly || state.remoteUrl.isNotBlank()) && subscriptionHost(state.remoteUrl.trim()) == null &&
                state.remoteUrl != state.originalRemoteUrl -> {
                notice("请输入有效的 HTTPS 地址。")
            }

            (readOnly || state.remoteUrl.isNotBlank() || minutes != null) && options.error != null -> {
                notice(requireNotNull(options.error))
            }

            !readOnly && state.remoteUrl.isNotBlank() && state.subscriptionTarget.isBlank() -> {
                notice("请先添加并选择目标策略组。")
            }

            !changed -> {
                exit()
            }

            else -> {
                vm.saveChanges()
            }
        }
    }
    val transfers = rememberProfileTransfers(listOfNotNull(profile), id, {}, {}, ::notice)
    BackHandler(onBack = ::back)
    LaunchedEffect(id, remote?.id) { if (remote == null) vm.loadProfile(id) }
    LaunchedEffect(page, dialog) { focus.clearFocus(force = true) }
    LaunchedEffect(state.showUpdateSuccess) {
        if (state.showUpdateSuccess) {
            revision++
            kotlinx.coroutines.delay(2000)
            vm.clearUpdateSuccess()
        }
    }
    LaunchedEffect(state.saved) { if (state.saved) exit() }
    LaunchedEffect(state.errorMessage) {
        state.errorMessage?.let {
            notice(it)
            vm.clearError()
        }
    }
    LaunchedEffect(json.showSaveSuccessMessage) {
        if (json.showSaveSuccessMessage) {
            code.clearSaveSuccessMessage()
            revision++
            vm.reloadTargets()
            page = EditPage.Form
        }
    }
    GlassFrame { _, theme, _ ->
        val w = layout
        val blur = if (dialog != null) Modifier.blur(5.dp).clearAndSetSemantics {} else Modifier
        SlidingPages(page, w.rail, { from, to -> if (to == EditPage.Form) -1 else 1 }, { _, _ -> 585 }) { current, _ ->
            store.SaveableStateProvider(current.name) {
                Column(Modifier.fillMaxSize().then(blur).safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
                    AdaptiveInk { ink ->
                        Row(
                            ink.fillMaxWidth().height(w.header).padding(horizontal = w.gutter),
                            Arrangement.SpaceBetween,
                            Alignment.CenterVertically,
                        ) {
                            RoundAction(Glyph.Back, "返回", action = ::back)
                            Label(current.title, 18, weight = 600)
                            RoundAction(if (scene.dark) Glyph.Sun else Glyph.Moon, "切换外观", action = theme)
                        }
                    }
                    Box(
                        Modifier
                            .widthIn(
                                max = 772.dp,
                            ).fillMaxSize()
                            .padding(horizontal = (w.width * .04f).coerceIn(16.dp, 40.dp))
                            .padding(top = 8.dp),
                    ) {
                        when {
                            remote != null -> {
                                Caption("请先返回本机再编辑配置。")
                            }

                            state.isLoading -> {
                                Caption("正在读取配置…")
                            }

                            profile == null -> {
                                Caption("配置已不可用，请返回配置文件列表。")
                            }

                            current == EditPage.Icons -> {
                                IconPicker(state.icon) {
                                    vm.updateIcon(it)
                                    leave()
                                }
                            }

                            current == EditPage.Code -> {
                                CodePanel(code, json)
                            }

                            current == EditPage.Quota -> {
                                Quota(state)
                            }

                            else -> {
                                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 36.dp)) {
                                    GroupTitle("基本信息", initial = true)
                                    Section {
                                        FormLine("配置名称", state.name, "必填", change = vm::updateName)
                                        Rule()
                                        Option("配置图标", Glyph.File, iconId = state.icon) { page = EditPage.Icons }
                                        Rule()
                                        PairLine(
                                            "服务模式",
                                            when (vpn) {
                                                true -> "VPN"
                                                false -> "仅代理"
                                                else -> "—"
                                            },
                                        ) { if (!busy) page = EditPage.Code }
                                    }
                                    if (readOnly || state.subscriptionTargets.isNotEmpty() || profile.typed.isSubscription) {
                                        GroupTitle(if (readOnly) "远程订阅" else "节点订阅")
                                        Section {
                                            PairLine("最后更新", updated(state))
                                            Rule()
                                            FormLine(
                                                "订阅地址",
                                                state.remoteUrl,
                                                "https://…",
                                                KeyboardType.Uri,
                                            ) { vm.updateRemoteUrl(it.trim()) }
                                            Rule()
                                            Option(
                                                "自动更新",
                                                Glyph.Refresh,
                                                toggle = state.autoUpdate,
                                            ) { vm.updateAutoUpdate(!state.autoUpdate) }
                                            if (state.autoUpdate || state.autoUpdateIntervalError != null) {
                                                Rule()
                                                FormLine("更新间隔（分钟）", interval, "至少 15", KeyboardType.Number) {
                                                    minutes = it
                                                    vm.updateAutoUpdateInterval(it)
                                                }
                                            }
                                            Rule()
                                            if (profile.typed.canRefresh) {
                                                PairLine(
                                                    "立即更新",
                                                    if (state.isUpdating) {
                                                        "更新中"
                                                    } else if (state.showUpdateSuccess) {
                                                        "已更新"
                                                    } else {
                                                        "检查更新"
                                                    },
                                                ) {
                                                    if (changed) notice("请先保存修改，再更新订阅。") else vm.updateRemoteProfile()
                                                }
                                                Rule()
                                            }
                                            FormLine(
                                                "User-Agent",
                                                state.subscriptionUserAgent,
                                                "默认",
                                                change = vm::updateSubscriptionUserAgent,
                                            )
                                            Rule()
                                            PairLine(
                                                "订阅类型",
                                                if (readOnly) {
                                                    "远程配置"
                                                } else if (profile.typed.isSubscription) {
                                                    "普通节点订阅"
                                                } else {
                                                    "附加到策略组"
                                                },
                                            )
                                            if (!readOnly) {
                                                Rule()
                                                PairLine("目标策略组", state.subscriptionTarget.ifEmpty { "选择" }) {
                                                    if (profile.typed.isSubscription) {
                                                        notice("已关联的策略组由订阅维护，不能直接更换。")
                                                    } else {
                                                        dialog = EditDialog.Target
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    GroupTitle("配置内容")
                                    Section {
                                        Option(if (readOnly) "查看 JSON" else "编辑 JSON", Glyph.File) { if (!busy) page = EditPage.Code }
                                        if (profile.typed.canRefresh) {
                                            Rule()
                                            Option("订阅信息", Glyph.Activity) { page = EditPage.Quota }
                                        }
                                    }
                                    Caption(
                                        if (state.autoUpdate &&
                                            state.autoUpdateIntervalError != null
                                        ) {
                                            "更新间隔至少为 15 分钟"
                                        } else {
                                            "服务模式由配置中的 TUN 入站决定。"
                                        },
                                    )
                                    Primary(if (state.isSaving) "正在保存…" else "保存配置", onClick = ::save)
                                    Spacer(Modifier.height(12.dp))
                                    Section {
                                        Option("分享与导出", Glyph.Up) { if (changed) notice("请先保存修改，再分享配置。") else dialog = EditDialog.Share }
                                        Rule()
                                        Option("删除配置", Glyph.Trash) { if (!busy) dialog = EditDialog.Delete }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        dialog?.let { current ->
            Tray(current.title, { dialog = null }) {
                fun finish(block: () -> Unit) {
                    dialog = null
                    block()
                }
                when (current) {
                    EditDialog.Message -> {
                        Label(message, 15, lines = Int.MAX_VALUE)
                    }

                    EditDialog.Discard -> {
                        Option("继续编辑", Glyph.Back, tray = true) { dialog = null }
                        Option("放弃修改", Glyph.Trash, tray = true) {
                            finish {
                                if (page == EditPage.Code) code.discardDraft()
                                leave()
                            }
                        }
                    }

                    EditDialog.Target -> {
                        state.subscriptionTargets.forEach { target ->
                            Choice(target, state.subscriptionTarget == target) { finish { vm.updateSubscriptionTarget(target) } }
                        }
                    }

                    EditDialog.Delete -> {
                        Label(state.name, 16)
                        Option("取消", Glyph.Back, tray = true) { dialog = null }
                        Option("确认删除", Glyph.Trash, tray = true) {
                            finish {
                                if (profile != null && remote == null) {
                                    delete(profile)
                                    exit()
                                }
                            }
                        }
                    }

                    EditDialog.Share -> {
                        Option("导出配置文件", Glyph.File, tray = true) { finish(transfers.onSaveFile) }
                        Option("导出 JSON", Glyph.File, tray = true) { finish(transfers.onSaveJson) }
                        Option("分享配置文件", Glyph.External, tray = true) { finish(transfers.onShareFile) }
                        Option("分享 JSON", Glyph.External, tray = true) { finish(transfers.onShareJson) }
                        Option("二维码分享", Glyph.Grid, tray = true) { finish(transfers.onShareQRS) }
                        if (profile?.typed?.canRefresh == true) Option("分享订阅地址", Glyph.Chain, tray = true) { finish(transfers.onShareURL) }
                    }
                }
            }
        }
    }
}

private fun updated(state: EditProfileUiState) =
    state.lastUpdated?.takeIf { it.time > 0 }?.let { DateFormat.getDateTimeInstance().format(it) } ?: "尚未更新"

@Composable
private fun Quota(state: EditProfileUiState) {
    val info =
        state.profile
            ?.typed
            ?.subscriptionInformation
            .orEmpty()
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 36.dp)) {
        Summary(Glyph.Activity, state.name, info.firstOrNull() ?: "提供方未返回额度信息")
        Readout(
            "订阅信息",
            buildList {
                add("更新周期" to if (state.autoUpdate) "${state.autoUpdateInterval} 分钟" else "手动")
                add("最近更新" to updated(state))
                info.drop(1).forEach { add("额度" to it) }
                state.subscriptionSummary?.let { add("节点" to "${it.first} 个 · 跳过 ${it.second} 个") }
                if (state.profile?.typed?.isSubscription == true) add("只返回状态时" to "保留上次节点")
            },
        )
    }
}

@Composable
private fun IconPicker(
    selected: String?,
    pick: (String?) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val icons = remember(query) { if (query.isBlank()) MaterialIconsLibrary.getAllIcons() else MaterialIconsLibrary.searchIcons(query) }
    Column {
        Section {
            TextInput(query, "搜索图标", Modifier.fillMaxWidth(), change = { query = it })
            Rule()
            Option("默认图标", Glyph.File) { pick(null) }
        }
        Spacer(Modifier.height(12.dp))
        Glass(Modifier.fillMaxSize(), 28.dp, Finish.List) {
            LazyVerticalGrid(GridCells.Adaptive(76.dp), contentPadding = PaddingValues(12.dp)) {
                items(icons) { icon ->
                    Column(Modifier.tap { pick(icon.id) }.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        androidx.compose.material3.Icon(
                            icon.icon,
                            icon.label,
                            Modifier
                                .size(38.dp)
                                .background(if (icon.id == selected) scene.milk else Color.Transparent, CircleShape)
                                .padding(6.dp),
                            tint = scene.blue,
                        )
                        Label(icon.label, 11)
                    }
                }
            }
        }
    }
}

@Composable
private fun CodePanel(
    vm: EditProfileContentViewModel,
    state: EditProfileContentUiState,
) {
    val bg = scene
    val colors =
        remember(bg.ink, bg.blue) {
            ProfileEditorColors(
                background = Color.Transparent.toArgb(),
                foreground = bg.ink.toArgb(),
                lineNumber = bg.sub.toArgb(),
                lineNumberBackground = Color.Transparent.toArgb(),
                selectionBackground = bg.blue.copy(.28f).toArgb(),
                currentLineBackground = bg.milk.toArgb(),
                cursor = bg.blue.toArgb(),
                matchedTextBackground = bg.cyan.copy(.38f).toArgb(),
                comment = bg.sub.toArgb(),
                key = bg.blue.toArgb(),
                string = bg.green.toArgb(),
                number = bg.cyan.toArgb(),
                literal = bg.blue.toArgb(),
            )
        }
    DisposableEffect(vm) { onDispose { vm.detachEditor() } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 28.dp)) {
        Section {
            FormLine("查找", state.searchQuery, "输入关键词", change = vm::updateSearchQuery)
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Link("上一个", null, vm::findPrevious)
                Label("${state.currentSearchIndex} / ${state.searchResultCount}", 13)
                Link("下一个", null, vm::findNext)
                Link("清除", null) { vm.updateSearchQuery("") }
            }
        }
        GroupTitle(if (state.isReadOnly) "远程配置预览" else "编辑 JSON")
        Section {
            if (!state.isReadOnly) {
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), Arrangement.SpaceBetween) {
                    Link("撤销", null, vm::undo)
                    Link("重做", null, vm::redo)
                    Link("格式化", null) { if (!state.isLoading) vm.formatConfiguration() }
                }
            }
            AndroidView(
                factory = { context ->
                    ProfileCodeEditor(context)
                        .also {
                            vm.attachEditor(it)
                            vm.loadConfiguration()
                        }.view
                },
                update = {
                    vm.applyEditorColors(colors)
                    vm.setReadOnly(state.isReadOnly || state.isLoading)
                },
                modifier = Modifier.fillMaxWidth().height((layout.height * .42f).coerceIn(250.dp, 580.dp)),
            )
        }
        val error = state.errorMessage ?: state.configurationError
        if (error != null) Caption(error)
        if (!state.isReadOnly) {
            Spacer(Modifier.height(16.dp))
            Primary(if (state.isLoading) "处理中…" else "检查并返回") { vm.saveConfiguration() }
        }
    }
}
