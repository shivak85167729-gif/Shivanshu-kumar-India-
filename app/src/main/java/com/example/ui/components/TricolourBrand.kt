package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AshokaNavy
import com.example.ui.theme.IndiaGreenBrand
import com.example.ui.theme.SaffronBrand
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun TricolourAccentStrip(
    modifier: Modifier = Modifier,
    height: Dp = 3.dp
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(SaffronBrand)
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(Color.White)
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(IndiaGreenBrand)
        )
    }
}

@Composable
fun IaioChakraAvatar(
    modifier: Modifier = Modifier,
    size: Dp = 32.dp
) {
    val ringBrush = Brush.sweepGradient(
        colors = listOf(
            SaffronBrand,
            Color.White,
            IndiaGreenBrand,
            SaffronBrand
        )
    )
    val spokeColor = MaterialTheme.colorScheme.onPrimaryContainer

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(AshokaNavy),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size * 0.78f)) {
            val radius = this.size.minDimension / 2f
            val center = Offset(this.size.width / 2f, this.size.height / 2f)

            drawCircle(
                brush = ringBrush,
                radius = radius - 1.5.dp.toPx(),
                center = center,
                style = Stroke(width = 2.dp.toPx())
            )

            // 12 crisp spokes inspired by the Ashoka Chakra + AI spark hub
            val innerR = radius * 0.25f
            val outerR = radius * 0.72f
            for (i in 0 until 12) {
                val angle = Math.toRadians((i * 30).toDouble())
                val start = Offset(
                    x = center.x + (innerR * cos(angle)).toFloat(),
                    y = center.y + (innerR * sin(angle)).toFloat()
                )
                val end = Offset(
                    x = center.x + (outerR * cos(angle)).toFloat(),
                    y = center.y + (outerR * sin(angle)).toFloat()
                )
                drawLine(
                    color = Color.White.copy(alpha = 0.9f),
                    start = start,
                    end = end,
                    strokeWidth = 1.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            drawCircle(
                color = SaffronBrand,
                radius = radius * 0.16f,
                center = center
            )
            drawCircle(
                color = Color.White,
                radius = radius * 0.08f,
                center = center
            )
        }
    }
}
