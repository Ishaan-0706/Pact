package com.socialscreentime.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import com.socialscreentime.MainActivity
import com.socialscreentime.data.LocalUsageLedger
import com.socialscreentime.data.SqliteUsageLedgerStore
import com.socialscreentime.health.AndroidPermissionHelper
import com.socialscreentime.health.TrackingHealthMonitor
import com.socialscreentime.model.TrackingHealth
import com.socialscreentime.model.UsageEvent
import com.socialscreentime.ui.screens.RestrictionOverlayActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.format.DateTimeFormatter
import kotlin.math.min

/**
 * Foreground service polling UsageStatsManager for com.instagram.android transitions.
 * Emits 30-second heartbeats while foregrounded and flushes remaining seconds on background/exit.
 * Does NOT use AccessibilityService.
 */
class UsageMonitorService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var monitorJob: Job? = null

    private lateinit var ledger: LocalUsageLedger
    private lateinit var healthMonitor: TrackingHealthMonitor
    private lateinit var usageStatsManager: UsageStatsManager

    private var lastEventQueryTimeMs: Long = 0L
    private var instagramForegroundSinceMs: Long? = null
    private var lastHeartbeatAtMs: Long = 0L
    private var lastRestrictionLaunchMs: Long = 0L

    override fun onCreate() {
        super.onCreate()
        val store = SqliteUsageLedgerStore(applicationContext)
        ledger = LocalUsageLedger(store = store, groupId = DEFAULT_GROUP_ID)
        healthMonitor = TrackingHealthMonitor(applicationContext)
        usageStatsManager = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        lastEventQueryTimeMs = System.currentTimeMillis() - INITIAL_LOOKBACK_MS

        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification("Tracking Instagram pool"))
        MonitoringStateHolder.update { it.copy(isServiceRunning = true) }

        monitorJob = scope.launch {
            while (isActive) {
                tick()
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    override fun onDestroy() {
        flushActiveSession(isOffline = false)
        monitorJob?.cancel()
        scope.cancel()
        MonitoringStateHolder.update {
            it.copy(isServiceRunning = false, isInstagramForeground = false)
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun tick() {
        val nowMs = System.currentTimeMillis()
        val hasUsagePerm = AndroidPermissionHelper.hasUsageStatsPermission(this)
        if (!hasUsagePerm) {
            flushActiveSession(isOffline = true)
            updateSnapshot(nowMs, TrackingHealth.PERMISSION_REVOKED)
            return
        }

        pollUsageEvents(nowMs)

        val fgStart = instagramForegroundSinceMs
        if (fgStart != null) {
            val elapsedSinceHeartbeatSec = ((nowMs - lastHeartbeatAtMs) / 1000L).toInt()
            if (elapsedSinceHeartbeatSec >= HEARTBEAT_INTERVAL_SECONDS) {
                val chunk = min(elapsedSinceHeartbeatSec, MAX_EVENT_SECONDS)
                val startedIso = DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(lastHeartbeatAtMs))
                ledger.recordUsage(
                    startedAtIso = startedIso,
                    durationSeconds = chunk,
                    isOfflineReconciliation = !AndroidPermissionHelper.isNetworkAvailable(this)
                )
                lastHeartbeatAtMs = nowMs
            }

            if (ledger.isOptimisticallyExhausted()) {
                maybeLaunchRestrictionOverlay(nowMs)
            }
        }

        val health = healthMonitor.currentHealth(
            remainingSeconds = ledger.optimisticRemainingSeconds(),
            lastSuccessfulSyncAgeSeconds = null
        )
        updateSnapshot(nowMs, health)
    }

    private fun pollUsageEvents(nowMs: Long) {
        val events = usageStatsManager.queryEvents(lastEventQueryTimeMs, nowMs)
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.packageName != UsageEvent.TARGET_APP_PACKAGE) continue

            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    if (instagramForegroundSinceMs == null) {
                        instagramForegroundSinceMs = event.timeStamp
                        lastHeartbeatAtMs = event.timeStamp
                    }
                }
                UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.ACTIVITY_STOPPED -> {
                    if (instagramForegroundSinceMs != null) {
                        flushActiveSession(
                            endMs = event.timeStamp,
                            isOffline = !AndroidPermissionHelper.isNetworkAvailable(this)
                        )
                    }
                }
            }
        }
        lastEventQueryTimeMs = nowMs
    }

    private fun flushActiveSession(
        endMs: Long = System.currentTimeMillis(),
        isOffline: Boolean
    ) {
        if (instagramForegroundSinceMs == null) return
        val elapsedSec = ((endMs - lastHeartbeatAtMs) / 1000L).toInt()
        if (elapsedSec >= 1) {
            val chunk = min(elapsedSec, MAX_EVENT_SECONDS)
            val startedIso = DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(lastHeartbeatAtMs))
            ledger.recordUsage(
                startedAtIso = startedIso,
                durationSeconds = chunk,
                isOfflineReconciliation = isOffline
            )
        }
        instagramForegroundSinceMs = null
        lastHeartbeatAtMs = 0L
    }

    private fun maybeLaunchRestrictionOverlay(nowMs: Long) {
        if (nowMs - lastRestrictionLaunchMs < OVERLAY_COOLDOWN_MS) return
        lastRestrictionLaunchMs = nowMs

        val intent = Intent(this, RestrictionOverlayActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        startActivity(intent)
    }

    private fun updateSnapshot(@Suppress("UNUSED_PARAMETER") nowMs: Long, health: TrackingHealth) {
        MonitoringStateHolder.update {
            it.copy(
                isServiceRunning = true,
                isInstagramForeground = instagramForegroundSinceMs != null,
                trackingHealth = health,
                optimisticRemainingSeconds = ledger.optimisticRemainingSeconds(),
                pendingEventsCount = ledger.pendingEvents().size
            )
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Social Screentime Monitor",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Tracks shared Instagram pool usage in the foreground."
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return builder
            .setContentTitle("Social Screentime")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "social_screentime_monitor"
        private const val NOTIFICATION_ID = 1001
        private const val POLL_INTERVAL_MS = 2_000L
        private const val INITIAL_LOOKBACK_MS = 5_000L
        private const val HEARTBEAT_INTERVAL_SECONDS = 30
        private const val MAX_EVENT_SECONDS = 300
        private const val OVERLAY_COOLDOWN_MS = 3_000L

        // shortcut: prototype uses a fixed local group ID until login/group join flow is wired.
        private const val DEFAULT_GROUP_ID = "00000000-0000-4000-8000-000000000001"

        fun start(context: Context) {
            val intent = Intent(context, UsageMonitorService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
