package com.socialscreentime.model

enum class TrackingHealth {
    ACTIVE,
    DELAYED,
    PERMISSION_REVOKED,
    UNAVAILABLE,
    EXHAUSTED
}

data class UsageEvent(
    val eventId: String,
    val groupId: String,
    val appId: String = TARGET_APP_PACKAGE,
    val startedAt: String,
    val durationSeconds: Int,
    val isOfflineReconciliation: Boolean = false
) {
    companion object {
        const val TARGET_APP_PACKAGE = "com.instagram.android"
    }
}

data class MemberUsage(
    val memberId: String,
    val displayName: String,
    val consumedSeconds: Int,
    val trackingHealth: TrackingHealth
)

data class GroupState(
    val groupId: String,
    val name: String,
    val ianaTimezone: String,
    val periodDate: String,
    val resetsAtUtc: String,
    val dailyAllowanceSeconds: Int,
    val consumedSeconds: Int,
    val remainingSeconds: Int,
    val isExhausted: Boolean,
    val members: List<MemberUsage> = emptyList()
)

data class GroupPoolSummary(
    val groupId: String,
    val periodDate: String,
    val dailyAllowanceSeconds: Int,
    val consumedSeconds: Int,
    val remainingSeconds: Int,
    val isExhausted: Boolean
)

data class UsageEventsResponse(
    val acceptedEventIds: List<String>,
    val duplicateEventIds: List<String>,
    val rejectedEventIds: List<String>,
    val groupState: GroupPoolSummary
)

data class CreateGroupResponse(
    val groupId: String,
    val inviteCode: String,
    val periodDate: String,
    val remainingSeconds: Int
)

data class JoinGroupResponse(
    val groupId: String,
    val memberId: String,
    val joinedAt: String
)
