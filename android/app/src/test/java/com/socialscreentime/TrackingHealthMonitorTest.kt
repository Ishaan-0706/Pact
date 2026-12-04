package com.socialscreentime

import com.socialscreentime.health.TrackingHealthEvaluator
import com.socialscreentime.model.TrackingHealth
import org.junit.Assert.assertEquals
import org.junit.Test

class TrackingHealthMonitorTest {

    @Test
    fun returnsActiveWhenAllPermissionsGrantedNetworkUpAndSyncFresh() {
        val health = TrackingHealthEvaluator.evaluate(
            hasUsagePermission = true,
            hasOverlayPermission = true,
            remainingSeconds = 3600,
            lastSuccessfulSyncAgeSeconds = 15L,
            isNetworkAvailable = true
        )
        assertEquals(TrackingHealth.ACTIVE, health)
    }

    @Test
    fun returnsPermissionRevokedOverAllOtherStates() {
        val health = TrackingHealthEvaluator.evaluate(
            hasUsagePermission = false,
            hasOverlayPermission = false,
            remainingSeconds = 0,
            lastSuccessfulSyncAgeSeconds = 999L,
            isNetworkAvailable = false
        )
        assertEquals(TrackingHealth.PERMISSION_REVOKED, health)
    }

    @Test
    fun returnsExhaustedWhenRemainingSecondsZeroAndUsagePermissionGranted() {
        val health = TrackingHealthEvaluator.evaluate(
            hasUsagePermission = true,
            hasOverlayPermission = true,
            remainingSeconds = 0,
            lastSuccessfulSyncAgeSeconds = 5L,
            isNetworkAvailable = true
        )
        assertEquals(TrackingHealth.EXHAUSTED, health)
    }

    @Test
    fun returnsUnavailableWhenOverlayPermissionMissing() {
        val health = TrackingHealthEvaluator.evaluate(
            hasUsagePermission = true,
            hasOverlayPermission = false,
            remainingSeconds = 120,
            lastSuccessfulSyncAgeSeconds = 5L,
            isNetworkAvailable = true
        )
        assertEquals(TrackingHealth.UNAVAILABLE, health)
    }

    @Test
    fun returnsDelayedWhenNetworkOfflineOrSyncStale() {
        val offline = TrackingHealthEvaluator.evaluate(
            hasUsagePermission = true,
            hasOverlayPermission = true,
            remainingSeconds = 120,
            lastSuccessfulSyncAgeSeconds = 10L,
            isNetworkAvailable = false
        )
        assertEquals(TrackingHealth.DELAYED, offline)

        val stale = TrackingHealthEvaluator.evaluate(
            hasUsagePermission = true,
            hasOverlayPermission = true,
            remainingSeconds = 120,
            lastSuccessfulSyncAgeSeconds = 121L,
            isNetworkAvailable = true
        )
        assertEquals(TrackingHealth.DELAYED, stale)
    }
}
