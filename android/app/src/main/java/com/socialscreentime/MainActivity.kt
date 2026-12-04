package com.socialscreentime

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.socialscreentime.data.ApiClient
import com.socialscreentime.data.LocalUsageLedger
import com.socialscreentime.data.SessionPrefs
import com.socialscreentime.data.SqliteUsageLedgerStore
import com.socialscreentime.health.AndroidPermissionHelper
import com.socialscreentime.model.TrackingHealth
import com.socialscreentime.service.MonitoringSnapshot
import com.socialscreentime.service.MonitoringStateHolder
import com.socialscreentime.service.UsageMonitorService
import com.socialscreentime.ui.screens.FriendsUsageScreen
import com.socialscreentime.ui.screens.GroupPoolDashboardScreen
import com.socialscreentime.ui.screens.MainTab
import com.socialscreentime.ui.screens.PermissionOnboardingScreen
import com.socialscreentime.ui.screens.RestrictionOverlayActivity
import com.socialscreentime.ui.screens.SocialScreentimeBottomBar
import com.socialscreentime.ui.theme.CreamBackground
import com.socialscreentime.ui.theme.InkBlack
import com.socialscreentime.ui.theme.MutedInk
import com.socialscreentime.ui.theme.NeoBrutalButton
import com.socialscreentime.ui.theme.NeoBrutalCard
import com.socialscreentime.ui.theme.SocialScreentimeTheme
import com.socialscreentime.ui.theme.TrackingHealthPill
import kotlinx.coroutines.launch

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
                var shareConsent by remember { mutableStateOf(sessionPrefs.shareConsent) }
                var selectedTab by remember { mutableStateOf(MainTab.POOL) }

                if (!onboardingCompleted && (!hasUsageAccess || !hasOverlayAccess)) {
                    PermissionOnboardingScreen(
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

                    when (selectedTab) {
                        MainTab.POOL -> GroupPoolDashboardScreen(
                            groupName = snapshot.groupName,
                            friendCount = snapshot.members.size,
                            dailyPoolMinutes = snapshot.dailyPoolMinutes,
                            usedMinutes = usedMinutes,
                            remainingSeconds = snapshot.optimisticRemainingSeconds,
                            trackingHealth = snapshot.trackingHealth,
                            selectedTab = selectedTab,
                            onSelectTab = { selectedTab = it },
                            onViewBreakdown = { selectedTab = MainTab.FRIENDS }
                        )

                        MainTab.FRIENDS -> FriendsUsageScreen(
                            groupName = snapshot.groupName,
                            friendCount = snapshot.members.size,
                            dailyPoolMinutes = snapshot.dailyPoolMinutes,
                            trackingHealth = snapshot.trackingHealth,
                            members = snapshot.members,
                            selectedTab = selectedTab,
                            onSelectTab = { selectedTab = it }
                        )

                        MainTab.HEALTH -> HealthStatusScreen(
                            snapshot = snapshot,
                            hasUsageAccess = hasUsageAccess,
                            hasOverlayAccess = hasOverlayAccess,
                            selectedTab = selectedTab,
                            onSelectTab = { selectedTab = it },
                            onOpenOnboarding = { onboardingCompleted = false },
                            onPreviewExhaustedOverlay = {
                                startActivity(Intent(this, RestrictionOverlayActivity::class.java))
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshPermissions()
        pullGroupStateIfConfigured()
    }

    private fun pullGroupStateIfConfigured() {
        val groupId = sessionPrefs.groupId ?: return
        if (!sessionPrefs.isConfigured()) return

        lifecycleScope.launch {
            val api = ApiClient(sessionPrefs.baseUrl) { sessionPrefs.authToken }
            api.getGroupState(groupId).onSuccess { state ->
                val ledger = LocalUsageLedger(
                    store = SqliteUsageLedgerStore(applicationContext),
                    groupId = groupId
                )
                ledger.updateAuthoritativeRemaining(state.remainingSeconds)
                MonitoringStateHolder.applyGroupState(state, ledger.optimisticRemainingSeconds())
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
private fun HealthStatusScreen(
    snapshot: MonitoringSnapshot,
    hasUsageAccess: Boolean,
    hasOverlayAccess: Boolean,
    selectedTab: MainTab,
    onSelectTab: (MainTab) -> Unit,
    onOpenOnboarding: () -> Unit,
    onPreviewExhaustedOverlay: () -> Unit
) {
    Scaffold(
        containerColor = CreamBackground,
        bottomBar = { SocialScreentimeBottomBar(selectedTab = selectedTab, onSelectTab = onSelectTab) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Tracking Health",
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold,
                color = InkBlack
            )
            NeoBrutalCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TrackingHealthPill(health = snapshot.trackingHealth)
                    Text("Monitor service running: ${snapshot.isServiceRunning}", color = InkBlack, fontSize = 13.sp)
                    Text("Instagram foregrounded: ${snapshot.isInstagramForeground}", color = InkBlack, fontSize = 13.sp)
                    Text("Usage Access granted: $hasUsageAccess", color = MutedInk, fontSize = 13.sp)
                    Text("Display Over Apps granted: $hasOverlayAccess", color = MutedInk, fontSize = 13.sp)
                    Text("Pending offline events: ${snapshot.pendingEventsCount}", color = MutedInk, fontSize = 13.sp)
                }
            }
            Spacer(Modifier.height(4.dp))
            NeoBrutalButton(
                text = "Review Permissions",
                onClick = onOpenOnboarding,
                modifier = Modifier.fillMaxWidth()
            )
            NeoBrutalButton(
                text = "Preview Pool Exhausted Overlay",
                onClick = onPreviewExhaustedOverlay,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
