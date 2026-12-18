package com.noxproject.noxdiet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.noxproject.noxdiet.AppContainer
import com.noxproject.noxdiet.data.prefs.AppSettings
import com.noxproject.noxdiet.ui.components.DeveloperCreditFooter
import com.noxproject.noxdiet.ui.home.HomeScreen
import com.noxproject.noxdiet.ui.onboarding.OnboardingScreen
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
    when {
        current == null -> Box(Modifier.fillMaxSize().background(NoxColors.Background))
        !current.onboardingDone -> OnboardingScreen()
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
            NavigationBar(containerColor = NoxColors.Surface, contentColor = NoxColors.TextSecondary) {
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
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            modifier = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding)
        ) {
            composable(Routes.HOME) { HomeScreen(voiceTrigger) }
            composable(Routes.HISTORY) { InfoScreen("History", "Your past days, weight trend and weekly insight arrive in the next update.") }
            composable(Routes.SETTINGS) { InfoScreen("Settings", "Profile, AI keys, reminders and backup arrive in the next update.") }
        }
    }
}

/** Stand-in for screens built in Phase 5. Real screen, with the credit footer, so nothing is a dead end. */
@Composable
private fun InfoScreen(title: String, body: String) {
    Column(
        modifier = Modifier.fillMaxSize().background(NoxColors.Background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)
        ) {
            Text(title, color = NoxColors.TextPrimary, style = MaterialTheme.typography.headlineMedium)
            Text(body, color = NoxColors.TextSecondary, style = MaterialTheme.typography.bodyLarge)
        }
        DeveloperCreditFooter()
    }
}
