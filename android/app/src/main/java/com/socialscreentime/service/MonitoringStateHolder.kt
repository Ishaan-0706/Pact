package com.socialscreentime.service

import com.socialscreentime.model.GroupProposal
import com.socialscreentime.model.GroupState
import com.socialscreentime.model.MemberUsage
import com.socialscreentime.model.NudgeMessage
import com.socialscreentime.model.TrackingHealth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class MonitoringSnapshot(
    val isServiceRunning: Boolean = false,
    val isInstagramForeground: Boolean = false,
    val isConfigured: Boolean = false,
    val trackingHealth: TrackingHealth = TrackingHealth.ACTIVE,
    val optimisticRemainingSeconds: Int = 0,
    val pendingEventsCount: Int = 0,
    val groupName: String = "",
    val inviteCode: String = "",
    val ianaTimezone: String = java.util.TimeZone.getDefault().id,
    val resetsAtUtc: String = "",
    val dailyPoolMinutes: Int = 0,
    val streakDays: Int = 0,
    val activeProposal: GroupProposal? = null,
    val recentNudges: List<NudgeMessage> = emptyList(),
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
            isConfigured = true,
            groupName = groupState.name,
            inviteCode = groupState.inviteCode,
            ianaTimezone = groupState.ianaTimezone,
            resetsAtUtc = groupState.resetsAtUtc,
            dailyPoolMinutes = (groupState.dailyAllowanceSeconds / 60).coerceAtLeast(1),
            optimisticRemainingSeconds = optimisticRemainingSeconds,
            streakDays = groupState.streakDays,
            activeProposal = groupState.activeProposal,
            recentNudges = groupState.recentNudges,
            members = groupState.members
        )
    }

    fun resetToUnconfigured() {
        _state.value = _state.value.copy(
            isConfigured = false,
            groupName = "",
            inviteCode = "",
            resetsAtUtc = "",
            dailyPoolMinutes = 0,
            optimisticRemainingSeconds = 0,
            streakDays = 0,
            activeProposal = null,
            recentNudges = emptyList(),
            members = emptyList()
        )
    }
}
