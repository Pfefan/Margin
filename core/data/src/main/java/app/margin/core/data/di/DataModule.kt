package app.margin.core.data.di

import androidx.room.withTransaction
import app.margin.core.data.api.BearerTokenBroker
import app.margin.core.data.api.BearerTokenSource
import app.margin.core.data.api.GarminApiConfig
import app.margin.core.data.api.GarminHttpClient
import app.margin.core.data.db.CustomHabitDao
import app.margin.core.data.db.DatabaseAccess
import app.margin.core.data.db.DayDao
import app.margin.core.data.db.DayStatsDao
import app.margin.core.data.db.JournalDao
import app.margin.core.data.db.MarginDatabase
import app.margin.core.data.db.MetaDao
import app.margin.core.data.repo.ConnectionStateRepository
import app.margin.core.data.repo.ConnectionTester
import app.margin.core.data.repo.DatabaseStateRepository
import app.margin.core.data.repo.DayRepository
import app.margin.core.data.repo.DefaultConnectionStateRepository
import app.margin.core.data.repo.DefaultConnectionTester
import app.margin.core.data.repo.DefaultDatabaseStateRepository
import app.margin.core.data.repo.DefaultDayRepository
import app.margin.core.data.repo.DefaultKeyRepository
import app.margin.core.data.repo.DefaultSyncMetadataRepository
import app.margin.core.data.repo.KeyRepository
import app.margin.core.data.repo.SyncMetadataRepository
import app.margin.core.data.security.AndroidDiagnosticLogger
import app.margin.core.data.security.DiagnosticLogger
import app.margin.core.data.security.SecretCipher
import app.margin.core.data.security.TinkSecretCipher
import app.margin.core.data.sync.HistoryBackfill
import app.margin.core.data.sync.SyncCoordinator
import app.margin.core.data.sync.SyncPostProcessor
import app.margin.core.data.sync.SyncRunner
import app.margin.core.data.sync.SyncScheduler
import app.margin.core.data.sync.TransactionRunner
import app.margin.core.data.sync.WorkSyncScheduler
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.Multibinds
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import javax.inject.Named
import javax.inject.Singleton
import okhttp3.OkHttpClient

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides
    @Singleton
    internal fun provideGarminApiConfig(): GarminApiConfig =
        GarminApiConfig(
            baseUrl = GARMIN_BASE_URL,
            allowedHost = GARMIN_HOST,
        )

    @Provides
    @Singleton
    internal fun provideOkHttpClient(config: GarminApiConfig): OkHttpClient =
        OkHttpClient
            .Builder()
            .addInterceptor(GarminHttpClient.hostAllowlistInterceptor(config))
            .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()

    @Provides
    @Singleton
    internal fun provideDatabase(access: DatabaseAccess): MarginDatabase = access.database()

    @Provides
    @Singleton
    internal fun provideTransactionRunner(db: MarginDatabase): TransactionRunner =
        TransactionRunner { block -> db.withTransaction { block() } }

    @Provides internal fun provideDayDao(db: MarginDatabase): DayDao = db.dayDao()

    @Provides internal fun provideDayStatsDao(db: MarginDatabase): DayStatsDao = db.dayStatsDao()

    @Provides internal fun provideJournalDao(db: MarginDatabase): JournalDao = db.journalDao()

    @Provides internal fun provideCustomHabitDao(db: MarginDatabase): CustomHabitDao = db.customHabitDao()

    @Provides internal fun provideMetaDao(db: MarginDatabase): MetaDao = db.metaDao()

    @Provides
    @Singleton
    internal fun provideDiagnosticLogger(): DiagnosticLogger = AndroidDiagnosticLogger

    @Provides
    @Singleton
    internal fun provideClock(): Clock =
        object : Clock() {
            override fun getZone(): ZoneId = ZoneId.systemDefault()

            override fun withZone(zone: ZoneId): Clock = Clock.system(zone)

            override fun instant(): Instant = Instant.now()
        }

    private const val GARMIN_BASE_URL = "https://personal.connectapi.garmin.com"
    private const val GARMIN_HOST = "personal.connectapi.garmin.com"
    private const val CONNECT_TIMEOUT_SECONDS = 20L
    private const val READ_TIMEOUT_SECONDS = 30L
}

@Module
@InstallIn(SingletonComponent::class)
object SyncModule {
    @Provides
    @Singleton
    @Named("standard")
    internal fun provideStandardRunner(impl: SyncCoordinator): SyncRunner = impl

    @Provides
    @Singleton
    @Named("history")
    internal fun provideHistoryRunner(impl: HistoryBackfill): SyncRunner = impl
}

@Module
@InstallIn(SingletonComponent::class)
abstract class DataBindings {
    @Binds
    @Singleton
    internal abstract fun bindBearerTokenSource(impl: BearerTokenBroker): BearerTokenSource

    @Binds
    @Singleton
    internal abstract fun bindDayRepository(impl: DefaultDayRepository): DayRepository

    @Binds
    @Singleton
    internal abstract fun bindKeyRepository(impl: DefaultKeyRepository): KeyRepository

    @Binds
    @Singleton
    internal abstract fun bindSyncScheduler(impl: WorkSyncScheduler): SyncScheduler

    @Binds
    @Singleton
    internal abstract fun bindConnectionTester(impl: DefaultConnectionTester): ConnectionTester

    @Binds
    @Singleton
    internal abstract fun bindSyncMetadataRepository(impl: DefaultSyncMetadataRepository): SyncMetadataRepository

    @Binds
    @Singleton
    internal abstract fun bindConnectionStateRepository(impl: DefaultConnectionStateRepository): ConnectionStateRepository

    @Binds
    @Singleton
    internal abstract fun bindDatabaseStateRepository(impl: DefaultDatabaseStateRepository): DatabaseStateRepository

    @Binds
    @Singleton
    internal abstract fun bindSecretCipher(impl: TinkSecretCipher): SecretCipher

    @Multibinds
    internal abstract fun bindSyncPostProcessors(): Set<SyncPostProcessor>
}
