package com.example.data

import com.example.data.local.CategoryEntity
import com.example.data.local.CoreCategorySeeds
import com.example.data.local.DailyNoteEntity
import com.example.data.local.DailyScoreEntity
import com.example.data.local.SamikshaDao
import com.example.util.JournalDate
import kotlinx.coroutines.flow.Flow
import java.util.UUID

enum class DeleteOutcome {
    HARD_DELETED,
    SOFT_DELETED_HISTORY_KEPT,
    IGNORED_CORE
}

class SamikshaRepository(private val dao: SamikshaDao) {

    val allCategories: Flow<List<CategoryEntity>> = dao.observeAllCategories()
    val allScores: Flow<List<DailyScoreEntity>> = dao.observeAllScores()
    val allNotes: Flow<List<DailyNoteEntity>> = dao.observeAllNotes()

    suspend fun ensureCoreCategoriesSeeded() {
        dao.insertCategoriesIgnore(CoreCategorySeeds.defaultCategories())
    }

    suspend fun addCustomCategory(
        name: String,
        reflectionCue: String,
        colorHex: String
    ): String {
        val cleanName = name.trim()
        val cleanCue = reflectionCue.trim()
        val nextSortOrder = dao.getMaxSortOrder() + 1
        val id = "custom_${UUID.randomUUID()}"
        dao.upsertCategory(
            CategoryEntity(
                id = id,
                name = cleanName,
                reflectionCue = cleanCue,
                colorHex = colorHex,
                isCore = false,
                isArchived = false,
                isDeleted = false,
                deletedAtDate = null,
                sortOrder = nextSortOrder,
                createdAtMillis = System.currentTimeMillis()
            )
        )
        return id
    }

    suspend fun updateCustomCategory(
        id: String,
        name: String,
        reflectionCue: String,
        colorHex: String
    ) {
        val existing = dao.getCategoryById(id) ?: return
        if (existing.isCore || existing.isDeleted) return
        dao.updateCustomCategory(
            id = id,
            name = name.trim(),
            reflectionCue = reflectionCue.trim(),
            colorHex = colorHex
        )
    }

    suspend fun archiveCustomCategory(id: String) {
        val existing = dao.getCategoryById(id) ?: return
        if (existing.isCore || existing.isDeleted) return
        dao.setCategoryArchived(id, archived = true)
    }

    suspend fun restoreCustomCategory(id: String) {
        val existing = dao.getCategoryById(id) ?: return
        if (existing.isCore || existing.isDeleted) return
        dao.setCategoryArchived(id, archived = false)
    }

    /**
     * Smart Deletion & Historical Data Control:
     * - Core categories cannot be deleted.
     * - If logged on <= 1 distinct day, always hard-delete completely.
     * - If logged on > 1 distinct day:
     *   - By default (removeHistoricalData = false): soft-delete with deletedAtDate = today,
     *     stopping it from appearing in Daily Check-In and future trends while keeping past trend history.
     *   - If removeHistoricalData = true: hard-delete category + all its scores completely.
     */
    suspend fun deleteCustomCategory(
        id: String,
        removeHistoricalData: Boolean
    ): DeleteOutcome {
        val existing = dao.getCategoryById(id) ?: return DeleteOutcome.IGNORED_CORE
        if (existing.isCore) return DeleteOutcome.IGNORED_CORE

        val loggedDays = dao.countLoggedDaysForCategory(id)
        return if (loggedDays <= 1 || removeHistoricalData) {
            dao.hardDeleteCustomCategory(id)
            DeleteOutcome.HARD_DELETED
        } else {
            val todayIso = JournalDate.today().toIsoString()
            dao.softDeleteCustomCategory(id = id, deletedAtDate = todayIso)
            DeleteOutcome.SOFT_DELETED_HISTORY_KEPT
        }
    }

    /**
     * Removes all logged scores for a custom category.
     * If the category is already in "Deleted (History Kept)", also removes the deleted category record completely.
     */
    suspend fun clearCustomCategoryHistory(id: String) {
        val existing = dao.getCategoryById(id) ?: return
        if (existing.isCore) return
        dao.deleteAllScoresForCategory(id)
        if (existing.isDeleted) {
            dao.hardDeleteCustomCategory(id)
        }
    }

    suspend fun setScore(categoryId: String, dateIso: String, score: Int) {
        val clamped = score.coerceIn(1, 10)
        dao.upsertScore(
            DailyScoreEntity(
                categoryId = categoryId,
                dateIso = dateIso,
                score = clamped,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun clearScore(categoryId: String, dateIso: String) {
        dao.deleteScore(categoryId, dateIso)
    }

    suspend fun saveScoresForDate(dateIso: String, updates: Map<String, Int?>) {
        val now = System.currentTimeMillis()
        for ((categoryId, score) in updates) {
            if (score == null) {
                dao.deleteScore(categoryId, dateIso)
            } else {
                dao.upsertScore(
                    DailyScoreEntity(
                        categoryId = categoryId,
                        dateIso = dateIso,
                        score = score.coerceIn(1, 10),
                        updatedAtMillis = now
                    )
                )
            }
        }
    }

    suspend fun saveDailyNote(dateIso: String, note: String) {
        val trimmed = note.trim()
        if (trimmed.isEmpty()) {
            dao.deleteNote(dateIso)
        } else {
            dao.upsertNote(
                DailyNoteEntity(
                    dateIso = dateIso,
                    note = note,
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun buildBackupJson(warmDarkMode: Boolean): String {
        ensureCoreCategoriesSeeded()
        val categories = dao.getAllCategoriesSnapshot()
        val scores = dao.getAllScoresSnapshot()
        val notes = dao.getAllNotesSnapshot()
        return SamikshaBackupSerializer.toJsonString(
            categories = categories,
            scores = scores,
            notes = notes,
            warmDarkMode = warmDarkMode
        )
    }

    suspend fun mergeBackup(payload: SamikshaBackupPayload): BackupMergeSummary {
        ensureCoreCategoriesSeeded()
        val existingCategories = dao.getAllCategoriesSnapshot()
        val existingById = existingCategories.associateBy { it.id }.toMutableMap()
        val existingCustomByLowerName = existingCategories
            .filter { !it.isCore && !it.isDeleted }
            .associateBy { it.name.trim().lowercase() }

        val remappedCategoryIds = mutableMapOf<String, String>()
        var nextSortOrder = (existingCategories.maxOfOrNull { it.sortOrder } ?: 3) + 1
        var categoriesAdded = 0

        for (incoming in payload.categories) {
            if (incoming.isCore) continue
            if (incoming.id in existingById) {
                remappedCategoryIds[incoming.id] = incoming.id
                continue
            }

            // If an active custom category with the same name already exists locally, merge scores into it
            val matchingByName = if (!incoming.isDeleted) {
                existingCustomByLowerName[incoming.name.trim().lowercase()]
            } else {
                null
            }

            if (matchingByName != null) {
                remappedCategoryIds[incoming.id] = matchingByName.id
            } else {
                val toInsert = incoming.copy(
                    isCore = false,
                    sortOrder = nextSortOrder++
                )
                dao.upsertCategory(toInsert)
                existingById[toInsert.id] = toInsert
                remappedCategoryIds[incoming.id] = toInsert.id
                categoriesAdded++
            }
        }

        val existingScores = dao.getAllScoresSnapshot()
            .associateBy { it.categoryId to it.dateIso }
        var scoresMerged = 0

        for (incomingScore in payload.dailyScores) {
            val resolvedCategoryId = remappedCategoryIds[incomingScore.categoryId]
                ?: incomingScore.categoryId
            if (resolvedCategoryId !in existingById) continue

            val existing = existingScores[resolvedCategoryId to incomingScore.dateIso]
            if (existing == null || incomingScore.updatedAtMillis > existing.updatedAtMillis) {
                dao.upsertScore(
                    incomingScore.copy(
                        categoryId = resolvedCategoryId,
                        score = incomingScore.score.coerceIn(1, 10)
                    )
                )
                scoresMerged++
            }
        }

        val existingNotes = dao.getAllNotesSnapshot().associateBy { it.dateIso }
        var notesMerged = 0

        for (incomingNote in payload.dailyNotes) {
            if (incomingNote.note.isBlank()) continue
            val existing = existingNotes[incomingNote.dateIso]
            if (existing == null ||
                existing.note.isBlank() ||
                incomingNote.updatedAtMillis > existing.updatedAtMillis
            ) {
                dao.upsertNote(incomingNote)
                notesMerged++
            }
        }

        return BackupMergeSummary(
            categoriesAdded = categoriesAdded,
            scoresMerged = scoresMerged,
            notesMerged = notesMerged
        )
    }
}
