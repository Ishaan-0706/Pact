package com.socialscreentime.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.socialscreentime.model.TrackingHealth

@Composable
fun NeoBrutalCard(
    modifier: Modifier = Modifier,
    backgroundColor: Color = CardSurface,
    cornerRadius: Dp = 18.dp,
    shadowOffset: Dp = 4.dp,
    borderWidth: Dp = 2.dp,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(modifier = modifier, propagateMinConstraints = true) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(x = shadowOffset, y = shadowOffset)
                .background(InkBlack, shape)
        )
        Box(
            modifier = Modifier
                .clip(shape)
                .background(backgroundColor, shape)
                .border(borderWidth, InkBlack, shape)
                .padding(contentPadding),
            content = content
        )
    }
}

@Composable
fun NeoBrutalButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    backgroundColor: Color = SunshineYellow,
    shape: Shape = RoundedCornerShape(50),
    shadowOffset: Dp = 3.dp
) {
    Box(modifier = modifier, propagateMinConstraints = true) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(x = shadowOffset, y = shadowOffset)
                .background(InkBlack, shape)
        )
        Box(
            modifier = Modifier
                .clip(shape)
                .background(backgroundColor, shape)
                .border(2.dp, InkBlack, shape)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 24.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                color = InkBlack,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 14.sp
            )
        }
    }
}

@Composable
fun NeoBrutalIconCircleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    backgroundColor: Color = SunshineYellow,
    size: Dp = 48.dp,
    content: @Composable BoxScope.() -> Unit
) {
    Box(modifier = modifier.size(size)) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(x = 2.dp, y = 2.dp)
                .background(InkBlack, CircleShape)
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(CircleShape)
                .background(backgroundColor, CircleShape)
                .border(2.dp, InkBlack, CircleShape)
                .clickable(role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
            content = content
        )
    }
}

@Composable
fun NeoBrutalPill(
    text: String,
    backgroundColor: Color,
    modifier: Modifier = Modifier,
    leadingDotColor: Color? = null
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(backgroundColor)
            .border(1.5.dp, InkBlack, RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingDotColor != null) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(leadingDotColor, CircleShape)
                    .border(1.dp, InkBlack, CircleShape)
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = text,
            color = InkBlack,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp
        )
    }
}

@Composable
fun TrackingHealthPill(
    health: TrackingHealth,
    modifier: Modifier = Modifier
) {
    val (label, bg) = when (health) {
        TrackingHealth.ACTIVE -> "Tracking Active" to SoftCyan
        TrackingHealth.DELAYED -> "Sync Delayed" to SunshineYellow
        TrackingHealth.PERMISSION_REVOKED -> "Permission Revoked" to CoralRed
        TrackingHealth.UNAVAILABLE -> "Overlay Needed" to SoftGrayPill
        TrackingHealth.EXHAUSTED -> "Pool Empty" to CoralRed
    }
    val isAlert = health == TrackingHealth.PERMISSION_REVOKED || health == TrackingHealth.EXHAUSTED
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(1.5.dp, InkBlack, RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (isAlert) Icons.Default.Warning else Icons.Default.Bolt,
            contentDescription = label,
            tint = InkBlack,
            modifier = Modifier.size(13.dp)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            color = InkBlack,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            maxLines = 1,
            softWrap = false
        )
    }
}

fun formatGroupSubtitle(friendCount: Int, dailyPoolMinutes: Int): String {
    val friendsLabel = if (friendCount == 1) "1 friend" else "$friendCount friends"
    val poolLabel = if (dailyPoolMinutes >= 60 && dailyPoolMinutes % 60 == 0) {
        "${dailyPoolMinutes / 60}h pool"
    } else {
        "${dailyPoolMinutes}m pool"
    }
    return "$friendsLabel · $poolLabel"
}

@Composable
fun GroupHeader(
    groupName: String,
    subtitle: String,
    health: TrackingHealth,
    onEditClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val initials = groupName
        .trim()
        .split(Regex("\\s+"))
        .filter { it.isNotEmpty() }
        .take(2)
        .mapNotNull { it.firstOrNull()?.uppercaseChar() }
        .joinToString("")
        .ifEmpty { "P" }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(CardSurface)
                    .border(2.dp, InkBlack, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = initials,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp,
                    color = InkBlack
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = groupName.ifBlank { "No Pact" },
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 17.sp,
                    color = InkBlack,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = MutedInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(10.dp))
            NeoBrutalIconCircleButton(onClick = onEditClick, size = 48.dp) {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "Edit Pact",
                    tint = InkBlack,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        TrackingHealthPill(health = health)
    }
}
