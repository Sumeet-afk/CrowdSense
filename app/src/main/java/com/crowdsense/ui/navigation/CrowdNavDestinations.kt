package com.crowdsense.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.vector.ImageVector

enum class CrowdTab(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    LIVE("live", "Live", Icons.Filled.Sensors),
    INSIGHTS("insights", "Insights", Icons.Filled.Analytics),
    HISTORY("history", "History", Icons.Filled.History),
    SETTINGS("settings", "Settings", Icons.Filled.Settings)
}

const val GUIDE_ROUTE = "guide"

