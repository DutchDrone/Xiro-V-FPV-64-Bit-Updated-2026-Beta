# XIRO V Companion v1.5.32

HitBox and stream/signal warnings on top of v1.5.31 (`69f5663`). Streaming and reconnect behavior are unchanged: no new restarts and no seek.

This build was **not re-tested on hardware**. No phone, camera, or `/dev/kvm` was available here.

## Artifact

| Field | Value |
| --- | --- |
| File | `/opt/cursor/artifacts/xiro-v-companion-v1.5.32-direct.apk` |
| Package | `nl.xiro.xplorerv` |
| versionName | `1.5.32` |
| versionCode | `38` |
| Branch | `cursor/telemetry-virtual-drone-6466` |
| ABI | `arm64-v8a` |
| Signing | same debug certificate as earlier direct APKs, SHA-256 `32c1364e122526c131403ffd43404299eed76b963ae0a561e9235b1f253bc51a` |
| Install | over v1.5.31, same package and certificate |

| Size | 23,876,928 bytes |
| APK SHA-256 | `62206ef9eaea2d969cea1154aa7916d1e05bcc45f3024caa9a41d3ea1055fae8` |
| Alignment | all `.so` LOAD segments `0x4000` (16 KB) |
| APK Sig Block | 42, v2 scheme, `unzip -t` clean |

ZIP size and SHA-256 are in the delivery report for this build.

## Tests

- `./gradlew testDebugUnitTest --offline`: **1070 tests, 0 failures, 0 errors, 0 skipped**
- `tools/virtual-drone/run_integration.sh`: **220 of 220 checks passed**
- `./gradlew :app:lintAnalyzeDebug --offline`: **16 definite incidents**
- New tests: `V1532ClosedLoopTest`, `V1532PersonVoiceRegressionTest`, `V1532StreamAlertSequenceTest`, `StreamAlertOptionsRobolectricTest`, using `AppSettings.defaults()`.

## Changes

1. **HitBox categories.** Multi-select groups over the 80 COCO labels: People, Vehicles, Air & water, Animals, Street, Sport, Belongings, Other. Default all on. Old `all` / `people` / `animals` / `vehicles` values migrate. Empty selection falls back to all. Summary is `Alles` or `N categorieën`.
2. **Dutch and English labels.** Overlay uses Dutch names when the app is Dutch.
3. **Extra thin stroke.** First option is Extra thin (1 dp). Default stays Normal 2.5 dp.
4. **Tracker.** Greedy IoU ≥ 0.3 on the same label, 600 ms hold, EMA alpha 0.50, stable track ids, score hysteresis for established tracks. Tap highlight follows the track id.
5. **Direction arrow.** Visual only. When a highlighted box center is outside the central 15% deadzone, a small edge arrow points toward it. Default on. Never sends a command.
6. **Stream warnings.** Thin FPV top banner: yellow `Beeld hapert` after 1 s without a new frame, red `Beeld weg, opnieuw verbinden... Ns` after 2 s or link-critical loss, green `Beeld hersteld` for 2 s after recovery. No banner before the first live frame. Red plays one beep and one short vibration plus voice. Yellow and recovery speak once. Cooldown 20 s per level, re-armed only after recovery. Options: Waarschuwingstoon and Trillen, default on. Banner shows on FPV; beep, vibration, and voice fire anywhere while connected.
7. **Person speech gate.** `FlightVoiceAlerts.speakPerson()` now respects Voice alerts and the HitBox person-alert toggle.
8. **Intentional RTSP stops stay silent.** Background, record start/stop, and SD download call `stopRelease(intentional = true)`. The observer resets without a banner, beep, vibration, or `Beeld hersteld`.
9. **Restart stays lost until a new frame.** After live video, Connecting / DecoderReady / `firstFrameRendered=false` / `lastFrameAt<=0` keep the gap from the last real frame across `stopRelease()` and `start()`. `Beeld hersteld` plays only after a new rendered frame.
10. **Alert timing.** The observer reads `lastRenderedFrameAt()` directly and ticks every 200 ms.
11. **Highlight lock.** A tap keeps the highlight on that track until tapped again, tapped elsewhere, or the track is gone for more than 600 ms. The highlight does not jump to another same-label object.

## Invariants

- Identity remains read-only `cmd=3012`. Routes, subnets, repeater, and FC do not confirm.
- The probe stays off the main thread.
- `gpsMasked` / `gpsRedacted` stay on by default. Tests use Dam Square (`52.37310, 4.89250`).
- `cmd=3010&par=1` only; format-`par=0` is absent from source and DEX.
- 0 FC application bytes to `6660` / `6662` / `6666` / `6800` / `7088`.
- No `cmd=3003` or `cmd=3004`.
- No firmware upload or flash.
- `photoAutoModeSwitch` stays off by default.
- User-Agent is `XIRO-V-Companion/1.5.32`.
- Live-edge catch-up stays off: no seek and no playback-speed change.
- Stream warnings observe only. They do not restart or seek the player.

## Not re-tested on hardware

HitBox tracking, the direction arrow, stream banners, beep, and vibration were checked with unit tests and the virtual drone. A device pass on the owner's phone and a real Xplorer V is still needed.
