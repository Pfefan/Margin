# Margin

A private, WHOOP-inspired recovery and strain tracker for Android backed by Garmin's official Personal API. Everything is computed and stored locally on-device.

## What It Does

- **4-Pillar Home (`Overview`, `Sleep`, `Recovery`, `Strain`):** Swipeable daily dashboard with a month calendar sheet (color-coded Recovery dots) and pull-to-refresh sync.
- **Recovery (0–100%):** Weighted score from overnight `ln(HRV)`, resting HR, sleep duration vs. need, Deep+REM share, sleep respiration, and Body Battery at wake against a rolling 28-night baseline (excluding partial/illness days).
- **Strain (0.0–21.0) & Optimal Corridor:** Banister HRR-TRIMP strain from 2-minute heart rate samples with a Recovery-driven optimal strain target arc, Body Battery drain windows, and tappable workouts with full **HR Zone 1–5** breakdowns.
- **Sleep Planner & Stages:** Sleep performance %, Awake/Light/REM/Deep breakdown, nocturnal HR-dip timing, 4-day rolling sleep debt, sleep consistency %, and a live **recommended bedtime** calculator (`Peak 100%` / `Perform 85%` / `Get By 70%` + wake-time stepper).
- **Local Daily Guidance:** Deterministic rule engine on Overview combining illness signals, strain corridor, sleep debt, nocturnal HR dip, and statistically valid journal correlations into 1–3 concrete actions for the day.
- **Trends & Weekly Review:** `7D` / `30D` interactive charts with a 25th–75th percentile baseline band, drag scrubber, Avg/Min/Max tiles, and a week-over-week **Weekly Review** picking one focus area for next week.
- **Habit Journal:** Log yesterday's habits + 1–5 morning feel; surfaces diverging impact bars once enough samples are collected (`≥ 21` entries, `≥ 5` per group).
- **Bilingual:** English and German (`values/` & `values-de/`).

## Development

Requires **JDK 17–21** (Gradle 8.14 does not run on JDK 25) and **Android SDK platform 36**. Set `sdk.dir` in `local.properties`.

```bash
./gradlew :app:assembleDebug   # build debug APK
./gradlew :app:installDebug    # install on connected USB device
./gradlew ci                   # full check: build, unit tests, ktlint, detekt, Android lint
./gradlew test                 # unit tests across all modules
./gradlew ktlintFormat         # auto-format Kotlin sources
./gradlew ktlint detekt        # formatting + static analysis
```

## Device Setup

1. Generate a Personal API token at **connect.garmin.com → Settings → Personal API token** (1-year validity recommended).
2. Install the debug APK.
3. Open **Settings / Optionen → API key**, paste the key, set its expiry date, and tap **Save** (runs a connection test and stores the key encrypted via Android Keystore + Tink AEAD).
4. Tap **Sync now** or **Load history (31 days)** to backfill. Periodic background sync runs every 12 hours via WorkManager.

