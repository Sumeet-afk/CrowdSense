package com.crowdsense.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        HistorySnapshotEntity::class,
        VenueProfileEntity::class,
        SessionEntity::class,
        ScanGapEntity::class
    ],
    version = 4,
    exportSchema = true
)
abstract class CrowdSenseDatabase : RoomDatabase() {
    abstract fun historyDao(): HistoryDao
    abstract fun venueProfileDao(): VenueProfileDao
    abstract fun scanGapDao(): ScanGapDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE venue_profiles ADD COLUMN calibrationSampleCount INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE history_snapshots ADD COLUMN arrivals INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE history_snapshots ADD COLUMN departures INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE history_snapshots ADD COLUMN devicesPresent INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE history_snapshots ADD COLUMN scanActivePercent INTEGER NOT NULL DEFAULT 100")
                db.execSQL("ALTER TABLE history_snapshots ADD COLUMN sessionId TEXT NOT NULL DEFAULT ''")
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS sessions (
                        id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, venue TEXT NOT NULL,
                        startTime INTEGER NOT NULL, endTime INTEGER, rangePreset TEXT NOT NULL,
                        coverage REAL NOT NULL, calibrated INTEGER NOT NULL
                    )
                """.trimIndent())
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS scan_gaps (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        startMs INTEGER NOT NULL,
                        endMs INTEGER,
                        reason TEXT NOT NULL
                    )
                """.trimIndent())
            }
        }
    }
}
