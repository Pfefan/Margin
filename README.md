# Margin

A private recovery-tracking Android app for a Garmin band. Syncs from Garmin's official
Personal API, computes recovery and strain scores locally, and presents a dark, data-first UI.
No server, no cloud AI, no analytics.

## Modules

| Module | Contents |
| --- | --- |
| `:app` | MainActivity, Hilt application, Today, Journal, and Settings screens |
| `:core:design` | Compose design system: palette, typography, spacing, reusable components, progress dial |
| `:core:domain` | Pure Kotlin/JVM domain logic: recovery & strain scoring, baselines, summaries, trend alerts, journal correlations |
| `:core:data` | Garmin API client, token exchange, Tink+DataStore secret storage, Room+SQLCipher database, repositories, background sync |

## Build

Requires JDK 17+ (Temurin 21 verified) and Android SDK with platform 36. Set `sdk.dir` in
`local.properties` and ensure `JAVA_HOME` points to JDK 17–21.

```bash
./gradlew :app:assembleDebug   # build the debug APK
./gradlew ci                   # run build, unit tests, ktlint, detekt, and Android lint
./gradlew test                 # unit tests only
./gradlew ktlint detekt        # formatting and static analysis only
./gradlew ktlintFormat         # auto-format Kotlin sources
```

## Setup & Device Install

1. Create a Personal API key at **connect.garmin.com → Settings → Personal API token** (pick 1-year validity).
2. Enable USB debugging on your Android device and install the debug build:
   ```bash
   ./gradlew :app:installDebug
   ```
3. Open **Settings → API key**, paste your key, pick its expiry date, and tap **Save**.
   The connection test runs on save; if it succeeds, the key is stored encrypted on-device
   (Tink AEAD with an Android Keystore master key).
4. Use **Sync now** (or **Load history** for a 31-day backfill) to pull data on demand.
   A periodic 12-hour background sync is scheduled automatically.

## Test Fixtures & Offline Replay

Synthetic parser fixtures live in `core/data/src/test/fixtures`.

To run the production scoring pipeline offline against your own probe dump (`garmin_probe.py`),
copy the JSON files into the git-ignored directory `core/data/src/test/fixtures/private/official/`:

```bash
mkdir -p core/data/src/test/fixtures/private/official
cp /path/to/garmin_dump/*.json core/data/src/test/fixtures/private/official/
./gradlew :core:data:testDebugUnitTest --tests "app.margin.core.data.test.PrivateDumpReplayTest"
```

The test writes an anonymized statistics report to `core/data/build/replay/replay.txt`
(under `build/`, which is git-ignored). When the private directory is absent or empty,
the replay test skips cleanly.

## Privacy

- `allowBackup=false` and `usesCleartextTraffic=false`; network security config forbids cleartext.
- Host allowlist interceptor blocks any host other than `personal.connectapi.garmin.com`.
- Local database is encrypted with SQLCipher using a randomly generated passphrase wrapped by the Android Keystore.
- No analytics, no crash reporting, and no Google Play Services dependencies.
