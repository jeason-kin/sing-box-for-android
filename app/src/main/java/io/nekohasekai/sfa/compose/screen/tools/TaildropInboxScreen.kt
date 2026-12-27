package io.nekohasekai.sfa.compose.screen.tools

import android.content.Intent
import android.net.Uri
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.navigation.NavController
import io.nekohasekai.libbox.Libbox
import io.nekohasekai.sfa.compose.glass.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaildropInboxScreen(
    navController: NavController,
    viewModel: TaildropViewModel,
    endpointTag: String,
    name: String? = null,
) {
    val state by viewModel.uiState.collectAsState()
    val sessions by TaildropSendManager.sessions.collectAsState()
    val base = "tools/tailscale/" + Uri.encode(endpointTag)
    var ask by remember { mutableStateOf<List<String>>(emptyList()) }
    var slow by remember { mutableStateOf(false) }
    var revision by remember { mutableIntStateOf(0) }
    DetailHeader(if (name == null) "Taildrop" else "传输详情") { navController.navigateUp() }
    DisposableEffect(endpointTag) {
        viewModel.subscribe(endpointTag)
        onDispose { viewModel.cancel() }
    }
    LaunchedEffect(state.hasUpdate, state.isSubscribed, revision) {
        slow = false
        if (!state.hasUpdate) {
            delay(8000)
            slow = true
        }
    }
    LaunchedEffect(endpointTag, state.hasUpdate, state.files) {
        if (name == null && state.hasUpdate && state.files.isNotEmpty()) viewModel.markInboxRead(endpointTag)
    }
    if (ask.isNotEmpty()) {
        val title = if (name == null) "全部删除？" else "删除文件？"
        Confirm(title, "将删除收件箱中的 ${ask.size} 个文件，无法撤销。", "删除", { ask = emptyList() }) {
            if (name == null) {
                viewModel.deleteAll(endpointTag, ask)
            } else {
                viewModel.delete(endpointTag, name)
            }
            ask = emptyList()
        }
    }
    when {
        !state.isSubscribed || !state.hasUpdate -> {
            DetailBody {
                val pending = state.isSubscribed && !slow
                Summary(Glyph.File, "Taildrop 收件箱", if (pending) "正在读取…" else "无法读取收件箱，请检查服务和端点。")
                if (!pending) {
                    Spacer(Modifier.height(16.dp))
                    Primary("重试") {
                        viewModel.cancel()
                        viewModel.subscribe(endpointTag)
                        revision++
                    }
                }
            }
        }

        name == null -> {
            DetailBody {
                InboxRows(
                    endpointTag,
                    state,
                    sessions.filter { it.endpointTag == endpointTag },
                    { ask = state.files.map { it.name } },
                    { navController.navigate("$base/taildrop/file/" + Uri.encode(it)) { launchSingleTop = true } },
                    { navController.navigate("$base/send") { launchSingleTop = true } },
                    { viewModel.cancelReceiving(endpointTag, it.senderID, it.name) },
                )
            }
        }

        else -> {
            val file = state.files.find { it.name == name }
            if (file == null) {
                DetailBody {
                    Summary(Glyph.File, "文件已移除", "此文件已不在收件箱中。")
                    Spacer(Modifier.height(16.dp))
                    Primary("返回收件箱") { navController.navigateUp() }
                }
            } else {
                FileActions(endpointTag, file) { ask = listOf(name) }
            }
        }
    }
}

@Composable
internal fun InboxRows(
    tag: String,
    state: TaildropInboxState,
    sessions: List<TaildropSendState>,
    clear: () -> Unit,
    open: (String) -> Unit,
    send: () -> Unit,
    cancel: (TaildropReceivingFileData) -> Unit,
) {
    Summary(Glyph.File, "Taildrop 收件箱", tag) {
        if (state.files.isNotEmpty()) Link("全部删除", null, clear)
    }
    sessions.forEach { task ->
        SessionRows(task, { TaildropSendManager.cancel(task.id) }, { TaildropSendManager.dismiss(task.id) }, send)
    }
    if (state.receiving.isNotEmpty()) {
        GroupTitle("接收中")
        Section {
            state.receiving.forEach { file ->
                TaildropTransferItem(file.name, file.senderName, file.receivedBytes, file.size, { cancel(file) })
            }
        }
    }
    GroupTitle("收到的文件")
    Section {
        if (state.files.isEmpty()) Caption("收件箱为空")
        state.files.forEachIndexed { i, file ->
            if (i > 0) Rule(50)
            Option(file.name, Glyph.File, if (file.senderName.isBlank()) "已接收" else "来自 " + file.senderName) { open(file.name) }
        }
    }
    Spacer(Modifier.height(16.dp))
    Primary("发送文件", onClick = send)
}

@Composable
private fun FileActions(
    tag: String,
    file: TaildropFileData,
    remove: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var working by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var cached by remember(file) { mutableStateOf<java.io.File?>(null) }

    fun perform(action: suspend (java.io.File) -> Unit) {
        if (working) return
        working = true
        scope.launch {
            try {
                val local = cached?.takeIf { it.isFile } ?: TaildropFiles.materialize(tag, file.name)
                cached = local
                action(local)
            } catch (
                e: CancellationException,
            ) {
                throw e
            } catch (e: Exception) {
                message = "操作未完成，请检查存储权限和可用应用后重试。"
            } finally {
                working = false
            }
        }
    }
    val save =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
            if (uri != null) {
                perform { local ->
                    withContext(Dispatchers.IO) {
                        requireNotNull(context.contentResolver.openOutputStream(uri)).use { out ->
                            local.inputStream().use { it.copyTo(out) }
                        }
                    }
                    message = "文件已保存"
                }
            }
        }

    fun open(share: Boolean) =
        perform { local ->
            val uri = FileProvider.getUriForFile(context, context.packageName + ".cache", local)
            val mime = TaildropFiles.mimeType(file.name)
            val intent =
                if (share) {
                    Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri)
                } else {
                    Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime)
                }
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.startActivity(if (share) Intent.createChooser(intent, "分享") else intent)
        }
    if (message.isNotBlank()) Notice(message) { message = "" }
    DetailBody {
        TransferRows(
            file,
            Libbox.formatBytes(file.size),
            working,
            cached != null,
            { perform {} },
            { open(false) },
            { runCatching { save.launch(file.name) }.onFailure { message = "无法打开保存位置。" } },
            { open(true) },
            remove,
        )
    }
}

@Composable
internal fun TransferRows(
    file: TaildropFileData,
    size: String,
    busy: Boolean,
    received: Boolean,
    receive: () -> Unit,
    open: () -> Unit,
    save: () -> Unit,
    share: () -> Unit,
    remove: () -> Unit,
) {
    GroupTitle("传输详情", initial = true)
    Section {
        PairLine("来源", file.senderName)
        Rule()
        PairLine("文件", file.name)
        Rule()
        PairLine("大小", size)
        if (file.modifiedAt > 0) {
            Rule()
            PairLine("修改时间", DateUtils.getRelativeTimeSpanString(file.modifiedAt * 1000).toString())
        }
    }
    Spacer(Modifier.height(16.dp))
    Primary(
        when {
            busy -> "处理中…"
            received -> "打开文件"
            else -> "接收文件"
        },
    ) {
        if (!busy) {
            if (received) open() else receive()
        }
    }
    GroupTitle("文件")
    Section {
        Option("保存", Glyph.Down) { if (!busy) save() }
        Rule(50)
        Option("分享", Glyph.Up) { if (!busy) share() }
        Rule(50)
        Option("删除", Glyph.Trash) { if (!busy) remove() }
    }
}
