package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val reflectionCue: String,
    val colorHex: String,
    val isCore: Boolean,
    val isArchived: Boolean = false,
    val isDeleted: Boolean = false,
    val deletedAtDate: String? = null,
    val sortOrder: Int = 0,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "daily_scores",
    primaryKeys = ["categoryId", "dateIso"],
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["dateIso"]),
        Index(value = ["categoryId"])
    ]
)
data class DailyScoreEntity(
    val categoryId: String,
    val dateIso: String,
    val score: Int,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "daily_notes")
data class DailyNoteEntity(
    @PrimaryKey val dateIso: String,
    val note: String,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

object CoreCategorySeeds {
    const val ID_KRODH = "core_krodh"
    const val ID_MAAN = "core_maan"
    const val ID_MAYA = "core_maya"
    const val ID_LOBH = "core_lobh"

    fun defaultCategories(): List<CategoryEntity> = listOf(
        CategoryEntity(
            id = ID_KRODH,
            name = "Krodh",
            reflectionCue = "Anger & reactivity",
            colorHex = "#B55D3C",
            isCore = true,
            sortOrder = 0,
            createdAtMillis = 0L
        ),
        CategoryEntity(
            id = ID_MAAN,
            name = "Maan",
            reflectionCue = "Pride & ego",
            colorHex = "#C58B2A",
            isCore = true,
            sortOrder = 1,
            createdAtMillis = 1L
        ),
        CategoryEntity(
            id = ID_MAYA,
            name = "Maya",
            reflectionCue = "Deceit & attachment",
            colorHex = "#7D556A",
            isCore = true,
            sortOrder = 2,
            createdAtMillis = 2L
        ),
        CategoryEntity(
            id = ID_LOBH,
            name = "Lobh",
            reflectionCue = "Greed & craving",
            colorHex = "#56785E",
            isCore = true,
            sortOrder = 3,
            createdAtMillis = 3L
        )
    )
}
