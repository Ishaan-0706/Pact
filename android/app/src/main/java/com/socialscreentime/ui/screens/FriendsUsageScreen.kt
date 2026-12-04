package com.socialscreentime.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.socialscreentime.model.MemberUsage
import com.socialscreentime.model.TrackingHealth
import com.socialscreentime.ui.theme.CardSurface
import com.socialscreentime.ui.theme.CoralRed
import com.socialscreentime.ui.theme.CreamBackground
import com.socialscreentime.ui.theme.GroupHeader
import com.socialscreentime.ui.theme.InkBlack
import com.socialscreentime.ui.theme.MintGreen
import com.socialscreentime.ui.theme.MutedInk
import com.socialscreentime.ui.theme.NeoBrutalIconCircleButton
import com.socialscreentime.ui.theme.NeoBrutalPill
import com.socialscreentime.ui.theme.SocialScreentimeTheme
import com.socialscreentime.ui.theme.SoftCyan
import com.socialscreentime.ui.theme.SunshineYellow
import com.socialscreentime.ui.theme.WarmBorder

@Composable
fun FriendsUsageScreen(
    groupName: String = "Weekend Crew",
    friendCount: Int = 5,
    dailyPoolMinutes: Int = 180,
    trackingHealth: TrackingHealth = TrackingHealth.ACTIVE,
    members: List<MemberUsage> = sampleMembers(),
    selectedTab: MainTab = MainTab.FRIENDS,
    onSelectTab: (MainTab) -> Unit = {},
    onInviteClick: () -> Unit = {},
    onEditGroup: () -> Unit = {}
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(query, members) {
        if (query.isBlank()) members
        else members.filter { it.displayName.contains(query, ignoreCase = true) }
    }

    Scaffold(
        containerColor = CreamBackground,
        bottomBar = {
            SocialScreentimeBottomBar(selectedTab = selectedTab, onSelectTab = onSelectTab)
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            GroupHeader(
                groupName = groupName,
                subtitle = "$friendCount friends · ${dailyPoolMinutes / 60}h daily pool",
                health = trackingHealth,
                onEditClick = onEditGroup
            )

            Spacer(Modifier.height(14.dp))

            // Search bar + '+' invite button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(50))
                        .background(CardSurface)
                        .border(2.dp, InkBlack, RoundedCornerShape(50))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Search",
                        tint = MutedInk,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                "Search friends...",
                                style = MaterialTheme.typography.bodyMedium,
                                fontSize = 13.sp
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = InkBlack,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                NeoBrutalIconCircleButton(onClick = onInviteClick, size = 48.dp) {
                    Icon(Icons.Default.Add, contentDescription = "Invite friend", tint = InkBlack)
                }
            }

            Spacer(Modifier.height(14.dp))

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                itemsIndexed(filtered, key = { _, m -> m.memberId }) { index, member ->
                    MemberUsageRow(member = member, colorIndex = index)
                    if (index < filtered.lastIndex) {
                        HorizontalDivider(color = WarmBorder, thickness = 1.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun MemberUsageRow(member: MemberUsage, colorIndex: Int) {
    val dotColors = listOf(SunshineYellow, SoftCyan, CoralRed, MintGreen)
    val dotColor = dotColors[colorIndex % dotColors.size]
    val minutes = member.consumedSeconds / 60
    val statusText = when (member.trackingHealth) {
        TrackingHealth.ACTIVE -> if (colorIndex == 0) "On Instagram now" else "Under limit"
        TrackingHealth.DELAYED -> "Sync delayed"
        TrackingHealth.PERMISSION_REVOKED -> "Permission revoked"
        TrackingHealth.UNAVAILABLE -> "Tracking paused"
        TrackingHealth.EXHAUSTED -> "Pool exhausted"
    }
    val initials = member.displayName
        .split(" ")
        .take(2)
        .mapNotNull { it.firstOrNull()?.uppercaseChar() }
        .joinToString("")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(CardSurface)
                .border(1.5.dp, InkBlack, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                initials,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 13.sp
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = member.displayName,
                style = MaterialTheme.typography.titleMedium,
                fontSize = 14.sp
            )
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 11.sp
            )
        }
        NeoBrutalPill(
            text = "${minutes}m used",
            backgroundColor = CardSurface,
            leadingDotColor = dotColor
        )
        Spacer(Modifier.width(6.dp))
        Icon(
            imageVector = Icons.Default.MoreVert,
            contentDescription = "Member options",
            tint = InkBlack,
            modifier = Modifier.size(18.dp)
        )
    }
}

fun sampleMembers(): List<MemberUsage> = listOf(
    MemberUsage("1", "Rohan Kapoor", 32 * 60, TrackingHealth.ACTIVE),
    MemberUsage("2", "Ananya Verma", 25 * 60, TrackingHealth.ACTIVE),
    MemberUsage("3", "Meera Nair", 18 * 60, TrackingHealth.ACTIVE),
    MemberUsage("4", "Kabir Sen", 12 * 60, TrackingHealth.DELAYED),
    MemberUsage("5", "Tara Joshi", 8 * 60, TrackingHealth.ACTIVE)
)

@Preview(showBackground = true)
@Composable
private fun FriendsUsagePreview() {
    SocialScreentimeTheme {
        FriendsUsageScreen()
    }
}
