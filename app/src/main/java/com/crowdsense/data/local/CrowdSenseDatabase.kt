package com.crowdsense.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        HistorySnapshotEntity::class,
        VenueProfileEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class CrowdSenseDatabase : RoomDatabase() {
    abstract fun historyDao(): HistoryDao
    abstract fun venueProfileDao(): VenueProfileDao
}
