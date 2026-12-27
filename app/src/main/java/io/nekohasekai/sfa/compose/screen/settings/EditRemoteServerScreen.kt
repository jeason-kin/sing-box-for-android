package io.nekohasekai.sfa.compose.screen.settings

import androidx.compose.runtime.Composable
import androidx.navigation.NavController
import io.nekohasekai.sfa.compose.glass.*

@Composable
fun EditRemoteServerScreen(
    navController: NavController,
    serverId: Long = -1L,
    example: Boolean = false,
) {
    ServerEditor(navController, serverId, example)
}
