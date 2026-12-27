package io.nekohasekai.sfa.compose.screen.tools

import android.graphics.Typeface
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import io.github.sagernet.libghostty.compose.GhosttyDialogs
import io.github.sagernet.libghostty.compose.GhosttyExtraKeysBar
import io.github.sagernet.libghostty.compose.GhosttyProgressIndicator
import io.github.sagernet.libghostty.compose.GhosttyTerminal
import io.github.sagernet.libghostty.compose.rememberGhosttyTerminalState
import io.github.sagernet.libghostty.extras.GhosttyCustomConfig
import io.github.sagernet.libghostty.extras.GhosttyFontStore
import io.github.sagernet.libghostty.extras.GhosttyThemeStore
import io.nekohasekai.sfa.R
import io.nekohasekai.sfa.compose.glass.*
import io.nekohasekai.sfa.database.Settings
import io.nekohasekai.sfa.terminal.DEFAULT_SSH_TERMINAL_TYPE
import io.nekohasekai.sfa.terminal.ManagedSession
import io.nekohasekai.sfa.terminal.TailscaleSSHPresentedSession
import io.nekohasekai.sfa.terminal.TailscaleSSHSessionStore
import io.nekohasekai.sfa.terminal.TerminalSessionPhase

internal const val DEFAULT_SSH_USERNAME = "root"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TailscaleSSHTerminalScreen(
    navController: NavController,
    sharedViewModel: TailscaleSSHSharedViewModel,
    tailscaleViewModel: TailscaleStatusViewModel,
) {
    val sessionStore = TailscaleSSHSessionStore
    val state by sessionStore.state.collectAsState()
    val isDark = scene.dark
    val keyboardController = LocalSoftwareKeyboardController.current

    val terminalState = rememberGhosttyTerminalState()

    LaunchedEffect(Unit) {
        val pending = sharedViewModel.consumePendingSession()
        if (pending != null) {
            sessionStore.addSession(pending)
        }
    }

    val activeSession = state.activeSession

    var showSessionMenu by remember { mutableStateOf(false) }
    var create by remember { mutableStateOf(false) }

    val tailscaleState by tailscaleViewModel.uiState.collectAsState()
    val quickConnectPeerIDs = Settings.tailscaleSSHQuickConnectPeers
    val activePeerAddress = activeSession?.presentedSession?.peerAddress
    val activeEndpointTag = activeSession?.presentedSession?.endpointTag
    val otherQuickConnectPeers =
        remember(tailscaleState, quickConnectPeerIDs, activePeerAddress, activeEndpointTag) {
            tailscaleState.endpoints.flatMap { endpoint ->
                endpoint.userGroups.flatMap { group ->
                    group.peers
                        .filter { peer ->
                            peer.sshReady &&
                                peer.id != endpoint.selfPeer?.id &&
                                quickConnectPeerIDs.contains(peer.stableID) &&
                                !(endpoint.endpointTag == activeEndpointTag && peer.tailscaleIPs.firstOrNull() == activePeerAddress)
                        }.map { peer -> peer to endpoint.endpointTag }
                }
            }
        }

    fun leave() {
        keyboardController?.hide()
        navController.navigateUp()
    }

    fun close(leaveScreen: Boolean) {
        if (activeSession != null) sessionStore.removeSession(activeSession.id)
        if (leaveScreen ||
            sessionStore.state.value.sessions
                .isEmpty()
        ) {
            leave()
        }
    }

    fun back() {
        when {
            create -> create = false
            showSessionMenu -> showSessionMenu = false
            else -> leave()
        }
    }
    DetailHeader("终端", ::back)
    androidx.activity.compose.BackHandler(showSessionMenu || create) { back() }
    val sessions = state.sessions.map { it.id to sessionTitle(it) }
    val controls: @Composable () -> Unit = {
        TerminalControls(sessions, state.activeSessionId, {
            if (otherQuickConnectPeers.isNotEmpty()) {
                create = true
            } else if (activeSession != null) {
                sessionStore.duplicateCurrentSession()
                showSessionMenu = false
            } else {
                create = true
            }
        }, {
            showSessionMenu = false
            close(false)
        }, {
            showSessionMenu = false
            sessionStore.switchSession(it)
        }, {
            showSessionMenu = false
            navController.navigate("settings/tailscale/terminal_config")
        }, { close(true) })
    }
    BoxWithConstraints(Modifier.fillMaxSize().imePadding(), contentAlignment = Alignment.TopCenter) {
        val compact = activeSession != null && maxHeight < 500.dp
        val padding = if (compact) 0.dp else (layout.width * .04f).coerceIn(16.dp, 40.dp)
        Column(Modifier.widthIn(max = if (compact) Dp.Infinity else 772.dp).fillMaxSize().padding(horizontal = padding)) {
            if (activeSession != null) {
                val directory =
                    activeSession.terminalSession.workingDirectory
                        .collectAsState()
                        .value
                if (!directory.isNullOrEmpty() && !compact) Label(directory, 13, scene.sub)
                TerminalConsole(Modifier.weight(1f).fillMaxWidth(), compact) {
                    GhosttyProgressIndicator(
                        activeSession.terminalSession,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        val context = LocalContext.current
                        val themeName = if (isDark) Settings.tailscaleSSHDarkTheme else Settings.tailscaleSSHLightTheme
                        val customConfig =
                            remember(themeName, isDark) {
                                if (themeName.isEmpty()) {
                                    GhosttyCustomConfig.parse(
                                        if (isDark) Settings.tailscaleSSHDarkConfig else Settings.tailscaleSSHLightConfig,
                                    )
                                } else {
                                    null
                                }
                            }
                        val theme =
                            remember(themeName, isDark, customConfig) {
                                customConfig?.theme ?: GhosttyThemeStore.loadThemeOrDefault(context, themeName, isDark)
                            }
                        val typeface =
                            remember(customConfig) {
                                if (Settings.tailscaleSSHFontFollowTheme) {
                                    customConfig?.fontFamily?.let { Typeface.create(it, Typeface.NORMAL) }
                                } else {
                                    GhosttyFontStore.resolveTypeface(
                                        Settings.tailscaleSSHFontFamily,
                                        Settings.tailscaleSSHCustomFontPath,
                                    )
                                } ?: Typeface.MONOSPACE
                            }
                        val fontSize = remember { Settings.tailscaleSSHFontSize }

                        GhosttyTerminal(
                            session = activeSession.terminalSession,
                            state = terminalState,
                            modifier = Modifier.fillMaxSize(),
                            theme = theme,
                            darkColorScheme = isDark,
                            typeface = typeface,
                            fontSizeSp = fontSize.toFloat(),
                            onFontSizeChanged = { Settings.tailscaleSSHFontSize = it.toInt() },
                            onFinishedSessionKey = {
                                val active = sessionStore.state.value.activeSession
                                if (active != null) {
                                    sessionStore.removeSession(active.id)
                                    if (sessionStore.state.value.sessions
                                            .isEmpty()
                                    ) {
                                        keyboardController?.hide()
                                        navController.navigateUp()
                                    }
                                }
                            },
                        )

                        val terminalPhase = activeSession.phase.collectAsState().value
                        val banner = activeSession.banner.collectAsState().value
                        if (terminalPhase == TerminalSessionPhase.CONNECTING ||
                            (terminalPhase == TerminalSessionPhase.FINISHED && !banner.isNullOrBlank())
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    if (terminalPhase == TerminalSessionPhase.CONNECTING) {
                                        CircularProgressIndicator()
                                        Text(
                                            stringResource(R.string.tailscale_ssh_connecting),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(top = 16.dp),
                                        )
                                    }
                                    if (!banner.isNullOrBlank()) {
                                        val linkColor = MaterialTheme.colorScheme.primary
                                        Surface(
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier =
                                                Modifier
                                                    .padding(top = 16.dp, start = 16.dp, end = 16.dp)
                                                    .widthIn(max = 480.dp),
                                        ) {
                                            Text(
                                                remember(banner, linkColor) { bannerAnnotatedString(banner, linkColor) },
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(12.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    GhosttyExtraKeysBar(
                        terminalState,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (compact) {
                    Row(
                        Modifier.fillMaxWidth().height(36.dp).padding(horizontal = 16.dp),
                        Arrangement.SpaceBetween,
                        Alignment.CenterVertically,
                    ) {
                        Label(sessionTitle(activeSession), 14, modifier = Modifier.weight(1f))
                        Link("会话", null) {
                            keyboardController?.hide()
                            showSessionMenu = true
                        }
                    }
                } else {
                    Column(Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState())) { controls() }
                }
            } else {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 8.dp)) {
                    EmptyConsole()
                    controls()
                }
            }
        }
    }
    if (showSessionMenu) Tray("终端", { showSessionMenu = false }) { controls() }
    if (create) {
        Tray("新建会话", { create = false }) {
            if (activeSession == null && otherQuickConnectPeers.isEmpty()) {
                Caption("暂无快速连接设备。请返回设备详情，选择 SSH 并填写连接选项。")
                Choice("返回选择设备", false) {
                    create = false
                    leave()
                }
            }
            if (activeSession != null) {
                Choice(activeSession.presentedSession.peerHostName, false) {
                    sessionStore.duplicateCurrentSession()
                    showSessionMenu = false
                    create = false
                }
            }
            otherQuickConnectPeers.forEach { (peer, tag) ->
                Choice(peer.hostName + " · " + tag, false) {
                    sessionStore.addSession(
                        TailscaleSSHPresentedSession(
                            endpointTag = tag,
                            peerHostName = peer.hostName,
                            peerAddress = peer.tailscaleIPs.first(),
                            username =
                                Settings.tailscaleSSHRememberedUsernames[peer.stableID]?.takeIf { it.isNotBlank() } ?: DEFAULT_SSH_USERNAME,
                            terminalType =
                                Settings.tailscaleSSHRememberedTerminalTypes[peer.stableID]?.takeIf {
                                    it.isNotBlank()
                                } ?: DEFAULT_SSH_TERMINAL_TYPE,
                            hostKeys = peer.sshHostKeys,
                        ),
                    )
                    showSessionMenu = false
                    create = false
                }
            }
        }
    }
    GhosttyDialogs(terminalState)

    DisposableEffect(Unit) {
        onDispose {
            keyboardController?.hide()
        }
    }
}

@Composable
private fun sessionTitle(session: ManagedSession): String {
    val phase = session.phase.collectAsState().value
    val terminalTitle =
        session.terminalSession.title
            .collectAsState()
            .value
    if (phase == TerminalSessionPhase.CONNECTING || terminalTitle.isNullOrBlank()) {
        return session.presentedSession.peerHostName
    }
    return terminalTitle
}

private val bannerUrlRegex = Regex("""https?://\S+""")

private fun bannerAnnotatedString(
    text: String,
    linkColor: Color,
) = buildAnnotatedString {
    var lastIndex = 0
    for (match in bannerUrlRegex.findAll(text)) {
        if (match.range.first > lastIndex) {
            append(text.substring(lastIndex, match.range.first))
        }
        val url = match.value
        withLink(
            LinkAnnotation.Url(
                url,
                TextLinkStyles(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)),
            ),
        ) {
            append(url)
        }
        lastIndex = match.range.last + 1
    }
    if (lastIndex < text.length) {
        append(text.substring(lastIndex))
    }
}

@Composable
internal fun TerminalConsole(
    modifier: Modifier,
    compact: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val radius = if (compact) 0.dp else 28.dp
    Glass(modifier, radius, Finish.List) {
        Column(
            Modifier.fillMaxSize().clip(RoundedCornerShape(radius)).background(
                androidx.compose.ui.graphics
                    .Color(0xcc06182d),
            ),
            content = content,
        )
    }
}

@Composable
internal fun TerminalControls(
    sessions: List<Pair<String, String>>,
    activeId: String?,
    create: () -> Unit,
    close: () -> Unit,
    switch: (String) -> Unit,
    settings: () -> Unit,
    disconnect: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 10.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Link("新建会话", null, create)
        if (activeId != null) Link("关闭会话", null, close)
    }
    GroupTitle("会话", initial = true)
    Section {
        sessions.forEachIndexed { i, (id, title) ->
            Option(title + " · " + (i + 1), Glyph.Tools, if (activeId == id) "当前" else "") { switch(id) }
            Rule(50)
        }
        Option("终端设置", Glyph.Tools, action = settings)
    }
    Spacer(Modifier.height(16.dp))
    SimpleAction(if (activeId == null) "返回" else "断开并返回", action = disconnect)
    Spacer(Modifier.height(16.dp))
}

@Composable
internal fun EmptyConsole() {
    TerminalConsole(Modifier.fillMaxWidth().height(66.dp)) {
        Label(
            "无活动会话",
            15,
            androidx.compose.ui.graphics
                .Color(0xffc5ffe6),
            modifier = Modifier.padding(21.dp),
        )
    }
}
