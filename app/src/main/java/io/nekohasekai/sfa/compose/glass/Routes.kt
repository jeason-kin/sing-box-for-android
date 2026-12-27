package io.nekohasekai.sfa.compose.glass

import androidx.compose.runtime.*
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import io.nekohasekai.sfa.compose.model.Connection
import io.nekohasekai.sfa.compose.navigation.NewProfileArgs
import io.nekohasekai.sfa.compose.navigation.Screen
import io.nekohasekai.sfa.constant.Status

internal enum class Panel(
    val title: String,
) {
    More("快捷操作"),
    Source("配置类型"),
    Filter("连接状态"),
    Sort("连接排序"),
    CloseOne("关闭连接？"),
    CloseAll("关闭所有连接？"),
    Level("日志级别"),
    LogMenu("日志操作"),
    ClearLogs("清除日志？"),
    Icons("图标与快捷开关"),
    Service("服务模式"),
    Range("时间范围"),
    Outbound("出站选择"),
    Paper("更换背景"),
    Discard("放弃未保存的修改？"),
    ProfileMenu("配置操作"),
    DeleteProfile("删除配置？"),
    ConfirmImport("导入配置"),
    Message("提示"),
}

internal enum class Page(
    val title: String,
) {
    Main("KinRoute"),
    Options("订阅选项"),
    Create("新建本地配置"),
    Groups("策略组"),
    Status("服务状态"),
    Add("新增配置"),
    Auth("Tailscale"),
    Profiles("配置文件"),
    Tools("网络工具"),
    Reports("诊断报告"),
    About("关于 KinRoute"),
    Connection("连接详情"),
    Logs("运行日志"),
    Remote("远程控制"),
    Permissions("系统权限"),
    Cards("首页卡片"),
    Imports("导入配置"),
}

/** One root tab, a path of detail screens, and transient overlays above that path.
 * Only screen names and non-sensitive preferences may enter Android saved state. */
internal class Controls(
    private val state: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {
    var tab by mutableIntStateOf((state.get<Int>("tab") ?: 0).coerceIn(0, 3))
        private set
    private var selectedSection by mutableIntStateOf((state.get<Int>("section") ?: 0).coerceIn(0, 2))
    var section: Int
        get() = selectedSection
        set(value) {
            require(value in 0..2)
            selectedSection = value
            state["section"] = value
        }
    private var path by mutableStateOf(restorePath(state.get<ArrayList<String>>("path")))
    private var panels by mutableStateOf(emptyList<Panel>())
    val depth get() = path.size
    val page get() = path.lastOrNull() ?: Page.Main
    val panel get() = panels.lastOrNull()
    val handlesBack get() = panel != null || depth > 0 || tab != 0 || sample || dirty
    val dirty get() = name.isNotEmpty() || url.isNotEmpty() || !auto || source != SubscriptionOptions()
    var source by mutableStateOf(SubscriptionOptions())
    var optionDraft by mutableStateOf(source)
    var optionError by mutableStateOf("")
    var localName by mutableStateOf("")
    var importData: ByteArray? = null
    var selectedGroup by mutableStateOf<String?>(null)
    var connectionId by mutableStateOf<String?>(null)
    var connectionSnapshot by mutableStateOf<Connection?>(null)
    var connectionToClose by mutableStateOf<String?>(null)
    var logSelection by mutableStateOf(emptySet<Long>())
    var selectingLogs by mutableStateOf(false)
    var pendingLogExport: String? = null
    var logJump by mutableIntStateOf(0)
    var sampleFilter by mutableIntStateOf(0)
    var sampleSort by mutableIntStateOf(0)
    var sampleSearch by mutableStateOf("")
    var closedExamples by mutableStateOf(emptySet<String>())
    var sampleLevel by mutableStateOf(io.nekohasekai.sfa.compose.screen.log.LogLevel.Default)
    var logSearch by mutableStateOf("")
    var samplePaused by mutableStateOf(false)
    var sampleCleared by mutableStateOf(false)

    fun options() {
        optionDraft = source
        optionError = ""
        open(Page.Options)
    }

    fun acceptOptions() {
        optionError = optionDraft.error.orEmpty()
        if (optionError.isNotEmpty()) return
        source = optionDraft
        pop()
    }

    fun beginImport(args: NewProfileArgs) {
        if (page == Page.Create && (localName.isNotBlank() || importData != null)) {
            notice("请先保存或放弃当前配置草稿，再导入。")
            return
        }
        if (args.importUrl != null) {
            if (dirty) {
                notice("请先保存或放弃当前订阅草稿，再导入链接。")
                return
            }
            add()
            name = args.importName.orEmpty()
            url = args.importUrl
            source = SubscriptionOptions(ordinary = false)
        } else {
            localName = args.importName.orEmpty()
            importData = args.qrsData
            open(Page.Create)
        }
    }

    fun connection(
        id: String,
        item: Connection? = null,
    ) {
        connectionId = id
        connectionSnapshot = item
        open(Page.Connection)
    }

    fun clearSelection() {
        selectingLogs = false
        logSelection = emptySet()
    }

    var message by mutableStateOf("")
        private set
    var menuProfileId by mutableStateOf<Long?>(null)
        private set
    var previewPaper by mutableStateOf<Paper?>(null)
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
    var outbound by mutableStateOf("")
    var query by mutableStateOf("")
    var sorted by mutableStateOf(false)
    var detail by mutableStateOf<List<Pair<String, String>>>(emptyList())
    var pendingNode by mutableStateOf<Pair<Long, String>?>(null)

    private fun restorePath(saved: List<String>?): List<Page> {
        val pages = mutableListOf<Page>()
        for (key in saved.orEmpty()) {
            val next = Page.entries.firstOrNull { it.name == key } ?: break
            if (next == Page.Main || next == Page.Connection || next in pages) break
            pages.add(next)
        }
        return pages
    }

    private fun replacePath(newPath: List<Page>) {
        path = newPath
        state["path"] = ArrayList(path.map { it.name })
    }

    fun selectTab(index: Int) {
        if (index == tab && page == Page.Main) {
            if (index == 2) section = 0
            return
        }
        navigate(index)
    }

    fun navigate(
        t: Int,
        sub: Int? = null,
    ) {
        require(t in 0..3)
        dismissAll()
        replacePath(emptyList())
        tab = t
        state["tab"] = t
        if (sub != null) section = sub
    }

    fun openRoot(route: String) {
        if (route.startsWith("connections/detail/")) {
            navigate(2, 1)
            connection(route.substringAfter("connections/detail/"))
            return
        }
        when (route) {
            "profile/new" -> beginImport(NewProfileArgs())
            Screen.Dashboard.route -> navigate(0)
            Screen.Groups.route -> navigate(1)
            Screen.Connections.route -> navigate(2, 1)
            Screen.Log.route -> navigate(2, 2)
            Screen.Settings.route -> navigate(3)
            Screen.Tools.route -> open(Page.Tools)
        }
    }

    fun open(next: Page) {
        require(next != Page.Main)
        dismissAll()
        if (next == page) return
        val existing = path.indexOf(next)
        replacePath(if (existing < 0) path + next else path.take(existing + 1))
    }

    fun show(next: Panel) {
        if (panel == next) return
        // Quick actions are launchers. Confirmations remain above their selector.
        panels = if (panel == Panel.More || next in panels) listOf(next) else panels + next
    }

    fun notice(text: String) {
        message = text
        show(Panel.Message)
    }

    fun profileMenu(id: Long) {
        menuProfileId = id
        show(Panel.ProfileMenu)
    }

    fun dismissAll() {
        panels = emptyList()
        previewPaper = null
        menuProfileId = null
    }

    fun add(example: Boolean = false) {
        open(Page.Add)
        error = ""
        if (example) fillExample()
    }

    fun fillExample() {
        error = ""
        name = "日常订阅"
        url = EXAMPLE
    }

    fun auth() = open(Page.Auth)

    private fun pop() {
        when (page) {
            Page.Auth -> {
                device = ""
            }

            Page.Create -> {
                localName = ""
                importData = null
            }

            Page.Options -> {
                optionDraft = source
            }

            else -> {
                Unit
            }
        }
        replacePath(path.dropLast(1))
    }

    fun back() {
        when {
            panel != null -> {
                if (panel == Panel.Paper) previewPaper = null
                if (panel == Panel.ProfileMenu) menuProfileId = null
                panels = panels.dropLast(1)
            }

            page == Page.Options && optionDraft != source -> {
                show(Panel.Discard)
            }

            page == Page.Create && (localName.isNotBlank() || importData != null) -> {
                show(Panel.Discard)
            }

            page == Page.Add && dirty -> {
                show(Panel.Discard)
            }

            page == Page.Auth && device.isNotBlank() -> {
                show(Panel.Discard)
            }

            depth > 0 -> {
                pop()
            }

            tab != 0 -> {
                navigate(0)
            }

            sample -> {
                sample = false
            }

            dirty -> {
                show(Panel.Discard)
            }
        }
    }

    fun discard() {
        if (panel != Panel.Discard) return
        dismissAll()
        if (page == Page.Add || page == Page.Main) clearDraft()
        if (depth > 0) pop()
    }

    private fun clearDraft() {
        source = SubscriptionOptions()
        optionDraft = source
        name = ""
        url = ""
        auto = true
        error = ""
    }

    fun localCreated() {
        if (page == Page.Create) pop()
        if (page == Page.Imports) pop()
    }

    fun saved() {
        clearDraft()
        navigate(0)
    }
}
