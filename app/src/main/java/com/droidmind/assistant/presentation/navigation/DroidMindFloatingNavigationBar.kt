package com.droidmind.assistant.presentation.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Visual wrapper around the existing Material 3 navigation items and their original callbacks. */
@Composable
fun DroidMindFloatingNavigationBar(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    contentColor: Color = contentColorFor(containerColor),
    tonalElevation: Dp = 0.dp,
    windowInsets: WindowInsets = NavigationBarDefaults.windowInsets,
    content: @Composable RowScope.() -> Unit
) {
    val shape = RoundedCornerShape(24.dp)
    val compact = if (LocalDensity.current.fontScale <= 1.15f) Modifier.heightIn(max = 72.dp) else Modifier
    // Consume system insets outside the rounded bar, preserving Scaffold's measured bottom slot.
    Box(modifier.fillMaxWidth().windowInsetsPadding(windowInsets).padding(horizontal = 14.dp, vertical = 6.dp)) {
        NavigationBar(
            modifier = Modifier.fillMaxWidth().then(compact)
                .shadow(6.dp, shape).clip(shape),
            containerColor = containerColor,
            contentColor = contentColor,
            tonalElevation = tonalElevation,
            windowInsets = WindowInsets(0, 0, 0, 0),
            content = content
        )
    }
}
