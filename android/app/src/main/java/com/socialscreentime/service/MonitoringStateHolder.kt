package com.socialscreentime.service

import com.socialscreentime.model.GroupState
import com.socialscreentime.model.MemberUsage
import com.socialscreentime.model.TrackingHealth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class MonitoringSnapshot(
    val isServiceRunning: Boolean = false,
    val isInstagramForeground: Boolean = false,
    val trackingHealth: TrackingHealth = TrackingHealth.ACTIVE,
    val optimisticRemainingSeconds: Int = 5100,
    val pendingEventsCount: Int = 0,
    val groupName: String = "Weekend Crew",
    val dailyPoolMinutes: Int = 180,
    val members: List<MemberUsage> = emptyList()
)

object MonitoringStateHolder {
    private val _state = MutableStateFlow(MonitoringSnapshot())
    val state: StateFlow<MonitoringSnapshot> = _state.asStateFlow()

    fun update(transform: (MonitoringSnapshot) -> MonitoringSnapshot) {
        _state.value = transform(_state.value)
    }

    fun applyGroupState(groupState: GroupState, optimisticRemainingSeconds: Int = groupState.remainingSeconds) {
        _state.value = _state.value.copy(
            groupName = groupState.name,
            dailyPoolMinutes = (groupState.dailyAllowanceSeconds / 60).coerceAtLeast(1),
            optimisticRemainingSeconds = optimisticRemainingSeconds,
            members = groupState.members
        )
    }
}
