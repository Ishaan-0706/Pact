package com.socialscreentime.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.socialscreentime.health.AndroidPermissionHelper

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }
        if (AndroidPermissionHelper.hasUsageStatsPermission(context)) {
            UsageMonitorService.start(context)
        } else {
            MonitoringStateHolder.update {
                it.copy(trackingHealth = com.socialscreentime.model.TrackingHealth.PERMISSION_REVOKED)
            }
        }
    }
}
