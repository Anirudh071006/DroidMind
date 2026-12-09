package com.droidmind.assistant.presentation.navigation

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.droidmind.assistant.presentation.assistant.AssistantScreen
import com.droidmind.assistant.presentation.assistant.AssistantViewModel
import com.droidmind.assistant.presentation.history.ConversationHistoryViewModel
import com.droidmind.assistant.presentation.home.HomeScreen
import com.droidmind.assistant.presentation.notification.NotificationSetupActivity
import com.droidmind.assistant.presentation.routine.RoutineDashboardScreen
import com.droidmind.assistant.presentation.settings.DroidMindSettingsScreen

private val FloatingBarHeight = 60.dp
private val FloatingBarBottomGap = 10.dp
private val ComposerClearance = 80.dp

// Preserve the existing entry point for callers that supply ViewModels directly.
@Composable
fun DroidMindNavigation(
    assistantViewModel: AssistantViewModel,
    historyViewModel: ConversationHistoryViewModel
) {
    DroidMindNavigation(
        getAssistantViewModel = { assistantViewModel },
        getHistoryViewModel = { historyViewModel }
    )
}

// MainActivity uses providers so Home does not eagerly instantiate chat ViewModels.
@Composable
fun DroidMindNavigation(
    getAssistantViewModel: () -> AssistantViewModel,
    getHistoryViewModel: () -> ConversationHistoryViewModel
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val keyboardVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    fun navigateTo(destination: DroidMindDestination) {
        navController.navigate(destination.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    // No bottomBar slot and no full-width divider or navigation strip.
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
        ) {
            // Full-size content layer: no global bottom reservation for the pill.
            NavHost(
                navController = navController,
                startDestination = DroidMindDestination.HOME.route,
                modifier = Modifier.fillMaxSize()
            ) {
                composable(DroidMindDestination.HOME.route) {
                    HomeScreen(
                        onOpenAssistant = { navigateTo(DroidMindDestination.ASSISTANT) },
                        onOpenRoutines = { navigateTo(DroidMindDestination.ROUTINES) },
                        onOpenSettings = { navigateTo(DroidMindDestination.SETTINGS) },
                        onOpenNotifications = {
                            context.startActivity(
                                Intent(context, NotificationSetupActivity::class.java)
                            )
                        }
                    )
                }

                composable(DroidMindDestination.ASSISTANT.route) {
                    AssistantScreen(
                        assistantViewModel = getAssistantViewModel(),
                        historyViewModel = getHistoryViewModel(),
                        bottomNavigationClearance = if (keyboardVisible) 0.dp else ComposerClearance
                    )
                }

                composable(DroidMindDestination.ROUTINES.route) {
                    RoutineDashboardScreen()
                }

                composable(DroidMindDestination.SETTINGS.route) {
                    DroidMindSettingsScreen()
                }
            }

            // Independent overlay drawn above the scrolling destination.
            if (!keyboardVisible) {
                FloatingNavigationPill(
                    currentDestination = currentDestination,
                    onNavigate = ::navigateTo,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .zIndex(1f)
                        .padding(horizontal = 14.dp)
                        .padding(bottom = FloatingBarBottomGap)
                        .widthIn(max = 480.dp)
                        .fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun FloatingNavigationPill(
    currentDestination: NavDestination?,
    onNavigate: (DroidMindDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
        tonalElevation = 0.dp,
        shadowElevation = 4.dp,
        border = null
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(FloatingBarHeight)
                .padding(6.dp)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DroidMindDestination.entries.forEach { destination ->
                val selected = currentDestination?.hierarchy?.any {
                    it.route == destination.route
                } == true

                val icon = when (destination) {
                    DroidMindDestination.HOME -> FloatingIcons.Home
                    DroidMindDestination.ASSISTANT -> FloatingIcons.Assistant
                    DroidMindDestination.ROUTINES -> FloatingIcons.Routines
                    DroidMindDestination.SETTINGS -> FloatingIcons.Settings
                    else -> destination.icon
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(
                            if (selected) MaterialTheme.colorScheme.primaryContainer
                            else Color.Transparent
                        )
                        .selectable(
                            selected = selected,
                            role = Role.Tab,
                            onClick = { onNavigate(destination) }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = destination.title,
                        modifier = Modifier.size(24.dp),
                        tint = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

// Clean, tintable vector redraws of the supplied reference icons.
private object FloatingIcons {
    private fun createIcon(
        name: String,
        strokeWidth: Float = 1.65f,
        draw: PathBuilder.() -> Unit
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = strokeWidth,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) { draw(this) }
    }.build()

    // Outline vectors redrawn from the latest navigation reference.
    val Home = createIcon("FloatingHome", strokeWidth = 1.8f) {
        moveTo(2.5f, 10.5f)
        lineTo(12f, 3f)
        lineTo(21.5f, 10.5f)
        moveTo(5f, 9.3f)
        lineTo(5f, 20.4f)
        curveTo(5f, 21.1f, 5.5f, 21.5f, 6.2f, 21.5f)
        lineTo(9.5f, 21.5f)
        lineTo(9.5f, 15f)
        lineTo(14.5f, 15f)
        lineTo(14.5f, 21.5f)
        lineTo(17.8f, 21.5f)
        curveTo(18.5f, 21.5f, 19f, 21.1f, 19f, 20.4f)
        lineTo(19f, 9.3f)
        moveTo(16.5f, 6.5f)
        lineTo(16.5f, 4.5f)
        lineTo(19f, 4.5f)
        lineTo(19f, 8.4f)
    }

    val Assistant = createIcon("FloatingAssistant", strokeWidth = 1.8f) {
        // Front rounded rectangular bubble.
        moveTo(4.5f, 3.2f)
        lineTo(12.7f, 3.2f)
        curveTo(14.2f, 3.2f, 15f, 4.2f, 15f, 5.6f)
        lineTo(15f, 10.6f)
        curveTo(15f, 12f, 14f, 13f, 12.6f, 13f)
        lineTo(7.5f, 13f)
        lineTo(3f, 17f)
        lineTo(3f, 5.5f)
        curveTo(3f, 4f, 3.5f, 3.2f, 4.5f, 3.2f)
        close()
        // Rear bubble with tail pointing down-right.
        moveTo(17.7f, 9f)
        lineTo(19.3f, 9f)
        curveTo(20.7f, 9f, 21.5f, 10f, 21.5f, 11.5f)
        lineTo(21.5f, 21.5f)
        lineTo(17.4f, 18f)
        lineTo(12.3f, 18f)
        curveTo(10.7f, 18f, 9.8f, 17f, 9.8f, 15.7f)
    }

    val Routines = createIcon("FloatingRoutines", strokeWidth = 1.8f) {
        // History / counterclockwise clock, matching the simpler reference.
        moveTo(3f, 10f)
        curveTo(4f, 5.4f, 7.4f, 3.2f, 12f, 3.2f)
        curveTo(17f, 3.2f, 21f, 7.1f, 21f, 12f)
        curveTo(21f, 16.9f, 17f, 20.8f, 12f, 20.8f)
        curveTo(8.2f, 20.8f, 5f, 18.6f, 3.7f, 15.2f)
        moveTo(3f, 4.8f)
        lineTo(3f, 10f)
        lineTo(8.2f, 10f)
        moveTo(12f, 7.2f)
        lineTo(12f, 12.1f)
        lineTo(15.5f, 14.3f)
    }

    val Settings = createIcon("FloatingSettings", strokeWidth = 1.8f) {
        moveTo(3f, 5f)
        lineTo(9f, 5f)
        moveTo(13f, 5f)
        lineTo(21f, 5f)
        moveTo(10.8f, 2.8f)
        lineTo(10.8f, 7.2f)
        moveTo(3f, 12f)
        lineTo(15f, 12f)
        moveTo(19f, 12f)
        lineTo(21f, 12f)
        moveTo(17f, 9.8f)
        lineTo(17f, 14.2f)
        moveTo(3f, 19f)
        lineTo(6f, 19f)
        moveTo(10f, 19f)
        lineTo(21f, 19f)
        moveTo(8f, 16.8f)
        lineTo(8f, 21.2f)
    }
}
