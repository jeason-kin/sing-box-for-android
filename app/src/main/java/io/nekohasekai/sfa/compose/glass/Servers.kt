package io.nekohasekai.sfa.compose.glass

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import io.nekohasekai.libbox.Libbox
import io.nekohasekai.sfa.compose.component.rememberRemoteServers
import io.nekohasekai.sfa.database.RemoteServer
import io.nekohasekai.sfa.database.RemoteServerManager
import io.nekohasekai.sfa.utils.CommandTarget
import io.nekohasekai.sfa.utils.RemoteControlManager
import kotlinx.coroutines.*
import java.net.URI

internal fun serverAddress(input: String): String? {
    val raw = input.trim()
    if ("://" in raw && !raw.startsWith("https://", true) && !raw.startsWith("http://", true)) return null
    val normalized = RemoteServer.validateURL(raw) ?: return null
    val uri = URI(RemoteServer.connectURL(normalized))
    if (uri.rawAuthority.endsWith(":") || uri.rawUserInfo != null || uri.port == 0 || uri.port > 65535 || uri.fragment != null) return null
    return normalized
}

@Composable
internal fun ServerList(
    open: (String) -> Unit,
    leave: () -> Unit,
) {
    val servers by rememberRemoteServers()
    val current by RemoteControlManager.remoteServer.collectAsState()
    val online by RemoteControlManager.isConnected.collectAsState()
    var choice by rememberSaveable { mutableStateOf<Long?>(null) }
    val selected = servers.find { it.id == choice } ?: current ?: servers.firstOrNull()
    var remove by remember { mutableStateOf<RemoteServer?>(null) }
    var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    ServerRows(servers, current, online, selected, { choice = it.id }, open, { remove = it }, {
        selected?.let {
            RemoteControlManager.enterRemoteControl(it)
            leave()
        }
    }, {
        RemoteControlManager.exitRemoteControl()
        leave()
    })
    remove?.let { server ->
        Confirm("删除服务器？", server.displayName, "删除", { remove = null }) {
            remove = null
            scope.launch {
                runCatching { withContext(Dispatchers.IO) { RemoteServerManager.delete(server) } }
                    .onSuccess {
                        if (server.id == current?.id) RemoteControlManager.exitRemoteControl()
                    }.onFailure { error = "删除失败，请重试。" }
            }
        }
    }
    if (error.isNotEmpty()) Notice(error) { error = "" }
}

@Composable
internal fun ServerRows(
    servers: List<RemoteServer>,
    current: RemoteServer?,
    online: Boolean,
    selected: RemoteServer?,
    choose: (RemoteServer) -> Unit,
    open: (String) -> Unit,
    remove: (RemoteServer) -> Unit,
    connect: () -> Unit,
    exit: () -> Unit,
) {
    Summary(
        Glyph.Nodes,
        when {
            current == null -> "本机模式"
            online -> "已连接 · " + current.displayName
            else -> "未连接 · " + current.displayName
        },
        if (current == null) "选择服务器或添加新地址" else "远程控制 · 本机配置保留",
    )
    GroupTitle("服务器")
    Section {
        servers.forEach { server ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).tap(hold = { remove(server) }) { choose(server) }) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                        Mark(Glyph.Nodes, 22, scene.blue)
                        Label(server.displayName, 16, weight = 600, modifier = Modifier.weight(1f))
                        if (server.id == selected?.id) Label("当前选择", 13, scene.sub)
                    }
                }
                Pill("编辑") { open("settings/remote_control/edit/${server.id}") }
            }
            Rule(50)
        }
        Option("添加服务器", Glyph.Plus) { open("settings/remote_control/new") }
    }
    Spacer(Modifier.height(16.dp))
    if (servers.isEmpty() && current == null) {
        SimpleAction("使用示例服务器") { open("settings/remote_control/example") }
    }
    if (selected != null && (selected.id != current?.id || !online)) {
        Primary(if (current?.id == selected.id) "重试连接" else "连接服务器", onClick = connect)
    }
    if (current != null) {
        Spacer(Modifier.height(12.dp))
        SimpleAction("断开并返回本机", true, exit)
    }
}

@Composable
internal fun SimpleAction(
    text: String,
    danger: Boolean = false,
    action: () -> Unit,
) {
    Glass(Modifier.fillMaxWidth().height(50.dp).tap(action = action), 25.dp, Finish.Clear) {
        Label(
            text,
            16,
            if (danger) {
                Color(0xffde2626)
            } else {
                scene.blue
            },
            600,
            Modifier.align(Alignment.Center),
        )
    }
}

internal class ServerDraft : ViewModel() {
    var origin by mutableStateOf<RemoteServer?>(null)
    var name by mutableStateOf("")
    var url by mutableStateOf("")
    var secret by mutableStateOf("")
    var useSecret by mutableStateOf(false)
    var ready by mutableStateOf(false)
    var probe by mutableStateOf("未检查")
    var message by mutableStateOf("")
    var saving by mutableStateOf(false)
    var complete by mutableStateOf(false)
    private var check: Job? = null
    val dirty get() =
        name != origin?.name.orEmpty() || url != origin?.url.orEmpty() ||
            (if (useSecret) secret else "") != origin?.secret.orEmpty()

    fun resetProbe() {
        check?.cancel()
        probe = "未检查"
    }

    fun load(id: Long) {
        if (ready) return
        if (id < 0) {
            ready = true
            return
        }
        viewModelScope.launch {
            val item = runCatching { withContext(Dispatchers.IO) { RemoteServerManager.get(id) } }.getOrNull()
            if (item == null) {
                message = "服务器不存在或无法读取。"
                return@launch
            }
            origin = item
            name = item.name
            url = item.url
            secret = item.secret
            useSecret = item.secret.isNotEmpty()
            ready = true
        }
    }

    private fun draft(): RemoteServer? {
        val address = serverAddress(url)
        if (address == null) {
            message = "请输入有效的主机名或 HTTP(S) 地址。"
            return null
        }
        if (URI(RemoteServer.connectURL(address)).host.endsWith(".invalid", true)) {
            message = "请先替换示例地址。"
            return null
        }
        if (useSecret && secret.isEmpty()) {
            message = "请输入密钥，或关闭使用密钥。"
            return null
        }
        return RemoteServer(origin?.id ?: 0, origin?.userOrder ?: 0, name.trim(), address, if (useSecret) secret else "")
    }

    fun probeServer() {
        val server = draft() ?: return
        resetProbe()
        probe = "检查中"
        check =
            viewModelScope.launch {
                val ok =
                    withContext(Dispatchers.IO) {
                        runCatching {
                            val client = Libbox.newStandaloneRemoteCommandClient(CommandTarget.libboxOptions(server))
                            try {
                                client.getStartedAt()
                            } finally {
                                client.disconnect()
                            }
                        }.isSuccess
                    }
                probe = if (ok) "可用" else "不可用"
            }
    }

    fun commit(delete: Boolean = false) {
        if (!ready || saving) return
        val item = if (delete) origin ?: return else draft() ?: return
        saving = true
        viewModelScope.launch {
            try {
                val active = item.id == RemoteControlManager.remoteServer.value?.id
                withContext(Dispatchers.IO) {
                    when {
                        delete -> kotlin.check(RemoteServerManager.delete(item) > 0)
                        origin == null -> RemoteServerManager.create(item)
                        else -> kotlin.check(RemoteServerManager.update(item) > 0)
                    }
                }
                if (active) {
                    if (delete) RemoteControlManager.exitRemoteControl() else RemoteControlManager.enterRemoteControl(item)
                }
                complete = true
            } catch (e: Exception) {
                message = "操作失败，请检查服务器记录后重试。"
            } finally {
                saving = false
            }
        }
    }
}

@Composable
internal fun ServerEditor(
    nav: NavController,
    id: Long,
    example: Boolean = false,
) {
    val draft: ServerDraft = viewModel()
    var confirm by remember { mutableStateOf("") }

    fun back() {
        if (!draft.saving) {
            if (draft.dirty) confirm = "discard" else nav.navigateUp()
        }
    }
    DetailHeader(if (id < 0) "添加服务器" else "编辑服务器", ::back)
    BackHandler(onBack = ::back)
    LaunchedEffect(id) {
        if (example && !draft.ready) {
            draft.name = "示例服务器"
            draft.url = "https://server.example.invalid"
        }
        draft.load(id)
    }
    LaunchedEffect(draft.complete) { if (draft.complete) nav.navigateUp() }
    if (draft.ready) ServerForm(draft) { confirm = "delete" }
    if (draft.message.isNotEmpty()) Notice(draft.message) { draft.message = "" }
    when (confirm) {
        "delete" -> {
            Confirm("删除服务器？", draft.origin?.displayName.orEmpty(), "删除", { confirm = "" }) {
                confirm = ""
                draft.commit(true)
            }
        }

        "discard" -> {
            Confirm("放弃未保存的修改？", "返回后将丢失本次编辑。", "放弃", { confirm = "" }) {
                confirm = ""
                nav.navigateUp()
            }
        }
    }
}

@Composable
internal fun ServerForm(
    d: ServerDraft,
    delete: () -> Unit,
) {
    var visible by remember { mutableStateOf(false) }
    DetailBody {
        GroupTitle("基本信息", initial = true)
        Section {
            FormLine("名称", d.name, "选填") { d.name = it }
            Rule()
            FormLine("地址", d.url, "主机名或 URL", KeyboardType.Uri) {
                d.url = it
                d.resetProbe()
            }
            Rule()
            Option("使用密钥", Glyph.Shield, toggle = d.useSecret) {
                d.useSecret = !d.useSecret
                d.resetProbe()
                visible = false
            }
            Rule(50)
            if (d.useSecret) {
                Row(Modifier.fillMaxWidth().height(64.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Label("密钥", 15)
                    BasicTextField(
                        d.secret,
                        {
                            d.secret = it
                            d.resetProbe()
                        },
                        Modifier.weight(1f),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                        textStyle = TextStyle(color = scene.ink, fontSize = 15.sp),
                    )
                    Link(if (visible) "隐藏" else "显示", null) { visible = !visible }
                }
                Rule()
            }
            Option("检查可用性", Glyph.Activity, d.probe) { d.probeServer() }
        }
        Caption(if (d.url.contains("example.invalid")) "请替换示例地址，再检查或保存。" else "仅连接可信服务器，建议使用 HTTPS。")
        Primary(if (d.saving) "保存中…" else "保存服务器") { d.commit() }
        if (d.origin != null) {
            Spacer(Modifier.height(14.dp))
            SimpleAction("删除服务器", true, delete)
        }
    }
}
