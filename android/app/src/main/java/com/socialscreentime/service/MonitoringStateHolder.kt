package com.socialscreentime.service

import com.socialscreentime.model.TrackingHealth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class MonitoringSnapshot(
    val isServiceRunning: Boolean = false,
    val isInstagramForeground: Boolean = false,
    val trackingHealth: TrackingHealth = TrackingHealth.ACTIVE,
    val optimisticRemainingSeconds: Int = 5100,
    val pendingEventsCount: Int = 0
)

object MonitoringStateHolder {
    private val _state = MutableStateFlow(MonitoringSnapshot())
    val state: StateFlow<MonitoringSnapshot> = _state.asStateFlow()

    fun update(transform: (MonitoringSnapshot) -> MonitoringSnapshot) {
        _state.value = transform(_state.value)
    }
}
