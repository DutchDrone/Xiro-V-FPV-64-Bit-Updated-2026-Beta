# XIRO V Companion

[![CI](https://github.com/DutchDrone/Xiro-V-FPV-64-Bit-Updated-2026-Beta/actions/workflows/ci.yml/badge.svg)](https://github.com/DutchDrone/Xiro-V-FPV-64-Bit-Updated-2026-Beta/actions/workflows/ci.yml)

XIRO V Companion is an open-source 64-bit (arm64-v8a) Android FPV and camera companion for the **XIRO Xplorer V**. It is unofficial and not affiliated with XIRO.

The original XIRO Xplore app is 32-bit and does not install on modern Android phones. This companion talks to the drone’s Novatek NT96655 camera over the XIRO Wi-Fi / Range Extender network and shows live RTSP video, camera and SD controls, and passive flight telemetry. Flight and gimbal stay with the physical RC controller.

This repository is the source for **v1.5.30** (`versionCode` 36), package `nl.xiro.xplorerv`. The UI is available in Dutch and English. Minimum Android version: 8.0 (API 26).

## Download

Get the latest APK from [GitHub Releases](https://github.com/DutchDrone/Xiro-V-FPV-64-Bit-Updated-2026-Beta/releases/latest).

Install notes:

- The APK is **arm64-v8a** only.
- Requires Android 8.0 (API 26) or newer.
- Connect the phone to the **Range Extender** Wi-Fi, not a leftover drone or camera SSID.
- Newer builds install over earlier ones when they share the same signing certificate.

This is a **beta**. v1.5.30 has not been flight-tested after the live-edge catch-up removal. **Test on a real drone at your own risk.**

## Features

- **Live FPV.** RTSP from the camera (`rtsp://192.168.1.254:554`), Auto (UDP-first) / UDP / TCP transport, stream presets, and live-stream bitrate via `cmd=2014` only. Playback stays at 1.0x; the app does not seek the live RTSP session.
- **Wi-Fi tuning.** Low-latency Wi-Fi lock, network bind, and a live RSSI / link-speed / channel radar. The drone is confirmed only when the camera answers read-only `cmd=3012` with a genuine Novatek/XIRO firmware identity.
- **Camera control.** Record, photo, zoom, EV, HDR, ISO, white balance, sharpness, metering, anti-flicker, and date/time sync on the Novatek HTTP API (`192.168.1.254:80`).
- **Passive telemetry.** UDP `:6800` flight-state frames (battery, satellites, GPS lock, heading, speed, flight status) plus a listen-only view of FC TCP ports. GPS and Home are masked by default.
- **HitBox.** Optional on-device object detection (EfficientDet-Lite0 / Lite2). Off by default.
- **SD manager.** File list, thumbnails, resumable downloads, and microSD formatting.
- **Simple / Advanced mode** and a one-tap diagnostic export (GPS-redacted).

Default addresses: camera `192.168.1.254`, flight controller `192.168.2.254`.

## Safety and privacy

- GPS coordinates and Home position are **masked by default** on screen and redacted in exports.
- **No firmware files are included**, and the app never flashes firmware.
- SD format is **microSD only** (`cmd=3010&par=1`). Internal camera flash format is not used.
- The app **never writes camera Wi-Fi credentials** (`cmd=3003` / `cmd=3004`).
- The app **never sends commands to flight-controller ports** (`6660`, `6662`, `6666`, UDP `6800`). A TCP handshake may occur; no flight or telemetry payload is written.
- No analytics, no accounts, and no cloud calls.

## Build from source

Requirements: **JDK 17**, Android SDK with API 35, and (for the virtual drone) Python 3. Create a machine-local `local.properties` with your SDK path; that file is not committed.

```bash
./gradlew assembleDebug
```

Release signing uses the debug certificate unless you set all of these environment variables before `./gradlew assembleRelease`:

- `XIRO_RELEASE_STORE_FILE`
- `XIRO_RELEASE_STORE_PASSWORD`
- `XIRO_RELEASE_KEY_ALIAS`
- `XIRO_RELEASE_KEY_PASSWORD`

## Tests

```bash
./gradlew testDebugUnitTest
tools/virtual-drone/run_integration.sh
```

GitHub Actions CI runs the unit tests, assembles a debug APK, and runs the virtual-drone integration suite. That suite is headless: it uses Python 3, ffmpeg, and a loopback mock on the runner. It does not start an Android emulator and does not talk to drone hardware.

`tools/virtual-drone/` is loopback test tooling only. It is not packaged in the APK. The mock emits synthetic Dam Square telemetry.

## Changelog and license

- [CHANGELOG.md](CHANGELOG.md)
- [LICENSE](LICENSE) (MIT)

This project is a beta. **Test on a real drone at your own risk.**
