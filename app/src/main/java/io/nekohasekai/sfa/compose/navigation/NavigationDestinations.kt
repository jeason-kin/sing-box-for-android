package io.nekohasekai.sfa.compose.navigation

/** Stable identifiers used by notifications and destinations restored from prior releases. */
enum class Screen(val route: String) {
    Dashboard("dashboard"),
    Log("log"),
    Groups("groups"),
    Connections("connections"),
    Tools("tools"),
    Settings("settings"),
}
