package com.example.data

import com.example.data.local.CategoryEntity
import com.example.data.local.CoreCategorySeeds
import com.example.data.local.DailyNoteEntity
import com.example.data.local.DailyScoreEntity
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

data class SamikshaBackupPayload(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val exportedAtMillis: Long,
    val warmDarkMode: Boolean?,
    val categories: List<CategoryEntity>,
    val dailyScores: List<DailyScoreEntity>,
    val dailyNotes: List<DailyNoteEntity>
) {
    companion object {
        const val APP_IDENTIFIER = "Samiksha"
        const val CURRENT_SCHEMA_VERSION = 1
    }
}

data class BackupMergeSummary(
    val categoriesAdded: Int,
    val scoresMerged: Int,
    val notesMerged: Int
)

sealed class BackupParseResult {
    data class Success(val payload: SamikshaBackupPayload) : BackupParseResult()
    data class Error(val reason: String) : BackupParseResult()
}

object SamikshaBackupSerializer {

    const val MAX_BACKUP_BYTES: Int = 5 * 1024 * 1024 // 5 MB safety cap
    private val ISO_DATE_REGEX = Regex("^\\d{4}-\\d{2}-\\d{2}$")
    private val HEX_COLOR_REGEX = Regex("^#[0-9A-Fa-f]{6}$")
    private val CORE_IDS = setOf(
        CoreCategorySeeds.ID_KRODH,
        CoreCategorySeeds.ID_MAAN,
        CoreCategorySeeds.ID_MAYA,
        CoreCategorySeeds.ID_LOBH
    )

    fun toJsonString(
        categories: List<CategoryEntity>,
        scores: List<DailyScoreEntity>,
        notes: List<DailyNoteEntity>,
        warmDarkMode: Boolean,
        exportedAtMillis: Long = System.currentTimeMillis()
    ): String {
        val root = JSONObject()
        root.put("app", SamikshaBackupPayload.APP_IDENTIFIER)
        root.put("schemaVersion", SamikshaBackupPayload.CURRENT_SCHEMA_VERSION)
        root.put("exportedAtMillis", exportedAtMillis)

        val prefsObj = JSONObject()
        prefsObj.put("warmDarkMode", warmDarkMode)
        root.put("preferences", prefsObj)

        val categoriesArr = JSONArray()
        categories.forEach { cat ->
            val obj = JSONObject()
            obj.put("id", cat.id)
            obj.put("name", cat.name)
            obj.put("reflectionCue", cat.reflectionCue)
            obj.put("colorHex", cat.colorHex)
            obj.put("isCore", cat.isCore)
            obj.put("isArchived", cat.isArchived)
            obj.put("isDeleted", cat.isDeleted)
            obj.put("deletedAtDate", cat.deletedAtDate ?: JSONObject.NULL)
            obj.put("sortOrder", cat.sortOrder)
            obj.put("createdAtMillis", cat.createdAtMillis)
            categoriesArr.put(obj)
        }
        root.put("categories", categoriesArr)

        val scoresArr = JSONArray()
        scores.forEach { score ->
            val obj = JSONObject()
            obj.put("categoryId", score.categoryId)
            obj.put("dateIso", score.dateIso)
            obj.put("score", score.score)
            obj.put("updatedAtMillis", score.updatedAtMillis)
            scoresArr.put(obj)
        }
        root.put("dailyScores", scoresArr)

        val notesArr = JSONArray()
        notes.forEach { note ->
            val obj = JSONObject()
            obj.put("dateIso", note.dateIso)
            obj.put("note", note.note)
            obj.put("updatedAtMillis", note.updatedAtMillis)
            notesArr.put(obj)
        }
        root.put("dailyNotes", notesArr)

        return root.toString(2)
    }

    fun parseAndValidate(rawJson: String): BackupParseResult {
        if (rawJson.isBlank()) {
            return BackupParseResult.Error("The selected file is empty.")
        }
        if (rawJson.length > MAX_BACKUP_BYTES) {
            return BackupParseResult.Error("Backup file exceeds the 5 MB safety limit.")
        }

        val root = try {
            JSONObject(rawJson)
        } catch (e: JSONException) {
            return BackupParseResult.Error("This file is not valid JSON.")
        }

        val appName = root.optString("app", "")
        if (appName != SamikshaBackupPayload.APP_IDENTIFIER) {
            return BackupParseResult.Error("This file is not a Samiksha backup.")
        }

        val schemaVersion = root.optInt("schemaVersion", -1)
        if (schemaVersion != SamikshaBackupPayload.CURRENT_SCHEMA_VERSION) {
            return BackupParseResult.Error("Unsupported backup version ($schemaVersion).")
        }

        val exportedAtMillis = root.optLong("exportedAtMillis", System.currentTimeMillis())
        val prefsObj = root.optJSONObject("preferences")
        val warmDarkMode = if (prefsObj != null && prefsObj.has("warmDarkMode")) {
            prefsObj.optBoolean("warmDarkMode", false)
        } else {
            null
        }

        val categoriesArr = root.optJSONArray("categories") ?: JSONArray()
        val parsedCategories = mutableListOf<CategoryEntity>()
        val validCategoryIds = CORE_IDS.toMutableSet()

        for (i in 0 until categoriesArr.length()) {
            val obj = categoriesArr.optJSONObject(i) ?: continue
            val id = obj.optString("id", "").trim()
            if (id.isEmpty() || id.length > 100) continue
            // Core categories are immutable; skip modifying them from backup
            if (id in CORE_IDS || obj.optBoolean("isCore", false)) {
                validCategoryIds.add(id)
                continue
            }

            val name = obj.optString("name", "").trim().take(80)
            if (name.isEmpty()) continue
            val cue = obj.optString("reflectionCue", "").trim().take(240)
            val rawHex = obj.optString("colorHex", "#B55D3C").trim()
            val colorHex = if (HEX_COLOR_REGEX.matches(rawHex)) rawHex else "#B55D3C"
            val isArchived = obj.optBoolean("isArchived", false)
            val isDeleted = obj.optBoolean("isDeleted", false)
            val rawDeletedDate = if (obj.isNull("deletedAtDate")) {
                null
            } else {
                obj.optString("deletedAtDate", "").trim().takeIf { isValidIsoDate(it) }
            }
            val sortOrder = obj.optInt("sortOrder", 4 + i).coerceAtLeast(4)
            val createdAt = obj.optLong("createdAtMillis", System.currentTimeMillis())

            parsedCategories.add(
                CategoryEntity(
                    id = id,
                    name = name,
                    reflectionCue = cue,
                    colorHex = colorHex,
                    isCore = false,
                    isArchived = if (isDeleted) false else isArchived,
                    isDeleted = isDeleted,
                    deletedAtDate = if (isDeleted) rawDeletedDate else null,
                    sortOrder = sortOrder,
                    createdAtMillis = createdAt
                )
            )
            validCategoryIds.add(id)
        }

        val scoresArr = root.optJSONArray("dailyScores") ?: JSONArray()
        val parsedScores = mutableListOf<DailyScoreEntity>()
        for (i in 0 until scoresArr.length()) {
            val obj = scoresArr.optJSONObject(i) ?: continue
            val categoryId = obj.optString("categoryId", "").trim()
            val dateIso = obj.optString("dateIso", "").trim()
            val score = obj.optInt("score", -1)
            if (categoryId !in validCategoryIds) continue
            if (!isValidIsoDate(dateIso)) continue
            if (score !in 1..10) continue

            val updatedAt = obj.optLong("updatedAtMillis", System.currentTimeMillis())
            parsedScores.add(
                DailyScoreEntity(
                    categoryId = categoryId,
                    dateIso = dateIso,
                    score = score,
                    updatedAtMillis = updatedAt
                )
            )
        }

        val notesArr = root.optJSONArray("dailyNotes") ?: JSONArray()
        val parsedNotes = mutableListOf<DailyNoteEntity>()
        for (i in 0 until notesArr.length()) {
            val obj = notesArr.optJSONObject(i) ?: continue
            val dateIso = obj.optString("dateIso", "").trim()
            val noteText = obj.optString("note", "").take(10_000)
            if (!isValidIsoDate(dateIso) || noteText.isBlank()) continue

            val updatedAt = obj.optLong("updatedAtMillis", System.currentTimeMillis())
            parsedNotes.add(
                DailyNoteEntity(
                    dateIso = dateIso,
                    note = noteText,
                    updatedAtMillis = updatedAt
                )
            )
        }

        return BackupParseResult.Success(
            SamikshaBackupPayload(
                schemaVersion = schemaVersion,
                exportedAtMillis = exportedAtMillis,
                warmDarkMode = warmDarkMode,
                categories = parsedCategories,
                dailyScores = parsedScores,
                dailyNotes = parsedNotes
            )
        )
    }

    private fun isValidIsoDate(iso: String): Boolean {
        if (!ISO_DATE_REGEX.matches(iso)) return false
        val parts = iso.split("-")
        val y = parts[0].toIntOrNull() ?: return false
        val m = parts[1].toIntOrNull() ?: return false
        val d = parts[2].toIntOrNull() ?: return false
        return y in 1970..2100 && m in 1..12 && d in 1..31
    }
}
