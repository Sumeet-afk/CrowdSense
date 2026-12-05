package com.crowdsense.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface HistoryDao {
    @Query("SELECT * FROM history_snapshots ORDER BY timestampMs DESC LIMIT :limit")
    fun observeRecentSnapshots(limit: Int = 500): Flow<List<HistorySnapshotEntity>>

    @Query("SELECT * FROM history_snapshots ORDER BY timestampMs ASC")
    suspend fun getAllSnapshotsOrdered(): List<HistorySnapshotEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(snapshot: HistorySnapshotEntity)

    @Query("DELETE FROM history_snapshots")
    suspend fun clearAll()
}
