
package com.droidmind.assistant.presentation.home

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

import com.droidmind.assistant.core.designsystem.DroidMindButton
import com.droidmind.assistant.core.designsystem.DroidMindFeatureCard
import com.droidmind.assistant.core.designsystem.DroidMindSectionHeader
import com.droidmind.assistant.presentation.navigation.NavigationIcons

// ============================================
// MAIN HOME SCREEN
// ============================================

@Composable
fun HomeScreen(
    onOpenAssistant: () -> Unit,
    onOpenRoutines: () -> Unit,
    onOpenSettings: () -> Unit
) {

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {

        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(
                    horizontal = 20.dp,
                    vertical = 18.dp
                )
        ) {

            HomeHeader(
                onOpenSettings = onOpenSettings
            )

            Spacer(modifier = Modifier.height(30.dp))

            WelcomeSection()

            Spacer(modifier = Modifier.height(10.dp))

            HomeOrb(
                state = AssistantOrbState.IDLE
            )

            Spacer(modifier = Modifier.height(8.dp))

            AssistantIntroduction()

            Spacer(modifier = Modifier.height(24.dp))

            DroidMindButton(
                text = "Open assistant",
                icon = NavigationIcons.Assistant,
                showArrow = true,
                onClick = onOpenAssistant
            )

            Spacer(modifier = Modifier.height(30.dp))

            QuickAccessSection(
                onOpenRoutines = onOpenRoutines
            )

            Spacer(modifier = Modifier.height(24.dp))

            PrivacyFooter()

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

// ============================================
// HOME HEADER
// ============================================

@Composable
private fun HomeHeader(
    onOpenSettings: () -> Unit
) {

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {

        Column(
            modifier = Modifier.weight(1f)
        ) {

            Text(
                text = "DroidMind",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = "PERSONAL INTELLIGENCE",
                style = MaterialTheme.typography.labelSmall,
                letterSpacing = 1.4.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface
        ) {

            IconButton(
                onClick = onOpenSettings
            ) {

                Icon(
                    imageVector = NavigationIcons.Settings,
                    contentDescription = "Open settings",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

// ============================================
// WELCOME SECTION
// ============================================

@Composable
private fun WelcomeSection() {

    Column {

        Text(
            text = "YOUR PERSONAL AI WORKSPACE",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            letterSpacing = 1.sp
        )

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "What shall we\naccomplish today?",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Think. Plan. Get things done.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// ============================================
// ASSISTANT INTRODUCTION
// ============================================

@Composable
private fun AssistantIntroduction() {

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {

        Text(
            text = "Your intelligent companion",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = "One workspace. Endless possibilities.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

// ============================================
// QUICK ACCESS SECTION
// ============================================

@Composable
private fun QuickAccessSection(
    onOpenRoutines: () -> Unit
) {

    Column(
        modifier = Modifier.fillMaxWidth()
    ) {

        DroidMindSectionHeader(
            title = "Quick access",
            subtitle = "Everything you need, in one place."
        )

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            DroidMindFeatureCard(
                modifier = Modifier.weight(1f),
                title = "Notifications",
                description = "Intelligent briefing",
                icon = DashboardIcons.Notifications
            )

            DroidMindFeatureCard(
                modifier = Modifier.weight(1f),
                title = "Tasks",
                description = "Stay productive",
                icon = DashboardIcons.Tasks
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            DroidMindFeatureCard(
                modifier = Modifier.weight(1f),
                title = "Device",
                description = "System insights",
                icon = DashboardIcons.Device
            )

            DroidMindFeatureCard(
                modifier = Modifier.weight(1f),
                title = "Routines",
                description = "Smart automation",
                icon = NavigationIcons.Routines,
                onClick = onOpenRoutines
            )
        }
    }
}

// ============================================
// PRIVACY FOOTER
// ============================================

@Composable
private fun PrivacyFooter() {

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {

        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {

            Icon(
                imageVector = DashboardIcons.Shield,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(26.dp)
            )

            Spacer(modifier = Modifier.width(14.dp))

            Column {

                Text(
                    text = "Intelligence with control",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = "Designed around privacy and user-approved actions.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

// ============================================
// CUSTOM DASHBOARD VECTOR ICONS
// ============================================

private object DashboardIcons {

    private fun createIcon(
        name: String,
        drawing: PathBuilder.() -> Unit
    ): ImageVector {

        return ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {

            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                drawing(this)
            }

        }.build()
    }

    // NOTIFICATIONS ICON

    val Notifications = createIcon("Notifications") {

        moveTo(18f, 8f)
        curveTo(18f, 4f, 15f, 3f, 12f, 3f)
        curveTo(9f, 3f, 6f, 4f, 6f, 8f)

        lineTo(6f, 13f)
        lineTo(3f, 17f)
        lineTo(21f, 17f)
        lineTo(18f, 13f)
        close()

        moveTo(10f, 20f)
        curveTo(11f, 22f, 13f, 22f, 14f, 20f)
    }

    // TASKS ICON

    val Tasks = createIcon("Tasks") {

        moveTo(9f, 5f)
        lineTo(21f, 5f)

        moveTo(9f, 12f)
        lineTo(21f, 12f)

        moveTo(9f, 19f)
        lineTo(21f, 19f)

        moveTo(3f, 5f)
        lineTo(4.5f, 6.5f)
        lineTo(7f, 3.5f)

        moveTo(3f, 12f)
        lineTo(4.5f, 13.5f)
        lineTo(7f, 10.5f)

        moveTo(3f, 19f)
        lineTo(4.5f, 20.5f)
        lineTo(7f, 17.5f)
    }

    // DEVICE ICON

    val Device = createIcon("Device") {

        moveTo(7f, 2f)
        lineTo(17f, 2f)
        curveTo(19f, 2f, 20f, 3f, 20f, 5f)

        lineTo(20f, 19f)
        curveTo(20f, 21f, 19f, 22f, 17f, 22f)

        lineTo(7f, 22f)
        curveTo(5f, 22f, 4f, 21f, 4f, 19f)

        lineTo(4f, 5f)
        curveTo(4f, 3f, 5f, 2f, 7f, 2f)

        close()

        moveTo(10f, 18f)
        lineTo(14f, 18f)
    }

    // PRIVACY SHIELD ICON

    val Shield = createIcon("Shield") {

        moveTo(12f, 2f)
        lineTo(21f, 6f)
        lineTo(21f, 12f)

        curveTo(21f, 17f, 16f, 21f, 12f, 22f)
        curveTo(8f, 21f, 3f, 17f, 3f, 12f)

        lineTo(3f, 6f)
        close()

        moveTo(8f, 12f)
        lineTo(11f, 15f)
        lineTo(16f, 9f)
    }
}
