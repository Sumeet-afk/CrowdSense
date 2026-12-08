package com.crowdsense.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.crowdsense.MainActivity
import com.crowdsense.R
import com.crowdsense.data.repository.CrowdRepository
import com.crowdsense.domain.model.CrowdEstimate
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Connected-device foreground service keeping passive radio scanning active
 * and displaying the live crowd estimate with a Stop action.
 */
@AndroidEntryPoint
class CrowdScanService : Service() {

    @Inject
    lateinit var repository: CrowdRepository

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observationJob: Job? = null
    private var intervalStarted = false

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopScanningAndService()
                return START_NOT_STICKY
            }
            ACTION_START, null -> {
                startInForeground(repository.pipelineResult.value.estimate)
                if (!intervalStarted) {
                    intervalStarted = true
                    repository.beginScanInterval()
                }
                repository.startScanning()
                observeUpdates()
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        observationJob?.cancel()
        repository.stopScanning()
        if (intervalStarted) repository.endScanInterval()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun observeUpdates() {
        observationJob?.cancel()
        observationJob = serviceScope.launch {
            launch {
                repository.pipelineResult.collectLatest { result ->
                    val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    mgr.notify(NOTIFICATION_ID, buildNotification(result.estimate))
                }
            }
            launch {
                repository.isScanning.collectLatest { scanning ->
                    if (!scanning) {
                        ServiceCompat.stopForeground(this@CrowdScanService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    }
                }
            }
        }
    }

    private fun stopScanningAndService() {
        observationJob?.cancel()
        repository.stopScanning()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun startInForeground(estimate: CrowdEstimate) {
        val notification = buildNotification(estimate)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(estimate: CrowdEstimate): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, CrowdScanService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (estimate.manualOverrideCount != null) {
            val word = if (estimate.manualOverrideCount == 1) "person" else "people"
            "CrowdSense: ${estimate.manualOverrideCount} $word (manual)"
        } else {
            val word = if (estimate.estimatedPeople == 1) "person" else "people"
            "CrowdSense: ~${estimate.estimatedPeople} (${estimate.intervalLow}–${estimate.intervalHigh}) $word"
        }
        val body = "${estimate.densityLevel.label} • ${estimate.confidence.label} confidence • ${estimate.breakdown.activeInRangeTrackCount} active tracks"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(contentPendingIntent)
            .addAction(0, getString(R.string.action_stop_scan), stopPendingIntent)
            .build()
    }

    private fun ensureNotificationChannel() {
        val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_description)
            setShowBadge(false)
        }
        mgr.createNotificationChannel(channel)
    }

    companion object {
        const val CHANNEL_ID = "crowdsense_scan_channel"
        const val NOTIFICATION_ID = 1001
        const val ACTION_START = "com.crowdsense.action.START_SCAN"
        const val ACTION_STOP = "com.crowdsense.action.STOP_SCAN"

        fun start(context: Context) {
            val intent = Intent(context, CrowdScanService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, CrowdScanService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
