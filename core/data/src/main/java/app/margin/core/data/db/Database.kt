package app.margin.core.data.db

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

@Entity(tableName = "days")
internal data class DayEntity(
    @PrimaryKey val dateEpochDay: Long,
    val sleepTotalSeconds: Int?,
    val sleepDeepSeconds: Int?,
    val sleepRemSeconds: Int?,
    val sleepLightSeconds: Int?,
    val sleepAwakeSeconds: Int?,
    val sleepNeedSeconds: Int?,
    val sleepOverallScore: Int?,
    val sleepScoreComponentsJson: String?,
    val sleepAvgRespiration: Double?,
    val sleepAvgHeartRate: Double?,
    val sleepAvgStress: Double?,
    val sleepAwakeCount: Int?,
    val sleepStartEpochMillis: Long? = null,
    val sleepEndEpochMillis: Long? = null,
    val hrvLastNightAvgMs: Int?,
    val hrvWeeklyAvgMs: Int?,
    val hrvBalancedLowMs: Int?,
    val hrvBalancedUpperMs: Int?,
    val hrvStatus: String?,
    val restingHeartRate: Int?,
    val hrSamplesJson: String?,
    val bodyBatteryAtWake: Int?,
    val bodyBatteryDuringSleep: Int?,
    val bodyBatterySeriesJson: String?,
    val steps: Int?,
    val averageStress: Int?,
    val hrSampleCount: Int? = null,
    val bodyBatterySampleCount: Int? = null,
    val trimpLoad: Double? = null,
) {
    companion object {
        fun blank(dateEpochDay: Long): DayEntity =
            DayEntity(
                dateEpochDay = dateEpochDay,
                sleepTotalSeconds = null,
                sleepDeepSeconds = null,
                sleepRemSeconds = null,
                sleepLightSeconds = null,
                sleepAwakeSeconds = null,
                sleepNeedSeconds = null,
                sleepOverallScore = null,
                sleepScoreComponentsJson = null,
                sleepAvgRespiration = null,
                sleepAvgHeartRate = null,
                sleepAvgStress = null,
                sleepAwakeCount = null,
                sleepStartEpochMillis = null,
                sleepEndEpochMillis = null,
                hrvLastNightAvgMs = null,
                hrvWeeklyAvgMs = null,
                hrvBalancedLowMs = null,
                hrvBalancedUpperMs = null,
                hrvStatus = null,
                restingHeartRate = null,
                hrSamplesJson = null,
                bodyBatteryAtWake = null,
                bodyBatteryDuringSleep = null,
                bodyBatterySeriesJson = null,
                steps = null,
                averageStress = null,
                hrSampleCount = null,
                bodyBatterySampleCount = null,
                trimpLoad = null,
            )
    }
}

internal data class DaySummaryRow(
    val dateEpochDay: Long,
    val sleepTotalSeconds: Int?,
    val sleepDeepSeconds: Int?,
    val sleepRemSeconds: Int?,
    val sleepLightSeconds: Int?,
    val sleepAwakeSeconds: Int?,
    val sleepNeedSeconds: Int?,
    val sleepOverallScore: Int?,
    val sleepScoreComponentsJson: String?,
    val sleepAvgRespiration: Double?,
    val sleepAvgHeartRate: Double?,
    val sleepAvgStress: Double?,
    val sleepAwakeCount: Int?,
    val sleepStartEpochMillis: Long?,
    val sleepEndEpochMillis: Long?,
    val hrvLastNightAvgMs: Int?,
    val hrvWeeklyAvgMs: Int?,
    val hrvBalancedLowMs: Int?,
    val hrvBalancedUpperMs: Int?,
    val hrvStatus: String?,
    val restingHeartRate: Int?,
    val bodyBatteryAtWake: Int?,
    val bodyBatteryDuringSleep: Int?,
    val steps: Int?,
    val averageStress: Int?,
    val hrSampleCount: Int?,
    val bodyBatterySampleCount: Int?,
    val trimpLoad: Double?,
    val hasHrSamples: Boolean,
    val hasBodyBatterySeries: Boolean,
)

@Entity(tableName = "workouts")
internal data class WorkoutEntity(
    @PrimaryKey val activityId: Long,
    val dateEpochDay: Long,
    val name: String?,
    val beginTimestampMillis: Long,
    val durationSeconds: Double?,
    val elapsedDurationSeconds: Double?,
    val zoneSecondsJson: String,
    val trainingLoad: Double?,
    val aerobicTrainingEffect: Double?,
    val anaerobicTrainingEffect: Double?,
    val bodyBatteryDrain: Int?,
)

@Entity(tableName = "zone_floors")
internal data class ZoneFloorsEntity(
    @PrimaryKey val dateEpochDay: Long,
    val floorsJson: String,
    val maxHeartRate: Int?,
    val restingHeartRate: Int?,
)

@Serializable
internal data class HabitEntryData(
    val logged: Boolean,
    val quantity: Int? = null,
    val timeMinutesOfDay: Int? = null,
)

@Entity(tableName = "journal")
internal data class JournalEntity(
    @PrimaryKey val dateEpochDay: Long,
    val habitsJson: String,
    val morningRating: Int?,
    val customHabitsJson: String? = null,
    val note: String? = null,
)

@Entity(tableName = "custom_habits")
internal data class CustomHabitEntity(
    @PrimaryKey val id: String,
    val name: String,
    val supportsQuantity: Boolean,
    val supportsTime: Boolean,
    val sortOrder: Int,
)

@Entity(tableName = "meta")
internal data class MetaEntity(
    @PrimaryKey val key: String,
    val value: String,
)

@Dao
internal interface DayDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDay(day: DayEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWorkouts(workouts: List<WorkoutEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertZoneFloors(zones: ZoneFloorsEntity)

    @Query("DELETE FROM workouts WHERE dateEpochDay = :dateEpochDay")
    suspend fun clearWorkouts(dateEpochDay: Long)

    @Query("SELECT * FROM days WHERE dateEpochDay = :dateEpochDay")
    suspend fun day(dateEpochDay: Long): DayEntity?

    @Query("SELECT * FROM days WHERE dateEpochDay = :dateEpochDay")
    fun observeDay(dateEpochDay: Long): Flow<DayEntity?>

    @Query("SELECT * FROM days WHERE dateEpochDay BETWEEN :from AND :to ORDER BY dateEpochDay")
    suspend fun daysBetween(
        from: Long,
        to: Long,
    ): List<DayEntity>

    @Query(
        """
        SELECT
            dateEpochDay,
            sleepTotalSeconds,
            sleepDeepSeconds,
            sleepRemSeconds,
            sleepLightSeconds,
            sleepAwakeSeconds,
            sleepNeedSeconds,
            sleepOverallScore,
            sleepScoreComponentsJson,
            sleepAvgRespiration,
            sleepAvgHeartRate,
            sleepAvgStress,
            sleepAwakeCount,
            sleepStartEpochMillis,
            sleepEndEpochMillis,
            hrvLastNightAvgMs,
            hrvWeeklyAvgMs,
            hrvBalancedLowMs,
            hrvBalancedUpperMs,
            hrvStatus,
            restingHeartRate,
            bodyBatteryAtWake,
            bodyBatteryDuringSleep,
            steps,
            averageStress,
            hrSampleCount,
            bodyBatterySampleCount,
            trimpLoad,
            (hrSamplesJson IS NOT NULL) AS hasHrSamples,
            (bodyBatterySeriesJson IS NOT NULL) AS hasBodyBatterySeries
        FROM days
        WHERE dateEpochDay BETWEEN :from AND :to
        ORDER BY dateEpochDay
        """,
    )
    suspend fun daysSummaryBetween(
        from: Long,
        to: Long,
    ): List<DaySummaryRow>

    @Query("SELECT * FROM days WHERE dateEpochDay IN (:epochDays)")
    suspend fun daysByEpochDays(epochDays: List<Long>): List<DayEntity>

    @Query(
        """
        UPDATE days
        SET hrSampleCount = :hrSampleCount,
            bodyBatterySampleCount = :bodyBatterySampleCount,
            trimpLoad = :trimpLoad
        WHERE dateEpochDay = :dateEpochDay
        """,
    )
    suspend fun updateDerivedMetrics(
        dateEpochDay: Long,
        hrSampleCount: Int?,
        bodyBatterySampleCount: Int?,
        trimpLoad: Double?,
    )

    @Query("SELECT * FROM workouts WHERE dateEpochDay BETWEEN :from AND :to")
    suspend fun workoutsBetween(
        from: Long,
        to: Long,
    ): List<WorkoutEntity>

    @Query("SELECT * FROM zone_floors WHERE dateEpochDay = :dateEpochDay")
    suspend fun zoneFloors(dateEpochDay: Long): ZoneFloorsEntity?

    @Query("SELECT * FROM zone_floors ORDER BY dateEpochDay DESC LIMIT 1")
    suspend fun latestZoneFloors(): ZoneFloorsEntity?

    @Query("SELECT * FROM zone_floors WHERE dateEpochDay BETWEEN :from AND :to")
    suspend fun zoneFloorsBetween(
        from: Long,
        to: Long,
    ): List<ZoneFloorsEntity>

    @Query("SELECT * FROM workouts WHERE dateEpochDay = :dateEpochDay")
    suspend fun workoutsForDay(dateEpochDay: Long): List<WorkoutEntity>
}

@Dao
internal interface DayStatsDao {
    @Query("SELECT COUNT(*) FROM days")
    suspend fun dayCount(): Int

    @Query("SELECT MIN(dateEpochDay) FROM days")
    suspend fun earliestDay(): Long?

    @Query("SELECT MAX(dateEpochDay) FROM days")
    suspend fun latestDay(): Long?

    @Query("SELECT COUNT(*) FROM days")
    fun dayCountFlow(): Flow<Int>

    @Query("SELECT MIN(dateEpochDay) FROM days")
    fun earliestDayFlow(): Flow<Long?>

    @Query("SELECT MAX(dateEpochDay) FROM days")
    fun latestDayFlow(): Flow<Long?>
}

@Dao
internal interface JournalDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: JournalEntity)

    @Query("SELECT * FROM journal WHERE dateEpochDay = :dateEpochDay")
    suspend fun entry(dateEpochDay: Long): JournalEntity?

    @Query("SELECT * FROM journal WHERE dateEpochDay = :dateEpochDay")
    fun observeEntry(dateEpochDay: Long): Flow<JournalEntity?>

    @Query("SELECT * FROM journal WHERE dateEpochDay BETWEEN :from AND :to")
    suspend fun entriesBetween(
        from: Long,
        to: Long,
    ): List<JournalEntity>

    @Query("SELECT * FROM journal WHERE dateEpochDay BETWEEN :from AND :to")
    fun observeEntriesBetween(
        from: Long,
        to: Long,
    ): Flow<List<JournalEntity>>
}

@Dao
internal interface CustomHabitDao {
    @Query("SELECT * FROM custom_habits ORDER BY sortOrder ASC, name ASC")
    fun observeAll(): Flow<List<CustomHabitEntity>>

    @Query("SELECT * FROM custom_habits ORDER BY sortOrder ASC, name ASC")
    suspend fun all(): List<CustomHabitEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(habit: CustomHabitEntity)

    @Query("DELETE FROM custom_habits WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
internal interface MetaDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entity: MetaEntity)

    @Query("SELECT value FROM meta WHERE `key` = :key")
    suspend fun get(key: String): String?

    @Query("SELECT value FROM meta WHERE `key` = :key")
    fun observe(key: String): Flow<String?>
}

@Database(
    entities = [
        DayEntity::class,
        WorkoutEntity::class,
        ZoneFloorsEntity::class,
        JournalEntity::class,
        CustomHabitEntity::class,
        MetaEntity::class,
    ],
    version = 4,
    exportSchema = false,
)
abstract class MarginDatabase : RoomDatabase() {
    internal abstract fun dayDao(): DayDao

    internal abstract fun dayStatsDao(): DayStatsDao

    internal abstract fun journalDao(): JournalDao

    internal abstract fun customHabitDao(): CustomHabitDao

    internal abstract fun metaDao(): MetaDao

    companion object {
        val MIGRATION_1_2: Migration =
            object : Migration(1, 2) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE days ADD COLUMN sleepStartEpochMillis INTEGER")
                    db.execSQL("ALTER TABLE days ADD COLUMN sleepEndEpochMillis INTEGER")
                }
            }

        val MIGRATION_2_3: Migration =
            object : Migration(2, 3) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE days ADD COLUMN hrSampleCount INTEGER")
                    db.execSQL("ALTER TABLE days ADD COLUMN bodyBatterySampleCount INTEGER")
                    db.execSQL("ALTER TABLE days ADD COLUMN trimpLoad REAL")
                }
            }

        val MIGRATION_3_4: Migration =
            object : Migration(3, 4) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE journal ADD COLUMN customHabitsJson TEXT")
                    db.execSQL("ALTER TABLE journal ADD COLUMN note TEXT")
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `custom_habits` (" +
                            "`id` TEXT NOT NULL, " +
                            "`name` TEXT NOT NULL, " +
                            "`supportsQuantity` INTEGER NOT NULL, " +
                            "`supportsTime` INTEGER NOT NULL, " +
                            "`sortOrder` INTEGER NOT NULL, " +
                            "PRIMARY KEY(`id`))",
                    )
                }
            }
    }
}

internal object MetaKeys {
    const val LAST_SYNC_MILLIS = "last_sync_millis"
    const val LAST_SYNC_RESULT = "last_sync_result"
    const val LAST_SYNC_REPORT = "last_sync_report"
    const val LAST_CONNECTION_OUTCOME = "last_connection_outcome"
    const val LAST_CONNECTION_MILLIS = "last_connection_millis"
    const val API_KEY_EXPIRY_EPOCH_DAY = "api_key_expiry_epoch_day"
    const val TIME_ZONE = "time_zone"
}
