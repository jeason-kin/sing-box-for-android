package io.nekohasekai.sfa.compose.screen.settings

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigation.NavController
import io.github.sagernet.libghostty.extras.GhosttyThemeStore
import io.nekohasekai.sfa.compose.glass.*
import io.nekohasekai.sfa.database.Settings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TailscaleTerminalConfigScreen(navController: NavController) {
    DetailHeader("终端设置") { navController.navigateUp() }
    val storedLightTheme = Settings.tailscaleSSHLightTheme
    val storedDarkTheme = Settings.tailscaleSSHDarkTheme
    var lightTheme by remember {
        mutableStateOf(storedLightTheme.ifEmpty { GhosttyThemeStore.DEFAULT_LIGHT_THEME })
    }
    var lightCustomEnabled by remember { mutableStateOf(storedLightTheme.isEmpty()) }
    var darkTheme by remember {
        mutableStateOf(storedDarkTheme.ifEmpty { GhosttyThemeStore.DEFAULT_DARK_THEME })
    }
    var darkCustomEnabled by remember { mutableStateOf(storedDarkTheme.isEmpty()) }
    var fontFollowTheme by remember { mutableStateOf(Settings.tailscaleSSHFontFollowTheme) }
    var fontFamily by remember { mutableStateOf(Settings.tailscaleSSHFontFamily) }
    var customFontPath by remember { mutableStateOf(Settings.tailscaleSSHCustomFontPath) }
    var fontSize by remember { mutableIntStateOf(Settings.tailscaleSSHFontSize) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val lightStored = Settings.tailscaleSSHLightTheme
        lightCustomEnabled = lightStored.isEmpty()
        lightTheme = lightStored.ifEmpty { GhosttyThemeStore.DEFAULT_LIGHT_THEME }
        val darkStored = Settings.tailscaleSSHDarkTheme
        darkCustomEnabled = darkStored.isEmpty()
        darkTheme = darkStored.ifEmpty { GhosttyThemeStore.DEFAULT_DARK_THEME }
        fontFollowTheme = Settings.tailscaleSSHFontFollowTheme
        fontFamily = Settings.tailscaleSSHFontFamily
        customFontPath = Settings.tailscaleSSHCustomFontPath
        fontSize = Settings.tailscaleSSHFontSize
    }

    var picker by remember { mutableStateOf("") }
    val font =
        when {
            fontFollowTheme -> "跟随主题"
            customFontPath.isNotBlank() -> java.io.File(customFontPath).nameWithoutExtension
            else -> fontFamily.ifBlank { "等宽字体" }
        }
    DetailBody {
        TerminalRows(
            lightTheme,
            darkTheme,
            lightCustomEnabled,
            darkCustomEnabled,
            font,
            fontSize,
            theme = { navController.navigate("settings/tailscale/theme_picker/$it") },
            toggle = { night ->
                if (night) {
                    darkCustomEnabled = !darkCustomEnabled
                    Settings.tailscaleSSHDarkTheme = if (darkCustomEnabled) "" else darkTheme
                } else {
                    lightCustomEnabled = !lightCustomEnabled
                    Settings.tailscaleSSHLightTheme = if (lightCustomEnabled) "" else lightTheme
                }
            },
            edit = { navController.navigate("settings/tailscale/config_editor/$it") },
            pickFont = { picker = "字体" },
            pickSize = { picker = "字号" },
        )
    }
    androidx.activity.compose.BackHandler(picker.isNotEmpty()) { picker = "" }
    if (picker.isNotEmpty()) {
        Tray(picker, { picker = "" }) {
            if (picker == "字体") {
                Choice("跟随主题", fontFollowTheme) {
                    fontFollowTheme = true
                    Settings.tailscaleSSHFontFollowTheme = true
                    picker = ""
                }
                Choice("选择字体", !fontFollowTheme) {
                    fontFollowTheme = false
                    Settings.tailscaleSSHFontFollowTheme = false
                    picker = ""
                    navController.navigate("settings/tailscale/font_picker")
                }
            } else {
                (8..32).forEach { n ->
                    Choice(n.toString(), fontSize == n) {
                        fontSize = n
                        Settings.tailscaleSSHFontSize = n
                        picker = ""
                    }
                }
            }
        }
    }
}
