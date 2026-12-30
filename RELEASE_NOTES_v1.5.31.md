# XIRO V Companion v1.5.31

Voice-alert fix on top of v1.5.30 (`ae5853f`). Scope is TTS only. Streaming, transport, HitBox, and other features are unchanged.

This build was **not re-tested on hardware**. The owner's Nothing A065 (Android 16 / SDK 36) reported that Advanced **Test** spoke nothing and **Load voices** stayed empty. No phone, camera, or `/dev/kvm` was available here to confirm the device fix.

## What was wrong in v1.5.30

- Advanced Test called `loadVoices()` on `Dispatchers.IO` and `voiceAlerts.test()` on the main thread at the same time. `ensureEngine()` was not thread-safe, so two `TextToSpeech` instances could be created and the pending phrase could be lost.
- `availableVoices()` read `engine.voices` immediately after constructing the engine, before `onInit`, so the list stayed empty and nothing re-queried after init.
- `initFailed` stayed true for the rest of the session after one failed init.
- `requestDuck()` requested audio focus and never abandoned it, so other audio stayed ducked.
- `setLanguage` results `LANG_MISSING_DATA` / `LANG_NOT_SUPPORTED` were ignored. Speech used `USAGE_ASSISTANCE_ACCESSIBILITY`, which can route to the accessibility volume stream.

## Artifact

| Field | Value |
| --- | --- |
| File | `/opt/cursor/artifacts/xiro-v-companion-v1.5.31-direct.apk` |
| Package | `nl.xiro.xplorerv` |
| versionName | `1.5.31` |
| versionCode | `37` |
| Branch | `cursor/telemetry-virtual-drone-6466` |
| ABI | `arm64-v8a` |
| Signing | same debug certificate as earlier direct APKs, SHA-256 `32c1364e122526c131403ffd43404299eed76b963ae0a561e9235b1f253bc51a` |
| Install | over v1.5.30, same package and certificate |

| Size | 23,864,316 bytes |
| APK SHA-256 | `bf55db320e52f3105ccd12244203789e8337c740c59f1f2f1dea68e5ef9b3776` |
| Alignment | all `.so` LOAD segments `0x4000` (16 KB) |
| APK Sig Block | 42, v2 scheme, `unzip -t` clean |

ZIP size and SHA-256 are in the delivery report for this build.

## Tests

- `./gradlew testDebugUnitTest --offline`: **1059 tests, 0 failures, 0 errors, 0 skipped**
- `tools/virtual-drone/run_integration.sh`: **213 of 213 checks passed**
- `./gradlew :app:lintAnalyzeDebug --offline`: **16 definite incidents**
- New tests: `V1531VoiceAlertsRegressionTest` (7), using a fake TTS engine and the real `AppSettings.defaults()`.

## Fixes

1. **One engine, main thread.** `FlightVoiceAlerts` owns a single TTS engine. All engine access is confined to the main thread. State is Idle / Initializing / Ready / Failed.
2. **Test and Load wait for init.** `availableVoices` and Test wait up to 5 s for init before reading voices or speaking. Advanced Test no longer races Load on a background thread.
3. **Retry after failure.** A failed init can retry on the next request, at most once per 10 s.
4. **Audio focus released.** Ducking focus is abandoned when the utterance finishes or errors.
5. **Language and stream fallback.** Missing nl/en falls back to the default locale or the engine default voice. Speech uses navigation-guidance usage so alerts follow the guidance/media path rather than the accessibility stream.
6. **Status and diagnostics.** After Test or Load, Advanced shows `Spraak klaar: <engine>, <n> stemmen` or `Spraak niet beschikbaar: <reason>` (English equivalents too). The unified export includes `voice: engine=… init=… language=… voices=… lastError=…`.

Defaults stay: voice alerts on, volume 80, rate 0.90, soft calm female voice preference, no bundled audio.

## Invariants

- Identity remains read-only `cmd=3012`. Routes, subnets, repeater, and FC do not confirm.
- The probe stays off the main thread.
- `gpsMasked` / `gpsRedacted` stay on by default. Tests use Dam Square (`52.37310, 4.89250`).
- `cmd=3010&par=1` only; format-`par=0` is absent from source and DEX.
- 0 FC application bytes to `6660` / `6662` / `6666` / `6800` / `7088`.
- No `cmd=3003` or `cmd=3004`.
- No firmware upload or flash.
- `photoAutoModeSwitch` stays off by default.
- User-Agent is `XIRO-V-Companion/1.5.31`.
- Live-edge catch-up stays off: no seek and no playback-speed change.

## Not re-tested on hardware

The TTS rewrite was checked with unit tests that use a fake engine and the real `AppSettings.defaults()`, plus the virtual drone. Whether Test speaks and Load lists voices on the owner's Nothing A065 still needs a device pass.
