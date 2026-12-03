
package com.droidmind.assistant.presentation.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController

@Composable
fun DroidMindNavigation() {

    val navController = rememberNavController()

    val navBackStackEntry by
    navController.currentBackStackEntryAsState()

    val currentDestination =
        navBackStackEntry?.destination

    Scaffold(

        modifier = Modifier.fillMaxSize(),

        containerColor =
            MaterialTheme.colorScheme.background,

        bottomBar = {

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant
            )

            NavigationBar(

                containerColor =
                    MaterialTheme.colorScheme.surface,

                tonalElevation = 0.dp

            ) {

                DroidMindDestination.entries.forEach { destination ->

                    val selected =
                        currentDestination?.hierarchy?.any {

                            it.route == destination.route

                        } == true

                    NavigationBarItem(

                        selected = selected,

                        onClick = {

                            navController.navigate(destination.route) {

                                popUpTo(
                                    navController.graph
                                        .findStartDestination().id
                                ) {
                                    saveState = true
                                }

                                launchSingleTop = true

                                restoreState = true
                            }
                        },

                        icon = {

                            Icon(
                                imageVector = destination.icon,
                                contentDescription = null,
                                modifier = Modifier.size(24.dp)
                            )
                        },

                        label = {

                            Text(
                                text = destination.title,
                                style = MaterialTheme.typography.labelMedium
                            )
                        },

                        alwaysShowLabel = true,

                        colors = NavigationBarItemDefaults.colors(

                            selectedIconColor =
                                MaterialTheme.colorScheme.primary,

                            selectedTextColor =
                                MaterialTheme.colorScheme.primary,

                            indicatorColor =
                                MaterialTheme.colorScheme.primaryContainer,

                            unselectedIconColor =
                                MaterialTheme.colorScheme.onSurfaceVariant,

                            unselectedTextColor =
                                MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            }
        }

    ) { innerPadding ->

        NavHost(

            navController = navController,

            startDestination =
                DroidMindDestination.HOME.route,

            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)

        ) {

            composable(
                route = DroidMindDestination.HOME.route
            ) {
                DestinationPlaceholder(
                    destination = DroidMindDestination.HOME
                )
            }

            composable(
                route = DroidMindDestination.ASSISTANT.route
            ) {
                DestinationPlaceholder(
                    destination = DroidMindDestination.ASSISTANT
                )
            }

            composable(
                route = DroidMindDestination.ROUTINES.route
            ) {
                DestinationPlaceholder(
                    destination = DroidMindDestination.ROUTINES
                )
            }

            composable(
                route = DroidMindDestination.SETTINGS.route
            ) {
                DestinationPlaceholder(
                    destination = DroidMindDestination.SETTINGS
                )
            }
        }
    }
}

// TEMPORARY SCREEN COMPONENT

@Composable
private fun DestinationPlaceholder(
    destination: DroidMindDestination
) {

    Column(

        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),

        horizontalAlignment = Alignment.CenterHorizontally

    ) {

        Column(
            modifier = Modifier.fillMaxWidth()
        ) {

            Text(
                text = "DroidMind",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )

            Text(
                text = "PERSONAL INTELLIGENCE",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.weight(1f))

        Surface(

            modifier = Modifier.size(88.dp),

            shape = MaterialTheme.shapes.extraLarge,

            color = MaterialTheme.colorScheme.primaryContainer

        ) {

            Box(
                contentAlignment = Alignment.Center
            ) {

                Icon(
                    imageVector = destination.icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(42.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = destination.title,
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = destination.description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(24.dp))

        Surface(

            shape = MaterialTheme.shapes.medium,

            color = MaterialTheme.colorScheme.surfaceVariant

        ) {

            Text(
                text = "Screen under development",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(
                    horizontal = 16.dp,
                    vertical = 10.dp
                )
            )
        }

        Spacer(modifier = Modifier.weight(1f))
    }
}
