
package com.droidmind.assistant.presentation.navigation

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

object NavigationIcons {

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

    // HOME ICON

    val Home = createIcon("Home") {

        moveTo(3f, 10.5f)
        lineTo(12f, 3f)
        lineTo(21f, 10.5f)

        moveTo(5f, 9f)
        lineTo(5f, 21f)
        lineTo(19f, 21f)
        lineTo(19f, 9f)

        moveTo(9f, 21f)
        lineTo(9f, 14f)
        lineTo(15f, 14f)
        lineTo(15f, 21f)
    }

    // AI ASSISTANT ICON

    val Assistant = createIcon("Assistant") {

        moveTo(20f, 11f)

        curveTo(20f, 6f, 17f, 3f, 12f, 3f)
        curveTo(7f, 3f, 3f, 6f, 3f, 11f)
        curveTo(3f, 13f, 4f, 15f, 5f, 16f)

        lineTo(3f, 21f)
        lineTo(9f, 19f)

        curveTo(10f, 19.5f, 11f, 19.5f, 12f, 19.5f)
        curveTo(17f, 19.5f, 20f, 16f, 20f, 11f)

        close()

        moveTo(12f, 7f)
        lineTo(12f, 15f)

        moveTo(8f, 11f)
        lineTo(16f, 11f)
    }

    // ROUTINES ICON

    val Routines = createIcon("Routines") {

        moveTo(3f, 3f)
        lineTo(9f, 3f)
        lineTo(9f, 9f)
        lineTo(3f, 9f)
        close()

        moveTo(15f, 15f)
        lineTo(21f, 15f)
        lineTo(21f, 21f)
        lineTo(15f, 21f)
        close()

        moveTo(9f, 6f)
        lineTo(18f, 6f)
        lineTo(18f, 15f)

        moveTo(6f, 9f)
        lineTo(6f, 18f)
        lineTo(15f, 18f)
    }

    // SETTINGS ICON

    val Settings = createIcon("Settings") {

        moveTo(4f, 6f)
        lineTo(20f, 6f)

        moveTo(4f, 12f)
        lineTo(20f, 12f)

        moveTo(4f, 18f)
        lineTo(20f, 18f)

        moveTo(8f, 3f)
        lineTo(8f, 9f)

        moveTo(16f, 9f)
        lineTo(16f, 15f)

        moveTo(10f, 15f)
        lineTo(10f, 21f)
    }
}
