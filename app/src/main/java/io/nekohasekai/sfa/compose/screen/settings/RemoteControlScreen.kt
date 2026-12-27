package io.nekohasekai.sfa.compose.screen.settings

import androidx.compose.runtime.Composable
import androidx.navigation.NavController
import io.nekohasekai.sfa.compose.glass.*

@Composable
fun RemoteControlScreen(navController: NavController) {
    DetailHeader("远程控制") { navController.navigateUp() }
    DetailBody {
        ServerList({ navController.navigate(it) }) { navController.navigateUp() }
    }
}
