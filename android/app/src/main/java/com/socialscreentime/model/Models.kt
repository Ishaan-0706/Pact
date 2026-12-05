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

data class GroupProposal(
    val proposalId: String,
    val proposedByMemberId: String,
    val proposedByName: String,
    val name: String? = null,
    val dailyAllowanceSeconds: Int? = null,
    val ianaTimezone: String? = null,
    val status: String,
    val yesVotes: Int,
    val noVotes: Int,
    val votesRequired: Int,
    val myVote: String? = null,
    val createdAt: String
)

data class AuthSessionResponse(
    val token: String,
    val userId: String,
    val displayName: String
)

data class NudgeMessage(
    val nudgeId: String,
    val fromMemberId: String,
    val fromName: String,
    val toMemberId: String,
    val toName: String,
    val message: String,
    val createdAt: String
)

data class GroupState(
    val groupId: String,
    val name: String,
    val inviteCode: String = "",
    val ianaTimezone: String,
    val periodDate: String,
    val resetsAtUtc: String,
    val dailyAllowanceSeconds: Int,
    val consumedSeconds: Int,
    val remainingSeconds: Int,
    val isExhausted: Boolean,
    val streakDays: Int = 0,
    val activeProposal: GroupProposal? = null,
    val recentNudges: List<NudgeMessage> = emptyList(),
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
