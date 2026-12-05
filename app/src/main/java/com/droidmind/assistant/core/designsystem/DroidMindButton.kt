
package com.droidmind.assistant.core.designsystem

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun DroidMindButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    showArrow: Boolean = false
) {

    Button(
        onClick = onClick,
        enabled = enabled,

        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp),

        shape = MaterialTheme.shapes.large,

        colors = ButtonDefaults.buttonColors(
            containerColor =
                MaterialTheme.colorScheme.primaryContainer,

            contentColor =
                MaterialTheme.colorScheme.onPrimaryContainer
        ),

        contentPadding = PaddingValues(
            horizontal = 20.dp,
            vertical = 16.dp
        )
    ) {

        if (icon != null) {

            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(24.dp)
            )

            Spacer(modifier = Modifier.width(12.dp))
        }

        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            modifier = if (showArrow) {
                Modifier.weight(1f)
            } else {
                Modifier
            }
        )

        if (showArrow) {

            Spacer(modifier = Modifier.width(8.dp))

            Text(
                text = "→",
                fontSize = 24.sp
            )
        }
    }
}
