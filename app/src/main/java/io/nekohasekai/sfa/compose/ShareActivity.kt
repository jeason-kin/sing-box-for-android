package io.nekohasekai.sfa.compose

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import io.nekohasekai.sfa.bg.ServiceConnection
import io.nekohasekai.sfa.compose.base.GlobalEventBus
import io.nekohasekai.sfa.compose.base.UiEvent
import io.nekohasekai.sfa.compose.glass.*
import io.nekohasekai.sfa.compose.screen.tools.TailscaleStatusViewModel
import io.nekohasekai.sfa.compose.theme.Theme
import io.nekohasekai.sfa.constant.Alert
import io.nekohasekai.sfa.constant.Status
import io.nekohasekai.sfa.database.Settings
import io.nekohasekai.sfa.utils.RemoteControlManager
import kotlinx.coroutines.launch

class ShareActivity :
    AppCompatActivity(),
    ServiceConnection.Callback {
    private val connection = ServiceConnection(this, this)
    private var serviceStatus by mutableStateOf(Status.Stopped)
    private var errorMessage by mutableStateOf<String?>(null)

    private val statusViewModel: TailscaleStatusViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        lifecycleScope.launch {
            Settings.dataStore.initialize()
            RemoteControlManager.restore()
            connection.reconnect()
            launch {
                GlobalEventBus.events.collect { if (it is UiEvent.ErrorMessage) errorMessage = it.message }
            }
            setContent {
                Theme {
                    GlassDestination {
                        val remote by RemoteControlManager.remoteServer.collectAsState()
                        val online by RemoteControlManager.isConnected.collectAsState()
                        LaunchedEffect(remote?.id, online, serviceStatus) {
                            statusViewModel.cancel()
                            if (if (remote == null) serviceStatus == Status.Started else online) statusViewModel.subscribe()
                        }
                        SendFiles(statusViewModel, serviceStatus, source = intent) { finish() }
                        errorMessage?.let { Notice(it) { errorMessage = null } }
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        connection.disconnect()
        super.onDestroy()
    }

    override fun onServiceStatusChanged(status: Status) {
        serviceStatus = status
    }

    override fun onServiceAlert(
        type: Alert,
        message: String?,
    ) {
        errorMessage = message ?: type.name
    }
}
