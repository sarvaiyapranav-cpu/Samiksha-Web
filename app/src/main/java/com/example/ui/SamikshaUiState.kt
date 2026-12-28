package com.example.ui

import com.example.util.JournalDate

enum class SamikshaTab {
    CHECK_IN,
    TRENDS,
    CATEGORIES
}

enum class TrendPeriodType(val days: Int) {
    WEEK(7),
    MONTH(30)
}

data class CategoryItemUi(
    val id: String,
    val name: String,
    val reflectionCue: String,
    val colorHex: String,
    val isCore: Boolean,
    val isArchived: Boolean,
    val isDeleted: Boolean,
    val deletedAtDate: String?,
    val loggedDaysCount: Int,
    val selectedDateScore: Int? = null
)

data class DateStripDay(
    val date: JournalDate,
    val isSelected: Boolean,
    val isToday: Boolean,
    val hasEntries: Boolean
)

data class TrendDataPoint(
    val date: JournalDate,
    val score: Int?
)

data class HistoryEntryUi(
    val date: JournalDate,
    val score: Int,
    val dailyNote: String?
)

data class CategoryTrendUi(
    val category: CategoryItemUi,
    val points: List<TrendDataPoint>,
    val average: Double?,
    val minScore: Int?,
    val maxScore: Int?,
    val delta: Double?,
    val deltaLabel: String,
    val loggedDaysInPeriod: Int,
    val periodEntries: List<HistoryEntryUi>,
    val allHistoryEntries: List<HistoryEntryUi>
)

data class LargestShiftUi(
    val categoryName: String,
    val colorHex: String,
    val delta: Double
)

data class TrendsSummaryUi(
    val daysLogged: Int = 0,
    val totalDays: Int = 7,
    val periodAverage: Double? = null,
    val largestShift: LargestShiftUi? = null
)

data class SamikshaUiState(
    val isLoading: Boolean = true,
    val activeTab: SamikshaTab = SamikshaTab.CHECK_IN,
    val isWarmDarkMode: Boolean = false,
    val today: JournalDate = JournalDate.today(),
    val selectedDate: JournalDate = JournalDate.today(),
    val dateStripDays: List<DateStripDay> = emptyList(),
    val activeCheckInCategories: List<CategoryItemUi> = emptyList(),
    val selectedDateNote: String = "",
    val hasUnsavedCheckInChanges: Boolean = false,
    val hasUnsavedNoteChanges: Boolean = false,
    val loggedCountForSelectedDate: Int = 0,
    val periodType: TrendPeriodType = TrendPeriodType.WEEK,
    val periodStart: JournalDate = JournalDate.today().minusDays(6),
    val periodEnd: JournalDate = JournalDate.today(),
    val periodRangeLabel: String = "",
    val canGoNextPeriod: Boolean = false,
    val periodDates: List<JournalDate> = emptyList(),
    val trendsSummary: TrendsSummaryUi = TrendsSummaryUi(),
    val categoryTrends: List<CategoryTrendUi> = emptyList(),
    val hiddenCategoryIdsInChart: Set<String> = emptySet(),
    val selectedDetailCategoryId: String? = null,
    val coreCategories: List<CategoryItemUi> = emptyList(),
    val activeCustomCategories: List<CategoryItemUi> = emptyList(),
    val archivedCustomCategories: List<CategoryItemUi> = emptyList(),
    val deletedHistoryCategories: List<CategoryItemUi> = emptyList(),
    val totalCategoriesCount: Int = 0,
    val totalScoresCount: Int = 0,
    val totalNotesCount: Int = 0,
    val cloudAccount: com.example.data.cloud.CloudAccountState = com.example.data.cloud.CloudAccountState(),
    val isAuthInProgress: Boolean = false,
    val pendingImportPayload: com.example.data.SamikshaBackupPayload? = null,
    val snackbarMessage: String? = null
) {
    val selectedDetailTrend: CategoryTrendUi?
        get() = selectedDetailCategoryId?.let { id ->
            categoryTrends.firstOrNull { it.category.id == id }
        }
}
