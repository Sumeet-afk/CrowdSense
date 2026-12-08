package com.crowdsense

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.crowdsense.ui.components.ConsentDialog
import com.crowdsense.ui.components.WalkthroughOverlay
import com.crowdsense.ui.navigation.CrowdTab
import com.crowdsense.ui.navigation.GUIDE_ROUTE
import com.crowdsense.ui.screens.GuideScreen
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
            val demoModeEnabled by mainViewModel.demoModeEnabled.collectAsStateWithLifecycle()
            val consentAccepted by mainViewModel.consentAccepted.collectAsStateWithLifecycle()
            val walkthroughCompleted by mainViewModel.walkthroughCompleted.collectAsStateWithLifecycle()

            CrowdSenseTheme(themeMode = themeMode) {
                CrowdSenseRoot(
                    consentAccepted = consentAccepted,
                    walkthroughCompleted = walkthroughCompleted,
                    demoModeEnabled = demoModeEnabled,
                    onAcceptConsent = mainViewModel::acceptConsent,
                    onCompleteWalkthrough = mainViewModel::completeWalkthrough
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CrowdSenseRoot(
    consentAccepted: Boolean?,
    walkthroughCompleted: Boolean?,
    demoModeEnabled: Boolean,
    onAcceptConsent: () -> Unit,
    onCompleteWalkthrough: () -> Unit
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination
    val isOnGuide = currentDest?.route == GUIDE_ROUTE
    val currentTab = CrowdTab.entries.firstOrNull { tab ->
        currentDest?.hierarchy?.any { it.route == tab.route } == true
    } ?: CrowdTab.LIVE

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (isOnGuide) {
                            stringResource(R.string.guide_title)
                        } else {
                            "CrowdSense • ${currentTab.label}"
                        }
                    )
                },
                navigationIcon = {
                    if (isOnGuide) {
                        IconButton(onClick = { navController.popBackStack() }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.cd_navigate_back)
                            )
                        }
                    }
                },
                actions = {
                    if (!isOnGuide) {
                        IconButton(
                            onClick = {
                                navController.navigate(GUIDE_ROUTE) {
                                    launchSingleTop = true
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                                contentDescription = stringResource(R.string.cd_open_guide)
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (!isOnGuide) {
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
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (demoModeEnabled) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiary,
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.demo_banner_badge),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = stringResource(R.string.demo_banner_message),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            }

            NavHost(
                navController = navController,
                startDestination = CrowdTab.LIVE.route,
                modifier = Modifier.weight(1f)
            ) {
                composable(CrowdTab.LIVE.route) {
                    val vm: LiveViewModel = hiltViewModel()
                    LiveScreen(viewModel = vm, onOpenGuide = { navController.navigate(GUIDE_ROUTE) })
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
                composable(GUIDE_ROUTE) {
                    GuideScreen()
                }
            }
        }

        if (consentAccepted == false) {
            ConsentDialog(onAccept = onAcceptConsent)
        } else if (consentAccepted == true && walkthroughCompleted == false) {
            WalkthroughOverlay(onFinish = onCompleteWalkthrough)
        }
    }
}
