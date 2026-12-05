package com.socialscreentime.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.socialscreentime.service.MonitoringSnapshot
import com.socialscreentime.ui.theme.CardSurface
import com.socialscreentime.ui.theme.CoralRed
import com.socialscreentime.ui.theme.CreamBackground
import com.socialscreentime.ui.theme.InkBlack
import com.socialscreentime.ui.theme.MintGreen
import com.socialscreentime.ui.theme.MutedInk
import com.socialscreentime.ui.theme.NeoBrutalButton
import com.socialscreentime.ui.theme.NeoBrutalCard
import com.socialscreentime.ui.theme.SoftCyan
import com.socialscreentime.ui.theme.SunshineYellow
import com.socialscreentime.ui.theme.TrackingHealthPill
import com.socialscreentime.ui.theme.WarmBorder

private val CharacterLabels = listOf(
    "Cat", "Frog", "Bear", "Bunny", "Bot", "Ghost", "Sun", "Owl"
)

@Composable
fun ProfileScreen(
    displayName: String,
    avatarIndex: Int,
    customAvatarPath: String?,
    snapshot: MonitoringSnapshot,
    hasUsageAccess: Boolean,
    hasOverlayAccess: Boolean,
    selectedTab: MainTab,
    onSelectTab: (MainTab) -> Unit,
    onSaveDisplayName: (String) -> Unit,
    onSelectCharacter: (Int) -> Unit,
    onUploadAvatarClick: () -> Unit,
    onOpenOnboarding: () -> Unit,
    onPreviewExhaustedOverlay: () -> Unit
) {
    var nameInput by remember(displayName) { mutableStateOf(displayName) }
    var savedBanner by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = CreamBackground,
        bottomBar = { SocialScreentimeBottomBar(selectedTab = selectedTab, onSelectTab = onSelectTab) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Profile",
                style = MaterialTheme.typography.headlineMedium,
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold
            )

            // Current profile card + editable name
            NeoBrutalCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ProfileAvatar(
                            avatarIndex = avatarIndex,
                            customAvatarPath = customAvatarPath,
                            size = 64.dp
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = displayName.ifBlank { "Set your name" },
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 18.sp,
                                color = InkBlack
                            )
                            Text(
                                text = if (customAvatarPath != null) "Custom photo" else CharacterLabels.getOrElse(avatarIndex.coerceIn(0, 7)) { "Cat" } + " avatar",
                                fontSize = 12.sp,
                                color = MutedInk
                            )
                        }
                    }

                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = {
                            nameInput = it
                            savedBanner = false
                        },
                        label = { Text("Display Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    NeoBrutalButton(
                        text = if (savedBanner) "Saved" else "Save Name",
                        onClick = {
                            val trimmed = nameInput.trim()
                            if (trimmed.isNotEmpty()) {
                                onSaveDisplayName(trimmed)
                                savedBanner = true
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Pact Streak card
            NeoBrutalCard(
                modifier = Modifier.fillMaxWidth(),
                backgroundColor = if (snapshot.streakDays > 0) SunshineYellow.copy(alpha = 0.28f) else CardSurface
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(if (snapshot.streakDays > 0) SunshineYellow else CreamBackground)
                            .border(2.dp, InkBlack, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocalFireDepartment,
                            contentDescription = "Pact streak",
                            tint = InkBlack,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (snapshot.isConfigured) {
                                val unit = if (snapshot.streakDays == 1) "day" else "days"
                                "Pact Streak: ${snapshot.streakDays} $unit"
                            } else {
                                "Pact Streak: --"
                            },
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp,
                            color = InkBlack
                        )
                        Text(
                            text = if (snapshot.isConfigured) {
                                "Keeping ${snapshot.groupName} under the Doomscroll Jar"
                            } else {
                                "Create or join a Pact to start a streak"
                            },
                            fontSize = 12.sp,
                            color = MutedInk
                        )
                    }
                }
            }

            // 8 Character Avatar Picker + File Upload
            NeoBrutalCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Choose Avatar",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp
                    )

                    for (row in 0..1) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            for (col in 0..3) {
                                val idx = row * 4 + col
                                val isSelected = customAvatarPath == null && avatarIndex == idx
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable(role = Role.Button) { onSelectCharacter(idx) }
                                        .padding(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(54.dp)
                                            .clip(CircleShape)
                                            .then(
                                                if (isSelected) Modifier.border(3.dp, InkBlack, CircleShape)
                                                else Modifier
                                            )
                                            .padding(if (isSelected) 3.dp else 0.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CharacterAvatar(index = idx, size = 48.dp)
                                    }
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = CharacterLabels[idx],
                                        fontSize = 10.sp,
                                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                        color = if (isSelected) InkBlack else MutedInk
                                    )
                                }
                            }
                        }
                    }

                    NeoBrutalButton(
                        text = "Upload Avatar Photo",
                        onClick = onUploadAvatarClick,
                        backgroundColor = SoftCyan,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Settings (including Health options)
            NeoBrutalCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Settings & Tracking Health",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp
                    )
                    TrackingHealthPill(health = snapshot.trackingHealth)
                    HorizontalDivider(color = WarmBorder, thickness = 1.dp)
                    Text("Monitor service running: ${snapshot.isServiceRunning}", color = InkBlack, fontSize = 13.sp)
                    Text("Instagram foregrounded: ${snapshot.isInstagramForeground}", color = InkBlack, fontSize = 13.sp)
                    Text("Usage Access granted: $hasUsageAccess", color = MutedInk, fontSize = 13.sp)
                    Text("Display Over Apps granted: $hasOverlayAccess", color = MutedInk, fontSize = 13.sp)
                    Text("Pending offline events: ${snapshot.pendingEventsCount}", color = MutedInk, fontSize = 13.sp)

                    Spacer(Modifier.height(4.dp))
                    NeoBrutalButton(
                        text = "Review Permissions",
                        onClick = onOpenOnboarding,
                        modifier = Modifier.fillMaxWidth()
                    )
                    NeoBrutalButton(
                        text = "Preview Pool Exhausted Overlay",
                        onClick = onPreviewExhaustedOverlay,
                        backgroundColor = CardSurface,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
fun ProfileAvatar(
    avatarIndex: Int,
    customAvatarPath: String?,
    size: Dp,
    modifier: Modifier = Modifier
) {
    val bitmap = remember(customAvatarPath) {
        customAvatarPath?.let { path ->
            runCatching { BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull()
        }
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = "Profile avatar",
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .border(2.dp, InkBlack, CircleShape)
        )
    } else {
        CharacterAvatar(index = avatarIndex.coerceIn(0, 7), size = size, modifier = modifier)
    }
}

@Composable
fun CharacterAvatar(
    index: Int,
    size: Dp,
    modifier: Modifier = Modifier
) {
    val bgColors = listOf(
        SunshineYellow, SoftCyan, CoralRed, MintGreen,
        SoftCyan, SunshineYellow, MintGreen, CoralRed
    )
    val bg = bgColors[index.coerceIn(0, 7)]

    Canvas(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(bg, CircleShape)
            .border(2.dp, InkBlack, CircleShape)
    ) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = (w * 0.055f).coerceAtLeast(1.5.dp.toPx()))
        val eyeR = w * 0.06f

        when (index.coerceIn(0, 7)) {
            0 -> { // Cat: pointy ears + whiskers
                val ears = Path().apply {
                    moveTo(w * 0.24f, h * 0.42f)
                    lineTo(w * 0.28f, h * 0.18f)
                    lineTo(w * 0.42f, h * 0.34f)
                    moveTo(w * 0.76f, h * 0.42f)
                    lineTo(w * 0.72f, h * 0.18f)
                    lineTo(w * 0.58f, h * 0.34f)
                }
                drawPath(ears, InkBlack, style = stroke)
                drawCircle(InkBlack, eyeR, Offset(w * 0.38f, h * 0.50f))
                drawCircle(InkBlack, eyeR, Offset(w * 0.62f, h * 0.50f))
                drawCircle(CoralRed, w * 0.05f, Offset(w * 0.50f, h * 0.60f))
            }
            1 -> { // Frog: top eye bumps + wide smile
                drawCircle(CardSurface, w * 0.14f, Offset(w * 0.34f, h * 0.34f))
                drawCircle(CardSurface, w * 0.14f, Offset(w * 0.66f, h * 0.34f))
                drawCircle(InkBlack, w * 0.14f, Offset(w * 0.34f, h * 0.34f), style = stroke)
                drawCircle(InkBlack, w * 0.14f, Offset(w * 0.66f, h * 0.34f), style = stroke)
                drawCircle(InkBlack, eyeR * 0.9f, Offset(w * 0.34f, h * 0.34f))
                drawCircle(InkBlack, eyeR * 0.9f, Offset(w * 0.66f, h * 0.34f))
                drawArc(InkBlack, 15f, 150f, false, Offset(w * 0.30f, h * 0.48f), Size(w * 0.40f, h * 0.24f), style = stroke)
            }
            2 -> { // Bear: round ears + snout
                drawCircle(CardSurface, w * 0.13f, Offset(w * 0.26f, h * 0.28f))
                drawCircle(CardSurface, w * 0.13f, Offset(w * 0.74f, h * 0.28f))
                drawCircle(InkBlack, w * 0.13f, Offset(w * 0.26f, h * 0.28f), style = stroke)
                drawCircle(InkBlack, w * 0.13f, Offset(w * 0.74f, h * 0.28f), style = stroke)
                drawCircle(InkBlack, eyeR, Offset(w * 0.38f, h * 0.48f))
                drawCircle(InkBlack, eyeR, Offset(w * 0.62f, h * 0.48f))
                drawCircle(CardSurface, w * 0.16f, Offset(w * 0.50f, h * 0.65f))
                drawCircle(InkBlack, w * 0.06f, Offset(w * 0.50f, h * 0.61f))
            }
            3 -> { // Bunny: tall ears + cute smile
                drawOval(CardSurface, Offset(w * 0.28f, h * 0.12f), Size(w * 0.14f, h * 0.30f))
                drawOval(CardSurface, Offset(w * 0.58f, h * 0.12f), Size(w * 0.14f, h * 0.30f))
                drawOval(InkBlack, Offset(w * 0.28f, h * 0.12f), Size(w * 0.14f, h * 0.30f), style = stroke)
                drawOval(InkBlack, Offset(w * 0.58f, h * 0.12f), Size(w * 0.14f, h * 0.30f), style = stroke)
                drawCircle(InkBlack, eyeR, Offset(w * 0.38f, h * 0.56f))
                drawCircle(InkBlack, eyeR, Offset(w * 0.62f, h * 0.56f))
                drawCircle(CoralRed, w * 0.05f, Offset(w * 0.50f, h * 0.65f))
            }
            4 -> { // Bot: visor + antenna
                drawLine(InkBlack, Offset(w * 0.50f, h * 0.14f), Offset(w * 0.50f, h * 0.30f), strokeWidth = stroke.width)
                drawCircle(CoralRed, w * 0.06f, Offset(w * 0.50f, h * 0.14f))
                drawRoundRect(CardSurface, Offset(w * 0.24f, h * 0.34f), Size(w * 0.52f, h * 0.26f), CornerRadius(w * 0.08f))
                drawRoundRect(InkBlack, Offset(w * 0.24f, h * 0.34f), Size(w * 0.52f, h * 0.26f), CornerRadius(w * 0.08f), style = stroke)
                drawCircle(InkBlack, eyeR * 0.9f, Offset(w * 0.38f, h * 0.47f))
                drawCircle(InkBlack, eyeR * 0.9f, Offset(w * 0.62f, h * 0.47f))
                drawLine(InkBlack, Offset(w * 0.34f, h * 0.72f), Offset(w * 0.66f, h * 0.72f), strokeWidth = stroke.width)
            }
            5 -> { // Ghost: wavy sheet + wide eyes
                val ghost = Path().apply {
                    moveTo(w * 0.26f, h * 0.76f)
                    lineTo(w * 0.26f, h * 0.44f)
                    cubicTo(w * 0.26f, h * 0.20f, w * 0.74f, h * 0.20f, w * 0.74f, h * 0.44f)
                    lineTo(w * 0.74f, h * 0.76f)
                    lineTo(w * 0.62f, h * 0.68f)
                    lineTo(w * 0.50f, h * 0.76f)
                    lineTo(w * 0.38f, h * 0.68f)
                    close()
                }
                drawPath(ghost, CardSurface)
                drawPath(ghost, InkBlack, style = stroke)
                drawCircle(InkBlack, eyeR, Offset(w * 0.40f, h * 0.46f))
                drawCircle(InkBlack, eyeR, Offset(w * 0.60f, h * 0.46f))
            }
            6 -> { // Sun: cool shades + smile
                drawRoundRect(InkBlack, Offset(w * 0.22f, h * 0.38f), Size(w * 0.24f, h * 0.16f), CornerRadius(w * 0.05f))
                drawRoundRect(InkBlack, Offset(w * 0.54f, h * 0.38f), Size(w * 0.24f, h * 0.16f), CornerRadius(w * 0.05f))
                drawLine(InkBlack, Offset(w * 0.46f, h * 0.45f), Offset(w * 0.54f, h * 0.45f), strokeWidth = stroke.width)
                drawArc(InkBlack, 15f, 150f, false, Offset(w * 0.34f, h * 0.56f), Size(w * 0.32f, h * 0.18f), style = stroke)
            }
            else -> { // Owl: big round eyes + beak
                drawCircle(CardSurface, w * 0.16f, Offset(w * 0.34f, h * 0.46f))
                drawCircle(CardSurface, w * 0.16f, Offset(w * 0.66f, h * 0.46f))
                drawCircle(InkBlack, w * 0.16f, Offset(w * 0.34f, h * 0.46f), style = stroke)
                drawCircle(InkBlack, w * 0.16f, Offset(w * 0.66f, h * 0.46f), style = stroke)
                drawCircle(InkBlack, eyeR, Offset(w * 0.34f, h * 0.46f))
                drawCircle(InkBlack, eyeR, Offset(w * 0.66f, h * 0.46f))
                val beak = Path().apply {
                    moveTo(w * 0.44f, h * 0.56f)
                    lineTo(w * 0.56f, h * 0.56f)
                    lineTo(w * 0.50f, h * 0.68f)
                    close()
                }
                drawPath(beak, SunshineYellow)
                drawPath(beak, InkBlack, style = stroke)
            }
        }
    }
}
