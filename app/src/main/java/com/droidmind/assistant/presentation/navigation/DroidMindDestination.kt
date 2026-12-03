
package com.droidmind.assistant.presentation.navigation

import androidx.compose.ui.graphics.vector.ImageVector

enum class DroidMindDestination(

    val route: String,
    val title: String,
    val description: String,
    val icon: ImageVector

) {

    HOME(
        route = "home",
        title = "Home",
        description = "Your personal AI workspace",
        icon = NavigationIcons.Home
    ),

    ASSISTANT(
        route = "assistant",
        title = "Assistant",
        description = "Talk to your intelligent assistant",
        icon = NavigationIcons.Assistant
    ),

    ROUTINES(
        route = "routines",
        title = "Routines",
        description = "Manage your smart automations",
        icon = NavigationIcons.Routines
    ),

    SETTINGS(
        route = "settings",
        title = "Settings",
        description = "Personalize your experience",
        icon = NavigationIcons.Settings
    )
}
