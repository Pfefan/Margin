package app.margin.core.data.repo

import app.margin.core.data.db.DayStatsDao
import app.margin.core.data.db.MetaDao
import app.margin.core.data.db.MetaEntity
import app.margin.core.data.db.MetaKeys
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

@Singleton
internal class DefaultSyncMetadataRepository
    @Inject
    constructor(
        private val metaDao: MetaDao,
        private val dayStatsDao: DayStatsDao,
    ) : SyncMetadataRepository {
        private val json =
            Json {
                ignoreUnknownKeys = true
                encodeDefaults = true
            }

        override suspend fun lastSyncMillis(): Long? = metaDao.get(MetaKeys.LAST_SYNC_MILLIS)?.toLongOrNull()

        override suspend fun setLastSyncMillis(millis: Long) {
            metaDao.put(MetaEntity(MetaKeys.LAST_SYNC_MILLIS, millis.toString()))
        }

        override suspend fun lastSyncResult(): String? = metaDao.get(MetaKeys.LAST_SYNC_RESULT)

        override suspend fun setLastSyncResult(result: String) {
            metaDao.put(MetaEntity(MetaKeys.LAST_SYNC_RESULT, result))
        }

        override suspend fun daysStored(): Int = dayStatsDao.dayCount()

        override suspend fun storedRange(): StoredRange? {
            val first = dayStatsDao.earliestDay() ?: return null
            val last = dayStatsDao.latestDay() ?: return null
            return StoredRange(first, last)
        }

        override fun observeSyncStatus(): Flow<SyncStatusSnapshot> =
            combine(
                metaDao.observe(MetaKeys.LAST_SYNC_MILLIS),
                metaDao.observe(MetaKeys.LAST_SYNC_RESULT),
                dayStatsDao.dayCountFlow(),
                combineRange(),
                metaDao.observe(MetaKeys.LAST_SYNC_REPORT),
            ) { lastSync, lastResult, days, range, reportJson ->
                SyncStatusSnapshot(
                    lastSyncMillis = lastSync?.toLongOrNull(),
                    lastResult = lastResult,
                    daysStored = days,
                    storedRange = range,
                    report = reportJson?.let { decodeReport(it) } ?: SyncReport.EMPTY,
                )
            }

        private fun combineRange(): Flow<StoredRange?> =
            combine(dayStatsDao.earliestDayFlow(), dayStatsDao.latestDayFlow()) { first, last ->
                if (first != null && last != null) StoredRange(first, last) else null
            }

        override suspend fun setSyncReport(report: SyncReport) {
            metaDao.put(MetaEntity(MetaKeys.LAST_SYNC_REPORT, json.encodeToString(SyncReport.serializer(), report)))
        }

        override suspend fun syncReport(): SyncReport = metaDao.get(MetaKeys.LAST_SYNC_REPORT)?.let { decodeReport(it) } ?: SyncReport.EMPTY

        private fun decodeReport(jsonText: String): SyncReport =
            runCatching { json.decodeFromString(SyncReport.serializer(), jsonText) }.getOrDefault(SyncReport.EMPTY)
    }

@Singleton
internal class DefaultConnectionStateRepository
    @Inject
    constructor(
        private val metaDao: MetaDao,
    ) : ConnectionStateRepository {
        override fun observeConnectionState(): Flow<ConnectionStateSnapshot> =
            combine(
                metaDao.observe(MetaKeys.LAST_CONNECTION_OUTCOME),
                metaDao.observe(MetaKeys.LAST_CONNECTION_MILLIS),
            ) { outcome, millis ->
                ConnectionStateSnapshot(outcome?.let { mapOutcome(it) }, millis?.toLongOrNull())
            }

        override suspend fun setConnectionOutcome(
            outcome: ConnectionTestOutcome?,
            millis: Long,
        ) {
            metaDao.put(MetaEntity(MetaKeys.LAST_CONNECTION_OUTCOME, outcome?.name ?: ""))
            metaDao.put(MetaEntity(MetaKeys.LAST_CONNECTION_MILLIS, millis.toString()))
        }

        override suspend fun clearConnectionOutcome() {
            metaDao.put(MetaEntity(MetaKeys.LAST_CONNECTION_OUTCOME, ""))
            metaDao.put(MetaEntity(MetaKeys.LAST_CONNECTION_MILLIS, ""))
        }

        override suspend fun connectionState(): ConnectionStateSnapshot =
            ConnectionStateSnapshot(
                outcome = metaDao.get(MetaKeys.LAST_CONNECTION_OUTCOME)?.let { mapOutcome(it) },
                millis = metaDao.get(MetaKeys.LAST_CONNECTION_MILLIS)?.toLongOrNull(),
            )

        private fun mapOutcome(raw: String): ConnectionTestOutcome? =
            if (raw.isBlank()) null else ConnectionTestOutcome.entries.firstOrNull { it.name == raw }
    }
