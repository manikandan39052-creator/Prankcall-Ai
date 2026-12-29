package com.prankcallai.app.ui.navigation

sealed class AppRoute(val route: String) {
    data object Dashboard : AppRoute("dashboard")          // Screen A
    data object EnterNumber : AppRoute("enter_number")     // Screen B
    data object Characters : AppRoute("characters")        // Screen C
    data object Config : AppRoute("config")                // Screen D
    data object LiveCall : AppRoute("live_call")           // Screen E
    data object History : AppRoute("history")              // Screen F
    data object Settings : AppRoute("settings")            // Screen G
}
