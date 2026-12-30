# Engineering baseline (Fase 0)

Measured on `main` at `51caa9ec3f8497bd7dbf353d8d0def1ec94b17cf` (v1.5.32, versionCode 38). Review findings from the 1.5.31 / `e5e12a5` review are treated as hypotheses and checked against this tree.

This document records the current repository. It does not change production behaviour.

## Toolchain used for this baseline

| Item | Value |
| --- | --- |
| JDK | OpenJDK 17.0.21 (`jvmToolchain(17)`) |
| Gradle wrapper | 8.9 |
| Android Gradle Plugin | 8.7.3 |
| compileSdk / targetSdk / minSdk | 35 / 35 / 26 |
| Build-tools | 35.0.0 |
| Python | 3.12.3 |
| ffmpeg | present |

## Architecture map

Single-module Android app (`:app`), package `nl.xiro.xplorerv`.

| Area | Package / files | Role |
| --- | --- | --- |
| Application | `XiroApp`, `MainActivity` | Process entry, owns long-lived collaborators |
| Settings | `data/` | DataStore preferences, locale, UI copy |
| Network | `net/` | Camera HTTP, identity probe, RTSP session, Wi-Fi bind |
| Telemetry | `telemetry/` | UDP 6800 decode, passive TCP listen, battery/stream alerts |
| Safety / GPS | `gps/` | Encrypted last-known fix, flight log, safety ticker |
| Media | `media/` | SD list, download, MediaStore publish, Wi-Fi locks |
| Vision | `vision/` | HitBox TFLite detection and tracker |
| Voice | `voice/` | TTS engine, spoken alert machine |
| UI | `ui/` | Compose screens and ViewModels |
| Diagnostics | `diag/` | Crash log, unified export |
| Virtual drone | `tools/virtual-drone/` | Loopback mock and integration harness |

Largest production Kotlin files: `FpvViewModel` (1368), `CameraViewModel` (1156), `FpvScreen` (1088), `InfoIconButton` (981), `FpvHudOverlay` (942).

## Entrypoints

- `XiroApp.onCreate()` constructs settings, network, RTSP, UDP listeners, battery/stream/voice alerts, GPS store, flight log, and `FlightSafetyTicker`.
- `MainActivity` hosts Compose tabs: Fly, Camera, SD, Options.
- No other exported application components besides the launcher activity and the log-share `FileProvider`.

## Network flows

| Flow | Endpoint | Direction |
| --- | --- | --- |
| Camera HTTP | `192.168.1.254:80` | App sends Novatek commands; responses are XML |
| RTSP | `rtsp://192.168.1.254:554` | App pulls H.264; no seek / 1.0x playback |
| UDP telemetry | listen `0.0.0.0:6800` | Passive receive of 98-byte frames |
| FC TCP | `192.168.2.254:6660/6662/6666` | Listen only; 0 application bytes written |
| Repeater probe | `192.168.1.3` | Optional, off by default |

Identity is confirmed only by read-only `cmd=3012` with a Novatek/XIRO firmware id. Cleartext HTTP is allowlisted. `cmd=3003`/`3004` are blocked. SD format is `cmd=3010&par=1` only.

## Lifecycle, threading, shared state

- `XiroApp` holds process-wide mutable collaborators (`batteryAlerts`, `voiceAlerts`, listeners, RTSP session).
- `FpvViewModel` owns Fly UI state and calls `evaluateBatteryAlerts()` from `refreshCapture()`.
- `FlightSafetyTicker.onTick()` builds `VoiceAlertSample` and calls `voiceAlerts.onSample()`.
- `FlightVoiceAlerts` posts all engine work to the main looper.
- GPS saves use a single-thread executor in `FlightSafetyTicker`.
- UDP 6800 and passive TCP listeners run on their own threads.
- Compose screens read ViewModel `StateFlow`s.

Shared mutable state includes telemetry snapshots, RTSP player state, settings DataStore, encrypted GPS file, and alert-machine fields (`lastBatteryBand`, cooldown map, TTS pending phrase).

## Dependencies

From `gradle/libs.versions.toml` plus one direct coordinate:

- AndroidX Core 1.15.0, Lifecycle 2.8.7, Activity Compose 1.9.3, Compose BOM 2024.12.01
- DataStore 1.1.1, OkHttp 4.12.0, Media3 1.5.1, Coroutines 1.9.0
- MediaPipe tasks-vision 0.10.32 (not in the version catalog)
- Test: JUnit 4.13.2, Robolectric 4.14.1, AndroidX Test

No analytics SDK.

## Tests

| Measure | Value |
| --- | --- |
| Test Kotlin files | 127 |
| Unique `@Test` methods | 401 |
| Parameterized / `@Parameters` annotations | 5 |
| Executed debug unit/Robolectric cases | 1070 |
| `app/src/androidTest` | absent |

Debug unit tests exercise production Kotlin, including Robolectric Compose tests. The virtual-drone suite is a Python client against the Python mock, plus one Gradle invocation of `V1532StreamAlertSequenceTest`.

## CI

`.github/workflows/ci.yml`, permissions `contents: read`:

1. **Unit tests and debug APK** — `./gradlew testDebugUnitTest assembleDebug`
2. **Virtual-drone integration** — JDK 17, Gradle cache, `tools/virtual-drone/run_integration.sh`

CI does not run `testReleaseUnitTest`, `lint`, or `assembleRelease`.

## Release process

Published GitHub Releases attach a `*-direct.apk`. There is no Play publishing in CI.

`app/build.gradle.kts` signs release with `XIRO_RELEASE_*` env vars when `XIRO_RELEASE_STORE_FILE` is set. Otherwise release **falls back to the debug signing config**.

Verified certificates:

| Artifact | DN | SHA-256 |
| --- | --- | --- |
| Published `xiro-v-companion-v1.5.32-direct.apk` | `CN=Android Debug` | `32c1364e122526c131403ffd43404299eed76b963ae0a561e9235b1f253bc51a` |
| Local `assembleRelease` on this VM (no release env) | `CN=Android Debug` | `af8a24c2ec0a717a7d0c0f1f3d8ce0007e32e42b087ae84965a34e7bca1ecbc0` |

Signing is documented only. This baseline does not change it.

## Privacy and storage

- `gpsMasked` and `gpsRedacted` default to `true` in `AppSettings`.
- Last-known GPS is stored in `encrypted_gps.bin` (AES-GCM via Android Keystore).
- `backup_rules.xml` and `data_extraction_rules.xml` exclude `encrypted_gps.bin` and `flight_log.json`.
- Tests and the virtual drone use synthetic Dam Square coordinates `52.37310, 4.89250` and home `52.37280, 4.89960`.
- EN and NL `strings.xml` both contain 630 keys.

## Duplication and competing decisions

Battery thresholds live in `BatteryThresholds`:

- Beep, vibration, and HUD warn at 30% and go critical at 20%.
- Voice speaks 30 / 20 / 15 / 10. The extra 15% and 10% spoken levels are intended.
- A level re-arms only after the reading rises above threshold + 5%.
- A rise above 35% is treated as a battery swap: every level re-arms and voice cooldown/severity memory clears.
- Tab switch, `onStart`/`onStop`, UDP restart, and `finishSession()` do not reset battery or voice alert state. The first fresh sample after resume therefore still sees the previous reading, and a drop that happened off-tab is announced once at the most severe crossed voice level.

`VoiceAlertMachine`, `BatteryAlertMachine`, `HudAlertEvaluator`, and the `FlightSafetyTicker` peak label read those constants. Voice still has its own 18 s category cooldown, with a higher-severity crossing allowed to bypass it.

TTS audio attributes and the progress listener are applied in `FlightVoiceAlerts.onEngineInitLocked()`, after the engine reports ready.

GPS reliability is evaluated once by the process-wide `GpsFixSafetyTracker`. HUD, TelemetryScreen, voice, flight history, and speed read that result. Compose recomposition does not re-evaluate GPS safety. `finishSession()` does not reset that tracker, so backgrounding does not hide a jump that happened while the app was stopped. HUD speed is computed by `FlightSafetyTicker`, not during composition.

## Dead code and unused resources

Lint debug reported 215 `UnusedResources` warnings. That count includes generated and translation leftovers; it is not a confirmed dead-code list. MediaPipe is declared outside the version catalog (`UseTomlInstead`).

## Known limits

- Battery `b[52]` is a candidate field, shown as `~%`. It is not a verified flight-battery percentage.
- UDP 6800 fields other than heading, GPS, home, UTC, and RC/out channels remain candidate or unconfirmed (`FlightConstants`).
- v1.5.32 has not been re-flown on hardware.
- No emulator/instrumented suite is present.
- Release unit tests currently fail (see measured results).
- Release builds fall back to debug signing when production keys are absent.

## Measured baseline

Commands were run on this VM against `51caa9e` before any production change.

| Command | Exit | Result |
| --- | --- | --- |
| `./gradlew clean testDebugUnitTest` | 0 | 1070 tests, 1070 passed, 0 failed, 0 skipped |
| `./gradlew testReleaseUnitTest` | 1 | 1070 tests, 1060 passed, 10 failed, 0 skipped |
| `./gradlew assembleDebug` | 0 | `app/build/outputs/apk/debug/app-debug.apk` |
| `./gradlew assembleRelease` | 0 | signed with this VM debug cert |
| `./gradlew lint` | 0 | 0 errors, 270 warnings, 6 information |
| `./gradlew check` | 1 | failed because `testReleaseUnitTest` failed |
| `tools/virtual-drone/run_integration.sh` | 0 | `failed 0 of 220` |
| Instrumented / emulator tests | — | **BLOCKED** (no `androidTest` sources, no device) |

Release unit-test failures are Compose Robolectric tests that cannot resolve `androidx.activity.ComponentActivity`. `ui-test-manifest` is `debugImplementation` only:

- `FormatSdDialogRobolectricTest.formatConfirmStaysDisabledUntilCheckboxTicked`
- `FpvHudOverlayRobolectricTest.hudSurvivesHomeGpsAppearingWhileCameraRtspIsUnreachable`
- `FpvHudOverlayRobolectricTest.hudStripsStayCompactAndControlsLiveInSheet`
- `HitBoxOverlayLandscapeRobolectricTest.landscapeHitBoxStatusDoesNotOverlapHudOrControls`
- `HitBoxOverlayLayoutRobolectricTest.hitBoxStatusSlotDoesNotOverlapHudStatsOrControls`
- `HudStreamPresetLandscapeRobolectricTest.landscapeHudKeepsBannerBelowPresetsAndClearOfShutter`
- `HudStreamPresetLayoutRobolectricTest.portraitHudShowsAutoAndDistinctBitratesWithBannerBelowPresets`
- `HudWifiBadgeLandscapeRobolectricTest.landscapeWifiBadgeDoesNotCollideWithPresetsOrShutter`
- `HudWifiBadgePortraitRobolectricTest.portraitWifiBadgeAndTransportStayInsideTopStackWithoutOverlap`
- `TelemetryScreenPrivacyRobolectricTest.damSquareDroneAndHomeStayHiddenUntilLocationMaskIsToggledOff`

### Size

| Measure | Value |
| --- | --- |
| Production files under `app/src/main` (`.kt`/`.xml`) | 211 |
| Production Kotlin files | 184 |
| Production Kotlin LOC | 28609 |
| Production `.kt`+`.xml` LOC | 30818 |
| Test Kotlin files | 127 |
| Test LOC | 13893 |
| Unique `@Test` methods | 401 |
| Executed debug cases | 1070 |
| Compiler warnings observed (unique `w:` lines) | 9 |
| Lint | 0 errors, 270 warnings |

Compiler warnings are deprecation notices (`allNetworks`, `createTempDir`, `getParcelableExtra`, `get(String)`).

### Functional defects confirmed on this tree (not fixed in the baseline PR)

1. Spoken battery alerts use an 18 s cooldown and advance `lastBatteryBand` even when speech is suppressed, so a rapid 31→30→20→15→10→9 sequence speaks only the 30% phrase.
2. TTS audio attributes and the utterance listener are set before the Android `TextToSpeech` instance exists.
3. Release unit tests fail because Compose test manifest is debug-only.

Items 1 and 2 are in scope for the next remediation PR. Item 3 is recorded here only.
