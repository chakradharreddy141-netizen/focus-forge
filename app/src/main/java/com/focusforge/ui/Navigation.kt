package com.focusforge.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.focusforge.ui.blocks.BlocksScreen
import com.focusforge.ui.focus.FocusTimerScreen
import com.focusforge.ui.home.HomeScreen
import com.focusforge.ui.onboarding.OnboardingScreen
import com.focusforge.ui.personality.PersonalityScreen
import com.focusforge.ui.settings.SettingsScreen
import com.focusforge.ui.stats.StatsScreen
import com.focusforge.ui.streaks.StreaksScreen

sealed class Screen(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    data object Home : Screen("home", "Home", Icons.Filled.Home, Icons.Outlined.Home)
    data object Blocks : Screen("blocks", "Blocks", Icons.Filled.Block, Icons.Outlined.Block)
    data object Focus : Screen("focus", "Focus", Icons.Filled.Timer, Icons.Outlined.Timer)
    data object Streaks : Screen("streaks", "Rhythm", Icons.Filled.EventAvailable, Icons.Outlined.EventAvailable)
    data object Stats : Screen("stats", "Stats", Icons.Filled.BarChart, Icons.Outlined.BarChart)
    data object Settings : Screen("settings", "Settings", Icons.Filled.Settings, Icons.Outlined.Settings)
    data object Personality : Screen("personality", "Personality", Icons.Filled.Psychology, Icons.Outlined.Psychology)
}

val bottomNavItems = listOf(
    Screen.Home,
    Screen.Blocks,
    Screen.Focus,
    Screen.Streaks,
    Screen.Stats
)

@Composable
fun FocusForgeNavHost(
    onboardingCompleted: Boolean,
    onCompleteOnboarding: () -> Unit
) {
    if (!onboardingCompleted) {
        OnboardingScreen(onFinish = onCompleteOnboarding)
        return
    }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val showBottomBar = currentDestination?.route != Screen.Settings.route &&
        currentDestination?.route != Screen.Personality.route

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = androidx.compose.ui.unit.Dp(0f)) {
                    bottomNavItems.forEach { screen ->
                        val selected = currentDestination?.hierarchy?.any { it.route == screen.route } == true
                        val lift by animateFloatAsState(if (selected) 1.1f else 1f, label = "Tab emphasis")
                        NavigationBarItem(
                            icon = {
                                Icon(
                                    modifier = Modifier.graphicsLayer { scaleX = lift; scaleY = lift },
                                    imageVector = if (selected) screen.selectedIcon else screen.unselectedIcon,
                                    contentDescription = screen.label
                                )
                            },
                            label = { Text(screen.label) },
                            selected = selected,
                            colors = NavigationBarItemDefaults.colors(
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            onClick = {
                                navController.navigate(screen.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        val navigateTab: (String) -> Unit = { route ->
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }

        NavHost(
            navController = navController,
            startDestination = Screen.Home.route,
            modifier = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding)
        ) {
            composable(Screen.Home.route) {
                HomeScreen(
                    onOpenSettings = { navController.navigate(Screen.Settings.route) },
                    onNavigateToBlocks = { navigateTab(Screen.Blocks.route) },
                    onNavigateToFocus = { navigateTab(Screen.Focus.route) },
                    onNavigateToStats = { navigateTab(Screen.Stats.route) },
                    onNavigateToPersonality = { navController.navigate(Screen.Personality.route) }
                )
            }
            composable(Screen.Blocks.route) { BlocksScreen() }
            composable(Screen.Focus.route) { FocusTimerScreen() }
            composable(Screen.Streaks.route) { StreaksScreen() }
            composable(Screen.Stats.route) {
                StatsScreen(
                    onNavigateToBlocks = { navigateTab(Screen.Blocks.route) },
                    onNavigateToFocus = { navigateTab(Screen.Focus.route) },
                    onNavigateToStreaks = { navigateTab(Screen.Streaks.route) },
                    onNavigateToSettings = { navController.navigate(Screen.Settings.route) }
                )
            }
            composable(Screen.Personality.route) {
                PersonalityScreen(
                    onBack = { navController.popBackStack() },
                    onNavigateToBlocks = {
                        navController.popBackStack()
                        navigateTab(Screen.Blocks.route)
                    },
                    onNavigateToFocus = {
                        navController.popBackStack()
                        navigateTab(Screen.Focus.route)
                    },
                    onNavigateToStreaks = {
                        navController.popBackStack()
                        navigateTab(Screen.Streaks.route)
                    },
                    onNavigateToSettings = {
                        navController.navigate(Screen.Settings.route)
                    }
                )
            }
            composable(Screen.Settings.route) {
                SettingsScreen(onBack = { navController.popBackStack() })
            }
        }
    }
}
