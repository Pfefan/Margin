# Architecture & Design Decisions

## Build & Dependency Versions

- **AGP 8.13.2 + Gradle 8.14.3** (`compileSdk 36`, `minSdk 34`): Hilt 2.58 is the last Hilt line compatible with AGP 8.x.
- **Kotlin 2.1.20 + KSP 2.1.20-2.0.1**: Compose BOM 2026.06.01 pins Compose 1.11.4, which is built against Kotlin 2.1.20.
- **Compose BOM 2026.06.01 & OkHttp 5.4.0**: Newest versions whose AARs support `compileSdk 36`.
- **kotlinx-serialization 1.9.0**: Compatible with Kotlin 2.1.20 metadata.
- **`:core:design` applies `kotlin.compose`** with `buildFeatures { compose = true }` so `@Composable` inline signatures match `:app`.
- **Repositories**: `google()` and `mavenCentral()` only.
- **Quality checks**: `ktlint` via `JavaExec` on `ktlint-cli` and `detekt` with `config/detekt/detekt.yml`.
- **Testing**: Plain JUnit 5 for JVM-only tests (`:core:domain`, HTTP client, mappers); Robolectric + JUnit 4 vintage engine for Room/WorkManager/Compose tests.

## Identity & Design System

- **App identity**: "Margin", package `app.margin.*`.
- **Typography**: IBM Plex Sans (copy) + Barlow (numbers), both SIL OFL, bundled in `core/design/src/main/res/font` with license files in `res/raw`.
- **Palette**: Dark "aurora on ink" palette with recovery teal, strain violet, sleep blue, and semantic status colors.

## Scoring & Domain Model

- **Usable day**: A day with at least one of sleep, HRV, heart rate, Body Battery, or workouts. Steps and stress alone do not count as usable.
- **Today view fallback**: Shows the empty state only when no usable day exists. Otherwise shows today if scored, or falls back to the newest scored day in the last 10 usable days with the reason today is not yet scored. Past days can be browsed and are scored against the baseline that existed prior to that day.
- **Recovery model**: Weighted z-score model (`HRV ln-z 0.40`, `RHR 0.20`, `sleep duration vs need 0.16`, `deep+REM share 0.08`, `sleep respiration 0.06`, `Body Battery at wake 0.10`) over a 28-day rolling baseline (calibrating below 14 nights). Requires night inputs (HRV, or sleep + resting HR) and at least 40% weight coverage. Sleep components use z-scores with minimum standard-deviation floors (`0.4 h`, `3 share points`, `0.4 breaths`, clipped to `±3`, requiring at least 7 prior nights).
- **Strain model**: Banister heart-rate-reserve TRIMP over the all-day 2-minute `dailyHeartRate` curve: `hrr * exp(1.92 * hrr) * 2 min`, mapped to `0–100` on a log scale (`STRAIN_LOG_SCALE = 400`, `STRAIN_LOG_REFERENCE_LOAD = 1500`). Workouts under 3 minutes or with zone sums exceeding duration are dropped at the mapper. Today's strain is computed from samples collected so far.
- **Habit journal**: Tri-state (`NotLogged` vs `Logged(quantity?)`) so "No" is never fabricated. Illness/injured days are excluded from recovery baselines. Habit-to-recovery correlations are shown after 21 entries.

## Data, Sync & API

- **HTTP & serialization**: OkHttp + `kotlinx-serialization` per endpoint (no Retrofit) so API shape changes stay localized. Both `GarminHttpClient` and offline replay decode through `GarminJson` with tolerant primitive serializers (`CalendarDateStringSerializer`, `EpochInstantSerializer`, lenient numeric/collection serializers).
- **Token lifecycle**: Exchanged into memory per sync run (24h lifetime), refreshed once on HTTP 401; 500 ms pacing between per-date calls and exponential backoff on HTTP 429. Token exchange lives in `TokenExchangeClient` to avoid a DI cycle with `BearerTokenBroker`.
- **Sync windows**: Automatic sync runs a 31-day backfill when fewer than 7 days are stored, and a 4-day window (today + 3 prior days) otherwise. Range limits are enforced per endpoint (31d for sleep/Body Battery/v2 summaries, 28d for HRV/steps/stress; activities paginated at 20/page). Periodic sync runs every 12 hours via WorkManager.
- **Sync status & connection state**: Each run persists a `SyncReport` and updates connection state (`connected` when at least one endpoint succeeds, `key_rejected` on 401/403; network failures never flip connection state to rejected). If all endpoints fail, WorkManager retries.
- **Storage**: Room + SQLCipher; HR samples and Body Battery series are stored as JSON columns on the day row.
- **Sleep need unit heuristic**: `DayMapper.sleepNeedToSeconds` converts values below `1440` (minutes-scale) to seconds at the mapper boundary.
- **Clock**: Zone-aware at call time so device time zone changes take effect without restarting.

## Security & Privacy

- **Secret storage**: API key and database passphrase are encrypted with Tink AEAD backed by an Android Keystore master key (`SecretCipher` abstraction for unit testability).
- **Database passphrase**: Generated as 32 ASCII printable bytes; `DatabaseAccess` opens the DB lazily and surfaces SQLCipher errors as `DatabaseState.UNREADABLE` without silently regenerating the passphrase.
- **Network & backup**: `allowBackup=false`, `usesCleartextTraffic=false`, strict host allowlist (`personal.connectapi.garmin.com`), and database/key files excluded from backup and device transfer.

## Scorer Inputs & API Sources

| Domain field | Garmin endpoint | DTO field |
| --- | --- | --- |
| `SleepNight.*` | `/sleep-service/sleep/dailySleepSummariesByDate` | `SleepSummaryDto.*` |
| `HrvNight.*` | `/hrv-service/hrv/daily/{from}/{to}` | `HrvSummaryDto.*` |
| `HeartRateDay.restingHeartRate`, `samples` | `/wellness-service/wellness/dailyHeartRate` | `DailyHeartRateDto.restingHeartRate`, `heartRateValues` |
| `BodyBatteryDay.series`, `levelAtSleep` | `/wellness-service/wellness/bodyBattery/reports/daily` | `BodyBatteryDailyReportDto.*` |
| `BodyBatteryDay.levelAtWake` | `/usersummary-service/usersummary/daily` | `bodyBatteryAtWakeTime` |
| `ActivityWorkout.*` | `/activitylist-service/activities/search/activities` | `SummarizedActivityDto.*` |
| `HeartRateZones.zoneFloors` | `/biometric-service/heartRateZones/v2` | `HeartRateZonesDto.zone{1..5}Floor` |
| `DayMetrics.steps` | `/usersummary-service/stats/steps/daily/{from}/{to}` | `StepsDailyStatDto.totalSteps` |
| `DayMetrics.averageStress`, fallback RHR | `/usersummary-service/v2/dailysummaries` & `/usersummary-service/stats/stress/daily/{from}/{to}` | `stress.avgLevel`, `heartRate.restingValue`, `overallStressLevel` |
| `JournalDay.entries` | Local only | — |
