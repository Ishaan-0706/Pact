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
import com.socialscreentime.data.ApiClient
import com.socialscreentime.data.LocalUsageLedger
import com.socialscreentime.data.SessionPrefs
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

    private lateinit var store: SqliteUsageLedgerStore
    private lateinit var sessionPrefs: SessionPrefs
    private lateinit var ledger: LocalUsageLedger
    private lateinit var healthMonitor: TrackingHealthMonitor
    private lateinit var usageStatsManager: UsageStatsManager

    private var activeGroupId: String = LOCAL_PROTOTYPE_GROUP_ID
    private var lastEventQueryTimeMs: Long = 0L
    private var instagramForegroundSinceMs: Long? = null
    private var lastHeartbeatAtMs: Long = 0L
    private var lastRestrictionLaunchMs: Long = 0L

    private var hasPulledInitialState: Boolean = false
    private var wasNetworkAvailable: Boolean = true
    private var lastSuccessfulSyncMs: Long? = null
    private var lastSyncFailed: Boolean = false
    private var lastReportedHealth: TrackingHealth? = null

    override fun onCreate() {
        super.onCreate()
        store = SqliteUsageLedgerStore(applicationContext)
        sessionPrefs = SessionPrefs(applicationContext)
        activeGroupId = sessionPrefs.groupId ?: LOCAL_PROTOTYPE_GROUP_ID
        ledger = LocalUsageLedger(store = store, groupId = activeGroupId)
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

    private suspend fun tick() {
        val nowMs = System.currentTimeMillis()
        syncLedgerGroupIfNeeded()

        val hasUsagePerm = AndroidPermissionHelper.hasUsageStatsPermission(this)
        if (!hasUsagePerm) {
            flushActiveSession(isOffline = true)
            val health = TrackingHealth.PERMISSION_REVOKED
            updateSnapshot(health)
            reportHealthIfChanged(health)
            return
        }

        if (!sessionPrefs.isConfigured()) {
            MonitoringStateHolder.update {
                it.copy(
                    isServiceRunning = true,
                    isConfigured = false,
                    isInstagramForeground = false,
                    trackingHealth = TrackingHealth.ACTIVE
                )
            }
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

        val networkUp = AndroidPermissionHelper.isNetworkAvailable(this)
        val reconnected = !wasNetworkAvailable && networkUp
        wasNetworkAvailable = networkUp

        if (sessionPrefs.isConfigured() && networkUp) {
            val groupId = sessionPrefs.groupId!!
            val api = ApiClient(sessionPrefs.baseUrl) { sessionPrefs.authToken }

            if (!hasPulledInitialState || reconnected) {
                pullGroupState(api, groupId, nowMs)
            }
            flushPendingEvents(api, groupId, nowMs)
        }

        val syncAgeSeconds = lastSuccessfulSyncMs?.let { ((nowMs - it) / 1000L).coerceAtLeast(0L) }
        val baseHealth = healthMonitor.currentHealth(
            remainingSeconds = ledger.optimisticRemainingSeconds(),
            lastSuccessfulSyncAgeSeconds = syncAgeSeconds
        )
        val effectiveHealth = if (lastSyncFailed && baseHealth == TrackingHealth.ACTIVE) {
            TrackingHealth.DELAYED
        } else {
            baseHealth
        }

        updateSnapshot(effectiveHealth)
        reportHealthIfChanged(effectiveHealth)
    }

    private fun syncLedgerGroupIfNeeded() {
        val configuredGroupId = sessionPrefs.groupId ?: LOCAL_PROTOTYPE_GROUP_ID
        if (configuredGroupId != activeGroupId) {
            activeGroupId = configuredGroupId
            ledger = LocalUsageLedger(store = store, groupId = activeGroupId)
            hasPulledInitialState = false
            lastReportedHealth = null
        }
    }

    private suspend fun pullGroupState(api: ApiClient, groupId: String, nowMs: Long) {
        api.getGroupState(groupId).onSuccess { state ->
            reconcileServerState(state.remainingSeconds, nowMs)
            MonitoringStateHolder.applyGroupState(state, ledger.optimisticRemainingSeconds())
            hasPulledInitialState = true
            lastSuccessfulSyncMs = nowMs
            lastSyncFailed = false
        }.onFailure {
            lastSyncFailed = true
        }
    }

    private suspend fun flushPendingEvents(api: ApiClient, groupId: String, nowMs: Long) {
        val pending = ledger.pendingEvents().filter { it.groupId == groupId }
        if (pending.isEmpty()) return

        api.postUsageEvents(pending).onSuccess { resp ->
            ledger.applyServerSyncResult(
                acceptedEventIds = resp.acceptedEventIds,
                duplicateEventIds = resp.duplicateEventIds,
                authoritativeRemainingSeconds = resp.groupState.remainingSeconds,
                rejectedEventIds = resp.rejectedEventIds
            )
            reconcileServerState(resp.groupState.remainingSeconds, nowMs)
            lastSuccessfulSyncMs = nowMs
            lastSyncFailed = false
        }.onFailure {
            lastSyncFailed = true
        }
    }

    private fun reconcileServerState(remainingSeconds: Int, nowMs: Long) {
        ledger.updateAuthoritativeRemaining(remainingSeconds)
        if (instagramForegroundSinceMs != null && ledger.isOptimisticallyExhausted()) {
            maybeLaunchRestrictionOverlay(nowMs)
        }
    }

    private suspend fun reportHealthIfChanged(health: TrackingHealth) {
        if (!sessionPrefs.isConfigured() || health == lastReportedHealth) return
        if (!AndroidPermissionHelper.isNetworkAvailable(this)) return

        val groupId = sessionPrefs.groupId ?: return
        val api = ApiClient(sessionPrefs.baseUrl) { sessionPrefs.authToken }
        api.postHealth(groupId, health).onSuccess {
            lastReportedHealth = health
        }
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

    private fun updateSnapshot(health: TrackingHealth) {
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
        private const val LOCAL_PROTOTYPE_GROUP_ID = "unconfigured"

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
