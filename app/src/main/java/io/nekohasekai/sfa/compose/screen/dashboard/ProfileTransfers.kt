package io.nekohasekai.sfa.compose.screen.dashboard

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.nekohasekai.libbox.Libbox
import io.nekohasekai.libbox.ProfileContent
import io.nekohasekai.sfa.R
import io.nekohasekai.sfa.compose.component.qr.QRCodeDialog
import io.nekohasekai.sfa.compose.component.qr.QRSDialog
import io.nekohasekai.sfa.compose.component.qr.QRScanSheet
import io.nekohasekai.sfa.compose.navigation.NewProfileArgs
import io.nekohasekai.sfa.compose.screen.configuration.ProfileImportHandler
import io.nekohasekai.sfa.compose.screen.qrscan.QRScanResult
import io.nekohasekai.sfa.compose.util.QRCodeGenerator
import io.nekohasekai.sfa.database.Profile
import io.nekohasekai.sfa.database.TypedProfile
import io.nekohasekai.sfa.ktx.shareProfile
import io.nekohasekai.sfa.ktx.shareProfileAsJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

internal data class ImportPrompt(
    val title: String,
    val message: String,
    val confirm: () -> Unit,
    val cancel: () -> Unit,
)

internal data class ProfileTransfers(
    val prompt: ImportPrompt?,
    val fromFile: () -> Unit,
    val scan: () -> Unit,
    val onShareFile: () -> Unit,
    val onSaveFile: () -> Unit,
    val onSaveJson: () -> Unit,
    val onShareJson: () -> Unit,
    val onShareURL: () -> Unit,
    val onShareQRS: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun rememberProfileTransfers(
    profiles: List<Profile>,
    selectedProfileId: Long,
    onProfileEdit: (Profile) -> Unit,
    onOpenNewProfile: (NewProfileArgs) -> Unit,
    onFailure: (String) -> Unit,
): ProfileTransfers {
    var exportId by androidx.compose.runtime.saveable
        .rememberSaveable { mutableStateOf<Long?>(null) }
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val importHandler = remember { ProfileImportHandler(context) }

    fun report(error: Exception) {
        onFailure(error.message ?: "配置操作失败")
    }

    var showQRCodeDialog by remember { mutableStateOf(false) }
    var qrCodeProfile by remember { mutableStateOf<Profile?>(null) }

    var showQRSDialog by remember { mutableStateOf(false) }
    var qrsProfile by remember { mutableStateOf<Profile?>(null) }
    var qrsProfileData by remember { mutableStateOf<ByteArray?>(null) }

    var showImportConfirmDialog by remember { mutableStateOf(false) }
    var pendingImportName by remember { mutableStateOf<String?>(null) }
    var pendingQrsData by remember { mutableStateOf<ByteArray?>(null) }
    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }

    var showQRScanSheet by androidx.compose.runtime.saveable
        .rememberSaveable { mutableStateOf(false) }

    val importFromFileLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.GetContent(),
        ) { uri ->
            uri?.let {
                coroutineScope.launch {
                    when (val parseResult = importHandler.parseUri(uri)) {
                        is ProfileImportHandler.UriParseResult.Success -> {
                            withContext(Dispatchers.Main) {
                                pendingImportName = parseResult.name
                                pendingImportUri = uri
                                showImportConfirmDialog = true
                            }
                        }

                        is ProfileImportHandler.UriParseResult.Error -> {
                            withContext(Dispatchers.Main) {
                                report(Exception(parseResult.message))
                            }
                        }
                    }
                }
            }
        }

    val saveFileLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
        ) { uri ->
            if (uri != null) {
                val selectedProfile = profiles.find { it.id == exportId }
                if (selectedProfile != null) {
                    coroutineScope.launch(Dispatchers.IO) {
                        try {
                            val profileData = createProfileContent(selectedProfile)
                            context.contentResolver.openOutputStream(uri)?.use { outputStream ->
                                outputStream.write(profileData)
                            }
                            withContext(Dispatchers.Main) {
                                Toast
                                    .makeText(
                                        context,
                                        context.getString(R.string.success_profile_saved),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                            }
                        } catch (e: Exception) {
                            withContext(Dispatchers.Main) {
                                Toast
                                    .makeText(
                                        context,
                                        context.getString(R.string.failed_save_profile, e.message),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                            }
                        }
                    }
                }
            }
        }

    val saveJsonFileLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("application/json"),
        ) { uri ->
            if (uri != null) {
                val selectedProfile = profiles.find { it.id == exportId }
                if (selectedProfile != null) {
                    coroutineScope.launch(Dispatchers.IO) {
                        try {
                            val jsonContent = File(selectedProfile.typed.path).readText()
                            context.contentResolver.openOutputStream(uri)?.use { outputStream ->
                                outputStream.write(jsonContent.toByteArray())
                            }
                            withContext(Dispatchers.Main) {
                                Toast
                                    .makeText(
                                        context,
                                        context.getString(R.string.success_profile_saved),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                            }
                        } catch (e: Exception) {
                            withContext(Dispatchers.Main) {
                                Toast
                                    .makeText(
                                        context,
                                        context.getString(R.string.failed_save_profile, e.message),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                            }
                        }
                    }
                }
            }
        }
    if (showQRCodeDialog && qrCodeProfile != null) {
        val profile = qrCodeProfile!!
        val link =
            remember(profile) {
                Libbox.generateRemoteProfileImportLink(
                    profile.name,
                    profile.typed.remoteURL,
                )
            }
        val qrBitmap = QRCodeGenerator.rememberPrimaryBitmap(link, backgroundColor = androidx.compose.ui.graphics.Color.White)

        QRCodeDialog(
            bitmap = qrBitmap,
            onDismiss = {
                showQRCodeDialog = false
                qrCodeProfile = null
            },
        )
    }

    if (showQRSDialog && qrsProfile != null && qrsProfileData != null) {
        QRSDialog(
            profileData = qrsProfileData!!,
            profileName = qrsProfile!!.name,
            onDismiss = {
                showQRSDialog = false
                qrsProfile = null
                qrsProfileData = null
            },
        )
    }

    fun clearImport() {
        showImportConfirmDialog = false
        pendingImportName = null
        pendingQrsData = null
        pendingImportUri = null
    }
    val prompt =
        if (showImportConfirmDialog && pendingImportName != null) {
            ImportPrompt(
                title = stringResource(R.string.import_profile_confirm_title),
                message = stringResource(R.string.import_profile_confirm_message, pendingImportName!!),
                cancel = ::clearImport,
                confirm = {
                    val data = pendingQrsData
                    val uri = pendingImportUri
                    clearImport()
                    coroutineScope.launch {
                        val result =
                            when {
                                data != null -> importHandler.importFromQRSData(data)
                                uri != null -> importHandler.importFromUri(uri)
                                else -> return@launch
                            }
                        when (result) {
                            is ProfileImportHandler.ImportResult.Success -> onProfileEdit(result.profile)
                            is ProfileImportHandler.ImportResult.Error -> report(Exception(result.message))
                        }
                    }
                },
            )
        } else {
            null
        }

    if (showQRScanSheet) {
        QRScanSheet(
            onDismiss = { showQRScanSheet = false },
            onScanResult = { result ->
                showQRScanSheet = false
                when (result) {
                    is QRScanResult.QRSData -> {
                        coroutineScope.launch {
                            when (val parseResult = importHandler.parseQRSData(result.data)) {
                                is ProfileImportHandler.QRSParseResult.Success -> {
                                    withContext(Dispatchers.Main) {
                                        pendingImportName = parseResult.name
                                        pendingQrsData = result.data
                                        showImportConfirmDialog = true
                                    }
                                }

                                is ProfileImportHandler.QRSParseResult.Error -> {
                                    withContext(Dispatchers.Main) {
                                        report(Exception(parseResult.message))
                                    }
                                }
                            }
                        }
                    }

                    is QRScanResult.RemoteProfile -> {
                        coroutineScope.launch {
                            when (val parseResult = importHandler.parseQRCode(result.uri.toString())) {
                                is ProfileImportHandler.QRCodeParseResult.RemoteProfile -> {
                                    withContext(Dispatchers.Main) {
                                        onOpenNewProfile(
                                            NewProfileArgs(
                                                importName = parseResult.name,
                                                importUrl = parseResult.url,
                                            ),
                                        )
                                    }
                                }

                                is ProfileImportHandler.QRCodeParseResult.LocalProfile -> {
                                    when (val importResult = importHandler.importFromQRCode(result.uri.toString())) {
                                        is ProfileImportHandler.ImportResult.Success -> {
                                            withContext(Dispatchers.Main) {
                                                onProfileEdit(importResult.profile)
                                            }
                                        }

                                        is ProfileImportHandler.ImportResult.Error -> {
                                            withContext(Dispatchers.Main) {
                                                report(Exception(importResult.message))
                                            }
                                        }
                                    }
                                }

                                is ProfileImportHandler.QRCodeParseResult.Error -> {
                                    withContext(Dispatchers.Main) {
                                        report(Exception(parseResult.message))
                                    }
                                }
                            }
                        }
                    }
                }
            },
        )
    }

    val selectedProfile = profiles.find { it.id == selectedProfileId }
    return ProfileTransfers(
        prompt = prompt,
        fromFile = { importFromFileLauncher.launch("*/*") },
        scan = { showQRScanSheet = true },
        onShareFile = {
            selectedProfile?.let {
                coroutineScope.launch(Dispatchers.IO) {
                    try {
                        context.shareProfile(it)
                    } catch (e: Exception) {
                        withContext(Dispatchers.Main) {
                            report(e)
                        }
                    }
                }
            }
        },
        onSaveFile = {
            selectedProfile?.let {
                exportId = it.id
                saveFileLauncher.launch("${it.name}.bpf")
            }
        },
        onSaveJson = {
            selectedProfile?.let {
                exportId = it.id
                saveJsonFileLauncher.launch("${it.name}.json")
            }
        },
        onShareJson = {
            selectedProfile?.let {
                coroutineScope.launch(Dispatchers.IO) {
                    try {
                        context.shareProfileAsJson(it)
                    } catch (e: Exception) {
                        withContext(Dispatchers.Main) {
                            report(e)
                        }
                    }
                }
            }
        },
        onShareURL = {
            selectedProfile?.let {
                qrCodeProfile = it
                showQRCodeDialog = true
            }
        },
        onShareQRS = {
            selectedProfile?.let { profile ->
                coroutineScope.launch(Dispatchers.IO) {
                    try {
                        val data = createProfileContent(profile)
                        withContext(Dispatchers.Main) {
                            qrsProfile = profile
                            qrsProfileData = data
                            showQRSDialog = true
                        }
                    } catch (e: Exception) {
                        withContext(Dispatchers.Main) {
                            report(e)
                        }
                    }
                }
            }
        },
    )
}

private suspend fun createProfileContent(profile: Profile): ByteArray {
    val content = ProfileContent()
    content.name = profile.name
    when (profile.typed.type) {
        TypedProfile.Type.Local -> {
            content.type = Libbox.ProfileTypeLocal
        }

        TypedProfile.Type.Remote -> {
            content.type = Libbox.ProfileTypeRemote
        }
    }
    content.config = java.io.File(profile.typed.path).readText()
    content.remotePath = if (profile.typed.type == TypedProfile.Type.Remote) profile.typed.remoteURL else ""
    content.autoUpdate = profile.typed.type == TypedProfile.Type.Remote && profile.typed.autoUpdate
    content.autoUpdateInterval = profile.typed.autoUpdateInterval
    content.lastUpdated = profile.typed.lastUpdated.time
    return content.encode()
}
