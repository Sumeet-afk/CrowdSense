package com.crowdsense

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.crowdsense.ui.components.ConsentDialog
import com.crowdsense.ui.navigation.CrowdTab
import com.crowdsense.ui.screens.HistoryScreen
import com.crowdsense.ui.screens.InsightsScreen
import com.crowdsense.ui.screens.LiveScreen
import com.crowdsense.ui.screens.SettingsScreen
import com.crowdsense.ui.theme.CrowdSenseTheme
import com.crowdsense.ui.viewmodel.HistoryViewModel
import com.crowdsense.ui.viewmodel.InsightsViewModel
import com.crowdsense.ui.viewmodel.LiveViewModel
import com.crowdsense.ui.viewmodel.MainViewModel
import com.crowdsense.ui.viewmodel.SettingsViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val mainViewModel: MainViewModel = hiltViewModel()
            val themeMode by mainViewModel.themeMode.collectAsStateWithLifecycle()
            val consentAccepted by mainViewModel.consentAccepted.collectAsStateWithLifecycle()

            CrowdSenseTheme(themeMode = themeMode) {
                CrowdSenseRoot(
                    consentAccepted = consentAccepted,
                    onAcceptConsent = mainViewModel::acceptConsent
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CrowdSenseRoot(
    consentAccepted: Boolean?,
    onAcceptConsent: () -> Unit
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination
    val currentTab = CrowdTab.entries.firstOrNull { tab ->
        currentDest?.hierarchy?.any { it.route == tab.route } == true
    } ?: CrowdTab.LIVE

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("CrowdSense • ${currentTab.label}") }
            )
        },
        bottomBar = {
            NavigationBar {
                CrowdTab.entries.forEach { tab ->
                    val selected = currentDest?.hierarchy?.any { it.route == tab.route } == true
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            navController.navigate(tab.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = CrowdTab.LIVE.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(CrowdTab.LIVE.route) {
                val vm: LiveViewModel = hiltViewModel()
                LiveScreen(viewModel = vm)
            }
            composable(CrowdTab.INSIGHTS.route) {
                val vm: InsightsViewModel = hiltViewModel()
                InsightsScreen(viewModel = vm)
            }
            composable(CrowdTab.HISTORY.route) {
                val vm: HistoryViewModel = hiltViewModel()
                HistoryScreen(viewModel = vm)
            }
            composable(CrowdTab.SETTINGS.route) {
                val vm: SettingsViewModel = hiltViewModel()
                SettingsScreen(viewModel = vm)
            }
        }

        if (consentAccepted == false) {
            ConsentDialog(onAccept = onAcceptConsent)
        }
    }
}
