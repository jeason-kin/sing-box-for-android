package io.nekohasekai.sfa.compose.screen.settings

import android.app.LocaleConfig
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.text.format.Formatter
import android.util.Log
import android.widget.Toast
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigation.NavController
import io.nekohasekai.sfa.Application
import io.nekohasekai.sfa.BuildConfig
import io.nekohasekai.sfa.R
import io.nekohasekai.sfa.compose.base.UiEvent
import io.nekohasekai.sfa.compose.base.rememberApplyServiceChangeNotifier
import io.nekohasekai.sfa.compose.component.UpdateAvailableDialog
import io.nekohasekai.sfa.compose.glass.*
import io.nekohasekai.sfa.compose.glass.DetailDialog
import io.nekohasekai.sfa.constant.Status
import io.nekohasekai.sfa.database.Settings
import io.nekohasekai.sfa.ktx.clipboardText
import io.nekohasekai.sfa.update.UpdateCheckException
import io.nekohasekai.sfa.update.UpdateSource
import io.nekohasekai.sfa.update.UpdateState
import io.nekohasekai.sfa.update.UpdateTrack
import io.nekohasekai.sfa.utils.HookStatusClient
import io.nekohasekai.sfa.vendor.Vendor
import io.nekohasekai.sfa.xposed.XposedActivation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.util.Locale
import android.provider.Settings as AndroidSettings

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun AppSettingsScreen(
    navController: NavController,
    serviceStatus: Status = Status.Stopped,
) {
    DetailHeader("应用设置") { navController.navigateUp() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hasUpdate by UpdateState.hasUpdate
    val updateInfo by UpdateState.updateInfo
    val isChecking by UpdateState.isChecking
    var showSourceDialog by remember { mutableStateOf(false) }
    var currentSource by remember { mutableStateOf(Settings.updateSource) }
    var showTrackDialog by remember { mutableStateOf(false) }
    var currentTrack by remember { mutableStateOf(Settings.updateTrack) }
    var showGitHubTokenDialog by remember { mutableStateOf(false) }
    var githubToken by remember { mutableStateOf(Settings.githubToken) }
    var checkUpdateEnabled by remember { mutableStateOf(Settings.checkUpdateEnabled) }
    var showErrorDialog by remember { mutableStateOf<String?>(null) }

    var silentInstallEnabled by remember { mutableStateOf(Settings.silentInstallEnabled) }
    var silentInstallMethod by remember { mutableStateOf(Settings.silentInstallMethod) }
    val systemHookStatus by HookStatusClient.status.collectAsState()
    val xposedActivated = systemHookStatus?.active == true || XposedActivation.isActivated(context)
    var isMethodAvailable by remember { mutableStateOf(true) }
    var autoUpdateEnabled by remember { mutableStateOf(Settings.autoUpdateEnabled) }
    var showInstallMethodMenu by remember { mutableStateOf(false) }
    var isVerifyingMethod by remember { mutableStateOf(false) }
    var silentInstallError by remember { mutableStateOf<String?>(null) }

    var showDownloadDialog by remember { mutableStateOf(false) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }
    var downloadError by remember { mutableStateOf<String?>(null) }
    var showUpdateAvailableDialog by remember { mutableStateOf(false) }
    var showVersionMenu by remember { mutableStateOf(false) }

    var notificationEnabled by remember { mutableStateOf(true) }
    var dynamicNotification by remember { mutableStateOf(Settings.dynamicNotification) }
    var showDisableNotificationDialog by remember { mutableStateOf(false) }
    val notifyApplyChange = rememberApplyServiceChangeNotifier(serviceStatus)

    var showLanguageDialog by remember { mutableStateOf(false) }
    val availableLocales = remember { getSupportedLocales(context) }
    var currentLocaleTag by remember {
        val appLocales = AppCompatDelegate.getApplicationLocales()
        mutableStateOf(if (appLocales.isEmpty) "" else appLocales.toLanguageTags())
    }

    var cacheSize by remember { mutableStateOf(0L) }
    var cacheSizeText by remember { mutableStateOf("") }

    fun refreshCacheSize() {
        scope.launch(Dispatchers.IO) {
            val size = calculateDirSize(context.cacheDir)
            withContext(Dispatchers.Main) {
                cacheSize = size
                cacheSizeText = Formatter.formatFileSize(context, size)
            }
        }
    }

    LaunchedEffect(Unit) {
        HookStatusClient.refresh()
        refreshCacheSize()
    }

    // Re-check states when returning from background (e.g., after granting permission)
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        HookStatusClient.refresh()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Application.notification.createNotificationChannel(
                NotificationChannel(
                    "service",
                    "Service Notifications",
                    NotificationManager.IMPORTANCE_LOW,
                ),
            )
            val channel = Application.notification.getNotificationChannel("service")
            notificationEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled() &&
                channel?.importance != NotificationManager.IMPORTANCE_NONE
        } else {
            notificationEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
        if (silentInstallEnabled) {
            scope.launch {
                val success =
                    withContext(Dispatchers.IO) {
                        Vendor.verifySilentInstallMethod(silentInstallMethod)
                    }
                isMethodAvailable = success
                silentInstallError =
                    if (success) {
                        null
                    } else {
                        when (silentInstallMethod) {
                            "PACKAGE_INSTALLER" -> context.getString(R.string.package_installer_not_available)
                            "SHIZUKU" -> context.getString(R.string.shizuku_not_available)
                            else -> context.getString(R.string.silent_install_verify_failed, silentInstallMethod)
                        }
                    }
            }
        }
    }

    if (showSourceDialog) {
        UpdateSourceDialog(
            currentSource = currentSource,
            onSourceSelected = { source ->
                currentSource = source
                UpdateState.clear()
                scope.launch(Dispatchers.IO) {
                    Settings.updateSource = source
                }
                showSourceDialog = false
            },
            onDismiss = { showSourceDialog = false },
        )
    }

    if (showTrackDialog) {
        UpdateTrackDialog(
            currentTrack = currentTrack,
            onTrackSelected = { track ->
                currentTrack = track
                UpdateState.clear()
                scope.launch(Dispatchers.IO) {
                    Settings.updateTrack = track
                }
                showTrackDialog = false
            },
            onDismiss = { showTrackDialog = false },
        )
    }

    if (showGitHubTokenDialog) {
        GitHubTokenDialog(
            currentToken = githubToken,
            onSave = { token ->
                githubToken = token
                scope.launch(Dispatchers.IO) {
                    Settings.githubToken = token
                }
                showGitHubTokenDialog = false
            },
            onDismiss = { showGitHubTokenDialog = false },
        )
    }

    showErrorDialog?.let { message ->
        DetailDialog(
            onDismissRequest = { showErrorDialog = null },
            title = { Text(stringResource(R.string.check_update)) },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = { showErrorDialog = null }) {
                    Text(stringResource(R.string.ok))
                }
            },
        )
    }

    if (showDownloadDialog) {
        DetailDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.update)) },
            text = {
                Column {
                    if (downloadError != null) {
                        Text(
                            downloadError!!,
                            color = MaterialTheme.colorScheme.error,
                        )
                    } else {
                        val progress by UpdateState.downloadProgress
                        val progressValue = progress
                        Column {
                            if (progressValue != null) {
                                Text("${stringResource(R.string.downloading)} ${(progressValue * 100).toInt()}%")
                            } else {
                                Text(stringResource(R.string.downloading))
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            if (progressValue != null) {
                                LinearProgressIndicator(
                                    progress = { progressValue },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            } else {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        downloadJob?.cancel()
                        downloadJob = null
                        showDownloadDialog = false
                        downloadError = null
                        UpdateState.downloadProgress.value = null
                    },
                ) {
                    Text(stringResource(if (downloadError != null) R.string.ok else android.R.string.cancel))
                }
            },
        )
    }

    if (showInstallMethodMenu) {
        InstallMethodDialog(
            currentMethod = silentInstallMethod,
            onMethodSelected = { method ->
                showInstallMethodMenu = false
                if (silentInstallMethod == method) return@InstallMethodDialog
                silentInstallMethod = method
                Settings.silentInstallMethod = method
                isVerifyingMethod = true
                scope.launch {
                    val success =
                        withContext(Dispatchers.IO) {
                            Vendor.verifySilentInstallMethod(method)
                        }
                    isVerifyingMethod = false
                    isMethodAvailable = success
                    silentInstallError =
                        if (success) {
                            null
                        } else {
                            when (method) {
                                "PACKAGE_INSTALLER" -> context.getString(R.string.package_installer_not_available)
                                "SHIZUKU" -> context.getString(R.string.shizuku_not_available)
                                else -> context.getString(R.string.silent_install_verify_failed, method)
                            }
                        }
                }
            },
            onDismiss = { showInstallMethodMenu = false },
        )
    }

    if (showDisableNotificationDialog) {
        DetailDialog(
            onDismissRequest = { showDisableNotificationDialog = false },
            title = { Text(stringResource(R.string.enable_notification)) },
            text = {
                Text(
                    stringResource(
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            R.string.disable_notification_description
                        } else {
                            R.string.disable_notification_description_legacy
                        },
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showDisableNotificationDialog = false
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        context.startActivity(
                            Intent(AndroidSettings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                                putExtra(AndroidSettings.EXTRA_APP_PACKAGE, context.packageName)
                                putExtra(AndroidSettings.EXTRA_CHANNEL_ID, "service")
                            },
                        )
                    } else {
                        context.startActivity(
                            Intent(
                                AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:${context.packageName}"),
                            ),
                        )
                    }
                }) {
                    Text(stringResource(R.string.ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDisableNotificationDialog = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }

    if (showUpdateAvailableDialog && updateInfo != null) {
        UpdateAvailableDialog(
            updateInfo = updateInfo!!,
            onDismiss = { showUpdateAvailableDialog = false },
            onUpdate = {
                showDownloadDialog = true
                downloadError = null
                downloadJob =
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) {
                                Vendor.downloadAndInstall(context, updateInfo!!.downloadUrl)
                            }
                            showDownloadDialog = false
                        } catch (e: Exception) {
                            Log.e("AppSettingsScreen", "Error downloading update", e)
                            downloadError = e.message
                        }
                    }
            },
        )
    }

    if (showLanguageDialog) {
        LanguageDialog(
            currentTag = currentLocaleTag,
            availableLocales = availableLocales,
            onLocaleSelected = { tag ->
                currentLocaleTag = tag
                val localeList =
                    if (tag.isEmpty()) {
                        LocaleListCompat.getEmptyLocaleList()
                    } else {
                        LocaleListCompat.forLanguageTags(tag)
                    }
                AppCompatDelegate.setApplicationLocales(localeList)
                showLanguageDialog = false
            },
            onDismiss = { showLanguageDialog = false },
        )
    }

    var clear by remember { mutableStateOf(false) }
    val fdroid = UpdateSource.fromString(currentSource) == UpdateSource.FDROID
    val method =
        if (xposedActivated) {
            "Root"
        } else {
            when (silentInstallMethod) {
                "ROOT" -> "Root"
                "SHIZUKU" -> "Shizuku"
                else -> "PackageInstaller"
            }
        }

    fun verify() {
        isVerifyingMethod = true
        scope.launch {
            isMethodAvailable =
                withContext(Dispatchers.IO) { runCatching { Vendor.verifySilentInstallMethod(silentInstallMethod) }.getOrDefault(false) }
            silentInstallError =
                if (isMethodAvailable) {
                    null
                } else {
                    context.getString(
                        R.string.silent_install_verify_failed,
                        silentInstallMethod,
                    )
                }
            isVerifyingMethod = false
        }
    }

    fun checkUpdates() {
        if (isChecking) return
        scope.launch {
            UpdateState.isChecking.value = true
            try {
                val result = withContext(Dispatchers.IO) { Vendor.checkUpdateAsync() }
                UpdateState.setUpdate(result)
                if (result == null) showErrorDialog = context.getString(R.string.no_updates_available) else showUpdateAvailableDialog = true
            } catch (e: UpdateCheckException.TrackNotSupported) {
                UpdateState.setUpdate(null)
                showErrorDialog = context.getString(R.string.update_track_not_supported)
            } catch (e: Exception) {
                showErrorDialog = e.message ?: "无法检查更新，请重试。"
            } finally {
                UpdateState.isChecking.value = false
            }
        }
    }
    val locale = Locale.forLanguageTag(currentLocaleTag)
    val state =
        AppOptions(
            BuildConfig.VERSION_NAME,
            if (currentLocaleTag.isEmpty()) "跟随系统" else locale.getDisplayName(locale),
            notificationEnabled,
            dynamicNotification,
            checkUpdateEnabled,
            fdroid,
            Vendor.updateSources.size > 1,
            Vendor.hasCustomUpdate,
            githubToken.isNotEmpty(),
            if (fdroid) Settings.fdroidMirror.name else "",
            UpdateTrack.fromString(currentTrack) == UpdateTrack.BETA,
            isChecking,
            updateInfo?.versionName?.takeIf { hasUpdate },
            silentInstallEnabled,
            method,
            autoUpdateEnabled,
            cacheSizeText,
            isVerifyingMethod,
            silentInstallError,
        )
    DetailBody {
        AppRows(state) { item ->
            when (item) {
                AppAction.Version -> {
                    clipboardText = BuildConfig.VERSION_NAME
                    Toast.makeText(context, R.string.copied_to_clipboard, Toast.LENGTH_SHORT).show()
                }

                AppAction.Language -> {
                    showLanguageDialog = true
                }

                AppAction.Notifications -> {
                    if (notificationEnabled) {
                        showDisableNotificationDialog = true
                    } else {
                        navController.navigate("settings/permissions")
                    }
                }

                AppAction.Speed -> {
                    dynamicNotification = !dynamicNotification
                    Settings.dynamicNotification = dynamicNotification
                    notifyApplyChange(UiEvent.ApplyServiceChange.Mode.Restart)
                }

                AppAction.Terminal -> {
                    navController.navigate("settings/tailscale/terminal_config")
                }

                AppAction.Automatic -> {
                    checkUpdateEnabled = !checkUpdateEnabled
                    Settings.checkUpdateEnabled = checkUpdateEnabled
                }

                AppAction.Source -> {
                    showSourceDialog = true
                }

                AppAction.Token -> {
                    showGitHubTokenDialog = true
                }

                AppAction.Mirror -> {
                    navController.navigate("settings/fdroid_mirror")
                }

                AppAction.Track -> {
                    showTrackDialog = true
                }

                AppAction.Check -> {
                    checkUpdates()
                }

                AppAction.Download -> {
                    showUpdateAvailableDialog = true
                }

                AppAction.Silent -> {
                    silentInstallEnabled = !silentInstallEnabled
                    Settings.silentInstallEnabled = silentInstallEnabled
                    if (silentInstallEnabled) verify() else silentInstallError = null
                }

                AppAction.Method -> {
                    if (!xposedActivated) showInstallMethodMenu = true else showErrorDialog = "安装方式由已激活的模块管理。"
                }

                AppAction.Permission -> {
                    navController.navigate("settings/permissions")
                }

                AppAction.Background -> {
                    autoUpdateEnabled = !autoUpdateEnabled
                    Settings.autoUpdateEnabled = autoUpdateEnabled
                }

                AppAction.Cache -> {
                    clear = true
                }
            }
        }
    }
    if (clear) {
        Confirm("清理缓存？", cacheSizeText, "清理", { clear = false }) {
            clear = false
            scope.launch {
                withContext(Dispatchers.IO) { context.cacheDir?.listFiles()?.forEach { it.deleteRecursively() } }
                refreshCacheSize()
            }
        }
    }
}

@Composable
private fun UpdateSourceDialog(
    currentSource: String,
    onSourceSelected: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sources =
        listOf(
            "github" to stringResource(R.string.update_source_github),
            "fdroid" to stringResource(R.string.update_source_fdroid),
        )

    DetailDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.update_source)) },
        text = {
            Column {
                sources.forEach { (value, label) ->
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onSourceSelected(value) }
                                .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = currentSource == value,
                            onClick = { onSourceSelected(value) },
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        },
    )
}

@Composable
private fun UpdateTrackDialog(
    currentTrack: String,
    onTrackSelected: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val tracks =
        listOf(
            "stable" to stringResource(R.string.update_track_stable),
            "beta" to stringResource(R.string.update_track_beta),
        )

    DetailDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.update_track)) },
        text = {
            Column {
                tracks.forEach { (value, label) ->
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onTrackSelected(value) }
                                .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = currentTrack == value,
                            onClick = { onTrackSelected(value) },
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        },
    )
}

@Composable
private fun GitHubTokenDialog(
    currentToken: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var token by remember(currentToken) { mutableStateOf(currentToken) }
    var tokenVisible by remember { mutableStateOf(false) }

    DetailDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.github_token)) },
        text = {
            OutlinedTextField(
                value = token,
                onValueChange = { token = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                visualTransformation = if (tokenVisible) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { tokenVisible = !tokenVisible }) {
                        Icon(
                            imageVector = if (tokenVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = null,
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(token.trim()) }) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
private fun LanguageDialog(
    currentTag: String,
    availableLocales: List<Locale>,
    onLocaleSelected: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    DetailDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.language)) },
        text = {
            Column {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onLocaleSelected("") }
                            .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(
                        selected = currentTag.isEmpty(),
                        onClick = { onLocaleSelected("") },
                    )
                    Text(
                        text = stringResource(R.string.system_default),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
                availableLocales.forEach { locale ->
                    val tag = locale.toLanguageTag()
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onLocaleSelected(tag) }
                                .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = currentTag == tag,
                            onClick = { onLocaleSelected(tag) },
                        )
                        Text(
                            text = locale.getDisplayName(locale).replaceFirstChar { it.uppercase(locale) },
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        },
    )
}

private fun calculateDirSize(dir: File?): Long {
    if (dir == null || !dir.exists()) return 0
    var size = 0L
    dir.listFiles()?.forEach { file ->
        size += if (file.isDirectory) calculateDirSize(file) else file.length()
    }
    return size
}

private fun getSupportedLocales(context: Context): List<Locale> {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val localeConfig = LocaleConfig(context)
        val localeList = localeConfig.supportedLocales ?: return emptyList()
        return (0 until localeList.size()).map { localeList.get(it) }
    }
    return parseLocalesConfig(context)
}

private fun parseLocalesConfig(context: Context): List<Locale> {
    val locales = mutableListOf<Locale>()
    try {
        val resId =
            context.resources.getIdentifier(
                "_generated_res_locale_config",
                "xml",
                context.packageName,
            )
        if (resId == 0) return emptyList()
        val parser = context.resources.getXml(resId)
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType == XmlPullParser.START_TAG && parser.name == "locale") {
                val name =
                    parser.getAttributeValue(
                        "http://schemas.android.com/apk/res/android",
                        "name",
                    )
                if (name != null) {
                    locales.add(Locale.forLanguageTag(name))
                }
            }
        }
    } catch (_: Exception) {
    }
    return locales
}

@Composable
private fun InstallMethodDialog(
    currentMethod: String,
    onMethodSelected: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val methods =
        buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add("PACKAGE_INSTALLER" to stringResource(R.string.install_method_package_installer))
            }
            add("SHIZUKU" to stringResource(R.string.install_method_shizuku))
            add("ROOT" to stringResource(R.string.install_method_root))
        }

    DetailDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.silent_install_method)) },
        text = {
            Column {
                methods.forEach { (value, label) ->
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onMethodSelected(value) }
                                .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = currentMethod == value,
                            onClick = { onMethodSelected(value) },
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        },
    )
}
