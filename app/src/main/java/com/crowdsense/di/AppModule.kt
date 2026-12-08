package com.crowdsense.di

import android.content.Context
import androidx.room.Room
import com.crowdsense.data.group.GroupModeManager
import com.crowdsense.data.group.NearbyGroupModeManager
import com.crowdsense.data.local.CrowdSenseDatabase
import com.crowdsense.data.local.HistoryDao
import com.crowdsense.data.local.ScanGapDao
import com.crowdsense.data.local.VenueProfileDao
import com.crowdsense.domain.pipeline.CalibrationManager
import com.crowdsense.domain.pipeline.CrowdEstimator
import com.crowdsense.domain.pipeline.CrowdPipeline
import com.crowdsense.domain.pipeline.DeviceClassifier
import com.crowdsense.domain.pipeline.PersonClusterer
import com.crowdsense.domain.pipeline.PresenceFilter
import com.crowdsense.domain.pipeline.RssiFilter
import com.crowdsense.domain.pipeline.TrackLinker
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): CrowdSenseDatabase =
        Room.databaseBuilder(
            context,
            CrowdSenseDatabase::class.java,
            "crowdsense.db"
        ).addMigrations(CrowdSenseDatabase.MIGRATION_1_2, CrowdSenseDatabase.MIGRATION_2_3, CrowdSenseDatabase.MIGRATION_3_4)
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()

    @Provides
    fun provideHistoryDao(db: CrowdSenseDatabase): HistoryDao = db.historyDao()

    @Provides
    fun provideVenueProfileDao(db: CrowdSenseDatabase): VenueProfileDao = db.venueProfileDao()

    @Provides
    fun provideScanGapDao(db: CrowdSenseDatabase): ScanGapDao = db.scanGapDao()

    @Provides
    @Singleton
    fun provideDeviceClassifier(): DeviceClassifier = DeviceClassifier()

    @Provides
    @Singleton
    fun provideRssiFilter(): RssiFilter = RssiFilter()

    @Provides
    @Singleton
    fun provideTrackLinker(
        classifier: DeviceClassifier,
        rssiFilter: RssiFilter
    ): TrackLinker = TrackLinker(classifier, rssiFilter)

    @Provides
    @Singleton
    fun providePresenceFilter(): PresenceFilter = PresenceFilter()

    @Provides
    @Singleton
    fun providePersonClusterer(): PersonClusterer = PersonClusterer()

    @Provides
    @Singleton
    fun provideCrowdEstimator(): CrowdEstimator = CrowdEstimator()

    @Provides
    @Singleton
    fun provideCalibrationManager(): CalibrationManager = CalibrationManager()

    @Provides
    @Singleton
    fun provideCrowdPipeline(
        classifier: DeviceClassifier,
        rssiFilter: RssiFilter,
        trackLinker: TrackLinker,
        presenceFilter: PresenceFilter,
        personClusterer: PersonClusterer,
        crowdEstimator: CrowdEstimator
    ): CrowdPipeline = CrowdPipeline(
        classifier = classifier,
        rssiFilter = rssiFilter,
        trackLinker = trackLinker,
        presenceFilter = presenceFilter,
        personClusterer = personClusterer,
        crowdEstimator = crowdEstimator
    )

    @Provides
    @Singleton
    fun provideGroupModeManager(
        nearbyGroupModeManager: NearbyGroupModeManager
    ): GroupModeManager = nearbyGroupModeManager
}
