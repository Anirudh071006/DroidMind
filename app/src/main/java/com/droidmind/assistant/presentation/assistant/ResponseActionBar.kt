package com.droidmind.assistant.presentation.assistant

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PersistableBundle
import android.widget.Toast

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

// ============================================
// RESPONSE ACTION TOOLBAR
// ============================================

@Composable
fun ResponseActionBar(
    content: String,
    canRegenerate: Boolean,
    onRegenerate: () -> Unit,
    modifier: Modifier = Modifier
) {

    val context = LocalContext.current

    Row(
        modifier = modifier.padding(top = 2.dp),

        horizontalArrangement =
            Arrangement.spacedBy(2.dp)
    ) {

        // COPY RESPONSE

        ResponseActionButton(
            action = ResponseAction.COPY,
            description = "Copy response",
            onClick = {
                copyResponse(context, content)
            }
        )

        // SHARE RESPONSE

        ResponseActionButton(
            action = ResponseAction.SHARE,
            description = "Share response",
            onClick = {
                shareResponse(context, content)
            }
        )

        // REGENERATE RESPONSE

        if (canRegenerate) {

            ResponseActionButton(
                action = ResponseAction.REGENERATE,
                description = "Regenerate response",
                onClick = onRegenerate
            )
        }
    }
}

// ============================================
// ACTION TYPES
// ============================================

private enum class ResponseAction {
    COPY,
    SHARE,
    REGENERATE
}

// ============================================
// CLIPBOARD INTEGRATION
// ============================================

private fun copyResponse(
    context: Context,
    content: String
) {

    val clipboard = context.getSystemService(
        Context.CLIPBOARD_SERVICE
    ) as ClipboardManager

    val clip = ClipData.newPlainText(
        "DroidMind response",
        content
    )

    // Prevent potentially sensitive AI content
    // appearing in the system clipboard preview

    clip.description.extras =
        PersistableBundle().apply {
            putBoolean(
                "android.content.extra.IS_SENSITIVE",
                true
            )
        }

    clipboard.setPrimaryClip(clip)

    // Android 13+ provides system copy feedback

    if (Build.VERSION.SDK_INT < 33) {

        Toast.makeText(
            context,
            "Response copied",
            Toast.LENGTH_SHORT
        ).show()
    }
}

// ============================================
// ANDROID NATIVE SHARING
// ============================================

private fun shareResponse(
    context: Context,
    content: String
) {

    val sendIntent = Intent(
        Intent.ACTION_SEND
    ).apply {

        type = "text/plain"

        putExtra(
            Intent.EXTRA_TEXT,
            content
        )
    }

    val chooser = Intent.createChooser(
        sendIntent,
        "Share DroidMind response"
    )

    try {

        context.startActivity(chooser)

    } catch (e: ActivityNotFoundException) {

        Toast.makeText(
            context,
            "No sharing app available",
            Toast.LENGTH_SHORT
        ).show()
    }
}

// ============================================
// ACCESSIBLE ACTION BUTTON
// ============================================

@Composable
private fun ResponseActionButton(
    action: ResponseAction,
    description: String,
    onClick: () -> Unit
) {

    IconButton(
        onClick = onClick,

        modifier = Modifier
            .size(48.dp)
            .semantics {
                contentDescription = description
            }
    ) {

        ResponseActionIcon(action)
    }
}

// ============================================
// CUSTOM VECTOR ICONS
// ============================================

@Composable
private fun ResponseActionIcon(
    action: ResponseAction
) {

    val iconColor =
        MaterialTheme.colorScheme.onSurfaceVariant

    Canvas(
        modifier = Modifier.size(20.dp)
    ) {

        val w = size.width
        val h = size.height

        val stroke = 1.7.dp.toPx()

        fun point(x: Float, y: Float): Offset =
            Offset(w * x, h * y)

        fun line(from: Offset, to: Offset) {

            drawLine(
                color = iconColor,
                start = from,
                end = to,
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
        }

        when (action) {

            // COPY ICON

            ResponseAction.COPY -> {

                line(
                    point(0.16f, 0.70f),
                    point(0.16f, 0.13f)
                )

                line(
                    point(0.16f, 0.13f),
                    point(0.70f, 0.13f)
                )

                drawRoundRect(
                    color = iconColor,

                    topLeft = point(
                        0.35f, 0.30f
                    ),

                    size = Size(
                        w * 0.50f,
                        h * 0.57f
                    ),

                    cornerRadius = CornerRadius(
                        w * 0.08f
                    ),

                    style = Stroke(
                        width = stroke
                    )
                )
            }

            // SHARE ICON

            ResponseAction.SHARE -> {

                val left =
                    point(0.18f, 0.50f)

                val top =
                    point(0.80f, 0.17f)

                val bottom =
                    point(0.80f, 0.83f)

                line(left, top)
                line(left, bottom)

                listOf(
                    left, top, bottom
                ).forEach { center ->

                    drawCircle(
                        color = iconColor,
                        radius = w * 0.13f,
                        center = center
                    )
                }
            }

            // REGENERATE ICON

            ResponseAction.REGENERATE -> {

                drawArc(
                    color = iconColor,

                    startAngle = 45f,
                    sweepAngle = 280f,

                    useCenter = false,

                    topLeft = point(
                        0.14f, 0.14f
                    ),

                    size = Size(
                        w * 0.72f,
                        h * 0.72f
                    ),

                    style = Stroke(
                        width = stroke,
                        cap = StrokeCap.Round
                    )
                )

                line(
                    point(0.80f, 0.29f),
                    point(0.80f, 0.06f)
                )

                line(
                    point(0.80f, 0.29f),
                    point(0.57f, 0.29f)
                )
            }
        }
    }
}
