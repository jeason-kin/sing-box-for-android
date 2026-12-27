package io.nekohasekai.sfa.compose.screen.profile

import android.app.Application
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.nekohasekai.libbox.Libbox
import io.nekohasekai.sfa.R
import io.nekohasekai.sfa.database.Profile
import io.nekohasekai.sfa.database.ProfileManager
import io.nekohasekai.sfa.database.Settings
import io.nekohasekai.sfa.database.TypedProfile
import io.nekohasekai.sfa.subscription.ProfileRefresh
import io.nekohasekai.sfa.subscription.SubscriptionConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class EditProfileUiState(
    val profile: Profile? = null,
    val name: String = "",
    val icon: String? = null,
    val profileType: TypedProfile.Type? = null,
    val remoteUrl: String = "",
    val subscriptionTarget: String = "",
    val subscriptionTargets: List<String> = emptyList(),
    val subscriptionUserAgent: String = "",
    val subscriptionSummary: Pair<Int, Int>? = null,
    val autoUpdate: Boolean = false,
    val autoUpdateInterval: Int = 60,
    val lastUpdated: Date? = null,
    // Original values for change detection
    val originalName: String = "",
    val originalIcon: String? = null,
    val originalRemoteUrl: String = "",
    val originalSubscriptionTarget: String = "",
    val originalSubscriptionUserAgent: String = "",
    val originalAutoUpdate: Boolean = false,
    val originalAutoUpdateInterval: Int = 60,
    // State flags
    val hasChanges: Boolean = false,
    val isLoading: Boolean = true,
    val isUpdating: Boolean = false,
    val showUpdateSuccess: Boolean = false,
    val isSaving: Boolean = false,
    val saved: Boolean = false,
    val errorMessage: String? = null,
    val autoUpdateIntervalError: String? = null,
    val showIconDialog: Boolean = false,
)

class EditProfileViewModel(application: Application) : AndroidViewModel(application) {
    private val _uiState = MutableStateFlow(EditProfileUiState())
    val uiState: StateFlow<EditProfileUiState> = _uiState.asStateFlow()

    // Store the content to export when user selects a file location
    var pendingExportContent: String? = null
    var pendingExportFileName: String? = null

    fun reloadTargets() {
        val profile = _uiState.value.profile ?: return
        if (profile.typed.type != TypedProfile.Type.Local) return
        viewModelScope.launch(Dispatchers.IO) {
            val items = runCatching { SubscriptionConfig.selectors(File(profile.typed.path).readText()) }.getOrNull() ?: return@launch
            _uiState.update { it.copy(subscriptionTargets = items) }
        }
    }

    fun loadProfile(profileId: Long) {
        if (_uiState.value.profile?.id == profileId) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val profile = ProfileManager.get(profileId)
                if (profile == null) {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = getApplication<Application>().getString(R.string.error_profile_not_found),
                        )
                    }
                    return@launch
                }

                val typedProfile = profile.typed
                val targets = if (typedProfile.type == TypedProfile.Type.Local) {
                    SubscriptionConfig.selectors(File(typedProfile.path).readText())
                } else emptyList()
                _uiState.update {
                    it.copy(
                        profile = profile,
                        name = profile.name,
                        originalName = profile.name,
                        icon = profile.icon,
                        originalIcon = profile.icon,
                        profileType = typedProfile.type,
                        remoteUrl = typedProfile.remoteURL,
                        originalRemoteUrl = typedProfile.remoteURL,
                        subscriptionTarget = typedProfile.subscriptionTarget.ifBlank { targets.singleOrNull().orEmpty() },
                        originalSubscriptionTarget = typedProfile.subscriptionTarget.ifBlank { targets.singleOrNull().orEmpty() },
                        subscriptionTargets = targets,
                        subscriptionUserAgent = typedProfile.subscriptionUserAgent,
                        originalSubscriptionUserAgent = typedProfile.subscriptionUserAgent,
                        autoUpdate = typedProfile.autoUpdate,
                        originalAutoUpdate = typedProfile.autoUpdate,
                        autoUpdateInterval = typedProfile.autoUpdateInterval,
                        originalAutoUpdateInterval = typedProfile.autoUpdateInterval,
                        lastUpdated = typedProfile.lastUpdated,
                        isLoading = false,
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = e.message,
                    )
                }
            }
        }
    }

    fun updateName(name: String) {
        _uiState.update { state ->
            state.copy(
                name = name,
                hasChanges =
                checkHasChanges(
                    state.copy(name = name),
                ),
            )
        }
    }

    fun updateIcon(icon: String?) {
        _uiState.update { state ->
            state.copy(
                icon = icon,
                hasChanges =
                checkHasChanges(
                    state.copy(icon = icon),
                ),
            )
        }
    }

    fun showIconDialog() {
        _uiState.update { it.copy(showIconDialog = true) }
    }

    fun hideIconDialog() {
        _uiState.update { it.copy(showIconDialog = false) }
    }

    fun updateRemoteUrl(url: String) {
        _uiState.update { state ->
            val updated = state.copy(
                remoteUrl = url,
                autoUpdate = if (state.profileType == TypedProfile.Type.Local &&
                    state.remoteUrl.isBlank() && url.isNotBlank() && state.originalRemoteUrl.isBlank()
                ) true else state.autoUpdate,
            )
            updated.copy(hasChanges = checkHasChanges(updated))
        }
    }

    fun updateSubscriptionTarget(target: String) {
        _uiState.update { state ->
            val changed = state.copy(subscriptionTarget = target)
            changed.copy(hasChanges = checkHasChanges(changed))
        }
    }

    fun updateSubscriptionUserAgent(agent: String) {
        _uiState.update { state ->
            val changed = state.copy(subscriptionUserAgent = agent)
            changed.copy(hasChanges = checkHasChanges(changed))
        }
    }

    fun updateAutoUpdate(enabled: Boolean) {
        _uiState.update { state ->
            state.copy(
                autoUpdate = enabled,
                hasChanges =
                checkHasChanges(
                    state.copy(autoUpdate = enabled),
                ),
            )
        }
    }

    fun updateAutoUpdateInterval(interval: String) {
        val intValue = interval.toIntOrNull() ?: 60
        val error =
            when {
                interval.isBlank() -> getApplication<Application>().getString(R.string.profile_input_required)
                intValue < 15 -> getApplication<Application>().getString(R.string.profile_auto_update_interval_minimum_hint)
                else -> null
            }

        _uiState.update { state ->
            state.copy(
                autoUpdateInterval = intValue,
                autoUpdateIntervalError = error,
                hasChanges =
                if (error == null) {
                    checkHasChanges(state.copy(autoUpdateInterval = intValue))
                } else {
                    state.hasChanges
                },
            )
        }
    }

    private fun checkHasChanges(state: EditProfileUiState): Boolean = state.name != state.originalName ||
        state.icon != state.originalIcon ||
        state.remoteUrl != state.originalRemoteUrl ||
        state.subscriptionTarget != state.originalSubscriptionTarget ||
        state.subscriptionUserAgent != state.originalSubscriptionUserAgent ||
        state.autoUpdate != state.originalAutoUpdate ||
        state.autoUpdateInterval != state.originalAutoUpdateInterval

    fun saveChanges() {
        val state = _uiState.value
        val profile = state.profile ?: return

        if (state.autoUpdateIntervalError != null || state.isSaving || state.isUpdating) {
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isSaving = true) }

            try {
                val saved = if (profile.typed.type == TypedProfile.Type.Local) {
                    ProfileRefresh.saveLocal(profile.id, state.name, state.icon, state.remoteUrl,
                        state.subscriptionTarget, state.subscriptionUserAgent, state.autoUpdate, state.autoUpdateInterval)
                } else {
                    profile.name = state.name
                    profile.icon = state.icon
                    profile.typed.remoteURL = state.remoteUrl
                    profile.typed.subscriptionUserAgent = state.subscriptionUserAgent
                    profile.typed.autoUpdate = state.autoUpdate
                    profile.typed.autoUpdateInterval = state.autoUpdateInterval
                    ProfileManager.update(profile)
                    ProfileRefresh.Result(profile, false)
                }
                if (saved.changed && profile.id == Settings.selectedProfile) {
                    runCatching { Libbox.newStandaloneCommandClient().serviceReload() }
                }

                // Update UI state with new original values
                _uiState.update {
                    it.copy(
                        saved = true,
                        originalName = state.name,
                        originalIcon = state.icon,
                        profile = saved.profile,
                        originalRemoteUrl = saved.profile.typed.remoteURL,
                        remoteUrl = saved.profile.typed.remoteURL,
                        originalSubscriptionTarget = state.subscriptionTarget,
                        originalSubscriptionUserAgent = state.subscriptionUserAgent,
                        originalAutoUpdate = saved.profile.typed.autoUpdate,
                        autoUpdate = saved.profile.typed.autoUpdate,
                        lastUpdated = saved.profile.typed.lastUpdated,
                        subscriptionSummary = saved.nodes?.let { it to saved.skipped } ?: it.subscriptionSummary,
                        originalAutoUpdateInterval = state.autoUpdateInterval,
                        hasChanges = false,
                        isSaving = false,
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = e.message,
                    )
                }
            }
        }
    }

    fun updateRemoteProfile() {
        val state = _uiState.value
        val profile = state.profile ?: return

        if (!profile.typed.canRefresh || state.hasChanges || state.isSaving || state.isUpdating) return

        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isUpdating = true) }

            try {
                val result = ProfileRefresh.refresh(profile.id)
                val selectedProfileUpdated = result.changed && profile.id == Settings.selectedProfile

                // Update UI state with success indicator
                _uiState.update {
                    it.copy(
                        profile = result.profile,
                        profileType = result.profile.typed.type,
                        subscriptionTargets = if (result.profile.typed.type == TypedProfile.Type.Local)
                            SubscriptionConfig.selectors(File(result.profile.typed.path).readText()) else emptyList(),
                        subscriptionTarget = result.profile.typed.subscriptionTarget,
                        originalSubscriptionTarget = result.profile.typed.subscriptionTarget,
                        lastUpdated = result.profile.typed.lastUpdated,
                        subscriptionSummary = result.nodes?.let { it to result.skipped } ?: it.subscriptionSummary,
                        isUpdating = false,
                        showUpdateSuccess = true,
                    )
                }

                // Reload service if needed
                if (selectedProfileUpdated) {
                    try {
                        Libbox.newStandaloneCommandClient().serviceReload()
                    } catch (e: Exception) {
                        // Service reload errors are not critical
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isUpdating = false,
                        errorMessage = e.message,
                    )
                }
            }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun clearUpdateSuccess() {
        _uiState.update { it.copy(showUpdateSuccess = false) }
    }

    fun prepareExport(context: Context): String? {
        val state = _uiState.value
        val profile = state.profile ?: return null

        return try {
            // Read the configuration file
            val configFile = File(profile.typed.path)
            if (!configFile.exists()) {
                Toast.makeText(context, R.string.error_configuration_file_not_found, Toast.LENGTH_SHORT).show()
                return null
            }

            val content = configFile.readText()
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val fileName = "${profile.name.replace(" ", "_")}_$timestamp.json"

            // Store content for later when user picks location
            pendingExportContent = content
            pendingExportFileName = fileName

            fileName
        } catch (e: Exception) {
            Toast.makeText(
                context,
                context.getString(
                    io.nekohasekai.sfa.R.string.failed_read_configuration,
                    e.message,
                ),
                Toast.LENGTH_SHORT,
            ).show()
            null
        }
    }

    fun saveExportToUri(context: Context, uri: Uri) {
        val content = pendingExportContent ?: return

        viewModelScope.launch(Dispatchers.IO) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { outputStream ->
                    outputStream.write(content.toByteArray())
                }

                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        context,
                        R.string.success_configuration_exported,
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        context,
                        context.getString(R.string.failed_export_configuration, e.message),
                        Toast.LENGTH_LONG,
                    ).show()
                }
            } finally {
                // Clear pending export data
                pendingExportContent = null
                pendingExportFileName = null
            }
        }
    }
}
