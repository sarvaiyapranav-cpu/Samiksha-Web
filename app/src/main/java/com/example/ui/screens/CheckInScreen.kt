package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.CategoryItemUi
import com.example.ui.DateStripDay
import com.example.ui.SamikshaUiState
import com.example.ui.theme.LocalIsWarmDark
import com.example.ui.theme.PlayfairDisplayFontFamily
import com.example.ui.theme.adaptiveInkColor
import com.example.util.JournalDate
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun CheckInScreen(
    uiState: SamikshaUiState,
    isWideLayout: Boolean,
    onSelectDate: (JournalDate) -> Unit,
    onJumpToToday: () -> Unit,
    onOpenDatePicker: () -> Unit,
    onSetScore: (categoryId: String, score: Int) -> Unit,
    onClearScore: (categoryId: String) -> Unit,
    onSaveCheckIn: () -> Unit,
    onNoteDraftChange: (String) -> Unit,
    onSaveReflection: () -> Unit,
    onOpenAddCustomCategory: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("check_in_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "hero_date_header") {
            EditorialCheckInHero(
                selectedDate = uiState.selectedDate,
                today = uiState.today,
                loggedCount = uiState.loggedCountForSelectedDate,
                totalCount = uiState.activeCheckInCategories.size,
                onOpenDatePicker = onOpenDatePicker,
                onJumpToToday = onJumpToToday
            )
        }

        item(key = "seven_day_strip") {
            SevenDayDateStrip(
                days = uiState.dateStripDays,
                onSelectDate = onSelectDate
            )
        }

        // Responsive category score cards: 2-column grid on wide screens, 1-column on phones
        val categories = uiState.activeCheckInCategories
        if (isWideLayout) {
            val rows = categories.chunked(2)
            items(
                count = rows.size,
                key = { rowIdx -> "cat_row_${rows[rowIdx].joinToString("_") { it.id }}" }
            ) { rowIdx ->
                val pair = rows[rowIdx]
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    pair.forEach { cat ->
                        CategoryCheckInCard(
                            category = cat,
                            selectedDateIso = uiState.selectedDate.toIsoString(),
                            onSetScore = { score -> onSetScore(cat.id, score) },
                            onClearScore = { onClearScore(cat.id) },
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
                count = categories.size,
                key = { idx -> "cat_${categories[idx].id}" }
            ) { idx ->
                val cat = categories[idx]
                CategoryCheckInCard(
                    category = cat,
                    selectedDateIso = uiState.selectedDate.toIsoString(),
                    onSetScore = { score -> onSetScore(cat.id, score) },
                    onClearScore = { onClearScore(cat.id) }
                )
            }
        }

        item(key = "save_checkin_action") {
            SaveCheckInActionCard(
                hasUnsavedChanges = uiState.hasUnsavedCheckInChanges,
                loggedCount = uiState.loggedCountForSelectedDate,
                totalCount = uiState.activeCheckInCategories.size,
                onSaveCheckIn = onSaveCheckIn
            )
        }

        item(key = "other_add_custom_category") {
            OtherAddCustomCategoryCard(onClick = onOpenAddCustomCategory)
        }

        item(key = "daily_reflection_note") {
            DailyReflectionNoteCard(
                noteText = uiState.selectedDateNote,
                hasUnsavedChanges = uiState.hasUnsavedNoteChanges,
                onNoteChange = onNoteDraftChange,
                onSaveReflection = onSaveReflection
            )
        }

        item(key = "bottom_spacer") {
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun EditorialCheckInHero(
    selectedDate: JournalDate,
    today: JournalDate,
    loggedCount: Int,
    totalCount: Int,
    onOpenDatePicker: () -> Unit,
    onJumpToToday: () -> Unit
) {
    val isDark = LocalIsWarmDark.current
    val surfaceColor = MaterialTheme.colorScheme.surface
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_editorial_banner_1798231547109)
    } else {
        null
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = surfaceColor,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(142.dp)
        ) {
            AsyncImage(
                model = R.drawable.img_editorial_banner_1798231547109,
                contentDescription = stringResource(R.string.cd_editorial_banner),
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                alpha = if (isDark) 0.24f else 0.72f,
                modifier = Modifier.fillMaxSize()
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                surfaceColor.copy(alpha = if (isDark) 0.94f else 0.92f),
                                surfaceColor.copy(alpha = if (isDark) 0.78f else 0.62f),
                                surfaceColor.copy(alpha = if (isDark) 0.55f else 0.20f)
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
                    ) {
                        Text(
                            text = if (selectedDate == today) {
                                stringResource(R.string.checkin_today)
                            } else {
                                selectedDate.shortMonthDay()
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (selectedDate != today) {
                            FilledTonalButton(
                                onClick = onJumpToToday,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("jump_to_today_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Today,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.checkin_today),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }

                        Surface(
                            shape = CircleShape,
                            color = surfaceColor.copy(alpha = 0.90f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            IconButton(
                                onClick = onOpenDatePicker,
                                modifier = Modifier.testTag("open_date_picker_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CalendarMonth,
                                    contentDescription = stringResource(R.string.cd_pick_date),
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = selectedDate.fullEditorialDate(),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(
                            R.string.checkin_logged_count_format,
                            loggedCount,
                            totalCount
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SevenDayDateStrip(
    days: List<DateStripDay>,
    onSelectDate: (JournalDate) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("seven_day_date_strip")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            days.forEach { dayItem ->
                val bgColor = when {
                    dayItem.isSelected -> MaterialTheme.colorScheme.primary
                    dayItem.isToday -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    else -> Color.Transparent
                }
                val primaryTextColor = when {
                    dayItem.isSelected -> MaterialTheme.colorScheme.onPrimary
                    else -> MaterialTheme.colorScheme.onSurface
                }
                val secondaryTextColor = when {
                    dayItem.isSelected -> MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                val dotColor = when {
                    dayItem.isSelected -> MaterialTheme.colorScheme.onPrimary
                    else -> MaterialTheme.colorScheme.secondary
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(bgColor)
                        .clickable(role = Role.Tab) { onSelectDate(dayItem.date) }
                        .padding(vertical = 8.dp)
                        .testTag("date_strip_${dayItem.date.toIsoString()}")
                ) {
                    Text(
                        text = dayItem.date.shortDayOfWeek().uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = secondaryTextColor
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = dayItem.date.day.toString(),
                        fontFamily = PlayfairDisplayFontFamily,
                        fontWeight = if (dayItem.isSelected) FontWeight.Bold else FontWeight.SemiBold,
                        fontSize = 18.sp,
                        color = primaryTextColor
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(if (dayItem.hasEntries) dotColor else Color.Transparent)
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryCheckInCard(
    category: CategoryItemUi,
    selectedDateIso: String,
    onSetScore: (Int) -> Unit,
    onClearScore: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsWarmDark.current
    val inkColor = adaptiveInkColor(category.colorHex, isDark)
    val persistedScore = category.selectedDateScore

    var isDragging by remember(category.id, selectedDateIso) { mutableStateOf(false) }
    var draftScore by remember(category.id, selectedDateIso, persistedScore) {
        mutableStateOf(persistedScore)
    }

    val displayedScore = if (isDragging) draftScore else persistedScore
    val sliderPosition = (displayedScore ?: 5).toFloat()

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (displayedScore != null) {
                inkColor.copy(alpha = if (isDark) 0.45f else 0.32f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("checkin_card_${category.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(34.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(inkColor)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = category.name,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (category.reflectionCue.isNotBlank()) {
                            Text(
                                text = category.reflectionCue,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    AnimatedVisibility(
                        visible = persistedScore != null,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        TextButton(
                            onClick = {
                                draftScore = null
                                isDragging = false
                                onClearScore()
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("clear_score_${category.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = stringResource(R.string.checkin_clear_score),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Text(
                        text = displayedScore?.toString() ?: "—",
                        fontFamily = PlayfairDisplayFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 38.sp,
                        lineHeight = 42.sp,
                        color = if (displayedScore != null) {
                            inkColor
                        } else {
                            MaterialTheme.colorScheme.outline
                        },
                        modifier = Modifier.testTag("score_readout_${category.id}")
                    )
                }
            }

            Slider(
                value = sliderPosition,
                onValueChange = { raw ->
                    isDragging = true
                    draftScore = raw.roundToInt().coerceIn(1, 10)
                },
                onValueChangeFinished = {
                    val committed = (draftScore ?: 5).coerceIn(1, 10)
                    isDragging = false
                    onSetScore(committed)
                },
                valueRange = 1f..10f,
                steps = 8,
                colors = SliderDefaults.colors(
                    thumbColor = if (displayedScore != null) inkColor else MaterialTheme.colorScheme.outline,
                    activeTrackColor = if (displayedScore != null) inkColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                    inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    activeTickColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                    inactiveTickColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("score_slider_${category.id}")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.checkin_scale_low),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = if (displayedScore == null) {
                        stringResource(R.string.checkin_unlogged_hint)
                    } else {
                        stringResource(R.string.checkin_scale_mid)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.checkin_scale_high),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SaveCheckInActionCard(
    hasUnsavedChanges: Boolean,
    loggedCount: Int,
    totalCount: Int,
    onSaveCheckIn: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (hasUnsavedChanges) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("save_checkin_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = if (hasUnsavedChanges) {
                        stringResource(R.string.checkin_unsaved_status)
                    } else {
                        stringResource(R.string.checkin_saved_status)
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = if (hasUnsavedChanges) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.secondary
                    }
                )
                Text(
                    text = "${stringResource(R.string.checkin_logged_count_format, loggedCount, totalCount)} · ${stringResource(R.string.checkin_save_hint)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Button(
                onClick = onSaveCheckIn,
                colors = if (hasUnsavedChanges) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    )
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("save_checkin_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.checkin_save_button))
            }
        }
    }
}

@Composable
private fun OtherAddCustomCategoryCard(
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("other_add_custom_category_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.checkin_other_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.checkin_other_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = onClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("checkin_add_custom_category_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.checkin_other_button))
            }
        }
    }
}

@Composable
private fun DailyReflectionNoteCard(
    noteText: String,
    hasUnsavedChanges: Boolean,
    onNoteChange: (String) -> Unit,
    onSaveReflection: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (hasUnsavedChanges) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("daily_reflection_note_card")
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.EditNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.checkin_note_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.checkin_note_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    text = if (hasUnsavedChanges) {
                        stringResource(R.string.checkin_unsaved_status)
                    } else {
                        stringResource(R.string.checkin_saved_status)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (hasUnsavedChanges) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.secondary
                    }
                )
            }

            OutlinedTextField(
                value = noteText,
                onValueChange = onNoteChange,
                placeholder = {
                    Text(
                        text = stringResource(R.string.checkin_note_placeholder),
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                minLines = 3,
                maxLines = 6,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("daily_reflection_note_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Button(
                    onClick = onSaveReflection,
                    colors = if (hasUnsavedChanges) {
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("save_reflection_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.checkin_note_save_button))
                }
            }
        }
    }
}
