package com.noxproject.noxdiet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.noxproject.noxdiet.AppContainer
import com.noxproject.noxdiet.data.prefs.AppSettings
import com.noxproject.noxdiet.security.LocalLockState
import com.noxproject.noxdiet.ui.history.HistoryScreen
import com.noxproject.noxdiet.ui.home.HomeScreen
import com.noxproject.noxdiet.ui.onboarding.OnboardingScreen
import com.noxproject.noxdiet.ui.settings.SettingsScreen
import com.noxproject.noxdiet.ui.theme.NoxColors

private object Routes {
    const val HOME = "home"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(Routes.HOME, "Home", Icons.Filled.Home),
    Tab(Routes.HISTORY, "History", Icons.Filled.History),
    Tab(Routes.SETTINGS, "Settings", Icons.Filled.Settings)
)

/**
 * Root of the app. Shows nothing but black while settings load, then either onboarding
 * (first run) or the three-tab app. [voiceTrigger] goes up when the widget or the
 * noxdiet://log?mode=voice link asks Home to start listening.
 */
@Composable
fun NoxApp(container: AppContainer, voiceTrigger: Int) {
    val settings by container.preferences.settings.collectAsStateWithLifecycle<AppSettings?>(initialValue = null)
    val current = settings
    val lock = LocalLockState.current
    when {
        current == null -> Box(Modifier.fillMaxSize().background(NoxColors.Background))
        !current.onboardingDone -> OnboardingScreen()
        current.appLockEnabled && lock != null && !lock.unlocked -> LockScreen(lock)
        else -> MainScaffold(voiceTrigger)
    }
}

@Composable
private fun MainScaffold(voiceTrigger: Int) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route

    Scaffold(
        containerColor = NoxColors.Background,
        bottomBar = {
            Column {
            Box(Modifier.fillMaxWidth().height(1.dp).background(NoxColors.Border))
            NavigationBar(containerColor = NoxColors.Background, contentColor = NoxColors.TextSecondary, tonalElevation = 0.dp) {
                tabs.forEach { tab ->
                    NavigationBarItem(
                        selected = currentRoute == tab.route,
                        onClick = {
                            navController.navigate(tab.route) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(tab.icon, contentDescription = null) },
                        label = { Text(tab.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = NoxColors.Energy,
                            selectedTextColor = NoxColors.Energy,
                            indicatorColor = NoxColors.SurfaceRaised,
                            unselectedIconColor = NoxColors.TextSecondary,
                            unselectedTextColor = NoxColors.TextSecondary
                        )
                    )
                }
            }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            modifier = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding)
        ) {
            composable(Routes.HOME) { HomeScreen(voiceTrigger) }
            composable(Routes.HISTORY) { HistoryScreen() }
            composable(Routes.SETTINGS) { SettingsScreen() }
        }
    }
}

/** Shown instead of the app while it is locked. Asks for the fingerprint, face or PIN straight away. */
@Composable
private fun LockScreen(lock: com.noxproject.noxdiet.security.LockState) {
    androidx.compose.runtime.LaunchedEffect(Unit) { lock.request() }
    Box(Modifier.fillMaxSize().background(NoxColors.Background), contentAlignment = androidx.compose.ui.Alignment.Center) {
        androidx.compose.material3.OutlinedButton(onClick = { lock.request() }) {
            Text("Unlock Nox Vis", color = NoxColors.Energy)
        }
    }
}
