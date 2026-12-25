package com.focusforge.ui

import androidx.core.content.edit

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import com.focusforge.ui.components.tactile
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
    data object Home : Screen("home", "Today", Icons.Filled.Home, Icons.Outlined.Home)
    data object Blocks : Screen("blocks", "Protect", Icons.Filled.Block, Icons.Outlined.Block)
    data object Focus : Screen("focus", "Focus", Icons.Filled.Timer, Icons.Outlined.Timer)
    data object Streaks : Screen("streaks", "Rhythm", Icons.Filled.EventAvailable, Icons.Outlined.EventAvailable)
    data object Stats : Screen("stats", "Journey", Icons.Filled.BarChart, Icons.Outlined.BarChart)
    data object Settings : Screen("settings", "Settings", Icons.Filled.Settings, Icons.Outlined.Settings)
    data object Personality : Screen("personality", "Personality", Icons.Filled.Psychology, Icons.Outlined.Psychology)
}

val bottomNavItems = listOf(
    Screen.Home,
    Screen.Focus,
    Screen.Blocks,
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
    var editingHours by remember { mutableStateOf<Long?>(null) }
    var progressTab by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val showBottomBar = currentDestination?.route != Screen.Settings.route &&
        currentDestination?.route != Screen.Personality.route

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                val inHabits = currentDestination?.route == Screen.Streaks.route
                val index = if (inHabits) bottomNavItems.lastIndex else bottomNavItems.indexOfFirst { it.route == currentDestination?.route }.coerceAtLeast(0)
                val colors = MaterialTheme.colorScheme
                BoxWithConstraints(Modifier.navigationBarsPadding().fillMaxWidth().background(colors.background)) {
                    val tab = maxWidth / bottomNavItems.size
                    val left by animateDpAsState(tab * index, spring(.79f, 380f), label = "Selected tab")
                    Box(Modifier.offset(x = left + 4.dp).width(tab - 8.dp).height(58.dp)
                        .background(colors.primary.copy(.12f), RoundedCornerShape(15.dp)))
                    Row(Modifier.fillMaxWidth().selectableGroup()) {
                        bottomNavItems.forEachIndexed { i, screen ->
                            val active = i == index
                            val tint by animateColorAsState(if (active) colors.primary else colors.onSurfaceVariant,
                                tween(160), label = "Tab ink")
                            val scale by animateFloatAsState(if (active) 1.1f else .94f, spring(.58f,420f),label="Tab lift")
                            Column(Modifier.weight(1f).height(60.dp).tactile(.90f).clip(RoundedCornerShape(10.dp))
                                .selectable(active, role = Role.Tab, onClick = {
                                    if (active && inHabits) { navController.popBackStack(); navController.navigate(Screen.Stats.route) { launchSingleTop = true } }
                                    else if (!active) navController.navigate(screen.route) {
                                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }), horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)) {
                                Icon(if (active) screen.selectedIcon else screen.unselectedIcon, null,
                                    Modifier.size(21.dp).graphicsLayer { scaleX=scale; scaleY=scale }, tint=tint)
                                Text(screen.label, color=tint, fontSize=11.sp, lineHeight=14.sp,
                                    fontWeight=if(active) FontWeight.Bold else FontWeight.Medium, maxLines=1)
                            }
                        }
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

        val setupPrefs = androidx.compose.ui.platform.LocalContext.current.getSharedPreferences("quick-study", 0)
        androidx.compose.runtime.LaunchedEffect(navController) {
            if (setupPrefs.getBoolean("openProtection", false)) {
                navigateTab(Screen.Blocks.route)
                setupPrefs.edit { remove("openProtection") }
            }
        }
        NavHost(
            navController = navController,
            startDestination = Screen.Home.route,
            enterTransition = {
                val direction = if (bottomNavItems.indexOfFirst { it.route == targetState.destination.route } >
                    bottomNavItems.indexOfFirst { it.route == initialState.destination.route }) 1 else -1
                fadeIn(tween(190)) + slideInHorizontally(tween(280)) { direction * it / 9 }
            },
            exitTransition = { fadeOut(tween(120)) + scaleOut(tween(160), targetScale = .98f) },
            modifier = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding)
        ) {
            composable(Screen.Home.route) {
                HomeScreen(
                    editHours = { editingHours = it; navigateTab(Screen.Blocks.route) },
                    onOpenSettings = { navController.navigate(Screen.Settings.route) },
                    onNavigateToBlocks = { navigateTab(Screen.Blocks.route) },
                    onNavigateToFocus = { navigateTab(Screen.Focus.route) },
                    onNavigateToStats = { progressTab = 0; navigateTab(Screen.Stats.route) },
                    onNavigateToWorld = { progressTab = 1; navigateTab(Screen.Stats.route) },
                    onNavigateToInsights = { progressTab = 2; navigateTab(Screen.Stats.route) },
                    onNavigateToPersonality = { navController.navigate(Screen.Personality.route) }
                )
            }
            composable(Screen.Blocks.route) { BlocksScreen(request = editingHours, consumed = { editingHours = null }) }
            composable(Screen.Focus.route) { FocusTimerScreen() }
            composable(Screen.Streaks.route) { StreaksScreen() }
            composable(Screen.Stats.route) {
                StatsScreen(
                    selectedTab = progressTab,
                    onSelect = { progressTab = it },
                    onOpenRank = { navController.navigate(Screen.Personality.route) },
                    onNavigateToBlocks = { navigateTab(Screen.Blocks.route) },
                    onNavigateToFocus = { navigateTab(Screen.Focus.route) },
                    onNavigateToStreaks = { navController.navigate(Screen.Streaks.route) { launchSingleTop = true } },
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
                        navController.navigate(Screen.Streaks.route) { launchSingleTop = true }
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
