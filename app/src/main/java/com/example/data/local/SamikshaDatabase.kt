package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        CategoryEntity::class,
        DailyScoreEntity::class,
        DailyNoteEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class SamikshaDatabase : RoomDatabase() {
    abstract fun samikshaDao(): SamikshaDao

    companion object {
        @Volatile
        private var INSTANCE: SamikshaDatabase? = null

        fun getInstance(context: Context): SamikshaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SamikshaDatabase::class.java,
                    "samiksha_journal.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
