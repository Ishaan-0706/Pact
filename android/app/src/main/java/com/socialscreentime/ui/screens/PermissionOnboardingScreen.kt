package com.socialscreentime.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.socialscreentime.ui.theme.CardSurface
import com.socialscreentime.ui.theme.CreamBackground
import com.socialscreentime.ui.theme.InkBlack
import com.socialscreentime.ui.theme.MutedInk
import com.socialscreentime.ui.theme.NeoBrutalButton
import com.socialscreentime.ui.theme.NeoBrutalCard
import com.socialscreentime.ui.theme.NeoBrutalPill
import com.socialscreentime.ui.theme.SocialScreentimeTheme
import com.socialscreentime.ui.theme.SoftCyan
import com.socialscreentime.ui.theme.SunshineYellow

@Composable
fun PermissionOnboardingScreen(
    groupName: String = "",
    dailyPoolMinutes: Int = 0,
    hasUsageAccess: Boolean = false,
    hasOverlayAccess: Boolean = false,
    shareMinutesConsent: Boolean = true,
    onToggleConsent: (Boolean) -> Unit = {},
    onGrantPermissions: () -> Unit = {}
) {
    Scaffold(containerColor = CreamBackground) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 22.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                NeoBrutalPill(text = "Android Setup", backgroundColor = SoftCyan)
                Text(
                    text = "Step 1 of 2",
                    style = MaterialTheme.typography.labelMedium,
                    color = MutedInk
                )
            }

            Spacer(Modifier.height(22.dp))

            Text(
                text = "Sync your\nInstagram timer",
                style = MaterialTheme.typography.headlineLarge
            )

            Spacer(Modifier.height(10.dp))

            val poolTarget = if (groupName.isNotBlank()) "$groupName's pool" else "your group's pool"
            Text(
                text = "Pact needs two Android permissions to count your daily minutes and pause Instagram when $poolTarget runs out.",
                style = MaterialTheme.typography.bodyMedium
            )

        Spacer(Modifier.height(22.dp))

        NeoBrutalCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 22.dp,
            shadowOffset = 5.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                PermissionExplanationRow(
                    icon = Icons.Default.QueryStats,
                    badgeColor = SoftCyan,
                    title = if (hasUsageAccess) "Usage Access (Granted)" else "Usage Access",
                    description = "Checks only how long Instagram stays open. Never reads messages, reels, or posts."
                )

                Spacer(Modifier.height(16.dp))

                    val limitText = if (dailyPoolMinutes > 0) "once the group hits $dailyPoolMinutes minutes." else "once the group's daily pool runs out."
                    PermissionExplanationRow(
                        icon = Icons.Default.Layers,
                        badgeColor = SunshineYellow,
                        title = if (hasOverlayAccess) "Display Over Apps (Granted)" else "Display Over Apps",
                        description = "Shows the friendly pool-empty card over Instagram $limitText"
                    )

                Spacer(Modifier.height(18.dp))

                // Consent toggle box
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(CreamBackground)
                        .border(1.5.dp, InkBlack, RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Share my daily Instagram minutes with my group",
                        style = MaterialTheme.typography.titleMedium,
                        fontSize = 13.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = shareMinutesConsent,
                        onCheckedChange = onToggleConsent,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = InkBlack,
                            checkedTrackColor = SunshineYellow,
                            uncheckedThumbColor = InkBlack,
                            uncheckedTrackColor = CardSurface
                        )
                    )
                }

                Spacer(Modifier.height(18.dp))

                NeoBrutalButton(
                    text = if (hasUsageAccess && hasOverlayAccess) "Continue" else "Grant Permissions",
                    onClick = onGrantPermissions,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Spacer(Modifier.height(18.dp))

        Text(
            text = "You can pause sharing or revoke access anytime in Android Settings.",
            style = MaterialTheme.typography.bodyMedium,
            fontSize = 11.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        }
    }
}

@Composable
private fun PermissionExplanationRow(
    icon: ImageVector,
    badgeColor: Color,
    title: String,
    description: String
) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(badgeColor)
                .border(1.5.dp, InkBlack, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = title, tint = InkBlack, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 15.sp
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun PermissionOnboardingPreview() {
    SocialScreentimeTheme {
        PermissionOnboardingScreen()
    }
}
