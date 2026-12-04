package com.socialscreentime.ui.screens

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.socialscreentime.model.TrackingHealth
import com.socialscreentime.ui.theme.CardSurface
import com.socialscreentime.ui.theme.CoralRed
import com.socialscreentime.ui.theme.CreamBackground
import com.socialscreentime.ui.theme.GroupHeader
import com.socialscreentime.ui.theme.InkBlack
import com.socialscreentime.ui.theme.MintGreen
import com.socialscreentime.ui.theme.MutedInk
import com.socialscreentime.ui.theme.NeoBrutalButton
import com.socialscreentime.ui.theme.NeoBrutalCard
import com.socialscreentime.ui.theme.NeoBrutalIconCircleButton
import com.socialscreentime.ui.theme.NeoBrutalPill
import com.socialscreentime.ui.theme.SocialScreentimeTheme
import com.socialscreentime.ui.theme.SoftCyan
import com.socialscreentime.ui.theme.SunshineYellow

data class DayChip(val label: String, val dayNumber: String, val isToday: Boolean = false)

@Composable
fun GroupPoolDashboardScreen(
    groupName: String = "Weekend Crew",
    friendCount: Int = 5,
    dailyPoolMinutes: Int = 180,
    usedMinutes: Int = 95,
    remainingSeconds: Int = 5100,
    resetTimeLabel: String = "12:00 AM IST",
    trackingHealth: TrackingHealth = TrackingHealth.ACTIVE,
    selectedTab: MainTab = MainTab.POOL,
    onSelectTab: (MainTab) -> Unit = {},
    onViewBreakdown: () -> Unit = {},
    onFabClick: () -> Unit = {},
    onEditGroup: () -> Unit = {}
) {
    val days = listOf(
        DayChip("SUN", "29"),
        DayChip("MON", "30"),
        DayChip("TUE", "01"),
        DayChip("WED", "02"),
        DayChip("THU", "03"),
        DayChip("FRI", "04", isToday = true),
        DayChip("SAT", "05")
    )

    Scaffold(
        containerColor = CreamBackground,
        bottomBar = {
            SocialScreentimeBottomBar(selectedTab = selectedTab, onSelectTab = onSelectTab)
        },
        floatingActionButton = {
            NeoBrutalIconCircleButton(
                onClick = onFabClick,
                backgroundColor = SunshineYellow,
                size = 50.dp
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add", tint = InkBlack)
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            GroupHeader(
                groupName = groupName,
                subtitle = "$friendCount friends · ${dailyPoolMinutes / 60}h daily pool",
                health = trackingHealth,
                onEditClick = onEditGroup
            )

            Spacer(Modifier.height(14.dp))

            // 7-day strip
            NeoBrutalCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 16.dp,
                shadowOffset = 3.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    days.forEach { day ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = day.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontSize = 10.sp,
                                color = MutedInk
                            )
                            Spacer(Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(if (day.isToday) CoralRed else Color.Transparent)
                                    .then(
                                        if (day.isToday) Modifier.border(1.5.dp, InkBlack, CircleShape)
                                        else Modifier
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = day.dayNumber,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (day.isToday) CardSurface else InkBlack
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Main Shared Instagram Pool card
            NeoBrutalCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 22.dp,
                shadowOffset = 5.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Shared Instagram Pool",
                            style = MaterialTheme.typography.headlineMedium,
                            fontSize = 18.sp
                        )
                        NeoBrutalPill(
                            text = "${dailyPoolMinutes / 60}h pool",
                            backgroundColor = SoftCyan
                        )
                    }

                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "$usedMinutes of $dailyPoolMinutes min used today. Resets at $resetTimeLabel.",
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = 12.sp
                    )

                    Spacer(Modifier.height(18.dp))

                    // Circular bubble-jar visualization with overlapping avatar badges
                    BubbleJarPoolVisualization(
                        usedMinutes = usedMinutes,
                        dailyPoolMinutes = dailyPoolMinutes,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )

                    Spacer(Modifier.height(18.dp))

                    // Boxed HH : MM : SS countdown
                    CountdownTimerRow(
                        remainingSeconds = remainingSeconds,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(Modifier.height(18.dp))

                    NeoBrutalButton(
                        text = "View Breakdown",
                        onClick = onViewBreakdown,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                }
            }
        }
    }
}

@Composable
private fun BubbleJarPoolVisualization(
    usedMinutes: Int,
    dailyPoolMinutes: Int,
    modifier: Modifier = Modifier
) {
    val fillFraction = (usedMinutes.toFloat() / dailyPoolMinutes.coerceAtLeast(1)).coerceIn(0f, 1f)
    val avatarColors = listOf(SunshineYellow, SoftCyan, CoralRed, MintGreen)

    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        // Overlapping friend avatars + '+' badge along the top rim
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy((-8).dp)
        ) {
            listOf("RK", "AV", "MN", "KS").forEachIndexed { idx, initials ->
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(avatarColors[idx % avatarColors.size])
                        .border(1.5.dp, InkBlack, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(initials, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, color = InkBlack)
                }
            }
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(CardSurface)
                    .border(1.5.dp, InkBlack, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text("+", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = InkBlack)
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(top = 6.dp)
        ) {
            Text(
                text = "${usedMinutes}m\nused",
                style = MaterialTheme.typography.labelMedium,
                fontSize = 10.sp,
                color = MutedInk,
                lineHeight = 12.sp
            )
            Spacer(Modifier.width(10.dp))

            Canvas(modifier = Modifier.size(164.dp)) {
                val radius = size.minDimension / 2f - 4.dp.toPx()
                val center = Offset(size.width / 2f, size.height / 2f)

                // Jar background
                drawCircle(color = CreamBackground, radius = radius, center = center)

                // Color-coded usage bubbles inside the jar, scaled by fillFraction
                val bubbles = listOf(
                    Triple(Offset(0.32f, 0.72f), 0.14f, SoftCyan),
                    Triple(Offset(0.55f, 0.75f), 0.16f, CoralRed),
                    Triple(Offset(0.72f, 0.65f), 0.12f, MintGreen),
                    Triple(Offset(0.42f, 0.56f), 0.13f, SunshineYellow),
                    Triple(Offset(0.62f, 0.50f), 0.12f, SoftCyan),
                    Triple(Offset(0.28f, 0.54f), 0.10f, CoralRed),
                    Triple(Offset(0.50f, 0.39f), 0.11f, SunshineYellow),
                    Triple(Offset(0.68f, 0.36f), 0.09f, MintGreen)
                )
                val visibleCount = (bubbles.size * fillFraction).toInt().coerceAtLeast(if (usedMinutes > 0) 2 else 0)
                bubbles.take(visibleCount).forEach { (relCenter, relR, color) ->
                    val c = Offset(size.width * relCenter.x, size.height * relCenter.y)
                    val r = radius * relR * 1.4f
                    drawCircle(color = color, radius = r, center = c)
                    drawCircle(
                        color = InkBlack,
                        radius = r,
                        center = c,
                        style = Stroke(width = 2.dp.toPx())
                    )
                }

                // Ink-bordered circular jar rim
                drawCircle(
                    color = InkBlack,
                    radius = radius,
                    center = center,
                    style = Stroke(width = 2.5.dp.toPx())
                )
            }

            Spacer(Modifier.width(10.dp))
            Text(
                text = "${dailyPoolMinutes / 60}h\ntotal\npool",
                style = MaterialTheme.typography.labelMedium,
                fontSize = 10.sp,
                color = MutedInk,
                lineHeight = 12.sp
            )
        }
    }
}

@Composable
private fun CountdownTimerRow(
    remainingSeconds: Int,
    modifier: Modifier = Modifier
) {
    val safe = remainingSeconds.coerceAtLeast(0)
    val hours = safe / 3600
    val minutes = (safe % 3600) / 60
    val seconds = safe % 60

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        TimeBox(value = "%02d".format(hours), unit = "Hours")
        Text(
            text = ":",
            fontSize = 24.sp,
            fontWeight = FontWeight.ExtraBold,
            color = InkBlack,
            modifier = Modifier.padding(horizontal = 8.dp).offset(y = (-8).dp)
        )
        TimeBox(value = "%02d".format(minutes), unit = "Minutes")
        Text(
            text = ":",
            fontSize = 24.sp,
            fontWeight = FontWeight.ExtraBold,
            color = InkBlack,
            modifier = Modifier.padding(horizontal = 8.dp).offset(y = (-8).dp)
        )
        TimeBox(value = "%02d".format(seconds), unit = "Seconds")
    }
}

@Composable
private fun TimeBox(value: String, unit: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(width = 64.dp, height = 56.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(CreamBackground)
                .border(2.dp, InkBlack, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                fontSize = 24.sp
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = unit,
            style = MaterialTheme.typography.labelMedium,
            fontSize = 10.sp,
            color = MutedInk
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun GroupPoolDashboardPreview() {
    SocialScreentimeTheme {
        GroupPoolDashboardScreen()
    }
}
