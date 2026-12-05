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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.socialscreentime.model.GroupProposal
import com.socialscreentime.model.MemberUsage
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
import com.socialscreentime.ui.theme.formatGroupSubtitle
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

data class DayChip(val label: String, val dayNumber: String, val isToday: Boolean = false)

fun formatResetTimeLabel(resetsAtUtc: String, ianaTimezone: String): String {
    if (resetsAtUtc.isBlank()) return "12:00 AM"
    return runCatching {
        val zone = runCatching { ZoneId.of(ianaTimezone) }.getOrElse { ZoneId.systemDefault() }
        val zoned = Instant.parse(resetsAtUtc).atZone(zone)
        DateTimeFormatter.ofPattern("h:mm a z", Locale.getDefault()).format(zoned)
    }.getOrDefault("12:00 AM")
}

private fun currentWeekDays(ianaTimezone: String): List<DayChip> {
    val zone = runCatching { ZoneId.of(ianaTimezone) }.getOrElse { ZoneId.systemDefault() }
    val today = LocalDate.now(zone)
    val startOfWeek = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))
    return (0L..6L).map { offset ->
        val date = startOfWeek.plusDays(offset)
        DayChip(
            label = date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()).uppercase(),
            dayNumber = "%02d".format(date.dayOfMonth),
            isToday = date == today
        )
    }
}

@Composable
fun GroupPoolDashboardScreen(
    groupName: String = "",
    friendCount: Int = 0,
    dailyPoolMinutes: Int = 0,
    usedMinutes: Int = 0,
    remainingSeconds: Int = 0,
    ianaTimezone: String = ZoneId.systemDefault().id,
    resetTimeLabel: String = "12:00 AM",
    trackingHealth: TrackingHealth = TrackingHealth.ACTIVE,
    isConfigured: Boolean = true,
    members: List<MemberUsage> = emptyList(),
    activeProposal: GroupProposal? = null,
    selectedTab: MainTab = MainTab.POOL,
    onSelectTab: (MainTab) -> Unit = {},
    onViewBreakdown: () -> Unit = {},
    onFabClick: () -> Unit = {},
    onEditGroup: () -> Unit = {},
    onSetupGroupClick: () -> Unit = {},
    onVoteProposal: (String, String) -> Unit = { _, _ -> }
) {
    val days = currentWeekDays(ianaTimezone)

    Scaffold(
        containerColor = CreamBackground,
        bottomBar = {
            SocialScreentimeBottomBar(selectedTab = selectedTab, onSelectTab = onSelectTab)
        },
        floatingActionButton = {
            if (isConfigured) {
                NeoBrutalIconCircleButton(
                    onClick = onFabClick,
                    backgroundColor = SunshineYellow,
                    size = 50.dp
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Invite friends", tint = InkBlack)
                }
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
                subtitle = formatGroupSubtitle(friendCount, dailyPoolMinutes),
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
                                color = MutedInk,
                                maxLines = 1,
                                softWrap = false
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

            if (activeProposal != null) {
                ProposalVoteCard(
                    proposal = activeProposal,
                    onVote = { vote -> onVoteProposal(activeProposal.proposalId, vote) }
                )
                Spacer(Modifier.height(14.dp))
            }

            if (!isConfigured) {
                NeoBrutalCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 22.dp,
                    shadowOffset = 5.dp
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Set Up Your Pact",
                            style = MaterialTheme.typography.headlineMedium,
                            fontSize = 20.sp
                        )
                        Text(
                            text = "Create a Pact or join with an invite code to share a daily Instagram pool with friends.",
                            style = MaterialTheme.typography.bodyMedium,
                            fontSize = 13.sp
                        )
                        NeoBrutalButton(
                            text = "Create or Join a Pact",
                            onClick = onSetupGroupClick,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            } else {
                // Main Shared Instagram Pool card
                NeoBrutalCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 22.dp,
                    shadowOffset = 5.dp
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        val poolBadge = if (dailyPoolMinutes >= 60 && dailyPoolMinutes % 60 == 0) {
                            "${dailyPoolMinutes / 60}h pool"
                        } else {
                            "${dailyPoolMinutes}m pool"
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Doomscroll Jar",
                                style = MaterialTheme.typography.headlineMedium,
                                fontSize = 17.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            NeoBrutalPill(
                                text = poolBadge,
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

                        // Circular bubble-jar visualization with real member avatar badges
                        BubbleJarPoolVisualization(
                            usedMinutes = usedMinutes,
                            dailyPoolMinutes = dailyPoolMinutes,
                            members = members,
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
                            text = "Breakdown",
                            onClick = onViewBreakdown,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            if (isConfigured) {
                Spacer(Modifier.height(72.dp))
            }
        }
    }
}

private data class JarBall(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    val radius: Float,
    val color: Color,
    val initials: String
)

@Composable
private fun BubbleJarPoolVisualization(
    usedMinutes: Int,
    dailyPoolMinutes: Int,
    members: List<MemberUsage>,
    modifier: Modifier = Modifier
) {
    val avatarColors = listOf(SunshineYellow, SoftCyan, CoralRed, MintGreen)
    val density = LocalDensity.current
    val jarWidthDp = 140.dp
    val jarHeightDp = 160.dp
    val jarW = with(density) { jarWidthDp.toPx() }
    val jarH = with(density) { jarHeightDp.toPx() }
    val strokePx = with(density) { 2.5.dp.toPx() }

    val lidW = jarW * 0.56f
    val lidH = jarH * 0.10f
    val lidLeft = (jarW - lidW) / 2f
    val neckTop = lidH
    val shoulderY = jarH * 0.25f
    val bodyLeft = jarW * 0.10f
    val bodyRight = jarW * 0.90f
    val bodyBottom = jarH - strokePx
    val cornerR = jarW * 0.14f

    val innerLeft = bodyLeft + strokePx * 0.6f
    val innerRight = bodyRight - strokePx * 0.6f
    val innerTop = shoulderY + strokePx * 0.6f
    val innerBottom = bodyBottom - strokePx * 0.6f

    val memberInitials = members.take(4).map { m ->
        m.displayName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            .take(2).mapNotNull { it.firstOrNull()?.uppercaseChar() }.joinToString("")
            .ifEmpty { "?" }
    }

    val totalPoolSec = (dailyPoolMinutes.coerceAtLeast(1) * 60).toFloat()
    val scaleForCount = if (members.size > 6) 0.8f else 1f
    val membersKey = members.map { "${it.memberId}:${it.consumedSeconds}" } + listOf(dailyPoolMinutes)

    val balls = remember(membersKey) {
        val list = members.mapIndexed { idx, m ->
            val share = (m.consumedSeconds.toFloat() / totalPoolSec).coerceIn(0f, 1f)
            val rDp = (12f + 12f * sqrt(share)) * scaleForCount
            val rPx = with(density) { rDp.dp.toPx() }
            val cols = 3
            val col = idx % cols
            val row = idx / cols
            val spanW = (innerRight - innerLeft - rPx * 2f).coerceAtLeast(1f)
            val startX = innerLeft + rPx + spanW * ((col + 0.5f) / cols)
            val startY = (innerTop + rPx + row * (rPx * 2.2f)).coerceAtMost(innerBottom - rPx)
            val initials = m.displayName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
                .take(2).mapNotNull { it.firstOrNull()?.uppercaseChar() }.joinToString("")
                .ifEmpty { "?" }
            JarBall(
                x = startX,
                y = startY,
                vx = if (idx % 2 == 0) 28f else -28f,
                vy = 0f,
                radius = rPx,
                color = avatarColors[idx % avatarColors.size],
                initials = initials
            )
        }
        list
    }

    var frameTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(balls) {
        if (balls.isEmpty()) return@LaunchedEffect
        var lastNs = 0L
        var elapsedSec = 0f
        while (true) {
            withFrameNanos { nowNs ->
                if (lastNs != 0L) {
                    val dt = ((nowNs - lastNs) / 1_000_000_000f).coerceIn(0.001f, 0.032f)
                    elapsedSec += dt

                    balls.forEachIndexed { idx, b ->
                        // Gentle gravity + subtle continuous horizontal drift
                        b.vy += 170f * dt
                        b.vx += sin(elapsedSec * 1.6f + idx * 1.9f) * 32f * dt
                        b.vx *= 0.988f
                        b.vy *= 0.988f
                        b.x += b.vx * dt
                        b.y += b.vy * dt
                    }

                    // Iterative solver: hard ball-ball separation + hard jar boundaries
                    repeat(4) {
                        for (i in balls.indices) {
                            for (j in i + 1 until balls.size) {
                                val a = balls[i]
                                val b = balls[j]
                                val dx = b.x - a.x
                                val dy = b.y - a.y
                                val dist = hypot(dx, dy)
                                val minDist = a.radius + b.radius + 1.5f
                                if (dist < minDist) {
                                    val nx = if (dist > 0.001f) dx / dist else 1f
                                    val ny = if (dist > 0.001f) dy / dist else 0f
                                    val overlap = (minDist - dist) * 0.5f
                                    a.x -= nx * overlap
                                    a.y -= ny * overlap
                                    b.x += nx * overlap
                                    b.y += ny * overlap

                                    val rvx = b.vx - a.vx
                                    val rvy = b.vy - a.vy
                                    val velAlongNormal = rvx * nx + rvy * ny
                                    if (velAlongNormal < 0f) {
                                        val impulse = -velAlongNormal * 0.65f
                                        a.vx -= nx * impulse
                                        a.vy -= ny * impulse
                                        b.vx += nx * impulse
                                        b.vy += ny * impulse
                                    }
                                }
                            }
                        }

                        for (b in balls) {
                            val r = b.radius
                            val minX = innerLeft + r
                            val maxX = innerRight - r
                            val minY = innerTop + r
                            val maxY = innerBottom - r
                            if (b.x < minX) {
                                b.x = minX
                                if (b.vx < 0f) b.vx = -b.vx * 0.55f
                            } else if (b.x > maxX) {
                                b.x = maxX
                                if (b.vx > 0f) b.vx = -b.vx * 0.55f
                            }
                            if (b.y < minY) {
                                b.y = minY
                                if (b.vy < 0f) b.vy = -b.vy * 0.55f
                            } else if (b.y > maxY) {
                                b.y = maxY
                                if (b.vy > 0f) b.vy = -b.vy * 0.45f
                            }

                            // Keep balls inside rounded bottom-left & bottom-right corners
                            val cornerCy = bodyBottom - cornerR
                            if (b.y > cornerCy) {
                                val cornerLeftCx = bodyLeft + cornerR
                                val cornerRightCx = bodyRight - cornerR
                                val maxCornerDist = (cornerR - strokePx * 0.6f - r).coerceAtLeast(1f)
                                if (b.x < cornerLeftCx) {
                                    val dx = b.x - cornerLeftCx
                                    val dy = b.y - cornerCy
                                    val d = hypot(dx, dy)
                                    if (d > maxCornerDist && d > 0.001f) {
                                        b.x = cornerLeftCx + (dx / d) * maxCornerDist
                                        b.y = cornerCy + (dy / d) * maxCornerDist
                                    }
                                } else if (b.x > cornerRightCx) {
                                    val dx = b.x - cornerRightCx
                                    val dy = b.y - cornerCy
                                    val d = hypot(dx, dy)
                                    if (d > maxCornerDist && d > 0.001f) {
                                        b.x = cornerRightCx + (dx / d) * maxCornerDist
                                        b.y = cornerCy + (dy / d) * maxCornerDist
                                    }
                                }
                            }
                        }
                    }

                    frameTick++
                }
                lastNs = nowNs
            }
        }
    }

    val textPaint = remember(density) {
        android.graphics.Paint().apply {
            isAntiAlias = true
            color = InkBlack.toArgb()
            textAlign = android.graphics.Paint.Align.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            textSize = with(density) { 9.sp.toPx() }
        }
    }

    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (memberInitials.isNotEmpty()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy((-8).dp)
            ) {
                memberInitials.forEachIndexed { idx, initials ->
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
                if (members.size > 4) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(CardSurface)
                            .border(1.5.dp, InkBlack, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("+${members.size - 4}", fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, color = InkBlack)
                    }
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
        ) {
            Text(
                text = "${usedMinutes}m\nused",
                style = MaterialTheme.typography.labelMedium,
                fontSize = 11.sp,
                color = MutedInk,
                lineHeight = 14.sp,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(10.dp))

            Canvas(modifier = Modifier.size(width = jarWidthDp, height = jarHeightDp)) {
                // Read frameTick so Canvas invalidates each physics step
                frameTick.let {}

                val jarBodyPath = Path().apply {
                    moveTo(lidLeft + jarW * 0.04f, neckTop)
                    lineTo(lidLeft + lidW - jarW * 0.04f, neckTop)
                    cubicTo(
                        lidLeft + lidW - jarW * 0.02f, shoulderY * 0.85f,
                        bodyRight, shoulderY * 0.90f,
                        bodyRight, shoulderY + cornerR * 0.4f
                    )
                    lineTo(bodyRight, bodyBottom - cornerR)
                    arcTo(
                        rect = Rect(bodyRight - cornerR * 2, bodyBottom - cornerR * 2, bodyRight, bodyBottom),
                        startAngleDegrees = 0f,
                        sweepAngleDegrees = 90f,
                        forceMoveTo = false
                    )
                    lineTo(bodyLeft + cornerR, bodyBottom)
                    arcTo(
                        rect = Rect(bodyLeft, bodyBottom - cornerR * 2, bodyLeft + cornerR * 2, bodyBottom),
                        startAngleDegrees = 90f,
                        sweepAngleDegrees = 90f,
                        forceMoveTo = false
                    )
                    lineTo(bodyLeft, shoulderY + cornerR * 0.4f)
                    cubicTo(
                        bodyLeft, shoulderY * 0.90f,
                        lidLeft + jarW * 0.02f, shoulderY * 0.85f,
                        lidLeft + jarW * 0.04f, neckTop
                    )
                    close()
                }

                drawPath(path = jarBodyPath, color = CreamBackground)

                clipPath(jarBodyPath) {
                    for (b in balls) {
                        val center = Offset(b.x, b.y)
                        drawCircle(color = b.color, radius = b.radius, center = center)
                        drawCircle(
                            color = InkBlack,
                            radius = b.radius,
                            center = center,
                            style = Stroke(width = 1.8.dp.toPx())
                        )
                        val textY = b.y - (textPaint.descent() + textPaint.ascent()) / 2f
                        drawContext.canvas.nativeCanvas.drawText(b.initials, b.x, textY, textPaint)
                    }
                }

                drawPath(path = jarBodyPath, color = InkBlack, style = Stroke(width = strokePx))

                val lidRect = RoundRect(
                    left = lidLeft,
                    top = strokePx / 2f,
                    right = lidLeft + lidW,
                    bottom = lidH + strokePx / 2f,
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                )
                val lidPath = Path().apply { addRoundRect(lidRect) }
                drawPath(path = lidPath, color = SunshineYellow)
                drawPath(path = lidPath, color = InkBlack, style = Stroke(width = strokePx))
            }

            Spacer(Modifier.width(10.dp))
            val totalPoolLabel = if (dailyPoolMinutes >= 60 && dailyPoolMinutes % 60 == 0) {
                "${dailyPoolMinutes / 60}h\npool"
            } else {
                "${dailyPoolMinutes}m\npool"
            }
            Text(
                text = totalPoolLabel,
                style = MaterialTheme.typography.labelMedium,
                fontSize = 11.sp,
                color = MutedInk,
                lineHeight = 14.sp,
                textAlign = TextAlign.Start,
                modifier = Modifier.weight(1f)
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
            fontSize = 22.sp,
            fontWeight = FontWeight.ExtraBold,
            color = InkBlack,
            modifier = Modifier.padding(horizontal = 6.dp).offset(y = (-8).dp)
        )
        TimeBox(value = "%02d".format(minutes), unit = "Minutes")
        Text(
            text = ":",
            fontSize = 22.sp,
            fontWeight = FontWeight.ExtraBold,
            color = InkBlack,
            modifier = Modifier.padding(horizontal = 6.dp).offset(y = (-8).dp)
        )
        TimeBox(value = "%02d".format(seconds), unit = "Seconds")
    }
}

@Composable
private fun TimeBox(value: String, unit: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(width = 58.dp, height = 52.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(CreamBackground)
                .border(2.dp, InkBlack, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                fontSize = 22.sp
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
        GroupPoolDashboardScreen(
            groupName = "Weekend Crew",
            friendCount = 5,
            dailyPoolMinutes = 180,
            usedMinutes = 95,
            remainingSeconds = 5100,
            resetTimeLabel = "12:00 AM IST"
        )
    }
}
