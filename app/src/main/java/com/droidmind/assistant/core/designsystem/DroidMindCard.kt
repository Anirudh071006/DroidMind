
package com.droidmind.assistant.core.designsystem

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

@Composable
fun DroidMindFeatureCard(
    title: String,
    description: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    statusText: String? = null,
    onClick: (() -> Unit)? = null
) {

    val shape = MaterialTheme.shapes.large

    Card(

        modifier = modifier
            .heightIn(min = 160.dp)
            .clip(shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        role = Role.Button,
                        onClick = onClick
                    )
                } else {
                    Modifier
                }
            ),

        shape = shape,

        colors = CardDefaults.cardColors(
            containerColor =
                MaterialTheme.colorScheme.surface
        )

    ) {

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {

            Surface(
                shape = MaterialTheme.shapes.medium,
                color =
                    MaterialTheme.colorScheme.primaryContainer
            ) {

                Box(
                    modifier = Modifier.size(44.dp),
                    contentAlignment = Alignment.Center
                ) {

                    Icon(
                        imageVector = icon,
                        contentDescription = null,

                        tint =
                            MaterialTheme.colorScheme.primary,

                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color =
                    MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(

                text = statusText ?: if (onClick != null) {
                    "Open →"
                } else {
                    "Coming soon"
                },

                style = MaterialTheme.typography.labelSmall,

                color = if (onClick != null) {

                    MaterialTheme.colorScheme.primary

                } else {

                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}
