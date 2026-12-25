# XIRO V Companion

XIRO V Companion is a 64-bit Android FPV and camera companion for the **XIRO Xplorer V**. It talks to the drone’s Novatek NT96655 camera over the XIRO Wi-Fi / Range Extender network and shows live RTSP video, camera/SD controls, and passive flight telemetry.

This repository is the source for **v1.5.24** (`versionCode` 30), package `nl.xiro.xplorerv`. The app is Kotlin/AndroidX and targets modern `arm64-v8a` phones. Minimum Android version: 8.0 (API 26). The UI is available in Dutch and English.

The original XIRO app is a 32-bit packed client. This companion is an independent diagnostic and FPV tool. It does not send flight-control commands.

## What it does

- **Live FPV.** Full-bleed RTSP from `rtsp://192.168.1.254:554/xxx.mov`, with a compact HUD, photo/record controls, and stream presets.
- **RTSP transport.** Default **Auto (UDP-first)**. Auto starts UDP and falls back to TCP after about 2.5 seconds without a first frame. **UDP** stays UDP with no fallback. **TCP** is the stable interleaved option.
- **Wi-Fi Tuning.** Live RSSI / link-speed / channel radar, optional HUD badge, low-latency Wi-Fi lock and network bind, live-stream bitrate via `cmd=2014` only, and a live-edge catch-up threshold.
- **HitBox.** On-device object detection with MediaPipe EfficientDet Lite0 / Lite2. Off by default.
- **SD manager.** Camera file list (`cmd=3015`), gallery download, and resumable downloads that restart when `ETag`, `Last-Modified`, or `Content-Range` no longer match.
- **Passive telemetry.** Listens to UDP `:6800` 98-byte flight-state frames and to FC TCP `6660` / `6662` / `6666`. Heading, GPS, home, RC channels, and candidate battery are decoded from live frames. Unknown fields stay marked as candidates or `—`.
- **Unified debug export.** One report with app/settings, Wi-Fi radar, camera readbacks, link events, UDP `:6800`, and passive TCP stats. Copy or share from Advanced & Diagnose.

Connect the phone to the **Range Extender** Wi-Fi, not a leftover drone or camera SSID. Default addresses:

| Role | Address |
| --- | --- |
| Camera / Novatek NT96655 | `192.168.1.254` |
| RTSP | `rtsp://192.168.1.254:554/xxx.mov` |
| Flight controller | `192.168.2.254` |
| Range Extender probe | `192.168.1.3` (off by default) |

## Safety invariants

- The passive listener sends **0 application bytes** to FC ports `6660`, `6662`, `6666`, and UDP `6800`. A TCP handshake is unavoidable; no flight or telemetry payload is written.
- SD format uses **`cmd=3010&par=1` only**. `par=0` is rejected.
- The app never issues Wi-Fi credential writes **`cmd=3003`** or **`cmd=3004`**.
- GPS is **masked and redacted by default** (`gpsMasked` / `gpsRedacted`). Exports strip drone/home coordinates and UDP `b[3..18]`.
- Photo auto mode-switch (`cmd=3001`) is **off by default**. Idle photo uses `cmd=1001`. Recording snapshot uses `cmd=2017`.
- Live bitrate changes use `cmd=2014` and do not rewrite SD recording bitrate `cmd=2013`.

## Build and test

JDK 17 and an Android SDK with API 35 are required. Create `local.properties` with your SDK path; that file is machine-local and is not part of the published source archive.

```bash
./gradlew testDebugUnitTest
tools/virtual-drone/run_integration.sh
./gradlew assembleRelease
```

Expected results for this tree:

- Unit / Robolectric: **990** tests
- Virtual-drone integration: **206** checks
- Release APK: `app/build/outputs/apk/release/app-release.apk`

`tools/virtual-drone/` is loopback test tooling only. It is not packaged in the APK. The mock emits synthetic Dam Square telemetry (`52.37310, 4.89250`) and generates its media fixtures on first start. See `tools/virtual-drone/README.md`.

Offline unit tests:

```bash
./gradlew testDebugUnitTest --offline
```

Use `--offline` only after dependencies are already cached.

## Hardware-test notes

Live FPV, the Novatek command list, firmware `UG3300_C_FW_4.9.1_150827_H`, and UDP `:6800` frames were confirmed on a real Xplorer V during earlier hardware sessions. Later work, including Auto UDP-first fallback, Wi-Fi lock, live radar, and the v1.5.23 truncated `cmd=3015` parser fix, was verified with unit tests and the virtual-drone harness.

This source tree was last packaged from a VM with no phone, camera, or `/dev/kvm`. Whether Auto keeps UDP on the real LIVE555 stream, whether the 2.5 s TCP fallback is needed, and whether the Wi-Fi lock and radar RSSI are granted on a given phone remain unconfirmed until the next device test.

`cmd=3001` remains experimental. Balanced preset `2010=2` is unconfirmed; the app falls back to `2010=0` if the camera rejects it. Candidate battery `b[52]` stays labeled `~%`. Camera register `cmd=3019` is not flight-battery percentage.

## License

MIT License. See [LICENSE](LICENSE).
