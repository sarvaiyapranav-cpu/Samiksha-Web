package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.CategoryTrendUi
import com.example.ui.TrendDataPoint
import com.example.ui.theme.LocalIsWarmDark
import com.example.ui.theme.PlayfairDisplayFontFamily
import com.example.ui.theme.adaptiveInkColor
import com.example.util.JournalDate
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MultiCategoryLineChartCard(
    periodDates: List<JournalDate>,
    categoryTrends: List<CategoryTrendUi>,
    hiddenCategoryIds: Set<String>,
    onToggleCategory: (String) -> Unit,
    onShowAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsWarmDark.current
    val visibleTrends = remember(categoryTrends, hiddenCategoryIds) {
        categoryTrends.filter { it.category.id !in hiddenCategoryIds }
    }
    var inspectedIndex by remember(periodDates) { mutableStateOf<Int?>(null) }

    val hasAnyLoggedPoint = remember(visibleTrends) {
        visibleTrends.any { trend -> trend.points.any { it.score != null } }
    }

    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val ruleColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
    val surfaceColor = MaterialTheme.colorScheme.surface

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.trends_multi_chart_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.trends_multi_chart_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Filter chips row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val allVisible = hiddenCategoryIds.isEmpty()
                FilterChip(
                    selected = allVisible,
                    onClick = onShowAll,
                    label = { Text(stringResource(R.string.trends_filter_all)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier.testTag("chart_filter_all")
                )

                categoryTrends.forEach { trend ->
                    val isVisible = trend.category.id !in hiddenCategoryIds
                    val inkColor = adaptiveInkColor(trend.category.colorHex, isDark)
                    FilterChip(
                        selected = isVisible,
                        onClick = { onToggleCategory(trend.category.id) },
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(if (isVisible) inkColor else inkColor.copy(alpha = 0.35f))
                            )
                        },
                        label = { Text(trend.category.name) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = inkColor.copy(alpha = if (isDark) 0.22f else 0.14f),
                            selectedLabelColor = MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier.testTag("chart_filter_${trend.category.id}")
                    )
                }
            }

            // Interactive inspection callout
            AnimatedVisibility(visible = inspectedIndex != null && periodDates.isNotEmpty()) {
                val idx = inspectedIndex?.coerceIn(0, periodDates.lastIndex) ?: 0
                val inspectedDate = periodDates[idx]
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("chart_inspection_callout")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = inspectedDate.fullEditorialDate(),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            IconButton(
                                onClick = { inspectedIndex = null },
                                modifier = Modifier.testTag("dismiss_inspection_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.action_close),
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            visibleTrends.forEach { trend ->
                                val score = trend.points.getOrNull(idx)?.score
                                val inkColor = adaptiveInkColor(trend.category.colorHex, isDark)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(inkColor)
                                    )
                                    Text(
                                        text = trend.category.name,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = score?.toString() ?: "—",
                                        fontFamily = PlayfairDisplayFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 15.sp,
                                        color = if (score != null) inkColor else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Chart area
            if (!hasAnyLoggedPoint) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.55f))
                        .padding(16.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.trends_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.trends_empty_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    // Y-axis editorial scale labels (10, 7, 4, 1)
                    Column(
                        modifier = Modifier
                            .width(24.dp)
                            .height(188.dp)
                            .padding(vertical = 6.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.End
                    ) {
                        listOf("10", "7", "4", "1").forEach { label ->
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(188.dp)
                                .pointerInput(periodDates) {
                                    if (periodDates.isEmpty()) return@pointerInput
                                    fun updateIndex(x: Float) {
                                        val pad = 12.dp.toPx()
                                        val usable = (size.width - pad * 2f).coerceAtLeast(1f)
                                        val ratio = ((x - pad) / usable).coerceIn(0f, 1f)
                                        val idx = (ratio * (periodDates.size - 1).coerceAtLeast(1))
                                            .roundToInt()
                                            .coerceIn(0, periodDates.lastIndex)
                                        inspectedIndex = idx
                                    }
                                    detectTapGestures { offset ->
                                        updateIndex(offset.x)
                                    }
                                }
                                .pointerInput(periodDates) {
                                    if (periodDates.isEmpty()) return@pointerInput
                                    fun updateIndex(x: Float) {
                                        val pad = 12.dp.toPx()
                                        val usable = (size.width - pad * 2f).coerceAtLeast(1f)
                                        val ratio = ((x - pad) / usable).coerceIn(0f, 1f)
                                        val idx = (ratio * (periodDates.size - 1).coerceAtLeast(1))
                                            .roundToInt()
                                            .coerceIn(0, periodDates.lastIndex)
                                        inspectedIndex = idx
                                    }
                                    detectHorizontalDragGestures { change, _ ->
                                        change.consume()
                                        updateIndex(change.position.x)
                                    }
                                }
                                .testTag("multi_category_chart_canvas")
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val count = periodDates.size
                                if (count == 0) return@Canvas

                                val horizontalPad = 12.dp.toPx()
                                val topPad = 10.dp.toPx()
                                val bottomPad = 10.dp.toPx()
                                val chartWidth = (size.width - horizontalPad * 2f).coerceAtLeast(1f)
                                val chartHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)

                                fun xForIndex(i: Int): Float {
                                    return if (count <= 1) {
                                        horizontalPad + chartWidth / 2f
                                    } else {
                                        horizontalPad + (i.toFloat() / (count - 1).toFloat()) * chartWidth
                                    }
                                }

                                fun yForScore(score: Int): Float {
                                    val normalized = (score - 1).toFloat() / 9f
                                    return topPad + chartHeight * (1f - normalized)
                                }

                                // Horizontal dashed guidelines at 1, 4, 7, 10
                                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                                listOf(1, 4, 7, 10).forEach { level ->
                                    val y = yForScore(level)
                                    drawLine(
                                        color = gridColor,
                                        start = Offset(horizontalPad, y),
                                        end = Offset(size.width - horizontalPad, y),
                                        strokeWidth = 1.dp.toPx(),
                                        pathEffect = if (level == 1) null else dashEffect
                                    )
                                }

                                // Vertical inspection hairline
                                inspectedIndex?.let { idx ->
                                    if (idx in 0 until count) {
                                        val x = xForIndex(idx)
                                        drawLine(
                                            color = ruleColor,
                                            start = Offset(x, topPad),
                                            end = Offset(x, size.height - bottomPad),
                                            strokeWidth = 1.5.dp.toPx()
                                        )
                                    }
                                }

                                // Draw each visible category series
                                visibleTrends.forEach { trend ->
                                    val inkColor = adaptiveInkColor(trend.category.colorHex, isDark)
                                    val loggedOffsets = mutableListOf<Pair<Int, Offset>>()
                                    trend.points.forEachIndexed { idx, pt ->
                                        val s = pt.score
                                        if (s != null) {
                                            loggedOffsets.add(idx to Offset(xForIndex(idx), yForScore(s)))
                                        }
                                    }

                                    if (loggedOffsets.size >= 2) {
                                        val linePath = Path().apply {
                                            moveTo(loggedOffsets.first().second.x, loggedOffsets.first().second.y)
                                            for (k in 1 until loggedOffsets.size) {
                                                val prev = loggedOffsets[k - 1].second
                                                val curr = loggedOffsets[k].second
                                                val midX = (prev.x + curr.x) / 2f
                                                cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                                            }
                                        }
                                        drawPath(
                                            path = linePath,
                                            color = inkColor,
                                            style = Stroke(
                                                width = 2.4.dp.toPx(),
                                                cap = StrokeCap.Round,
                                                join = StrokeJoin.Round
                                            )
                                        )
                                    }

                                    val showAllDots = count <= 10
                                    loggedOffsets.forEach { (idx, offset) ->
                                        val isInspected = inspectedIndex == idx
                                        if (isInspected) {
                                            drawCircle(
                                                color = surfaceColor,
                                                radius = 6.5.dp.toPx(),
                                                center = offset
                                            )
                                            drawCircle(
                                                color = inkColor,
                                                radius = 5.dp.toPx(),
                                                center = offset
                                            )
                                        } else if (showAllDots || loggedOffsets.size == 1) {
                                            drawCircle(
                                                color = surfaceColor,
                                                radius = 4.2.dp.toPx(),
                                                center = offset
                                            )
                                            drawCircle(
                                                color = inkColor,
                                                radius = 3.dp.toPx(),
                                                center = offset
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // X-axis labels
                        val axisIndices = remember(periodDates) {
                            when {
                                periodDates.isEmpty() -> emptyList()
                                periodDates.size <= 7 -> periodDates.indices.toList()
                                else -> {
                                    val last = periodDates.lastIndex
                                    listOf(0, last / 4, last / 2, (last * 3) / 4, last).distinct()
                                }
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            axisIndices.forEach { idx ->
                                val d = periodDates[idx]
                                val label = if (periodDates.size <= 7) {
                                    d.shortDayOfWeek()
                                } else {
                                    d.compactAxisLabel()
                                }
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (inspectedIndex == idx) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CategorySparklineCanvas(
    points: List<TrendDataPoint>,
    colorHex: String,
    modifier: Modifier = Modifier,
    showDots: Boolean = true
) {
    val isDark = LocalIsWarmDark.current
    val inkColor = adaptiveInkColor(colorHex, isDark)
    val baselineColor = MaterialTheme.colorScheme.outlineVariant
    val surfaceColor = MaterialTheme.colorScheme.surface

    Canvas(modifier = modifier) {
        val count = points.size
        if (count == 0) return@Canvas

        val padX = 6.dp.toPx()
        val padY = 8.dp.toPx()
        val width = (size.width - padX * 2f).coerceAtLeast(1f)
        val height = (size.height - padY * 2f).coerceAtLeast(1f)

        // Subtle baseline
        drawLine(
            color = baselineColor,
            start = Offset(padX, size.height - padY),
            end = Offset(size.width - padX, size.height - padY),
            strokeWidth = 1.dp.toPx()
        )

        fun xFor(i: Int): Float = if (count <= 1) {
            padX + width / 2f
        } else {
            padX + (i.toFloat() / (count - 1).toFloat()) * width
        }

        fun yFor(score: Int): Float {
            val norm = (score - 1).toFloat() / 9f
            return padY + height * (1f - norm)
        }

        val logged = points.mapIndexedNotNull { idx, pt ->
            pt.score?.let { Offset(xFor(idx), yFor(it)) }
        }

        if (logged.isEmpty()) return@Canvas

        if (logged.size >= 2) {
            val linePath = Path().apply {
                moveTo(logged.first().x, logged.first().y)
                for (i in 1 until logged.size) {
                    val prev = logged[i - 1]
                    val curr = logged[i]
                    val midX = (prev.x + curr.x) / 2f
                    cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                }
            }

            val areaPath = Path().apply {
                addPath(linePath)
                lineTo(logged.last().x, size.height - padY)
                lineTo(logged.first().x, size.height - padY)
                close()
            }

            drawPath(
                path = areaPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        inkColor.copy(alpha = if (isDark) 0.30f else 0.22f),
                        Color.Transparent
                    ),
                    startY = padY,
                    endY = size.height - padY
                )
            )

            drawPath(
                path = linePath,
                color = inkColor,
                style = Stroke(
                    width = 2.2.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }

        if (showDots && (count <= 10 || logged.size == 1)) {
            logged.forEach { offset ->
                drawCircle(
                    color = surfaceColor,
                    radius = 3.8.dp.toPx(),
                    center = offset
                )
                drawCircle(
                    color = inkColor,
                    radius = 2.7.dp.toPx(),
                    center = offset
                )
            }
        }
    }
}
