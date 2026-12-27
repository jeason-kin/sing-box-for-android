package io.nekohasekai.sfa.compose.screen.tools

import androidx.lifecycle.viewModelScope
import io.nekohasekai.libbox.TailscalePingHandler
import io.nekohasekai.libbox.TailscalePingResult
import io.nekohasekai.libbox.TailscalePingSession
import io.nekohasekai.sfa.compose.base.BaseViewModel
import io.nekohasekai.sfa.utils.CommandTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class TailscalePingState(
    val isRunning: Boolean = false,
    val hasResult: Boolean = false,
    val latencyMs: Double = 0.0,
    val isDirect: Boolean = false,
    val derpRegionCode: String = "",
    val endpoint: String = "",
    val peerRelay: String = "",
    val error: String = "",
    val latencyHistory: List<Float> = emptyList(),
)

class TailscalePingViewModel : BaseViewModel<TailscalePingState, Nothing>() {
    private val maxHistorySize = 30
    private var pingSession: TailscalePingSession? = null

    override fun createInitialState() = TailscalePingState()

    private var generation = 0L

    fun startPing(
        endpointTag: String,
        peerIP: String,
    ) {
        if (currentState.isRunning) return
        val run = ++generation
        updateState {
            copy(
                isRunning = true,
                hasResult = false,
                error = "",
                latencyHistory = emptyList(),
            )
        }

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val session =
                    CommandTarget
                        .standaloneClient()
                        .startTailscalePing(
                            endpointTag,
                            peerIP,
                            object : TailscalePingHandler {
                                override fun onPingResult(result: TailscalePingResult?) {
                                    result ?: return
                                    viewModelScope.launch {
                                        if (generation != run || !currentState.isRunning) return@launch
                                        if (result.error.isNotEmpty()) {
                                            updateState { copy(error = result.error) }
                                            return@launch
                                        }
                                        val newHistory = currentState.latencyHistory.toMutableList()
                                        newHistory.add(result.latencyMs.toFloat())
                                        if (newHistory.size > maxHistorySize) {
                                            newHistory.removeFirstOrNull()
                                        }
                                        updateState {
                                            copy(
                                                hasResult = true,
                                                latencyMs = result.latencyMs,
                                                isDirect = result.isDirect,
                                                derpRegionCode = result.derpRegionCode,
                                                endpoint = result.endpoint,
                                                peerRelay = result.peerRelay,
                                                error = "",
                                                latencyHistory = newHistory,
                                            )
                                        }
                                    }
                                }

                                override fun onError(message: String?) {
                                    viewModelScope.launch {
                                        if (generation != run || !currentState.isRunning) return@launch
                                        updateState { copy(isRunning = false, error = message ?: "检测失败") }
                                        pingSession = null
                                    }
                                }
                            },
                        )
                withContext(Dispatchers.Main + kotlinx.coroutines.NonCancellable) {
                    if (run == generation && currentState.isRunning) {
                        pingSession = session
                    } else {
                        runCatching { session.close() }
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    if (generation != run || !currentState.isRunning) return@withContext
                    updateState { copy(isRunning = false, error = e.message ?: "检测失败") }
                    pingSession = null
                }
            }
        }
    }

    fun stopPing() {
        generation++
        try {
            pingSession?.close()
        } catch (_: Exception) {
        }
        pingSession = null
        updateState { copy(isRunning = false) }
    }

    override fun onCleared() {
        super.onCleared()
        stopPing()
    }
}
