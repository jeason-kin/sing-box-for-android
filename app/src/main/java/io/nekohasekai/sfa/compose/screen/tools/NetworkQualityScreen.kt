package io.nekohasekai.sfa.compose.screen.tools

import androidx.compose.runtime.Composable
import androidx.navigation.NavController
import io.nekohasekai.sfa.compose.glass.NetworkTest
import io.nekohasekai.sfa.constant.Status

@Composable
fun NetworkQualityScreen(
    navController: NavController,
    serviceStatus: Status = Status.Stopped,
) {
    NetworkTest(navController, serviceStatus, quality = true)
}
