package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.BackupParseResult
import com.example.data.DeleteOutcome
import com.example.data.SamikshaBackupPayload
import com.example.data.SamikshaBackupSerializer
import com.example.data.SamikshaRepository
import com.example.data.ThemePreferencesRepository
import com.example.data.cloud.CloudAccountState
import com.example.data.cloud.GoogleSignInOutcome
import com.example.data.cloud.SamikshaCloudSync
import com.example.data.local.CategoryEntity
import com.example.data.local.DailyNoteEntity
import com.example.data.local.DailyScoreEntity
import com.example.util.JournalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.abs

private data class LocalNavState(
    val activeTab: SamikshaTab = SamikshaTab.CHECK_IN,
    val selectedDate: JournalDate = JournalDate.today(),
    val draftCheckInScores: Map<String, Int?> = emptyMap(),
    val draftNote: String? = null,
    val periodType: TrendPeriodType = TrendPeriodType.WEEK,
    val periodEnd: JournalDate = JournalDate.today(),
    val hiddenCategoryIdsInChart: Set<String> = emptySet(),
    val selectedDetailCategoryId: String? = null,
    val pendingImportPayload: SamikshaBackupPayload? = null,
    val isAuthInProgress: Boolean = false,
    val snackbarMessage: String? = null
)

class SamikshaViewModel(
    private val repository: SamikshaRepository,
    private val themePreferencesRepository: ThemePreferencesRepository,
    private val cloudSync: SamikshaCloudSync
) : ViewModel() {

    private val navState = MutableStateFlow(LocalNavState())

    init {
        viewModelScope.launch {
            repository.ensureCoreCategoriesSeeded()
        }
    }

    private val localDataFlow = combine(
        repository.allCategories,
        repository.allScores,
        repository.allNotes,
        themePreferencesRepository.isWarmDarkMode
    ) { categories, scores, notes, isDark ->
        LocalDataSnapshot(categories, scores, notes, isDark)
    }

    val uiState: StateFlow<SamikshaUiState> = combine(
        localDataFlow,
        navState,
        cloudSync.accountState
    ) { local, nav, cloudAccount ->
        buildUiState(
            categories = local.categories,
            scores = local.scores,
            notes = local.notes,
            isDark = local.isDark,
            nav = nav,
            cloudAccount = cloudAccount
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SamikshaUiState()
    )

    fun selectTab(tab: SamikshaTab) {
        if (tab != navState.value.activeTab) {
            flushPendingCheckInScores(showToast = false)
            flushPendingNote(showToast = false)
        }
        navState.update { it.copy(activeTab = tab) }
    }

    fun toggleWarmDarkMode() {
        val next = !uiState.value.isWarmDarkMode
        viewModelScope.launch {
            themePreferencesRepository.setWarmDarkMode(next)
            cloudSync.pushWarmDarkModeAsync(next)
        }
    }

    fun setAuthInProgress(inProgress: Boolean) {
        navState.update { it.copy(isAuthInProgress = inProgress) }
    }

    fun handleGoogleSignInOutcome(outcome: GoogleSignInOutcome) {
        navState.update { it.copy(isAuthInProgress = false) }
        when (outcome) {
            is GoogleSignInOutcome.Success -> {
                val user = outcome.user
                cloudSync.startSyncForUser(
                    uid = user.uid,
                    displayName = user.displayName,
                    email = user.email
                )
                val label = user.email ?: user.displayName ?: "your Google account"
                showSnackbar("Signed in as $label")
            }
            GoogleSignInOutcome.Cancelled -> Unit
            is GoogleSignInOutcome.Failure -> {
                showSnackbar(outcome.message)
            }
        }
    }

    fun setupEncryptionPassphrase(passphrase: String) {
        viewModelScope.launch {
            navState.update { it.copy(isAuthInProgress = true) }
            val result = cloudSync.setupNewPassphrase(passphrase)
            navState.update { it.copy(isAuthInProgress = false) }
            result.onSuccess {
                showSnackbar("End-to-end encryption enabled — syncing privately")
            }.onFailure { err ->
                showSnackbar(err.localizedMessage ?: "Could not enable encryption.")
            }
        }
    }

    fun unlockEncryptionVault(passphrase: String) {
        viewModelScope.launch {
            navState.update { it.copy(isAuthInProgress = true) }
            val result = cloudSync.unlockVaultWithPassphrase(passphrase)
            navState.update { it.copy(isAuthInProgress = false) }
            result.onSuccess {
                showSnackbar("Encrypted journal unlocked — syncing across devices")
            }.onFailure { err ->
                showSnackbar(err.localizedMessage ?: "Incorrect passphrase.")
            }
        }
    }

    fun triggerManualCloudSync() {
        flushPendingCheckInScores(showToast = false)
        flushPendingNote(showToast = false)
        cloudSync.triggerManualSync()
        showSnackbar("Syncing your encrypted journal…")
    }

    fun stopCloudSyncBeforeSignOut() {
        flushPendingCheckInScores(showToast = false)
        flushPendingNote(showToast = false)
        cloudSync.stopSync(clearLocalVaultKey = true)
    }

    fun onSignedOut() {
        navState.update { it.copy(isAuthInProgress = false) }
        showSnackbar("Signed out — local journal remains saved on this device")
    }

    override fun onCleared() {
        super.onCleared()
        cloudSync.close()
    }

    fun selectDate(date: JournalDate) {
        val today = JournalDate.today()
        val clamped = if (date > today) today else date
        if (clamped == navState.value.selectedDate) return
        flushPendingCheckInScores(showToast = false)
        flushPendingNote(showToast = false)
        navState.update {
            it.copy(
                selectedDate = clamped,
                draftCheckInScores = emptyMap(),
                draftNote = null
            )
        }
    }

    fun jumpToToday() {
        selectDate(JournalDate.today())
    }

    fun setScore(categoryId: String, score: Int) {
        val clamped = score.coerceIn(1, 10)
        navState.update { current ->
            current.copy(
                draftCheckInScores = current.draftCheckInScores + (categoryId to clamped)
            )
        }
    }

    fun clearScore(categoryId: String) {
        navState.update { current ->
            current.copy(
                draftCheckInScores = current.draftCheckInScores + (categoryId to null)
            )
        }
    }

    fun saveDailyCheckIn() {
        val snapshot = navState.value
        val date = snapshot.selectedDate
        val updates = snapshot.draftCheckInScores
        viewModelScope.launch {
            if (updates.isNotEmpty()) {
                repository.saveScoresForDate(date.toIsoString(), updates)
                navState.update { current ->
                    if (current.selectedDate == date) {
                        val remaining = current.draftCheckInScores.filter { (k, v) -> updates[k] != v }
                        current.copy(draftCheckInScores = remaining)
                    } else {
                        current
                    }
                }
            }
            showSnackbar("Check-in saved for ${date.shortMonthDay()}")
        }
    }

    fun updateDraftNote(note: String) {
        navState.update { it.copy(draftNote = note) }
    }

    fun saveDailyNote(note: String) {
        val date = navState.value.selectedDate
        viewModelScope.launch {
            repository.saveDailyNote(dateIso = date.toIsoString(), note = note)
            navState.update { current ->
                if (current.selectedDate == date && current.draftNote == note) {
                    current.copy(draftNote = null)
                } else {
                    current
                }
            }
            showSnackbar("Reflection saved for ${date.shortMonthDay()}")
        }
    }

    fun saveDailyReflection() {
        val snapshot = navState.value
        val date = snapshot.selectedDate
        val textToSave = snapshot.draftNote ?: uiState.value.selectedDateNote
        viewModelScope.launch {
            repository.saveDailyNote(dateIso = date.toIsoString(), note = textToSave)
            navState.update { current ->
                if (current.selectedDate == date && current.draftNote == textToSave) {
                    current.copy(draftNote = null)
                } else {
                    current
                }
            }
            showSnackbar("Reflection saved for ${date.shortMonthDay()}")
        }
    }

    private fun flushPendingCheckInScores(showToast: Boolean) {
        val snapshot = navState.value
        val updates = snapshot.draftCheckInScores
        if (updates.isEmpty()) return
        val date = snapshot.selectedDate
        viewModelScope.launch {
            repository.saveScoresForDate(date.toIsoString(), updates)
            navState.update { current ->
                if (current.selectedDate == date) {
                    val remaining = current.draftCheckInScores.filter { (k, v) -> updates[k] != v }
                    current.copy(draftCheckInScores = remaining)
                } else {
                    current
                }
            }
            if (showToast) {
                showSnackbar("Check-in saved for ${date.shortMonthDay()}")
            }
        }
    }

    private fun flushPendingNote(showToast: Boolean) {
        val snapshot = navState.value
        val pendingNote = snapshot.draftNote ?: return
        val date = snapshot.selectedDate
        viewModelScope.launch {
            repository.saveDailyNote(dateIso = date.toIsoString(), note = pendingNote)
            navState.update { current ->
                if (current.selectedDate == date && current.draftNote == pendingNote) {
                    current.copy(draftNote = null)
                } else {
                    current
                }
            }
            if (showToast) {
                showSnackbar("Reflection saved for ${date.shortMonthDay()}")
            }
        }
    }

    fun setTrendPeriodType(type: TrendPeriodType) {
        navState.update {
            it.copy(periodType = type)
        }
    }

    fun goToPreviousPeriod() {
        navState.update { current ->
            current.copy(periodEnd = current.periodEnd.minusDays(current.periodType.days))
        }
    }

    fun goToNextPeriod() {
        val today = JournalDate.today()
        navState.update { current ->
            val candidate = current.periodEnd.plusDays(current.periodType.days)
            current.copy(periodEnd = if (candidate > today) today else candidate)
        }
    }

    fun toggleChartCategoryFilter(categoryId: String) {
        navState.update { current ->
            val updated = if (categoryId in current.hiddenCategoryIdsInChart) {
                current.hiddenCategoryIdsInChart - categoryId
            } else {
                current.hiddenCategoryIdsInChart + categoryId
            }
            current.copy(hiddenCategoryIdsInChart = updated)
        }
    }

    fun showAllChartCategories() {
        navState.update { it.copy(hiddenCategoryIdsInChart = emptySet()) }
    }

    fun openCategoryDetail(categoryId: String) {
        navState.update { it.copy(selectedDetailCategoryId = categoryId) }
    }

    fun closeCategoryDetail() {
        navState.update { it.copy(selectedDetailCategoryId = null) }
    }

    fun addCustomCategory(name: String, reflectionCue: String, colorHex: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.addCustomCategory(name, reflectionCue, colorHex)
            showSnackbar("Added \"${name.trim()}\"")
        }
    }

    fun updateCustomCategory(id: String, name: String, reflectionCue: String, colorHex: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.updateCustomCategory(id, name, reflectionCue, colorHex)
            showSnackbar("Updated \"${name.trim()}\"")
        }
    }

    fun archiveCustomCategory(category: CategoryItemUi) {
        if (category.isCore) return
        viewModelScope.launch {
            repository.archiveCustomCategory(category.id)
            showSnackbar("Archived \"${category.name}\"")
        }
    }

    fun restoreCustomCategory(category: CategoryItemUi) {
        if (category.isCore) return
        viewModelScope.launch {
            repository.restoreCustomCategory(category.id)
            showSnackbar("Restored \"${category.name}\"")
        }
    }

    fun deleteCustomCategory(category: CategoryItemUi, removeHistoricalData: Boolean) {
        if (category.isCore) return
        viewModelScope.launch {
            val outcome = repository.deleteCustomCategory(
                id = category.id,
                removeHistoricalData = removeHistoricalData
            )
            when (outcome) {
                DeleteOutcome.HARD_DELETED -> {
                    if (navState.value.selectedDetailCategoryId == category.id) {
                        navState.update { it.copy(selectedDetailCategoryId = null) }
                    }
                    showSnackbar("Deleted \"${category.name}\" and removed its data")
                }
                DeleteOutcome.SOFT_DELETED_HISTORY_KEPT -> {
                    showSnackbar("Deleted \"${category.name}\" (past history kept)")
                }
                DeleteOutcome.IGNORED_CORE -> Unit
            }
        }
    }

    fun clearCustomCategoryHistory(category: CategoryItemUi) {
        if (category.isCore) return
        viewModelScope.launch {
            repository.clearCustomCategoryHistory(category.id)
            if (category.isDeleted && navState.value.selectedDetailCategoryId == category.id) {
                navState.update { it.copy(selectedDetailCategoryId = null) }
            }
            val msg = if (category.isDeleted) {
                "Cleared history and removed \"${category.name}\""
            } else {
                "Cleared historical data for \"${category.name}\""
            }
            showSnackbar(msg)
        }
    }

    fun consumeSnackbar() {
        navState.update { it.copy(snackbarMessage = null) }
    }

    suspend fun generateBackupJson(): String {
        val snapshot = navState.value
        val dateIso = snapshot.selectedDate.toIsoString()
        if (snapshot.draftCheckInScores.isNotEmpty()) {
            repository.saveScoresForDate(dateIso, snapshot.draftCheckInScores)
            navState.update { it.copy(draftCheckInScores = emptyMap()) }
        }
        snapshot.draftNote?.let { note ->
            repository.saveDailyNote(dateIso, note)
            navState.update { it.copy(draftNote = null) }
        }
        return repository.buildBackupJson(warmDarkMode = uiState.value.isWarmDarkMode)
    }

    fun notifyExportSuccess() {
        showSnackbar("Backup exported to JSON file")
    }

    fun notifyBackupError(message: String) {
        showSnackbar(message)
    }

    fun stageImportJson(rawJson: String) {
        when (val result = SamikshaBackupSerializer.parseAndValidate(rawJson)) {
            is BackupParseResult.Success -> {
                navState.update { it.copy(pendingImportPayload = result.payload) }
            }
            is BackupParseResult.Error -> {
                showSnackbar("Import failed: ${result.reason}")
            }
        }
    }

    fun dismissPendingImport() {
        navState.update { it.copy(pendingImportPayload = null) }
    }

    fun confirmMergeImport(applyThemePreference: Boolean) {
        val payload = navState.value.pendingImportPayload ?: return
        navState.update { it.copy(pendingImportPayload = null) }
        viewModelScope.launch {
            val summary = repository.mergeBackup(payload)
            if (applyThemePreference && payload.warmDarkMode != null) {
                themePreferencesRepository.setWarmDarkMode(payload.warmDarkMode)
                cloudSync.pushWarmDarkModeAsync(payload.warmDarkMode)
            }
            cloudSync.pushAllLocalDataAsync()
            showSnackbar(
                "Merged ${summary.categoriesAdded} categories, ${summary.scoresMerged} scores, ${summary.notesMerged} notes"
            )
        }
    }

    private fun showSnackbar(message: String) {
        navState.update { it.copy(snackbarMessage = message) }
    }

    private fun buildUiState(
        categories: List<CategoryEntity>,
        scores: List<DailyScoreEntity>,
        notes: List<DailyNoteEntity>,
        isDark: Boolean,
        nav: LocalNavState,
        cloudAccount: CloudAccountState
    ): SamikshaUiState {
        val today = JournalDate.today()
        val selectedDate = if (nav.selectedDate > today) today else nav.selectedDate
        val selectedDateIso = selectedDate.toIsoString()

        val scoresByCategory = scores.groupBy { it.categoryId }
        val notesByDate = notes.associate { it.dateIso to it.note }

        val activeCategoryIds = categories
            .filter { !it.isArchived && !it.isDeleted }
            .map { it.id }
            .toSet()

        val datesWithEntries = scores
            .map { it.dateIso }
            .toMutableSet()
            .apply {
                notes.filter { it.note.isNotBlank() }.forEach { add(it.dateIso) }
            }

        val persistedSelectedDateScores = scores
            .filter { it.dateIso == selectedDateIso }
            .associate { it.categoryId to it.score }

        val effectiveSelectedDateScores = mutableMapOf<String, Int?>().apply {
            persistedSelectedDateScores.forEach { (k, v) -> put(k, v) }
            nav.draftCheckInScores.forEach { (k, v) -> put(k, v) }
        }

        val hasUnsavedCheckInChanges = nav.draftCheckInScores.any { (catId, draftVal) ->
            persistedSelectedDateScores[catId] != draftVal
        }

        val persistedNote = notesByDate[selectedDateIso] ?: ""
        val effectiveNote = nav.draftNote ?: persistedNote
        val hasUnsavedNoteChanges = nav.draftNote != null && nav.draftNote != persistedNote

        val categoryItems = categories.map { entity ->
            val loggedDays = scoresByCategory[entity.id]?.map { it.dateIso }?.distinct()?.size ?: 0
            CategoryItemUi(
                id = entity.id,
                name = entity.name,
                reflectionCue = entity.reflectionCue,
                colorHex = entity.colorHex,
                isCore = entity.isCore,
                isArchived = entity.isArchived,
                isDeleted = entity.isDeleted,
                deletedAtDate = entity.deletedAtDate,
                loggedDaysCount = loggedDays,
                selectedDateScore = effectiveSelectedDateScores[entity.id]
            )
        }

        // Build 7-day date strip (never showing future dates)
        val stripEnd = if (selectedDate >= today.minusDays(6)) {
            today
        } else {
            val candidateEnd = selectedDate.plusDays(3)
            if (candidateEnd > today) today else candidateEnd
        }
        val stripStart = stripEnd.minusDays(6)
        val dateStripDays = JournalDate.rangeList(stripStart, stripEnd).map { d ->
            DateStripDay(
                date = d,
                isSelected = d == selectedDate,
                isToday = d == today,
                hasEntries = d.toIsoString() in datesWithEntries
            )
        }

        val activeCheckInCategories = categoryItems.filter { !it.isArchived && !it.isDeleted }
        val loggedCountForSelectedDate = activeCheckInCategories.count { it.selectedDateScore != null }

        // Build Trends period & analytics
        val periodEnd = if (nav.periodEnd > today) today else nav.periodEnd
        val periodStart = periodEnd.minusDays(nav.periodType.days - 1)
        val periodDates = JournalDate.rangeList(periodStart, periodEnd)
        val periodDateIsos = periodDates.map { it.toIsoString() }.toSet()

        val prevPeriodEnd = periodStart.minusDays(1)
        val prevPeriodStart = prevPeriodEnd.minusDays(nav.periodType.days - 1)
        val prevPeriodDateIsos = JournalDate.rangeList(prevPeriodStart, prevPeriodEnd)
            .map { it.toIsoString() }
            .toSet()

        val categoryTrends = mutableListOf<CategoryTrendUi>()

        for (cat in categoryItems) {
            val catScores = scoresByCategory[cat.id].orEmpty()
            val scoreByDate = catScores.associate { it.dateIso to it.score }

            val periodScores = catScores.filter { it.dateIso in periodDateIsos }
            val prevPeriodScores = catScores.filter { it.dateIso in prevPeriodDateIsos }

            // Visibility rules for Trends:
            // - Active (non-archived, non-deleted) categories always appear.
            // - Archived categories appear only if they have logged scores in this period.
            // - Deleted (History Kept) categories stop appearing in periods starting on/after deletion,
            //   and appear in past periods only when they have logged scores in that period.
            val isVisibleInPeriod = when {
                !cat.isArchived && !cat.isDeleted -> true
                cat.isArchived && !cat.isDeleted -> periodScores.isNotEmpty()
                cat.isDeleted -> {
                    val delDateIso = cat.deletedAtDate
                    val beforeDeletion = delDateIso != null && periodStart.toIsoString() < delDateIso
                    beforeDeletion && periodScores.isNotEmpty()
                }
                else -> false
            }

            if (!isVisibleInPeriod) continue

            val points = periodDates.map { date ->
                val iso = date.toIsoString()
                TrendDataPoint(date = date, score = scoreByDate[iso])
            }

            val numericPeriodScores = periodScores.map { it.score }
            val average = if (numericPeriodScores.isNotEmpty()) {
                numericPeriodScores.average()
            } else {
                null
            }
            val minScore = numericPeriodScores.minOrNull()
            val maxScore = numericPeriodScores.maxOrNull()

            // Delta calculation: compare current period average vs previous period average;
            // if previous period has no entries, fall back to last-minus-first inside current period.
            val (delta, deltaLabel) = when {
                average != null && prevPeriodScores.isNotEmpty() -> {
                    val prevAvg = prevPeriodScores.map { it.score }.average()
                    (average - prevAvg) to "vs prev ${if (nav.periodType == TrendPeriodType.WEEK) "week" else "month"}"
                }
                periodScores.size >= 2 -> {
                    val sorted = periodScores.sortedBy { it.dateIso }
                    (sorted.last().score - sorted.first().score).toDouble() to "in period"
                }
                else -> null to "—"
            }

            val periodEntries = periodScores
                .sortedByDescending { it.dateIso }
                .map { s ->
                    HistoryEntryUi(
                        date = JournalDate.parse(s.dateIso),
                        score = s.score,
                        dailyNote = notesByDate[s.dateIso]
                    )
                }

            val allHistoryEntries = catScores
                .sortedByDescending { it.dateIso }
                .map { s ->
                    HistoryEntryUi(
                        date = JournalDate.parse(s.dateIso),
                        score = s.score,
                        dailyNote = notesByDate[s.dateIso]
                    )
                }

            categoryTrends.add(
                CategoryTrendUi(
                    category = cat,
                    points = points,
                    average = average,
                    minScore = minScore,
                    maxScore = maxScore,
                    delta = delta,
                    deltaLabel = deltaLabel,
                    loggedDaysInPeriod = periodScores.map { it.dateIso }.distinct().size,
                    periodEntries = periodEntries,
                    allHistoryEntries = allHistoryEntries
                )
            )
        }

        // Period summary stats across visible categories in this period
        val visibleCategoryIds = categoryTrends.map { it.category.id }.toSet()
        val visiblePeriodScores = scores.filter {
            it.dateIso in periodDateIsos && it.categoryId in visibleCategoryIds
        }
        val daysLogged = visiblePeriodScores.map { it.dateIso }.distinct().size
        val periodAvg = if (visiblePeriodScores.isNotEmpty()) {
            visiblePeriodScores.map { it.score }.average()
        } else {
            null
        }
        val largestShiftTrend = categoryTrends
            .filter { it.delta != null && abs(it.delta) > 0.001 }
            .maxByOrNull { abs(it.delta ?: 0.0) }
        val largestShift = largestShiftTrend?.let {
            LargestShiftUi(
                categoryName = it.category.name,
                colorHex = it.category.colorHex,
                delta = it.delta ?: 0.0
            )
        }

        val coreCategories = categoryItems.filter { it.isCore }
        val activeCustomCategories = categoryItems.filter { !it.isCore && !it.isArchived && !it.isDeleted }
        val archivedCustomCategories = categoryItems.filter { !it.isCore && it.isArchived && !it.isDeleted }
        val deletedHistoryCategories = categoryItems.filter { !it.isCore && it.isDeleted && it.loggedDaysCount > 0 }

        // Keep selectedDetailCategoryId valid if still present
        val validDetailId = nav.selectedDetailCategoryId?.takeIf { id ->
            categoryTrends.any { it.category.id == id }
        }

        return SamikshaUiState(
            isLoading = false,
            activeTab = nav.activeTab,
            isWarmDarkMode = isDark,
            today = today,
            selectedDate = selectedDate,
            dateStripDays = dateStripDays,
            activeCheckInCategories = activeCheckInCategories,
            selectedDateNote = effectiveNote,
            hasUnsavedCheckInChanges = hasUnsavedCheckInChanges,
            hasUnsavedNoteChanges = hasUnsavedNoteChanges,
            loggedCountForSelectedDate = loggedCountForSelectedDate,
            periodType = nav.periodType,
            periodStart = periodStart,
            periodEnd = periodEnd,
            periodRangeLabel = JournalDate.formatRangeLabel(periodStart, periodEnd),
            canGoNextPeriod = periodEnd < today,
            periodDates = periodDates,
            trendsSummary = TrendsSummaryUi(
                daysLogged = daysLogged,
                totalDays = nav.periodType.days,
                periodAverage = periodAvg,
                largestShift = largestShift
            ),
            categoryTrends = categoryTrends,
            hiddenCategoryIdsInChart = nav.hiddenCategoryIdsInChart,
            selectedDetailCategoryId = validDetailId,
            coreCategories = coreCategories,
            activeCustomCategories = activeCustomCategories,
            archivedCustomCategories = archivedCustomCategories,
            deletedHistoryCategories = deletedHistoryCategories,
            totalCategoriesCount = categories.size,
            totalScoresCount = scores.size,
            totalNotesCount = notes.count { it.note.isNotBlank() },
            cloudAccount = cloudAccount,
            isAuthInProgress = nav.isAuthInProgress,
            pendingImportPayload = nav.pendingImportPayload,
            snackbarMessage = nav.snackbarMessage
        )
    }

    class Factory(
        private val repository: SamikshaRepository,
        private val themePreferencesRepository: ThemePreferencesRepository,
        private val cloudSync: SamikshaCloudSync
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SamikshaViewModel(repository, themePreferencesRepository, cloudSync) as T
        }
    }
}

private data class LocalDataSnapshot(
    val categories: List<CategoryEntity>,
    val scores: List<DailyScoreEntity>,
    val notes: List<DailyNoteEntity>,
    val isDark: Boolean
)

