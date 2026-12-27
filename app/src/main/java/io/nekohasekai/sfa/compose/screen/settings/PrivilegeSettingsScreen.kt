package io.nekohasekai.sfa.compose.screen.settings

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.navigation.NavController
import io.nekohasekai.libbox.Libbox
import io.nekohasekai.sfa.R
import io.nekohasekai.sfa.compose.base.SelectableMessageDialog
import io.nekohasekai.sfa.compose.base.UiEvent
import io.nekohasekai.sfa.compose.base.rememberApplyServiceChangeNotifier
import io.nekohasekai.sfa.compose.glass.*
import io.nekohasekai.sfa.compose.glass.DetailDialog
import io.nekohasekai.sfa.compose.theme.LocalStatusColors
import io.nekohasekai.sfa.constant.Status
import io.nekohasekai.sfa.database.Settings
import io.nekohasekai.sfa.utils.DetectionResult
import io.nekohasekai.sfa.utils.HookModuleUpdateNotifier
import io.nekohasekai.sfa.utils.HookStatusClient
import io.nekohasekai.sfa.utils.PrivilegeSettingsClient
import io.nekohasekai.sfa.utils.VpnDetectionTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivilegeSettingsScreen(
    navController: NavController,
    serviceStatus: Status = Status.Stopped,
) {
    DetailHeader("特权设置") { navController.navigateUp() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val notifyApplyChange = rememberApplyServiceChangeNotifier(serviceStatus)
    val systemHookStatus by HookStatusClient.status.collectAsState()
    var privilegeSettingsEnabled by remember { mutableStateOf(Settings.privilegeSettingsEnabled) }

    var showTestDialog by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<DetectionResult?>(null) }
    var isTestRunning by remember { mutableStateOf(false) }
    var interfaceRenameEnabled by remember { mutableStateOf(Settings.privilegeSettingsInterfaceRenameEnabled) }
    var interfacePrefix by remember { mutableStateOf(Settings.privilegeSettingsInterfacePrefix) }
    var showInterfacePrefixDialog by remember { mutableStateOf(false) }
    var interfacePrefixInput by remember { mutableStateOf(interfacePrefix) }
    var showExportProgressDialog by remember { mutableStateOf(false) }
    var exportCancelled by remember { mutableStateOf(false) }
    var exportError by remember { mutableStateOf<String?>(null) }
    var showExportSuccessDialog by remember { mutableStateOf(false) }
    var exportedFile by remember { mutableStateOf<File?>(null) }
    var showMessageDialog by remember { mutableStateOf(false) }
    var messageDialogTitle by remember { mutableStateOf("") }
    var messageDialogMessage by remember { mutableStateOf("") }

    val saveFileLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("application/zip"),
        ) { uri ->
            val file = exportedFile
            if (uri != null && file != null) {
                scope.launch(Dispatchers.IO) {
                    try {
                        context.contentResolver.openOutputStream(uri)?.use { output ->
                            FileInputStream(file).use { input ->
                                input.copyTo(output)
                            }
                        }
                    } catch (e: Throwable) {
                        android.util.Log.e("PrivilegeSettings", "Failed to save file", e)
                    }
                }
            }
            showExportSuccessDialog = false
            exportedFile = null
        }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        HookStatusClient.refresh()
    }

    val hasPendingDowngrade = HookModuleUpdateNotifier.isDowngrade(systemHookStatus)
    val hasPendingUpdate = HookModuleUpdateNotifier.isUpgrade(systemHookStatus)
    val hasPendingChange = hasPendingDowngrade || hasPendingUpdate
    androidx.compose.runtime.LaunchedEffect(systemHookStatus) {
        HookModuleUpdateNotifier.maybeNotify(context, systemHookStatus)
    }

    if (showTestDialog) {
        SelfTestDialog(
            isRunning = isTestRunning,
            result = testResult,
            onDismiss = {
                showTestDialog = false
                testResult = null
            },
        )
    }
    if (showInterfacePrefixDialog) {
        DetailDialog(
            onDismissRequest = { showInterfacePrefixDialog = false },
            title = { Text(stringResource(R.string.privilege_settings_interface_rename_title)) },
            text = {
                OutlinedTextField(
                    value = interfacePrefixInput,
                    onValueChange = { interfacePrefixInput = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.privilege_settings_interface_prefix)) },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = interfacePrefixInput.trim()
                        val filtered =
                            buildString(trimmed.length) {
                                for (ch in trimmed) {
                                    if (ch.isLetterOrDigit() || ch == '_') {
                                        append(ch)
                                    }
                                }
                            }
                        val normalized = if (filtered.isEmpty()) "en" else filtered
                        interfacePrefix = normalized
                        Settings.privilegeSettingsInterfacePrefix = normalized
                        showInterfacePrefixDialog = false
                        scope.launch {
                            val failure =
                                withContext(Dispatchers.IO) {
                                    PrivilegeSettingsClient.sync()
                                }
                            if (failure != null) {
                                messageDialogTitle = context.getString(R.string.error_title)
                                messageDialogMessage = failure.message ?: failure.toString()
                                showMessageDialog = true
                            } else {
                                notifyApplyChange(UiEvent.ApplyServiceChange.Mode.Reload)
                            }
                        }
                    },
                ) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showInterfacePrefixDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
    if (showMessageDialog) {
        SelectableMessageDialog(
            title = messageDialogTitle,
            message = messageDialogMessage,
            onDismiss = { showMessageDialog = false },
        )
    }
    if (showExportProgressDialog) {
        DetailDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.privilege_settings_export_debug)) },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        if (exportError != null) {
                            exportError!!
                        } else {
                            stringResource(R.string.exporting)
                        },
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (exportError != null) {
                            showExportProgressDialog = false
                            exportError = null
                        } else {
                            exportCancelled = true
                            showExportProgressDialog = false
                        }
                    },
                ) {
                    Text(stringResource(if (exportError != null) R.string.ok else android.R.string.cancel))
                }
            },
        )
    }
    if (showExportSuccessDialog && exportedFile != null) {
        DetailDialog(
            onDismissRequest = {
                showExportSuccessDialog = false
                exportedFile = null
            },
            title = { Text(stringResource(R.string.privilege_settings_export_debug_complete)) },
            text = {
                val file = exportedFile
                if (file != null) {
                    Text(stringResource(R.string.privilege_settings_export_debug_message, Libbox.formatBytes(file.length())))
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val file = exportedFile ?: return@TextButton
                        val uri =
                            FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.cache",
                                file,
                            )
                        val intent =
                            Intent(Intent.ACTION_SEND).apply {
                                type = "application/zip"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                        context.startActivity(Intent.createChooser(intent, null))
                        showExportSuccessDialog = false
                        exportedFile = null
                    },
                ) {
                    Text(stringResource(R.string.menu_share))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        val file = exportedFile ?: return@TextButton
                        saveFileLauncher.launch(file.name)
                    },
                ) {
                    Text(stringResource(R.string.save))
                }
            },
        )
    }

    val isLsposedActivated = systemHookStatus?.active == true
    val statusLabel =
        when {
            hasPendingDowngrade -> stringResource(R.string.lsposed_module_pending_downgrade)
            hasPendingUpdate -> stringResource(R.string.lsposed_module_pending_update)
            isLsposedActivated -> stringResource(R.string.lsposed_module_activated)
            else -> stringResource(R.string.lsposed_module_not_activated)
        }

    var confirm by remember { mutableStateOf<ModuleAction?>(null) }

    fun warning(detail: String) {
        messageDialogTitle = "特权设置"
        messageDialogMessage = detail
        showMessageDialog = true
    }
    DetailBody {
        ModuleRows(
            statusLabel,
            isLsposedActivated,
            hasPendingChange,
            privilegeSettingsEnabled,
            interfaceRenameEnabled,
            interfacePrefix,
            Settings.privilegeSettingsList.size,
        ) { action ->
            when {
                action == ModuleAction.Permissions -> {
                    navController.navigate("settings/permissions")
                }

                action == ModuleAction.More -> {
                    runCatching {
                        context.startActivity(
                            android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://shizuku.rikka.app/")),
                        )
                    }.onFailure { warning("无法打开浏览器。") }
                }

                action == ModuleAction.Status -> {
                    warning("模块状态由 LSPosed 管理。请在 LSPosed 中更改启用状态和作用域。")
                }

                action == ModuleAction.Restart -> {
                    if (hasPendingChange) confirm = action else warning("模块没有待生效的更改，无需重启。")
                }

                hasPendingChange -> {
                    warning("模块版本已变更，重启设备后再试。")
                }

                action == ModuleAction.Test -> {
                    showTestDialog = true
                    isTestRunning = true
                    testResult = null
                    scope.launch {
                        val result =
                            withContext(Dispatchers.IO) {
                                VpnDetectionTest.runDetection(context)
                            }
                        testResult = result
                        isTestRunning = false
                    }
                }

                !isLsposedActivated -> {
                    warning("请在 LSPosed 中启用模块，确认作用域后重试。")
                }

                action == ModuleAction.Logs -> {
                    navController.navigate("settings/privilege/logs")
                }

                action == ModuleAction.Export -> {
                    confirm = action
                }

                action == ModuleAction.Enable -> {
                    val checked = !privilegeSettingsEnabled
                    privilegeSettingsEnabled = checked
                    if (checked && !interfaceRenameEnabled) {
                        interfaceRenameEnabled = true
                    }
                    scope.launch {
                        val failure =
                            withContext(Dispatchers.IO) {
                                Settings.privilegeSettingsEnabled = checked
                                if (checked) {
                                    Settings.privilegeSettingsInterfaceRenameEnabled = true
                                }
                                PrivilegeSettingsClient.sync()
                            }
                        if (failure != null) {
                            messageDialogTitle = context.getString(R.string.error_title)
                            messageDialogMessage = failure.message ?: failure.toString()
                            showMessageDialog = true
                        } else {
                            notifyApplyChange(UiEvent.ApplyServiceChange.Mode.Reload)
                        }
                    }
                }

                action == ModuleAction.Manage -> {
                    if (privilegeSettingsEnabled) {
                        navController.navigate("settings/privilege/manage")
                    } else {
                        warning("请先启用抵抗 VPN 检测。")
                    }
                }

                action == ModuleAction.Rename -> {
                    val checked = !interfaceRenameEnabled
                    interfaceRenameEnabled = checked
                    scope.launch {
                        val failure =
                            withContext(Dispatchers.IO) {
                                Settings.privilegeSettingsInterfaceRenameEnabled = checked
                                PrivilegeSettingsClient.sync()
                            }
                        if (failure != null) {
                            messageDialogTitle = context.getString(R.string.error_title)
                            messageDialogMessage = failure.message ?: failure.toString()
                            showMessageDialog = true
                        } else {
                            notifyApplyChange(UiEvent.ApplyServiceChange.Mode.Reload)
                        }
                    }
                }

                action == ModuleAction.Prefix -> {
                    interfacePrefixInput = interfacePrefix
                    showInterfacePrefixDialog = true
                }
            }
        }
    }
    if (confirm == ModuleAction.Export) {
        Confirm("导出调试信息？", "调试信息可能包含设备信息、应用名单和日志。请仅分享给信任的接收者。", "导出", { confirm = null }) {
            confirm = null
            val exportBase = File(context.cacheDir, "debug")
            if (!exportBase.exists()) {
                exportBase.mkdirs()
            }
            val timestamp =
                SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val outZip = File(exportBase, "sing-box-lsposed-debug-$timestamp.zip")
            exportCancelled = false
            exportError = null
            showExportProgressDialog = true
            scope.launch {
                val result =
                    withContext(Dispatchers.IO) {
                        PrivilegeSettingsClient.exportDebugInfo(outZip.absolutePath)
                    }
                if (exportCancelled) {
                    outZip.delete()
                    return@launch
                }
                showExportProgressDialog = false
                val failure = result.error
                if (failure == null) {
                    exportedFile = outZip
                    showExportSuccessDialog = true
                } else {
                    messageDialogTitle = context.getString(R.string.error_title)
                    messageDialogMessage =
                        context.getString(
                            R.string.privilege_settings_export_debug_failed,
                            failure,
                        )
                    showMessageDialog = true
                }
            }
        }
    }
    if (confirm == ModuleAction.Restart) {
        Confirm("重新启动设备？", "设备将立即重启，请先保存工作。此操作需要 Root 授权。", "重新启动", { confirm = null }) {
            confirm = null
            scope.launch {
                val failure =
                    withContext(Dispatchers.IO) {
                        runCatching {
                            val process =
                                Runtime.getRuntime().exec(
                                    arrayOf(
                                        "su",
                                        "-c",
                                        "/system/bin/svc power reboot || /system/bin/reboot",
                                    ),
                                )
                            val error = process.errorStream.bufferedReader().use { it.readText().trim() }
                            process.inputStream.close()
                            process.outputStream.close()
                            process.errorStream.close()
                            val code = process.waitFor()
                            if (code == 0) {
                                null
                            } else {
                                error.ifBlank { "exit=$code" }
                            }
                        }.getOrElse { it.message ?: "unknown" }
                    }
                if (failure != null) {
                    val message =
                        if (failure == "unknown" || failure.startsWith("exit=")) {
                            context.getString(R.string.root_access_required)
                        } else {
                            context.getString(R.string.privilege_module_restart_failed, failure)
                        }
                    messageDialogTitle = context.getString(R.string.error_title)
                    messageDialogMessage = message
                    showMessageDialog = true
                }
            }
        }
    }
}

@Composable
private fun SelfTestDialog(
    isRunning: Boolean,
    result: DetectionResult?,
    onDismiss: () -> Unit,
) {
    val notDetectedText = stringResource(R.string.privilege_settings_hide_test_not_detected)

    DetailDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(R.string.privilege_settings_hide_test_result))
        },
        text = {
            if (isRunning) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator()
                    Text(
                        text = stringResource(R.string.privilege_settings_hide_test_running),
                        modifier = Modifier.padding(start = 16.dp),
                    )
                }
            } else if (result != null) {
                val frameworkInterfacesText =
                    result.frameworkInterfaces
                        .takeIf { it.isNotEmpty() }
                        ?.joinToString(", ")
                val frameworkProxyText = result.httpProxy?.takeIf { it.isNotBlank() }
                val frameworkExtraLines = listOfNotNull(frameworkInterfacesText, frameworkProxyText)
                val nativeInterfacesText =
                    result.nativeInterfaces
                        .takeIf { it.isNotEmpty() }
                        ?.joinToString(", ")
                val nativeExtraLines = listOfNotNull(nativeInterfacesText)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column {
                        Text(
                            text = "Framework",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (result.frameworkDetected.isEmpty()) {
                            Text(
                                text = notDetectedText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = LocalStatusColors.current.good,
                            )
                        } else {
                            Text(
                                text = result.frameworkDetected.joinToString(", "),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                            if (frameworkExtraLines.isNotEmpty()) {
                                Column(
                                    modifier = Modifier.padding(top = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    frameworkExtraLines.forEach { line ->
                                        Text(
                                            text = line,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Column {
                        Text(
                            text = "Native",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (!result.nativeDetected) {
                            Text(
                                text = notDetectedText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = LocalStatusColors.current.good,
                            )
                        } else {
                            Text(
                                text = "getifaddrs()",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                            if (nativeExtraLines.isNotEmpty()) {
                                Column(
                                    modifier = Modifier.padding(top = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    nativeExtraLines.forEach { line ->
                                        Text(
                                            text = line,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close))
            }
        },
    )
}
