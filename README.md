# Margin

A private, recovery and strain tracker for Android backed by Garmin's official Personal API. Everything is computed and stored locally on-device.

## What It Does

- **4-Pillar Home (`Overview`, `Sleep`, `Recovery`, `Strain`):** Swipeable daily dashboard with a month calendar sheet (color-coded Recovery dots), interactive intraday **Body Battery & Heart Rate** charts, and pull-to-refresh sync.
- **Recovery (0–100%):** Weighted score from overnight `ln(HRV)`, resting HR, sleep duration vs. need, Deep+REM share, sleep respiration, and Body Battery at wake against a rolling 28-night baseline (excluding partial/illness days).
- **Strain (0.0–21.0) & Optimal Corridor:** Banister HRR-TRIMP strain from 2-minute heart rate samples with a Recovery-driven optimal strain target arc, Body Battery drain windows, and tappable workouts with sliced **HR curves**, Activity Strain, and **HR Zone 1–5** breakdowns.
- **Sleep Planner & Stages:** Sleep performance %, Awake/Light/REM/Deep breakdown, nocturnal HR-dip timing, 4-day rolling sleep debt, sleep consistency %, and a live **recommended bedtime** calculator (`Peak 100%` / `Perform 85%` / `Get By 70%` + wake-time stepper).
- **Home Screen Widget & Notifications:** Compact transparent `4×1` (or expandable `4×2`) Jetpack Glance widget with Sleep, Recovery, and Strain rings, plus optional morning recovery summaries and Sleep Planner bedtime reminders.
- **Local Daily Guidance & Optional On-Device AI Coach:** Deterministic rule engine on Overview combining illness signals, strain corridor, sleep debt, nocturnal HR dip, and journal correlations—plus an opt-in offline LLM coach via LiteRT-LM.
- **Trends & Weekly Review:** `7D` / `30D` / `90D` / `180D` interactive charts with a 25th–75th percentile baseline band, drag scrubber, Avg/Min/Max tiles, and a week-over-week **Weekly Review**.
- **Habit Journal:** Built-in and custom habits (with optional count and time-of-day tracking), daily notes, 1-tap auto-fill from yesterday, Overview quick card, and diverging impact bars (`≥ 21` entries, `≥ 5` per group).
- **Bilingual:** English and German (`values/` & `values-de/`).

## On-Device AI Coach (Optional)

Margin can run an offline coach on Android using **LiteRT-LM** (no cloud calls, no Play Services required). Models are not bundled in the APK. Download a `.litertlm` file onto your phone, then open **Settings → On-device AI (Beta) → Import `.litertlm` model**.

Margin currently uses LiteRT-LM `0.16.1`. The RAM tiers are estimates, and none of these models has been verified in Margin yet.

| Device RAM | Model | File | Status |
|---|---|---|---|
| **6–8 GB** | [Gemma 3 1B IT](https://huggingface.co/litert-community/Gemma3-1B-IT) | `gemma3-1b-it-int4.litertlm` | Untested on `0.16.1` |
| **8–11 GB** | [Gemma 4 E2B](https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm) | `gemma-4-E2B-it.litertlm` (~2.6 GB) | Untested on `0.16.1` |
| **12+ GB** | [Gemma 4 E4B](https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm) | `gemma-4-E4B-it.litertlm` (~3.65 GB) | Untested on `0.16.1` |
| **12+ GB** | [Qwen3 4B Instruct 2507](https://huggingface.co/litert-community/Qwen3-4B-Instruct-2507) | `qwen3_4b_instruct_2507_mixed_int4.litertlm` (~2.5 GiB) | Community benchmark on `0.16.0` (GPU and CPU); its card reports a chat template problem on newer versions |

Gemma 4 and Qwen3 are Apache 2.0 and ungated. Gemma 3 1B uses the Gemma license, which you must accept while signed in to Hugging Face before downloading.

## Development

Requires **JDK 17–21** and **Android SDK platform 36**. Set `sdk.dir` in `local.properties`.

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
3. Open **Settings / Einstellungen → API key**, paste the key, set its expiry date, and tap **Save** (runs a connection test and stores the key encrypted via Android Keystore + Tink AEAD).
4. Tap **Sync now** or **Load history** to backfill. Periodic background sync runs every 12 hours via WorkManager.