package com.socialscreentime.health

import android.app.AppOpsManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Process
import android.provider.Settings
import com.socialscreentime.model.TrackingHealth

/**
 * Pure state machine for tracking health evaluation (unit-testable without Android framework).
 */
object TrackingHealthEvaluator {
    private const val STALE_SYNC_THRESHOLD_SECONDS = 120L

    fun evaluate(
        hasUsagePermission: Boolean,
        hasOverlayPermission: Boolean,
        remainingSeconds: Int,
        lastSuccessfulSyncAgeSeconds: Long?,
        isNetworkAvailable: Boolean
    ): TrackingHealth {
        if (!hasUsagePermission) return TrackingHealth.PERMISSION_REVOKED
        if (remainingSeconds <= 0) return TrackingHealth.EXHAUSTED
        if (!hasOverlayPermission) return TrackingHealth.UNAVAILABLE
        if (!isNetworkAvailable) return TrackingHealth.DELAYED
        if (lastSuccessfulSyncAgeSeconds != null && lastSuccessfulSyncAgeSeconds > STALE_SYNC_THRESHOLD_SECONDS) {
            return TrackingHealth.DELAYED
        }
        return TrackingHealth.ACTIVE
    }
}

object AndroidPermissionHelper {
    fun hasUsageStatsPermission(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun hasOverlayPermission(context: Context): Boolean = Settings.canDrawOverlays(context)

    fun isNetworkAvailable(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}

class TrackingHealthMonitor(private val context: Context) {
    fun currentHealth(
        remainingSeconds: Int,
        lastSuccessfulSyncAgeSeconds: Long?
    ): TrackingHealth = TrackingHealthEvaluator.evaluate(
        hasUsagePermission = AndroidPermissionHelper.hasUsageStatsPermission(context),
        hasOverlayPermission = AndroidPermissionHelper.hasOverlayPermission(context),
        remainingSeconds = remainingSeconds,
        lastSuccessfulSyncAgeSeconds = lastSuccessfulSyncAgeSeconds,
        isNetworkAvailable = AndroidPermissionHelper.isNetworkAvailable(context)
    )
}
