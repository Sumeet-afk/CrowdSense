package com.crowdsense.ui.components

import android.Manifest
import android.app.AlarmManager
import android.net.Uri
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.crowdsense.R
import com.crowdsense.data.repository.RadioStatus

private data class HealthCheckItem(
    @param:StringRes val labelRes: Int,
    val passed: Boolean,
    @param:StringRes val buttonRes: Int,
    val onOpenSettings: () -> Unit
)

@Composable
fun SetupHealthCheckCard(
    radioStatus: RadioStatus,
    includeGroupMode: Boolean,
    refreshKey: Int,
    autoStartEnabled: Boolean = false,
    onOpenGuide: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val checks = buildHealthChecks(
        context = context,
        radioStatus = radioStatus,
        includeGroupMode = includeGroupMode,
        refreshKey = refreshKey,
        autoStartEnabled = autoStartEnabled
    )

    val failingCount = checks.count { !it.passed }
    if (failingCount == 0) return

    var expanded by rememberSaveable { mutableStateOf(true) }
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val passColor = if (isDark) Color(0xFF4ADE80) else Color(0xFF16A34A)
    val warnColor = if (isDark) Color(0xFFF87171) else Color(0xFFDC2626)

    ElevatedCard(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = null,
                        tint = warnColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.health_check_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = stringResource(
                                R.string.health_check_issues_summary,
                                failingCount,
                                checks.size
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = warnColor
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider()
                    checks.forEach { item ->
                        HealthCheckRow(item = item, passColor = passColor, warnColor = warnColor)
                    }
                    if (autoStartEnabled) {
                        Text(stringResource(R.string.health_schedule_oem_note), style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = onOpenGuide) { Text(stringResource(R.string.health_schedule_guide_link)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun HealthCheckRow(
    item: HealthCheckItem,
    passColor: Color,
    warnColor: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = if (item.passed) Icons.Filled.CheckCircle else Icons.Filled.Warning,
            contentDescription = null,
            tint = if (item.passed) passColor else warnColor,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = stringResource(item.labelRes),
            style = MaterialTheme.typography.bodySmall,
            color = if (item.passed) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            fontWeight = if (item.passed) FontWeight.Normal else FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        if (item.passed) {
            TextButton(
                onClick = item.onOpenSettings,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = stringResource(item.buttonRes),
                    style = MaterialTheme.typography.labelSmall
                )
            }
        } else {
            OutlinedButton(
                onClick = item.onOpenSettings,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = warnColor)
            ) {
                Text(
                    text = stringResource(item.buttonRes),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Suppress("UNUSED_PARAMETER")
private fun buildHealthChecks(
    context: Context,
    radioStatus: RadioStatus,
    includeGroupMode: Boolean,
    refreshKey: Int,
    autoStartEnabled: Boolean
): List<HealthCheckItem> {
    val btPermGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        hasPermission(context, Manifest.permission.BLUETOOTH_SCAN) &&
            hasPermission(context, Manifest.permission.BLUETOOTH_CONNECT) &&
            (!includeGroupMode || hasPermission(context, Manifest.permission.BLUETOOTH_ADVERTISE))
    } else {
        hasPermission(context, Manifest.permission.BLUETOOTH) &&
            hasPermission(context, Manifest.permission.BLUETOOTH_ADMIN)
    }

    val nearbyPermGranted = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
            hasPermission(context, Manifest.permission.NEARBY_WIFI_DEVICES)
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            hasPermission(context, Manifest.permission.BLUETOOTH_SCAN)
        else -> true
    }

    val locationPermGranted = hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)

    val notificationPermGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        hasPermission(context, Manifest.permission.POST_NOTIFICATIONS) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()
    } else {
        NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    val batteryOptimizationDisabled =
        powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true

    val checks = mutableListOf(
        HealthCheckItem(
            labelRes = R.string.health_check_bt_on,
            passed = radioStatus.bluetoothEnabled,
            buttonRes = R.string.health_check_btn_bt,
            onOpenSettings = {
                launchSystemSettings(context, Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            }
        ),
        HealthCheckItem(
            labelRes = R.string.health_check_location_on,
            passed = radioStatus.locationServicesEnabled,
            buttonRes = R.string.health_check_btn_location,
            onOpenSettings = {
                launchSystemSettings(context, Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            }
        ),
        HealthCheckItem(
            labelRes = R.string.health_check_bt_perm,
            passed = btPermGranted,
            buttonRes = R.string.health_check_btn_permissions,
            onOpenSettings = { openAppSettings(context) }
        ),
        HealthCheckItem(
            labelRes = R.string.health_check_nearby_perm,
            passed = nearbyPermGranted,
            buttonRes = R.string.health_check_btn_permissions,
            onOpenSettings = { openAppSettings(context) }
        ),
        HealthCheckItem(
            labelRes = R.string.health_check_location_perm,
            passed = locationPermGranted,
            buttonRes = R.string.health_check_btn_permissions,
            onOpenSettings = { openAppSettings(context) }
        ),
        HealthCheckItem(
            labelRes = R.string.health_check_notification_perm,
            passed = notificationPermGranted,
            buttonRes = R.string.health_check_btn_notifications,
            onOpenSettings = {
                val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                }
                launchSystemSettings(context, intent)
            }
        ),
        HealthCheckItem(
            labelRes = R.string.health_check_battery_opt,
            passed = batteryOptimizationDisabled,
            buttonRes = R.string.health_check_btn_battery,
            onOpenSettings = {
                launchSystemSettings(
                    context,
                    Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                )
            }
        )
    )
    if (autoStartEnabled) {
        val exactAlarmAllowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ((context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager)?.canScheduleExactAlarms() == true)
        checks += HealthCheckItem(
            R.string.health_schedule_exact_alarm, exactAlarmAllowed, R.string.health_schedule_alarm_settings,
            { launchSystemSettings(context, Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).setData(Uri.parse("package:${context.packageName}"))) }
        )
        checks += HealthCheckItem(
            R.string.health_schedule_notifications, notificationPermGranted, R.string.health_check_btn_notifications,
            { launchSystemSettings(context, Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) }
        )
        checks += HealthCheckItem(
            R.string.health_schedule_battery, batteryOptimizationDisabled, R.string.health_check_btn_battery,
            { launchSystemSettings(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
        )
    }
    return checks
}

private fun hasPermission(context: Context, permission: String): Boolean {
    return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}

private fun launchSystemSettings(context: Context, intent: Intent) {
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        openAppSettings(context)
    }
}
