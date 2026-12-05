package com.crowdsense.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface VenueProfileDao {
    @Query("SELECT * FROM venue_profiles ORDER BY name ASC")
    fun observeAllProfiles(): Flow<List<VenueProfileEntity>>

    @Query("SELECT * FROM venue_profiles WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): VenueProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: VenueProfileEntity)

    @Query("DELETE FROM venue_profiles WHERE id = :id")
    suspend fun deleteById(id: String)
}
