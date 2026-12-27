package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SamikshaDao {

    @Query("SELECT * FROM categories ORDER BY isCore DESC, sortOrder ASC, createdAtMillis ASC")
    fun observeAllCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM daily_scores ORDER BY dateIso ASC")
    fun observeAllScores(): Flow<List<DailyScoreEntity>>

    @Query("SELECT * FROM daily_notes ORDER BY dateIso DESC")
    fun observeAllNotes(): Flow<List<DailyNoteEntity>>

    @Query("SELECT * FROM categories ORDER BY isCore DESC, sortOrder ASC, createdAtMillis ASC")
    suspend fun getAllCategoriesSnapshot(): List<CategoryEntity>

    @Query("SELECT * FROM daily_scores ORDER BY dateIso ASC")
    suspend fun getAllScoresSnapshot(): List<DailyScoreEntity>

    @Query("SELECT * FROM daily_notes ORDER BY dateIso DESC")
    suspend fun getAllNotesSnapshot(): List<DailyNoteEntity>

    @Query("SELECT * FROM categories WHERE id = :id LIMIT 1")
    suspend fun getCategoryById(id: String): CategoryEntity?

    @Query("SELECT COALESCE(MAX(sortOrder), 3) FROM categories")
    suspend fun getMaxSortOrder(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCategoriesIgnore(categories: List<CategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategory(category: CategoryEntity)

    @Query(
        "UPDATE categories SET name = :name, reflectionCue = :reflectionCue, colorHex = :colorHex " +
            "WHERE id = :id AND isCore = 0"
    )
    suspend fun updateCustomCategory(id: String, name: String, reflectionCue: String, colorHex: String)

    @Query("UPDATE categories SET isArchived = :archived WHERE id = :id AND isCore = 0 AND isDeleted = 0")
    suspend fun setCategoryArchived(id: String, archived: Boolean)

    @Query(
        "UPDATE categories SET isDeleted = 1, isArchived = 0, deletedAtDate = :deletedAtDate " +
            "WHERE id = :id AND isCore = 0"
    )
    suspend fun softDeleteCustomCategory(id: String, deletedAtDate: String)

    @Query("DELETE FROM categories WHERE id = :id AND isCore = 0")
    suspend fun hardDeleteCustomCategory(id: String)

    @Query("SELECT COUNT(DISTINCT dateIso) FROM daily_scores WHERE categoryId = :categoryId")
    suspend fun countLoggedDaysForCategory(categoryId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertScore(score: DailyScoreEntity)

    @Query("DELETE FROM daily_scores WHERE categoryId = :categoryId AND dateIso = :dateIso")
    suspend fun deleteScore(categoryId: String, dateIso: String)

    @Query("DELETE FROM daily_scores WHERE categoryId = :categoryId")
    suspend fun deleteAllScoresForCategory(categoryId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNote(note: DailyNoteEntity)

    @Query("DELETE FROM daily_notes WHERE dateIso = :dateIso")
    suspend fun deleteNote(dateIso: String)
}
