package com.godrill.app.core.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * 类似 GitHub 贡献图的做题热力图（Canvas 自绘，FR-STAT-04 / §9.7）。
 * 5 档颜色：0、1–5、6–15、16–30、>30。
 */
@Composable
fun ContributionHeatmap(
    dailyCounts: Map<Long, Int>,
    todayLogicalDay: Long,
    weeks: Int = 26,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()
    LaunchedEffect(weeks) {
        scrollState.scrollTo(scrollState.maxValue)
    }

    val emptyColor = MaterialTheme.colorScheme.surfaceVariant
    val primary = MaterialTheme.colorScheme.primary
    val level1 = primary.copy(alpha = 0.25f)
    val level2 = primary.copy(alpha = 0.50f)
    val level3 = primary.copy(alpha = 0.75f)
    val level4 = primary

    val cellSizeDp = 12.dp
    val gapDp = 3.dp
    val totalWidth = (cellSizeDp + gapDp) * weeks
    val totalHeight = (cellSizeDp + gapDp) * 7

    val totalDays = weeks * 7
    val startDay = todayLogicalDay - totalDays + 1

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState),
    ) {
        Canvas(
            modifier = Modifier
                .width(totalWidth)
                .height(totalHeight),
        ) {
            val cellPx = cellSizeDp.toPx()
            val gapPx = gapDp.toPx()
            val radius = CornerRadius(2.dp.toPx(), 2.dp.toPx())

            for (week in 0 until weeks) {
                for (dayOfWeek in 0 until 7) {
                    val day = startDay + week * 7L + dayOfWeek
                    val count = dailyCounts[day] ?: 0
                    val color = when {
                        count <= 0 -> emptyColor
                        count <= 5 -> level1
                        count <= 15 -> level2
                        count <= 30 -> level3
                        else -> level4
                    }
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(week * (cellPx + gapPx), dayOfWeek * (cellPx + gapPx)),
                        size = Size(cellPx, cellPx),
                        cornerRadius = radius,
                    )
                }
            }
        }
    }
}

/**
 * 三段式掌握度进度条（已掌握 / 学习中 / 未学，Canvas 自绘，FR-STAT-02）。
 */
@Composable
fun MasteryProgressBar(
    mastered: Int,
    learning: Int,
    unlearned: Int,
    modifier: Modifier = Modifier,
) {
    val total = (mastered + learning + unlearned).coerceAtLeast(1)
    val masteredColor = Color(0xFF2E7D32)
    val learningColor = MaterialTheme.colorScheme.primary
    val unlearnedColor = MaterialTheme.colorScheme.surfaceVariant

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(8.dp),
    ) {
        val w = size.width
        val h = size.height
        val r = CornerRadius(h / 2f, h / 2f)

        drawRoundRect(color = unlearnedColor, size = Size(w, h), cornerRadius = r)

        val learnedRatio = (mastered + learning).toFloat() / total
        if (learnedRatio > 0f) {
            drawRoundRect(
                color = learningColor,
                size = Size(w * learnedRatio, h),
                cornerRadius = r,
            )
        }

        val masteredRatio = mastered.toFloat() / total
        if (masteredRatio > 0f) {
            drawRoundRect(
                color = masteredColor,
                size = Size(w * masteredRatio, h),
                cornerRadius = r,
            )
        }
    }
}
