package io.nekohasekai.sfa.compose.glass

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.IntentCompat
import io.nekohasekai.sfa.compose.MainActivity
import io.nekohasekai.sfa.compose.screen.tools.*
import io.nekohasekai.sfa.constant.Status
import io.nekohasekai.sfa.utils.RemoteControlManager
import kotlinx.coroutines.*

internal fun TailscaleEndpointData.receivers() =
    userGroups
        .flatMap { it.peers }
        .filter { it.canReceiveFiles && it.stableID.isNotBlank() && it.stableID != selfPeer?.stableID }
        .distinctBy { it.stableID }
        .sortedWith(compareByDescending<TailscalePeerData> { it.online }.thenBy { it.displayName })

internal fun transferStatus(
    started: Boolean,
    waiting: Boolean,
    hasFile: Boolean,
    available: Boolean,
): String =
    when {
        !started -> "服务未启动"
        waiting -> "正在连接…"
        !available -> "没有可接收的设备"
        !hasFile -> "未选择文件"
        else -> "正常"
    }

internal fun sharedUris(intent: Intent?): ArrayList<Uri> {
    if (intent == null) return arrayListOf()
    val streams =
        when (intent.action) {
            Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
            Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            else -> return arrayListOf()
        }
    val uris = streams.ifEmpty { intent.clipData?.let { clip -> (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri } }.orEmpty() }
    return ArrayList(uris.distinct())
}

internal fun sharedTextName(
    subject: String?,
    text: String,
): String {
    val source = subject?.takeIf { it.isNotBlank() } ?: text.trim().lineSequence().first()
    val stem = source.take(48).replace(Regex("[^\\p{L}\\p{N}._-]+"), "_").trim('_', '.')
    return (stem.ifEmpty { "shared" }) + ".txt"
}

@Composable
internal fun FileDrop(
    enabled: Boolean,
    accept: (List<Uri>) -> Unit,
    content: @Composable () -> Unit,
) {
    val activity = LocalContext.current as? Activity
    val receive by rememberUpdatedState(accept)
    val target =
        remember(activity) {
            object : DragAndDropTarget {
                override fun onDrop(event: DragAndDropEvent): Boolean {
                    val native = event.toAndroidDragEvent()
                    val data = native.clipData ?: return false
                    val uris = (0 until data.itemCount).mapNotNull { data.getItemAt(it).uri }.distinct()
                    if (uris.isEmpty()) return false
                    activity?.let { ActivityCompat.requestDragAndDropPermissions(it, native) }
                    receive(uris)
                    return true
                }
            }
        }
    Box(Modifier.fillMaxSize().dragAndDropTarget({ enabled && it.mimeTypes().isNotEmpty() }, target)) { content() }
}

@Composable
internal fun SendFiles(
    vm: TailscaleStatusViewModel,
    status: Status,
    source: Intent? = null,
    initialTag: String? = null,
    initialPeer: String? = null,
    dropped: ArrayList<Uri>? = null,
    back: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val remote by RemoteControlManager.remoteServer.collectAsState()
    val connected by RemoteControlManager.isConnected.collectAsState()
    val started = if (remote == null) status == Status.Started else connected
    val state by vm.uiState.collectAsState()
    val sessions by TaildropSendManager.sessions.collectAsState()
    var selectedTag by rememberSaveable(remote?.id) { mutableStateOf(initialTag) }
    var selectedPeer by rememberSaveable(remote?.id) { mutableStateOf(initialPeer) }
    val endpoints = state.endpoints.filter { started && it.backendState == "Running" && it.canShareFiles }
    val endpoint = endpoints.firstOrNull { it.endpointTag == selectedTag } ?: endpoints.firstOrNull()?.takeIf { selectedTag == null }
    val peers = endpoint?.receivers().orEmpty()
    val receiver = peers.firstOrNull { it.stableID == selectedPeer } ?: peers.firstOrNull { it.online }?.takeIf { selectedPeer == null }
    LaunchedEffect(endpoint?.endpointTag, receiver?.stableID) {
        if (endpoint != null && selectedTag == null) selectedTag = endpoint.endpointTag
        if (receiver != null && selectedPeer == null) selectedPeer = receiver.stableID
    }
    val original = remember(source) { dropped ?: runCatching { sharedUris(source) }.getOrDefault(arrayListOf()) }
    var uris by rememberSaveable { mutableStateOf(original) }
    val text =
        if (uris.isEmpty()) {
            runCatching {
                source?.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.takeIf { it.isNotBlank() }
            }.getOrNull()
        } else {
            null
        }
    val textName = text?.let { sharedTextName(runCatching { source?.getStringExtra(Intent.EXTRA_SUBJECT) }.getOrNull(), it) }
    var error by remember { mutableStateOf("") }
    var preparing by remember { mutableStateOf(false) }
    var sessionId by rememberSaveable { mutableLongStateOf(-1) }
    val current = sessions.find { it.id == sessionId }
    var timedOut by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    LaunchedEffect(started, state.hasUpdate, state.isSubscribed, refresh) {
        timedOut = false
        if (!state.hasUpdate) {
            delay(10000)
            timedOut = true
        }
    }
    var chooser by rememberSaveable { mutableStateOf("") }
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { if (it.isNotEmpty()) uris = ArrayList(it) }
    val names by produceState<List<String>>(emptyList(), uris, textName) {
        value =
            if (textName != null) {
                listOf(textName)
            } else {
                withContext(Dispatchers.IO) {
                    uris.map { uri ->
                        runCatching {
                            require(uri.scheme == "content")
                            TaildropSendManager.displayName(ctx.contentResolver, uri)
                        }.getOrDefault("无法读取")
                    }
                }
            }
    }

    fun pick() {
        runCatching { picker.launch(arrayOf("*/*")) }.onFailure { error = "无法打开文件选择器。" }
    }

    fun send() {
        if (preparing || current?.finished == false) return
        if (endpoint == null || receiver == null || !receiver.online) {
            error = "请选择在线的接收设备。"
            return
        }
        val serverId = remote?.id
        val chosen = uris
        preparing = true
        scope.launch {
            var opened = emptyList<TaildropSendFile>()
            try {
                withContext(Dispatchers.IO) {
                    opened =
                        if (text != null && textName != null) {
                            listOf(TaildropSendManager.createTextFile(textName, text))
                        } else {
                            TaildropSendManager.openURIs(chosen)
                        }
                }
                check(opened.isNotEmpty())
                val active =
                    vm.uiState.value.endpoints
                        .find { it.endpointTag == endpoint.endpointTag }
                check(
                    RemoteControlManager.remoteServer.value?.id == serverId && active?.canShareFiles == true &&
                        active.backendState == "Running" && active.receivers().any { it.online && it.stableID == receiver.stableID },
                )
                sessionId = TaildropSendManager.send(endpoint.endpointTag, receiver.stableID, receiver.displayName, opened)
                opened = emptyList()
            } catch (
                e: CancellationException,
            ) {
                throw e
            } catch (
                e: Exception,
            ) {
                error = "无法发送，请检查文件读取权限及接收设备后重试。"
            } finally {
                opened.forEach { it.close() }
                preparing = false
            }
        }
    }
    DetailHeader("发送文件") { if (chooser.isNotEmpty()) chooser = "" else back() }
    BackHandler(chooser.isNotEmpty()) { chooser = "" }
    FileDrop(!preparing && current == null, { uris = ArrayList(it) }) {
        DetailBody {
            if (current != null) {
                SessionRows(current, {
                    TaildropSendManager.cancel(current.id)
                    sessionId = -1
                }, {
                    TaildropSendManager.dismiss(current.id)
                    sessionId = -1
                    if (current.errorMessage == null) back()
                }, {
                    TaildropSendManager.dismiss(current.id)
                    sessionId = -1
                    send()
                })
            } else {
                val label =
                    transferStatus(
                        started || status == Status.Starting,
                        !timedOut && (!started || (!state.hasUpdate && state.isSubscribed)),
                        uris.isNotEmpty() || text != null,
                        peers.any { it.online },
                    )
                SendRows(
                    label,
                    endpoint?.endpointTag,
                    receiver?.displayName,
                    names,
                    preparing,
                    { chooser = "发送端点" },
                    { chooser = "接收设备" },
                    ::pick,
                    ::send,
                    {
                        if (!started &&
                            source != null
                        ) {
                            runCatching { ctx.startActivity(Intent(ctx, MainActivity::class.java)) }.onFailure { error = "无法打开应用。" }
                        } else if (started) {
                            refresh++
                            vm.cancel()
                            vm.subscribe()
                        } else {
                            back()
                        }
                    },
                )
            }
        }
        if (chooser.isNotEmpty()) {
            Tray(chooser, { chooser = "" }) {
                if (chooser == "发送端点") {
                    if (endpoints.isEmpty()) Caption("暂无可用端点")
                    endpoints.forEach { item ->
                        Choice(item.endpointTag, item.endpointTag == endpoint?.endpointTag) {
                            selectedTag = item.endpointTag
                            selectedPeer = null
                            chooser = ""
                        }
                    }
                } else {
                    if (peers.isEmpty()) Caption("暂无可接收的设备")
                    peers.forEach { item ->
                        Choice(item.displayName + " · " + item.os + if (item.online) "" else " · 离线", item.stableID == receiver?.stableID) {
                            if (item.online) {
                                selectedTag = endpoint?.endpointTag
                                selectedPeer = item.stableID
                                chooser = ""
                            } else {
                                error = "设备已离线。"
                            }
                        }
                    }
                }
            }
        }
    }
    if (error.isNotBlank()) Notice(error) { error = "" }
}

@Composable
internal fun SendRows(
    status: String,
    endpoint: String?,
    device: String?,
    names: List<String>,
    busy: Boolean,
    chooseEndpoint: () -> Unit,
    chooseDevice: () -> Unit,
    pick: () -> Unit,
    send: () -> Unit,
    retry: () -> Unit,
) {
    Summary(Glyph.Up, "发送文件", "选择或拖入文件，确认设备后发送。")
    GroupTitle("系统分享")
    Section {
        Box(Modifier.heightIn(min = 64.dp), contentAlignment = androidx.compose.ui.Alignment.Center) { PairLine("来源状态", status) }
        if (status != "服务未启动" && status != "正在连接…") {
            Rule()
            PairLine("发送端点", endpoint ?: "请选择", chooseEndpoint)
            Rule()
            PairLine("接收设备", device ?: "请选择", chooseDevice)
        }
    }
    GroupTitle("文件")
    Section {
        Option(
            "选择文件",
            Glyph.File,
            when (names.size) {
                0 -> "未选择"
                1 -> names.first()
                else -> "${names.size} 个文件"
            },
        ) { if (!busy) pick() }
        if (names.isNotEmpty()) {
            Rule()
            PairLine("已选择", "${names.size} 个文件")
            Rule()
            Caption("发送前请核对接收设备和文件。")
        }
        if (names.size > 1) {
            names.forEach {
                Rule()
                Caption(it)
            }
        }
    }
    Spacer(Modifier.height(16.dp))
    when (status) {
        "服务未启动" -> Primary("返回应用", onClick = retry)
        "正在连接…" -> Caption("正在读取设备列表…")
        "未选择文件" -> Primary("重新选择", onClick = pick)
        "没有可接收的设备" -> Primary("刷新设备", onClick = retry)
        else -> Primary(if (busy) "准备中…" else "发送文件", onClick = send)
    }
}

@Composable
internal fun SessionRows(
    session: TaildropSendState,
    cancel: () -> Unit,
    dismiss: () -> Unit,
    retry: (() -> Unit)? = null,
) {
    GroupTitle("发送至 " + session.peerName)
    Section {
        session.files.forEach { file ->
            PairLine(
                file.name.take(30),
                when {
                    file.completed -> "已发送"
                    session.errorMessage != null -> "发送失败"
                    file.size > 0 -> "${(file.sentBytes * 100 / file.size).coerceIn(0,100)}%"
                    else -> "${file.sentBytes} B"
                },
            )
        }
        session.errorMessage?.let { Caption(it) }
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), Arrangement.SpaceEvenly) {
            if (!session.finished) {
                Link("取消传输", null, cancel)
            } else {
                Link("关闭", null, dismiss)
                if (session.errorMessage != null && retry != null) Link("重试", null, retry)
            }
        }
    }
}
