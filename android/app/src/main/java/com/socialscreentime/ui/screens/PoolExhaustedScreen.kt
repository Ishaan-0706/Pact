package com.socialscreentime.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.socialscreentime.ui.theme.CardSurface
import com.socialscreentime.ui.theme.CoralRed
import com.socialscreentime.ui.theme.CreamBackground
import com.socialscreentime.ui.theme.InkBlack
import com.socialscreentime.ui.theme.MintGreen
import com.socialscreentime.ui.theme.NeoBrutalButton
import com.socialscreentime.ui.theme.SocialScreentimeTheme
import com.socialscreentime.ui.theme.SoftCyan
import com.socialscreentime.ui.theme.SunshineYellow

@Composable
fun PoolExhaustedScreen(
    usedMinutes: Int = 0,
    dailyPoolMinutes: Int = 0,
    resetTimeLabel: String = "12:00 AM",
    onViewGroupPool: () -> Unit = {}
) {
    Scaffold(containerColor = CreamBackground) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Memphis-editorial geometric accents kept clear of the center text area
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = 2.dp.toPx()

                // Top-left yellow grid square
                val gridLeft = size.width * 0.06f
                val gridTop = size.height * 0.05f
                val gridSize = 68.dp.toPx()
                drawRect(color = SunshineYellow, topLeft = Offset(gridLeft, gridTop), size = Size(gridSize, gridSize))
                drawRect(color = InkBlack, topLeft = Offset(gridLeft, gridTop), size = Size(gridSize, gridSize), style = Stroke(stroke))
                for (i in 1..3) {
                    val offset = gridSize * (i / 4f)
                    drawLine(InkBlack, Offset(gridLeft + offset, gridTop), Offset(gridLeft + offset, gridTop + gridSize), 1.dp.toPx())
                    drawLine(InkBlack, Offset(gridLeft, gridTop + offset), Offset(gridLeft + gridSize, gridTop + offset), 1.dp.toPx())
                }

                // Top-center mint square
                val mintLeft = size.width * 0.44f
                val mintTop = size.height * 0.04f
                val mintSize = 64.dp.toPx()
                drawRect(color = MintGreen, topLeft = Offset(mintLeft, mintTop), size = Size(mintSize, mintSize))
                drawRect(color = InkBlack, topLeft = Offset(mintLeft, mintTop), size = Size(mintSize, mintSize), style = Stroke(stroke))

                // Top-right coral plus
                val plusCenter = Offset(size.width * 0.86f, size.height * 0.09f)
                val plusArm = 12.dp.toPx()
                drawLine(CoralRed, Offset(plusCenter.x - plusArm, plusCenter.y), Offset(plusCenter.x + plusArm, plusCenter.y), 3.dp.toPx())
                drawLine(CoralRed, Offset(plusCenter.x, plusCenter.y - plusArm), Offset(plusCenter.x, plusCenter.y + plusArm), 3.dp.toPx())

                // Bottom-left cyan half-circle & bottom-right coral half-circle
                drawArc(
                    color = SoftCyan,
                    startAngle = 90f,
                    sweepAngle = 180f,
                    useCenter = true,
                    topLeft = Offset(size.width * 0.08f, size.height * 0.86f),
                    size = Size(36.dp.toPx(), 36.dp.toPx())
                )
                drawArc(
                    color = CoralRed,
                    startAngle = 270f,
                    sweepAngle = 180f,
                    useCenter = true,
                    topLeft = Offset(size.width * 0.78f, size.height * 0.82f),
                    size = Size(44.dp.toPx(), 44.dp.toPx())
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 28.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(CardSurface)
                        .border(2.dp, InkBlack, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.HourglassEmpty,
                        contentDescription = "Pool empty",
                        tint = InkBlack,
                        modifier = Modifier.size(34.dp)
                    )
                }

                Spacer(Modifier.height(20.dp))

                Text(
                    text = buildAnnotatedString {
                        append("Group pool is\n")
                        withStyle(SpanStyle(color = CoralRed)) {
                            append("empty")
                        }
                        append(" for today!")
                    },
                    style = MaterialTheme.typography.headlineLarge,
                    fontSize = 26.sp,
                    lineHeight = 30.sp,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(10.dp))

                Text(
                    text = "$usedMinutes / $dailyPoolMinutes min used · Resets at $resetTimeLabel",
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(24.dp))

                NeoBrutalButton(
                    text = "View Group Pool",
                    onClick = onViewGroupPool
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun PoolExhaustedPreview() {
    SocialScreentimeTheme {
        PoolExhaustedScreen(usedMinutes = 180, dailyPoolMinutes = 180, resetTimeLabel = "12:00 AM IST")
    }
}
