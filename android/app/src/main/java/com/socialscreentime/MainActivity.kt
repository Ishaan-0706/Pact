package com.socialscreentime

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.socialscreentime.data.ApiClient
import com.socialscreentime.data.LocalUsageLedger
import com.socialscreentime.data.SessionPrefs
import com.socialscreentime.data.SqliteUsageLedgerStore
import com.socialscreentime.health.AndroidPermissionHelper
import com.socialscreentime.model.MemberUsage
import com.socialscreentime.model.TrackingHealth
import com.socialscreentime.service.MonitoringSnapshot
import com.socialscreentime.service.MonitoringStateHolder
import com.socialscreentime.service.UsageMonitorService
import com.socialscreentime.ui.screens.FriendsUsageScreen
import com.socialscreentime.ui.screens.GroupPoolDashboardScreen
import com.socialscreentime.ui.screens.MainTab
import com.socialscreentime.ui.screens.PermissionOnboardingScreen
import com.socialscreentime.ui.screens.ProfileScreen
import com.socialscreentime.ui.screens.RestrictionOverlayActivity
import com.socialscreentime.ui.screens.SocialScreentimeBottomBar
import com.socialscreentime.ui.screens.formatResetTimeLabel
import com.socialscreentime.ui.theme.CardSurface
import com.socialscreentime.ui.theme.CoralRed
import com.socialscreentime.ui.theme.CreamBackground
import com.socialscreentime.ui.theme.InkBlack
import com.socialscreentime.ui.theme.MintGreen
import com.socialscreentime.ui.theme.MutedInk
import com.socialscreentime.ui.theme.NeoBrutalButton
import com.socialscreentime.ui.theme.NeoBrutalCard
import com.socialscreentime.ui.theme.SocialScreentimeTheme
import com.socialscreentime.ui.theme.SunshineYellow
import com.socialscreentime.ui.theme.TrackingHealthPill
import kotlinx.coroutines.launch
import java.io.File
import java.util.TimeZone

class MainActivity : ComponentActivity() {

    private lateinit var sessionPrefs: SessionPrefs
    private var hasUsageAccess by mutableStateOf(false)
    private var hasOverlayAccess by mutableStateOf(false)
    private var onboardingCompleted by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sessionPrefs = SessionPrefs(applicationContext)
        refreshPermissions()

        setContent {
            SocialScreentimeTheme {
                val snapshot by MonitoringStateHolder.state.collectAsState()
                val scope = rememberCoroutineScope()
                var shareConsent by remember { mutableStateOf(sessionPrefs.shareConsent) }
                var selectedTab by remember { mutableStateOf(MainTab.POOL) }
                var showSetupDialog by remember { mutableStateOf(false) }
                var showInviteDialog by remember { mutableStateOf(false) }
                var showEditDialog by remember { mutableStateOf(false) }
                var nudgeTarget by remember { mutableStateOf<MemberUsage?>(null) }
                var actionError by remember { mutableStateOf<String?>(null) }
                var profileDisplayName by remember { mutableStateOf(sessionPrefs.displayName.orEmpty()) }
                var profileAvatarIndex by remember { mutableStateOf(sessionPrefs.avatarIndex) }
                var profileCustomAvatarPath by remember { mutableStateOf(sessionPrefs.customAvatarPath) }

                val avatarPicker = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.GetContent()
                ) { uri: Uri? ->
                    if (uri != null) {
                        val dest = File(filesDir, "profile_avatar_${System.currentTimeMillis()}.jpg")
                        runCatching {
                            contentResolver.openInputStream(uri)?.use { input ->
                                dest.outputStream().use { output -> input.copyTo(output) }
                            }
                            sessionPrefs.customAvatarPath?.let { old -> File(old).delete() }
                            sessionPrefs.customAvatarPath = dest.absolutePath
                            profileCustomAvatarPath = dest.absolutePath
                        }
                    }
                }

                val openInviteOrSetup = {
                    actionError = null
                    if (sessionPrefs.isConfigured()) showInviteDialog = true
                    else showSetupDialog = true
                }
                val openEditOrSetup = {
                    actionError = null
                    if (sessionPrefs.isConfigured()) showEditDialog = true
                    else showSetupDialog = true
                }

                if (!onboardingCompleted && (!hasUsageAccess || !hasOverlayAccess)) {
                    PermissionOnboardingScreen(
                        groupName = snapshot.groupName,
                        dailyPoolMinutes = snapshot.dailyPoolMinutes,
                        hasUsageAccess = hasUsageAccess,
                        hasOverlayAccess = hasOverlayAccess,
                        shareMinutesConsent = shareConsent,
                        onToggleConsent = {
                            shareConsent = it
                            sessionPrefs.shareConsent = it
                        },
                        onGrantPermissions = { requestNextMissingPermission() }
                    )
                } else {
                    val dailyPoolSeconds = snapshot.dailyPoolMinutes * 60
                    val usedMinutes = ((dailyPoolSeconds - snapshot.optimisticRemainingSeconds).coerceAtLeast(0)) / 60
                    val resetLabel = formatResetTimeLabel(snapshot.resetsAtUtc, snapshot.ianaTimezone)
                    val voteHandler: (String, String) -> Unit = { proposalId, vote ->
                        val gid = sessionPrefs.groupId
                        if (gid != null) {
                            scope.launch {
                                val api = ApiClient(sessionPrefs.baseUrl) { sessionPrefs.authToken }
                                api.voteOnProposal(gid, proposalId, vote).onSuccess { state ->
                                    applyAuthoritativeState(gid, state)
                                }.onFailure { err ->
                                    actionError = err.message ?: "Vote failed"
                                }
                            }
                        }
                    }

                    when (selectedTab) {
                        MainTab.POOL -> GroupPoolDashboardScreen(
                            groupName = snapshot.groupName,
                            friendCount = snapshot.members.size,
                            dailyPoolMinutes = snapshot.dailyPoolMinutes,
                            usedMinutes = usedMinutes,
                            remainingSeconds = snapshot.optimisticRemainingSeconds,
                            ianaTimezone = snapshot.ianaTimezone,
                            resetTimeLabel = resetLabel,
                            trackingHealth = snapshot.trackingHealth,
                            isConfigured = sessionPrefs.isConfigured(),
                            members = snapshot.members,
                            activeProposal = snapshot.activeProposal,
                            selectedTab = selectedTab,
                            onSelectTab = { selectedTab = it },
                            onViewBreakdown = { selectedTab = MainTab.FRIENDS },
                            onFabClick = openInviteOrSetup,
                            onEditGroup = openEditOrSetup,
                            onSetupGroupClick = {
                                actionError = null
                                showSetupDialog = true
                            },
                            onVoteProposal = voteHandler
                        )

                        MainTab.FRIENDS -> FriendsUsageScreen(
                            groupName = snapshot.groupName,
                            friendCount = snapshot.members.size,
                            dailyPoolMinutes = snapshot.dailyPoolMinutes,
                            trackingHealth = snapshot.trackingHealth,
                            members = snapshot.members,
                            isConfigured = sessionPrefs.isConfigured(),
                            activeProposal = snapshot.activeProposal,
                            recentNudges = snapshot.recentNudges,
                            selectedTab = selectedTab,
                            onSelectTab = { selectedTab = it },
                            onInviteClick = openInviteOrSetup,
                            onEditGroup = openEditOrSetup,
                            onSetupGroupClick = {
                                actionError = null
                                showSetupDialog = true
                            },
                            onNudgeClick = { member ->
                                actionError = null
                                nudgeTarget = member
                            },
                            onVoteProposal = voteHandler
                        )

                        MainTab.PROFILE -> ProfileScreen(
                            displayName = profileDisplayName,
                            avatarIndex = profileAvatarIndex,
                            customAvatarPath = profileCustomAvatarPath,
                            snapshot = snapshot,
                            hasUsageAccess = hasUsageAccess,
                            hasOverlayAccess = hasOverlayAccess,
                            selectedTab = selectedTab,
                            onSelectTab = { selectedTab = it },
                            onSaveDisplayName = { newName ->
                                profileDisplayName = newName
                                sessionPrefs.displayName = newName
                                scope.launch {
                                    val api = ApiClient(sessionPrefs.baseUrl) { sessionPrefs.authToken }
                                    ensureSession(api, newName)
                                }
                            },
                            onSelectCharacter = { idx ->
                                sessionPrefs.avatarIndex = idx
                                sessionPrefs.customAvatarPath = null
                                profileAvatarIndex = idx
                                profileCustomAvatarPath = null
                            },
                            onUploadAvatarClick = { avatarPicker.launch("image/*") },
                            onOpenOnboarding = { onboardingCompleted = false },
                            onPreviewExhaustedOverlay = {
                                startActivity(Intent(this, RestrictionOverlayActivity::class.java))
                            }
                        )
                    }
                }

                if (showSetupDialog) {
                    GroupSetupDialog(
                        initialDisplayName = sessionPrefs.displayName.orEmpty(),
                        initialBaseUrl = sessionPrefs.baseUrl,
                        errorMessage = actionError,
                        onDismiss = { showSetupDialog = false },
                        onCreateGroup = { displayName, baseUrl, groupName, poolMinutes ->
                            scope.launch {
                                actionError = null
                                sessionPrefs.baseUrl = baseUrl
                                val api = ApiClient(baseUrl) { sessionPrefs.authToken }
                                val tokenResult = ensureSession(api, displayName)
                                tokenResult.onFailure {
                                    actionError = it.message ?: "Could not sign in"
                                }.onSuccess {
                                    api.createGroup(
                                        name = groupName,
                                        ianaTimezone = TimeZone.getDefault().id,
                                        dailyAllowanceSeconds = poolMinutes * 60,
                                        shareUsageConsent = sessionPrefs.shareConsent
                                    ).onSuccess { created ->
                                        sessionPrefs.groupId = created.groupId
                                        sessionPrefs.inviteCode = created.inviteCode
                                        showSetupDialog = false
                                        pullGroupStateIfConfigured()
                                    }.onFailure { err ->
                                        actionError = err.message ?: "Could not create group"
                                    }
                                }
                            }
                        },
                        onJoinGroup = { displayName, baseUrl, inviteCode ->
                            scope.launch {
                                actionError = null
                                sessionPrefs.baseUrl = baseUrl
                                val api = ApiClient(baseUrl) { sessionPrefs.authToken }
                                val tokenResult = ensureSession(api, displayName)
                                tokenResult.onFailure {
                                    actionError = it.message ?: "Could not sign in"
                                }.onSuccess {
                                    api.joinGroup(
                                        inviteCode = inviteCode,
                                        shareUsageConsent = sessionPrefs.shareConsent
                                    ).onSuccess { joined ->
                                        sessionPrefs.groupId = joined.groupId
                                        showSetupDialog = false
                                        pullGroupStateIfConfigured()
                                    }.onFailure { err ->
                                        actionError = err.message ?: "Could not join group"
                                    }
                                }
                            }
                        }
                    )
                }

                if (showInviteDialog) {
                    val code = snapshot.inviteCode.ifBlank { sessionPrefs.inviteCode.orEmpty() }
                    InviteFriendsDialog(
                        groupName = snapshot.groupName,
                        inviteCode = code,
                        onDismiss = { showInviteDialog = false },
                        onShareCode = {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(
                                    Intent.EXTRA_TEXT,
                                    "Join my Pact \"${snapshot.groupName}\" with invite code: $code"
                                )
                            }
                            startActivity(Intent.createChooser(sendIntent, "Share Pact Invite"))
                        },
                        onSwitchGroup = {
                            showInviteDialog = false
                            showSetupDialog = true
                        }
                    )
                }

                if (nudgeTarget != null) {
                    NudgeFriendDialog(
                        member = nudgeTarget!!,
                        errorMessage = actionError,
                        onDismiss = { nudgeTarget = null },
                        onSendNudge = { comment ->
                            val gid = sessionPrefs.groupId ?: return@NudgeFriendDialog
                            val targetId = nudgeTarget!!.memberId
                            scope.launch {
                                actionError = null
                                val api = ApiClient(sessionPrefs.baseUrl) { sessionPrefs.authToken }
                                api.sendNudge(gid, targetId, comment).onSuccess {
                                    nudgeTarget = null
                                    pullGroupStateIfConfigured()
                                }.onFailure { err ->
                                    actionError = err.message ?: "Could not send nudge"
                                }
                            }
                        }
                    )
                }

                if (showEditDialog) {
                    ProposeEditGroupDialog(
                        currentName = snapshot.groupName,
                        currentPoolMinutes = snapshot.dailyPoolMinutes,
                        currentTimezone = snapshot.ianaTimezone,
                        errorMessage = actionError,
                        onDismiss = { showEditDialog = false },
                        onSubmitProposal = { newName, newPoolMinutes, newTimezone ->
                            val gid = sessionPrefs.groupId ?: return@ProposeEditGroupDialog
                            scope.launch {
                                actionError = null
                                val api = ApiClient(sessionPrefs.baseUrl) { sessionPrefs.authToken }
                                api.createProposal(
                                    groupId = gid,
                                    name = newName.takeIf { it != snapshot.groupName },
                                    dailyAllowanceSeconds = (newPoolMinutes * 60).takeIf { newPoolMinutes != snapshot.dailyPoolMinutes },
                                    ianaTimezone = newTimezone.takeIf { it != snapshot.ianaTimezone }
                                ).onSuccess {
                                    showEditDialog = false
                                    pullGroupStateIfConfigured()
                                }.onFailure { err ->
                                    actionError = err.message ?: "Could not submit proposal"
                                }
                            }
                        },
                        onLeaveGroup = {
                            val gid = sessionPrefs.groupId ?: return@ProposeEditGroupDialog
                            scope.launch {
                                val api = ApiClient(sessionPrefs.baseUrl) { sessionPrefs.authToken }
                                api.leaveGroup(gid).onSuccess {
                                    sessionPrefs.clearGroup()
                                    MonitoringStateHolder.resetToUnconfigured()
                                    showEditDialog = false
                                }.onFailure { err ->
                                    actionError = err.message ?: "Could not leave group"
                                }
                            }
                        }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshPermissions()
        pullGroupStateIfConfigured()
    }

    private suspend fun ensureSession(api: ApiClient, displayName: String): Result<Unit> {
        val trimmed = displayName.trim()
        if (sessionPrefs.authToken != null && sessionPrefs.displayName == trimmed) {
            return Result.success(Unit)
        }
        return api.createSession(trimmed, sessionPrefs.deviceId).map { session ->
            sessionPrefs.authToken = session.token
            sessionPrefs.displayName = session.displayName
        }
    }

    private fun applyAuthoritativeState(groupId: String, state: com.socialscreentime.model.GroupState) {
        if (state.inviteCode.isNotBlank()) {
            sessionPrefs.inviteCode = state.inviteCode
        }
        val ledger = LocalUsageLedger(
            store = SqliteUsageLedgerStore(applicationContext),
            groupId = groupId
        )
        ledger.updateAuthoritativeRemaining(state.remainingSeconds)
        MonitoringStateHolder.applyGroupState(state, ledger.optimisticRemainingSeconds())
    }

    private fun pullGroupStateIfConfigured() {
        val groupId = sessionPrefs.groupId ?: return
        if (!sessionPrefs.isConfigured()) return

        lifecycleScope.launch {
            val api = ApiClient(sessionPrefs.baseUrl) { sessionPrefs.authToken }
            api.getGroupState(groupId).onSuccess { state ->
                applyAuthoritativeState(groupId, state)
            }
        }
    }

    private fun refreshPermissions() {
        hasUsageAccess = AndroidPermissionHelper.hasUsageStatsPermission(this)
        hasOverlayAccess = AndroidPermissionHelper.hasOverlayPermission(this)
        if (hasUsageAccess && hasOverlayAccess) {
            onboardingCompleted = true
            UsageMonitorService.start(this)
        } else if (!hasUsageAccess) {
            MonitoringStateHolder.update { it.copy(trackingHealth = TrackingHealth.PERMISSION_REVOKED) }
        }
    }

    private fun requestNextMissingPermission() {
        when {
            !hasUsageAccess -> startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            !hasOverlayAccess -> startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
            else -> {
                onboardingCompleted = true
                UsageMonitorService.start(this)
            }
        }
    }
}

@Composable
private fun GroupSetupDialog(
    initialDisplayName: String,
    initialBaseUrl: String,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onCreateGroup: (displayName: String, baseUrl: String, groupName: String, poolMinutes: Int) -> Unit,
    onJoinGroup: (displayName: String, baseUrl: String, inviteCode: String) -> Unit
) {
    var isCreateMode by remember { mutableStateOf(true) }
    var displayName by remember { mutableStateOf(initialDisplayName) }
    var groupName by remember { mutableStateOf("") }
    var poolMinutesText by remember { mutableStateOf("180") }
    var inviteCode by remember { mutableStateOf("") }
    var baseUrl by remember { mutableStateOf(initialBaseUrl) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CreamBackground,
        title = {
            Text(
                text = if (isCreateMode) "Create a Pact" else "Join a Pact",
                fontWeight = FontWeight.ExtraBold,
                color = InkBlack
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NeoBrutalButton(
                        text = "Create",
                        onClick = { isCreateMode = true },
                        backgroundColor = if (isCreateMode) SunshineYellow else CardSurface,
                        modifier = Modifier.weight(1f)
                    )
                    NeoBrutalButton(
                        text = "Join",
                        onClick = { isCreateMode = false },
                        backgroundColor = if (!isCreateMode) SunshineYellow else CardSurface,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Your Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (isCreateMode) {
                    OutlinedTextField(
                        value = groupName,
                        onValueChange = { groupName = it },
                        label = { Text("Pact Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = poolMinutesText,
                        onValueChange = { poolMinutesText = it.filter(Char::isDigit) },
                        label = { Text("Daily Pool (minutes)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    OutlinedTextField(
                        value = inviteCode,
                        onValueChange = { inviteCode = it.uppercase() },
                        label = { Text("Invite Code") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("Backend URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (!errorMessage.isNullOrBlank()) {
                    Text(text = errorMessage, color = CoralRed, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            NeoBrutalButton(
                text = if (isCreateMode) "Create" else "Join",
                onClick = {
                    val name = displayName.trim()
                    if (name.isEmpty()) return@NeoBrutalButton
                    if (isCreateMode) {
                        val gName = groupName.trim()
                        val mins = poolMinutesText.toIntOrNull()?.coerceAtLeast(1) ?: 180
                        if (gName.isNotEmpty()) {
                            onCreateGroup(name, baseUrl.trim(), gName, mins)
                        }
                    } else {
                        val code = inviteCode.trim()
                        if (code.isNotEmpty()) {
                            onJoinGroup(name, baseUrl.trim(), code)
                        }
                    }
                }
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = InkBlack)
            }
        }
    )
}

@Composable
private fun InviteFriendsDialog(
    groupName: String,
    inviteCode: String,
    onDismiss: () -> Unit,
    onShareCode: () -> Unit,
    onSwitchGroup: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CreamBackground,
        title = {
            Text("Invite to $groupName", fontWeight = FontWeight.ExtraBold, color = InkBlack)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Share this invite code with friends so they can join your shared Instagram pool:",
                    fontSize = 13.sp,
                    color = MutedInk
                )
                NeoBrutalCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = inviteCode.ifBlank { "Unavailable" },
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = InkBlack
                    )
                }
                if (copied) {
                    Text("Invite code copied!", fontSize = 12.sp, color = InkBlack, fontWeight = FontWeight.Bold)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NeoBrutalButton(
                        text = "Copy",
                        onClick = {
                            if (inviteCode.isNotBlank()) {
                                clipboard.setText(AnnotatedString(inviteCode))
                                copied = true
                            }
                        },
                        backgroundColor = MintGreen,
                        modifier = Modifier.weight(1f)
                    )
                    NeoBrutalButton(
                        text = "Share",
                        onClick = onShareCode,
                        modifier = Modifier.weight(1f)
                    )
                }
                TextButton(onClick = onSwitchGroup) {
                    Text("Create or join another Pact", color = InkBlack)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", color = InkBlack)
            }
        }
    )
}

@Composable
private fun ProposeEditGroupDialog(
    currentName: String,
    currentPoolMinutes: Int,
    currentTimezone: String,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onSubmitProposal: (name: String, poolMinutes: Int, timezone: String) -> Unit,
    onLeaveGroup: () -> Unit
) {
    var name by remember(currentName) { mutableStateOf(currentName) }
    var poolMinutesText by remember(currentPoolMinutes) { mutableStateOf(currentPoolMinutes.toString()) }
    var timezone by remember(currentTimezone) { mutableStateOf(currentTimezone) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CreamBackground,
        title = {
            Text("Propose Pact Edit", fontWeight = FontWeight.ExtraBold, color = InkBlack)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Any member can propose changes. Solo Pacts apply immediately; multi-member Pacts decide by majority vote.",
                    fontSize = 12.sp,
                    color = MutedInk
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Pact Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = poolMinutesText,
                    onValueChange = { poolMinutesText = it.filter(Char::isDigit) },
                    label = { Text("Daily Pool (minutes)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = timezone,
                    onValueChange = { timezone = it },
                    label = { Text("IANA Timezone") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (!errorMessage.isNullOrBlank()) {
                    Text(text = errorMessage, color = CoralRed, fontSize = 12.sp)
                }
                TextButton(onClick = onLeaveGroup) {
                    Text("Leave Pact", color = CoralRed, fontWeight = FontWeight.Bold)
                }
            }
        },
        confirmButton = {
            NeoBrutalButton(
                text = "Propose",
                onClick = {
                    val cleanName = name.trim()
                    val mins = poolMinutesText.toIntOrNull() ?: currentPoolMinutes
                    val tz = timezone.trim()
                    if (cleanName.isNotEmpty() && mins > 0 && tz.isNotEmpty()) {
                        onSubmitProposal(cleanName, mins, tz)
                    }
                }
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = InkBlack)
            }
        }
    )
}

@Composable
private fun NudgeFriendDialog(
    member: MemberUsage,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onSendNudge: (String) -> Unit
) {
    var comment by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CreamBackground,
        title = {
            Text("Nudge ${member.displayName}", fontWeight = FontWeight.ExtraBold, color = InkBlack)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Write a playful reminder for ${member.displayName}:",
                    fontSize = 12.sp,
                    color = MutedInk
                )
                OutlinedTextField(
                    value = comment,
                    onValueChange = { if (it.length <= 140) comment = it },
                    label = { Text("Your comment") },
                    placeholder = { Text("Put the reels down!") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                if (!errorMessage.isNullOrBlank()) {
                    Text(text = errorMessage, color = CoralRed, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            NeoBrutalButton(
                text = "Send Nudge",
                onClick = {
                    val trimmed = comment.trim()
                    if (trimmed.isNotEmpty()) onSendNudge(trimmed)
                }
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = InkBlack)
            }
        }
    )
}
