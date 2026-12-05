
package com.droidmind.assistant.presentation.home

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable

import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp

// ============================================
// AI ASSISTANT ANIMATION STATES
// ============================================

enum class AssistantOrbState(
    val rotationDuration: Int,
    val pulseDuration: Int,
    val pulseScale: Float,
    val glowIntensity: Float
) {

    IDLE(
        rotationDuration = 18000,
        pulseDuration = 2200,
        pulseScale = 1.06f,
        glowIntensity = 0.24f
    ),

    LISTENING(
        rotationDuration = 10000,
        pulseDuration = 900,
        pulseScale = 1.15f,
        glowIntensity = 0.38f
    ),

    THINKING(
        rotationDuration = 4000,
        pulseDuration = 1000,
        pulseScale = 1.09f,
        glowIntensity = 0.42f
    ),

    SPEAKING(
        rotationDuration = 8000,
        pulseDuration = 650,
        pulseScale = 1.18f,
        glowIntensity = 0.40f
    )
}

// ============================================
// ANIMATED AI ORB
// ============================================

@Composable
fun HomeOrb(
    modifier: Modifier = Modifier,
    state: AssistantOrbState = AssistantOrbState.IDLE
) {

    val accent = MaterialTheme.colorScheme.primary

    val transition = rememberInfiniteTransition(
        label = "DroidMindOrb"
    )

    // ========================================
    // BREATHING ANIMATION
    // ========================================

    val pulse = transition.animateFloat(

        initialValue = 0.94f,

        targetValue = state.pulseScale,

        animationSpec = infiniteRepeatable(

            animation = tween(
                durationMillis = state.pulseDuration,
                easing = FastOutSlowInEasing
            ),

            repeatMode = RepeatMode.Reverse
        ),

        label = "OrbPulse"
    )

    // ========================================
    // CLOCKWISE ROTATION
    // ========================================

    val rotation = transition.animateFloat(

        initialValue = 0f,

        targetValue = 360f,

        animationSpec = infiniteRepeatable(

            animation = tween(
                durationMillis = state.rotationDuration,
                easing = LinearEasing
            ),

            repeatMode = RepeatMode.Restart
        ),

        label = "OrbRotation"
    )

    // ========================================
    // GLOW ANIMATION
    // ========================================

    val glow = transition.animateFloat(

        initialValue = state.glowIntensity * 0.5f,

        targetValue = state.glowIntensity,

        animationSpec = infiniteRepeatable(

            animation = tween(
                durationMillis = state.pulseDuration,
                easing = FastOutSlowInEasing
            ),

            repeatMode = RepeatMode.Reverse
        ),

        label = "OrbGlow"
    )

    Box(

        modifier = modifier
            .fillMaxWidth()
            .height(220.dp),

        contentAlignment = Alignment.Center

    ) {

        Canvas(
            modifier = Modifier.size(220.dp)
        ) {

            val centerPoint = center

            val baseRadius =
                size.minDimension * 0.23f

            val radius =
                baseRadius * pulse.value

            val angle = rotation.value

            // ====================================
            // OUTER ANIMATED GLOW
            // ====================================

            drawCircle(

                brush = Brush.radialGradient(

                    colors = listOf(

                        Color(0xFF8B5CF6)
                            .copy(alpha = glow.value),

                        Color.Transparent
                    ),

                    center = centerPoint,

                    radius = radius * 2.1f
                ),

                radius = radius * 2.1f,

                center = centerPoint
            )

            // ====================================
            // OUTER DECORATIVE RINGS
            // ====================================

            drawCircle(

                color = accent.copy(alpha = 0.08f),

                radius = radius * 1.9f,

                style = Stroke(
                    width = 1.dp.toPx()
                )
            )

            drawCircle(

                color = accent.copy(alpha = 0.15f),

                radius = radius * 1.65f,

                style = Stroke(
                    width = 1.dp.toPx()
                )
            )

            drawCircle(

                color = accent.copy(alpha = 0.22f),

                radius = radius * 1.35f,

                style = Stroke(
                    width = 1.dp.toPx()
                )
            )

            // ====================================
            // MAIN GRADIENT SPHERE
            // ====================================

            drawCircle(

                brush = Brush.radialGradient(

                    colors = listOf(

                        Color(0xFFF3E8FF),

                        Color(0xFFC4B5FD),

                        Color(0xFF8B5CF6),

                        Color(0xFF382064)
                    ),

                    center = Offset(

                        x = centerPoint.x -
                                radius * 0.35f,

                        y = centerPoint.y -
                                radius * 0.45f
                    ),

                    radius = radius * 1.6f
                ),

                radius = radius
            )

            // ====================================
            // FIRST ORBITAL RING
            // ====================================

            rotate(

                degrees = angle - 35f,

                pivot = centerPoint

            ) {

                drawOval(

                    color = Color(0xFFC4B5FD),

                    topLeft = Offset(

                        centerPoint.x - radius * 1.55f,

                        centerPoint.y - radius * 0.45f
                    ),

                    size = Size(

                        radius * 3.1f,

                        radius * 0.9f
                    ),

                    style = Stroke(
                        width = 1.5.dp.toPx()
                    )
                )

                // Orbiting particle

                drawCircle(

                    color = Color(0xFFE9D5FF),

                    radius = 3.dp.toPx(),

                    center = Offset(

                        centerPoint.x + radius * 1.55f,

                        centerPoint.y
                    )
                )
            }

            // ====================================
            // SECOND ORBITAL RING
            // ====================================

            rotate(

                degrees = -angle + 35f,

                pivot = centerPoint

            ) {

                drawOval(

                    color = Color(0xFFA78BFA)
                        .copy(alpha = 0.65f),

                    topLeft = Offset(

                        centerPoint.x - radius * 1.55f,

                        centerPoint.y - radius * 0.45f
                    ),

                    size = Size(

                        radius * 3.1f,

                        radius * 0.9f
                    ),

                    style = Stroke(
                        width = 1.dp.toPx()
                    )
                )

                drawCircle(

                    color = Color(0xFFC4B5FD),

                    radius = 2.5.dp.toPx(),

                    center = Offset(

                        centerPoint.x - radius * 1.55f,

                        centerPoint.y
                    )
                )
            }

            // ====================================
            // THIRD ORBITAL RING
            // ====================================

            rotate(

                degrees = angle + 90f,

                pivot = centerPoint

            ) {

                drawOval(

                    color = Color(0xFF8B5CF6)
                        .copy(alpha = 0.35f),

                    topLeft = Offset(

                        centerPoint.x - radius * 1.6f,

                        centerPoint.y - radius * 0.5f
                    ),

                    size = Size(

                        radius * 3.2f,

                        radius
                    ),

                    style = Stroke(
                        width = 1.dp.toPx()
                    )
                )
            }
        }
    }
}
