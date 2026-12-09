package com.droidmind.assistant.presentation.home

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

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

/** Decorative orb. Animation state is read only during drawing, not composition. */
@Composable
fun HomeOrb(
    modifier: Modifier = Modifier,
    state: AssistantOrbState = AssistantOrbState.IDLE
) {
    val accent = MaterialTheme.colorScheme.primary
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var resumed by remember(lifecycle) {
        mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, _ ->
            resumed = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycle.addObserver(observer)
        resumed = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        onDispose { lifecycle.removeObserver(observer) }
    }

    // Removing the transition from composition stops its infinite animation work.
    // Resume restarts the decorative animation without retaining a background job.
    val pulseProgress: androidx.compose.runtime.State<Float>?
    val rotation: androidx.compose.runtime.State<Float>?
    if (resumed) {
        val transition = rememberInfiniteTransition(label = "DroidMindOrb")
        pulseProgress = transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(state.pulseDuration, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "OrbBreathing"
        )
        rotation = transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(state.rotationDuration, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "OrbRotation"
        )
    } else {
        pulseProgress = null
        rotation = null
    }

    Box(
        modifier = modifier.fillMaxWidth().height(220.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.size(220.dp).drawWithCache {
                val centerPoint = Offset(size.width / 2f, size.height / 2f)
                val baseRadius = size.minDimension * 0.23f
                val thinStroke = Stroke(width = 1.dp.toPx())
                val orbitStroke = Stroke(width = 1.5.dp.toPx())
                val particleRadius = 3.dp.toPx()
                val smallParticleRadius = 2.5.dp.toPx()
                val outerRingColor = accent.copy(alpha = 0.08f)
                val middleRingColor = accent.copy(alpha = 0.15f)
                val innerRingColor = accent.copy(alpha = 0.22f)
                val glowColor = Color(0xFF8B5CF6)
                val firstOrbitColor = Color(0xFFC4B5FD)
                val secondOrbitColor = Color(0xFFA78BFA).copy(alpha = 0.65f)
                val thirdOrbitColor = glowColor.copy(alpha = 0.35f)
                val brightParticleColor = Color(0xFFE9D5FF)

                // Cache gradients at the base size. Scale only the two gradient
                // circles when drawing; ring strokes and particles keep their dp sizes.
                val glowBrush = Brush.radialGradient(
                    colors = listOf(glowColor, Color.Transparent),
                    center = centerPoint,
                    radius = baseRadius * 2.1f
                )
                val sphereBrush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFF3E8FF), firstOrbitColor,
                        glowColor, Color(0xFF382064)
                    ),
                    center = Offset(
                        centerPoint.x - baseRadius * 0.35f,
                        centerPoint.y - baseRadius * 0.45f
                    ),
                    radius = baseRadius * 1.6f
                )

                onDrawBehind {
                    // Pulse and glow originally used the same easing and duration.
                    // Derive both from one progress value, without a third animation.
                    val progress = pulseProgress?.value ?: 0.5f
                    val pulse = 0.94f + (state.pulseScale - 0.94f) * progress
                    val glow = state.glowIntensity * (0.5f + 0.5f * progress)
                    val angle = rotation?.value ?: 0f
                    val radius = baseRadius * pulse

                    scale(scaleX = pulse, scaleY = pulse, pivot = centerPoint) {
                        drawCircle(
                            brush = glowBrush,
                            radius = baseRadius * 2.1f,
                            center = centerPoint,
                            alpha = glow
                        )
                    }
                    drawCircle(outerRingColor, radius * 1.9f, style = thinStroke)
                    drawCircle(middleRingColor, radius * 1.65f, style = thinStroke)
                    drawCircle(innerRingColor, radius * 1.35f, style = thinStroke)

                    scale(scaleX = pulse, scaleY = pulse, pivot = centerPoint) {
                        drawCircle(brush = sphereBrush, radius = baseRadius, center = centerPoint)
                    }

                    val orbitTopLeft = Offset(
                        centerPoint.x - radius * 1.55f,
                        centerPoint.y - radius * 0.45f
                    )
                    val orbitSize = Size(radius * 3.1f, radius * 0.9f)
                    rotate(angle - 35f, pivot = centerPoint) {
                        drawOval(firstOrbitColor, orbitTopLeft, orbitSize, style = orbitStroke)
                        drawCircle(brightParticleColor, particleRadius,
                            center = Offset(centerPoint.x + radius * 1.55f, centerPoint.y))
                    }
                    rotate(-angle + 35f, pivot = centerPoint) {
                        drawOval(secondOrbitColor, orbitTopLeft, orbitSize, style = thinStroke)
                        drawCircle(firstOrbitColor, smallParticleRadius,
                            center = Offset(centerPoint.x - radius * 1.55f, centerPoint.y))
                    }
                    rotate(angle + 90f, pivot = centerPoint) {
                        drawOval(
                            color = thirdOrbitColor,
                            topLeft = Offset(centerPoint.x - radius * 1.6f, centerPoint.y - radius * 0.5f),
                            size = Size(radius * 3.2f, radius),
                            style = thinStroke
                        )
                    }
                }
            }
        )
    }
}
