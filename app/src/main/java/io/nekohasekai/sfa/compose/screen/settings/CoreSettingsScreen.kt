package io.nekohasekai.sfa.compose.screen.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavController
import io.nekohasekai.libbox.Libbox
import io.nekohasekai.sfa.R
import io.nekohasekai.sfa.compose.glass.*
import io.nekohasekai.sfa.database.Settings
import io.nekohasekai.sfa.ktx.clipboardText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun CoreSettingsScreen(navController: NavController) {
    DetailHeader("内核与数据") { navController.navigateUp() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var dataSize by remember { mutableStateOf("") }
    val version = remember { Libbox.version() }
    var disableDeprecatedWarnings by remember { mutableStateOf(Settings.disableDeprecatedWarnings) }

    // Calculate data size on launch
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            val filesDir = context.getExternalFilesDir(null) ?: return@withContext
            val size =
                filesDir
                    .walkTopDown()
                    .filter { it.isFile }
                    .map { it.length() }
                    .sum()
            val formattedSize = Libbox.formatBytes(size)
            dataSize = formattedSize
        }
    }

    var erase by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    DetailBody {
        CoreRows(version, disableDeprecatedWarnings, dataSize, {
            clipboardText = version
            Toast.makeText(context, R.string.copied_to_clipboard, Toast.LENGTH_SHORT).show()
        }, { openInFileManager(context) }, {
            disableDeprecatedWarnings = !disableDeprecatedWarnings
            Settings.disableDeprecatedWarnings = disableDeprecatedWarnings
        }, { erase = true })
    }
    if (erase) {
        Confirm("清除内核数据？", "将删除工作目录内的内核数据，此操作无法撤销。", "清除", { erase = false }) {
            erase = false
            scope.launch {
                val result =
                    withContext(Dispatchers.IO) {
                        runCatching {
                            // Never fall back to deleting the entire private files directory, which contains profiles.
                            val dir = requireNotNull(context.getExternalFilesDir(null))
                            requireNotNull(dir.listFiles()).forEach { check(it.deleteRecursively()) }
                            Libbox.formatBytes(dir.walkTopDown().filter { it.isFile }.sumOf { it.length() })
                        }
                    }
                result.onSuccess { dataSize = it }.onFailure { message = "无法清除工作目录，请检查存储权限。" }
            }
        }
    }
    if (message.isNotEmpty()) Notice(message) { message = "" }
}

private fun openInFileManager(context: Context) {
    val authority = "${context.packageName}.workingdir"
    val rootUri = DocumentsContract.buildRootUri(authority, "working_directory")

    val intent =
        Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(rootUri, DocumentsContract.Document.MIME_TYPE_DIR)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }

    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Toast
            .makeText(
                context,
                context.getString(R.string.no_file_manager),
                Toast.LENGTH_SHORT,
            ).show()
    }
}
