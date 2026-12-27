package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.CategoryItemUi
import com.example.ui.CategoryTrendUi
import com.example.ui.SamikshaUiState
import com.example.ui.TrendPeriodType
import com.example.ui.TrendsSummaryUi
import com.example.ui.components.CategorySparklineCanvas
import com.example.ui.components.MultiCategoryLineChartCard
import com.example.ui.theme.LocalIsWarmDark
import com.example.ui.theme.PlayfairDisplayFontFamily
import com.example.ui.theme.adaptiveInkColor
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrendsScreen(
    uiState: SamikshaUiState,
    isWideLayout: Boolean,
    onSetPeriodType: (TrendPeriodType) -> Unit,
    onPreviousPeriod: () -> Unit,
    onNextPeriod: () -> Unit,
    onToggleChartCategory: (String) -> Unit,
    onShowAllChartCategories: () -> Unit,
    onOpenCategoryDetail: (String) -> Unit,
    onCloseCategoryDetail: () -> Unit,
    onRequestClearHistory: (CategoryItemUi) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("trends_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "trends_period_controls") {
            PeriodControlHeader(
                periodType = uiState.periodType,
                rangeLabel = uiState.periodRangeLabel,
                canGoNext = uiState.canGoNextPeriod,
                onSetPeriodType = onSetPeriodType,
                onPreviousPeriod = onPreviousPeriod,
                onNextPeriod = onNextPeriod
            )
        }

        item(key = "trends_summary_stats") {
            TrendsSummaryStatsRow(summary = uiState.trendsSummary)
        }

        item(key = "trends_multi_line_chart") {
            MultiCategoryLineChartCard(
                periodDates = uiState.periodDates,
                categoryTrends = uiState.categoryTrends,
                hiddenCategoryIds = uiState.hiddenCategoryIdsInChart,
                onToggleCategory = onToggleChartCategory,
                onShowAll = onShowAllChartCategories
            )
        }

        val trends = uiState.categoryTrends
        if (isWideLayout) {
            val rows = trends.chunked(2)
            items(
                count = rows.size,
                key = { rowIdx -> "trend_row_${rows[rowIdx].joinToString("_") { it.category.id }}" }
            ) { rowIdx ->
                val pair = rows[rowIdx]
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    pair.forEach { trend ->
                        CategoryTrendCard(
                            trend = trend,
                            onClick = { onOpenCategoryDetail(trend.category.id) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (pair.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        } else {
            items(
                items = trends,
                key = { "trend_card_${it.category.id}" }
            ) { trend ->
                CategoryTrendCard(
                    trend = trend,
                    onClick = { onOpenCategoryDetail(trend.category.id) }
                )
            }
        }

        item(key = "trends_bottom_spacer") {
            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    // Category History Detail Modal
    val detailTrend = uiState.selectedDetailTrend
    if (detailTrend != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = onCloseCategoryDetail,
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
        ) {
            CategoryHistoryDetailSheet(
                trend = detailTrend,
                periodRangeLabel = uiState.periodRangeLabel,
                onDismiss = onCloseCategoryDetail,
                onRequestClearHistory = { onRequestClearHistory(detailTrend.category) }
            )
        }
    }
}

@Composable
private fun PeriodControlHeader(
    periodType: TrendPeriodType,
    rangeLabel: String,
    canGoNext: Boolean,
    onSetPeriodType: (TrendPeriodType) -> Unit,
    onPreviousPeriod: () -> Unit,
    onNextPeriod: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth()
            ) {
                TrendPeriodType.entries.forEachIndexed { index, type ->
                    SegmentedButton(
                        selected = periodType == type,
                        onClick = { onSetPeriodType(type) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = TrendPeriodType.entries.size
                        ),
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            activeContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("period_toggle_${type.name.lowercase()}")
                    ) {
                        Text(
                            text = stringResource(
                                if (type == TrendPeriodType.WEEK) R.string.trends_week else R.string.trends_month
                            ),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onPreviousPeriod,
                    modifier = Modifier.testTag("previous_period_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = stringResource(R.string.cd_previous_period)
                    )
                }

                Text(
                    text = rangeLabel,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                IconButton(
                    onClick = onNextPeriod,
                    enabled = canGoNext,
                    modifier = Modifier.testTag("next_period_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = stringResource(R.string.cd_next_period)
                    )
                }
            }
        }
    }
}

@Composable
private fun TrendsSummaryStatsRow(summary: TrendsSummaryUi) {
    val isDark = LocalIsWarmDark.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("trends_summary_row"),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SummaryStatCard(
            label = stringResource(R.string.trends_stat_days_logged),
            value = "${summary.daysLogged}/${summary.totalDays}",
            sublabel = null,
            accentColor = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )

        SummaryStatCard(
            label = stringResource(R.string.trends_stat_period_avg),
            value = summary.periodAverage?.let { formatOneDecimal(it) } ?: "—",
            sublabel = "1–10 scale",
            accentColor = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f)
        )

        val shift = summary.largestShift
        val shiftValue = shift?.let { formatSignedOneDecimal(it.delta) } ?: "—"
        val shiftColor = if (shift != null) {
            adaptiveInkColor(shift.colorHex, isDark)
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }
        SummaryStatCard(
            label = stringResource(R.string.trends_stat_largest_shift),
            value = shiftValue,
            sublabel = shift?.categoryName ?: "No shift yet",
            accentColor = shiftColor,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun SummaryStatCard(
    label: String,
    value: String,
    sublabel: String?,
    accentColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                fontFamily = PlayfairDisplayFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 24.sp,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = sublabel ?: " ",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CategoryTrendCard(
    trend: CategoryTrendUi,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsWarmDark.current
    val inkColor = adaptiveInkColor(trend.category.colorHex, isDark)

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("trend_card_${trend.category.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(inkColor)
                    )
                    Text(
                        text = trend.category.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (trend.category.isDeleted) {
                        StatusChipBadge(
                            text = stringResource(R.string.categories_badge_deleted),
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        )
                    } else if (trend.category.isArchived) {
                        StatusChipBadge(
                            text = stringResource(R.string.categories_badge_archived),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.trends_card_view_history),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            CategorySparklineCanvas(
                points = trend.points,
                colorHex = trend.category.colorHex,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(74.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                MetricMiniColumn(
                    label = stringResource(R.string.trends_card_avg),
                    value = trend.average?.let { formatOneDecimal(it) } ?: "—"
                )

                MetricMiniColumn(
                    label = stringResource(R.string.trends_card_range),
                    value = if (trend.minScore != null && trend.maxScore != null) {
                        "${trend.minScore}–${trend.maxScore}"
                    } else {
                        "—"
                    }
                )

                DeltaBadgeColumn(
                    label = stringResource(R.string.trends_card_delta),
                    delta = trend.delta
                )
            }
        }
    }
}

@Composable
private fun MetricMiniColumn(
    label: String,
    value: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            fontFamily = PlayfairDisplayFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 19.sp,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun DeltaBadgeColumn(
    label: String,
    delta: Double?
) {
    val isUp = delta != null && delta > 0.05
    val isDown = delta != null && delta < -0.05
    val deltaColor = when {
        isDown -> MaterialTheme.colorScheme.secondary
        isUp -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (delta != null) {
                Icon(
                    imageVector = when {
                        isUp -> Icons.Rounded.ArrowUpward
                        isDown -> Icons.Rounded.ArrowDownward
                        else -> Icons.Rounded.Remove
                    },
                    contentDescription = null,
                    tint = deltaColor,
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = delta?.let { formatSignedOneDecimal(it) } ?: "—",
                fontFamily = PlayfairDisplayFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 18.sp,
                color = deltaColor
            )
        }
    }
}

@Composable
private fun StatusChipBadge(
    text: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = containerColor
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun CategoryHistoryDetailSheet(
    trend: CategoryTrendUi,
    periodRangeLabel: String,
    onDismiss: () -> Unit,
    onRequestClearHistory: () -> Unit
) {
    val isDark = LocalIsWarmDark.current
    val inkColor = adaptiveInkColor(trend.category.colorHex, isDark)
    val entriesToShow = if (trend.periodEntries.isNotEmpty()) {
        trend.periodEntries
    } else {
        trend.allHistoryEntries
    }
    val showingPeriodOnly = trend.periodEntries.isNotEmpty()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp)
            .testTag("category_history_detail_modal"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(inkColor)
                )
                Column {
                    Text(
                        text = trend.category.name,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (trend.category.reflectionCue.isNotBlank()) {
                        Text(
                            text = trend.category.reflectionCue,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("close_detail_modal_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.action_close)
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = periodRangeLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                CategorySparklineCanvas(
                    points = trend.points,
                    colorHex = trend.category.colorHex,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(104.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    MetricMiniColumn(
                        label = stringResource(R.string.trends_card_avg),
                        value = trend.average?.let { formatOneDecimal(it) } ?: "—"
                    )
                    MetricMiniColumn(
                        label = stringResource(R.string.trends_card_range),
                        value = if (trend.minScore != null && trend.maxScore != null) {
                            "${trend.minScore}–${trend.maxScore}"
                        } else {
                            "—"
                        }
                    )
                    DeltaBadgeColumn(
                        label = trend.deltaLabel,
                        delta = trend.delta
                    )
                }
            }
        }

        Text(
            text = stringResource(
                if (showingPeriodOnly) R.string.trends_detail_period_entries else R.string.trends_detail_all_entries
            ),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )

        if (entriesToShow.isEmpty()) {
            Text(
                text = stringResource(R.string.trends_detail_no_entries),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    items = entriesToShow,
                    key = { it.date.toIsoString() }
                ) { entry ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = entry.date.fullEditorialDate(),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (!entry.dailyNote.isNullOrBlank()) {
                                    Text(
                                        text = entry.dailyNote,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = entry.score.toString(),
                                fontFamily = PlayfairDisplayFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 26.sp,
                                color = inkColor
                            )
                        }
                    }
                }
            }
        }

        // Remove Historical Data action for any custom category (active, archived, or deleted)
        if (!trend.category.isCore && trend.category.loggedDaysCount > 0) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            OutlinedButton(
                onClick = onRequestClearHistory,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.65f)),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("detail_remove_history_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteSweep,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.trends_detail_remove_history))
            }
        }
    }
}

private fun formatOneDecimal(value: Double): String =
    String.format(Locale.US, "%.1f", value)

private fun formatSignedOneDecimal(value: Double): String {
    val sign = when {
        value > 0.05 -> "+"
        value < -0.05 -> "−"
        else -> ""
    }
    return "$sign${String.format(Locale.US, "%.1f", abs(value))}"
}
