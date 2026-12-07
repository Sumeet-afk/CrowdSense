package com.crowdsense.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        HistorySnapshotEntity::class,
        VenueProfileEntity::class
    ],
    version = 2,
    exportSchema = true
)
abstract class CrowdSenseDatabase : RoomDatabase() {
    abstract fun historyDao(): HistoryDao
    abstract fun venueProfileDao(): VenueProfileDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE venue_profiles ADD COLUMN calibrationSampleCount INTEGER NOT NULL DEFAULT 0"
                )
            }
        }
    }
}
