# XIRO V Companion

[![CI](https://github.com/DutchDrone/Xiro-V-FPV-64-Bit-Updated-2026-Beta/actions/workflows/ci.yml/badge.svg)](https://github.com/DutchDrone/Xiro-V-FPV-64-Bit-Updated-2026-Beta/actions/workflows/ci.yml)
[![Latest release](https://img.shields.io/github/v/release/DutchDrone/Xiro-V-FPV-64-Bit-Updated-2026-Beta)](https://github.com/DutchDrone/Xiro-V-FPV-64-Bit-Updated-2026-Beta/releases/latest)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

**XIRO V Companion** is an unofficial, open-source 64-bit (arm64-v8a) Android FPV and camera companion for the **XIRO Xplorer V**. It is for modern phones where the original 32-bit XIRO app no longer installs — that app had a good run, and then Android stopped inviting it in. The companion shows live camera video, camera and SD controls, optional on-device HitBox detection, voice alerts, and read-only flight telemetry. GPS and Home stay masked by default. There is no account and no cloud. This is a **beta**: source on `main` is **v1.5.32** (`versionCode` 38), and that build has not been re-tested on the owner's phone. **Test on a real drone at your own risk.**

## Contents

- [Download](#download)
- [Features](#features)
- [What it does not do](#what-it-does-not-do)
- [Privacy & safety](#privacy--safety)
- [Compatibility](#compatibility)
- [Documentation](#documentation)
- [Build from source](#build-from-source)
- [Tests & CI](#tests--ci)
- [Contributing](#contributing)
- [Changelog](#changelog)
- [License](#license)
- [Disclaimer](#disclaimer)

## Download

Get the latest APK from **[GitHub Releases (latest)](https://github.com/DutchDrone/Xiro-V-FPV-64-Bit-Updated-2026-Beta/releases/latest)**.

1. Download the APK on an **arm64** phone running **Android 8.0 (API 26)** or newer.
2. Allow installs from the browser or file manager you used (unknown sources / Install unknown apps). The menu name depends on the Android version.
3. Install the APK, join the **Range Extender** Wi-Fi, and open **XIRO V Companion**.

Newer builds install over earlier ones when they share package `nl.xiro.xplorerv` and the same signing certificate. The UI is Dutch or English.

Default addresses: camera `192.168.1.254`, flight controller `192.168.2.254`.

## Features

Simple mode keeps the Fly screen calm. Advanced mode puts the extra switches back. You can change mode later in Options without losing settings.

### Live view & HUD

- RTSP live view from the camera. Default URL: `rtsp://192.168.1.254:554/xxx.mov`.
- Tabs: **Fly**, **Camera**, **SD**, **Options**.
- HUD shows Wi-Fi, RTSP transport, UDP 6800 rate, heading, candidate battery, distance to home, GPS (masked by default), GPS-derived speed, SD remaining, and resolution.
- Photo, record, and preview zoom 1×–4× (pinch; double-tap resets). Preview zoom stays on the phone.
- Playback stays at 1.0×. The app does not seek the live RTSP session.
- Stream presets: **Range** 1.5 Mbps, **Balanced** 3.0 Mbps, **Sharp** 4.5 Mbps (default), plus **Auto**.

### Camera & recording

- Photo, record, photo size, and recording resolution chips (`1080p30` / `720p60` / `720p30` / `480p120`). Many `par` labels are firmware-dependent; the app re-reads camera status after a write.
- Advanced adds EV, HDR/WDR, ISO, white balance, camera sharpness, metering, recording bitrate (`cmd=2013`), anti-flicker, camera zoom (`cmd=2031`), and auto time sync (default on).
- Keep-alive during Live uses `cmd=3016`.

### SD card

- File list, thumbnails, filters for all / videos / photos.
- Downloads go to `Movies/XIRO V` (videos) and `Pictures/XIRO V` (photos). Interrupted downloads can resume from a `.part` file.
- **Format SD** is Advanced-only, two-step, and microSD only (`cmd=3010&par=1`). Internal flash is never formatted.

### HitBox

- Optional on-device object detection. Default **Off**.
- Models: **Fast (Lite0)** default, **Sharp (Lite2)**.
- Advanced settings include color, box style, confidence (default 50%), categories, max boxes (default 5), and speed (default Normal ~5 fps).
- Optional person alert, default Off.

### Voice & alerts

- Spoken GPS, link, battery, SD, and camera alerts. Default **On**. Unknown values stay silent.
- Battery HUD / vibrate / tone at about **30%** and **20%** (candidate telemetry). Battery alert default On.
- Advanced: voice picker, volume default 80%, speech rate default 0.90, **Load voices**, **Test**.
- v1.5.31: Test and Load wait for the speech engine; a status line appears under the buttons; a failed start can retry after 10 seconds. Copy/Share logs include a `voice:` line.

### Wi-Fi tuning

- RTSP transport default **Auto**: start on UDP, fall back to TCP after about 2.5 s without a first frame. UDP stays UDP. TCP is the steadier choice.
- Low-latency Wi-Fi lock default On. Live RSSI / link-speed / channel radar in Advanced.
- Live-stream bitrate slider default **4.5 Mbps** (`cmd=2014` only; SD recording quality is unchanged).
- The drone is confirmed only when the camera answers read-only `cmd=3012` with a Novatek/XIRO firmware identity (`UG3300…` or `NT966`).

### Diagnostics

- Advanced → **Log & telemetry**: **Copy all** / **Share all**. Share writes a `.txt` file. GPS stays redacted while anonymous export is on (default).
- Diagnostics, telemetry listen-only views, crash log, and a diagnostic bundle.
- Last known position stays hidden until you reveal it on the phone.

### Languages NL/EN

- **Options → Language:** NL, EN, or System (default System).
- Voice phrases follow the app language.

## What it does not do

- **No flight or gimbal control.** Those stay with the RC. The app listens to flight-controller ports and does not send flight or gimbal commands.
- **No in-app map.** The HUD shows heading, masked GPS, and distance to home. You can usually see the drone from where you are standing.
- **No firmware flashing.** System info is reference only. The app never writes firmware.
- **No camera Wi-Fi credential writes.** `cmd=3003` and `cmd=3004` are blocked, including in the custom command field.

## Privacy & safety

- **GPS mask** defaults On. The Fly HUD shows `••.•••, •.•••` instead of coordinates.
- **Anonymous export (clear GPS)** defaults On.
- Last known position is stored encrypted (AES-256-GCM). **Erase GPS data** deletes it from the phone.
- SD format is microSD only (`cmd=3010&par=1`).
- The app never sends application commands to flight-controller ports `6660`, `6662`, `6666`, UDP `6800`, or `7088`.
- The Gradle dependency list has no analytics SDK. The app talks to the camera and flight controller on the local drone network.

This project is unofficial and not affiliated with XIRO.

## Compatibility

Verified in this repository:

- Phone: **arm64-v8a**, **Android 8.0 (API 26)** or newer. The APK is arm64 only.
- Link: phone joined to the **Range Extender** Wi-Fi. Diagnostics: green transmitter LED = camera linked.
- Drone confirm: camera `cmd=3012` firmware identity starting with `UG3300` or containing `NT966`.
- Camera path: Novatek HTTP on the camera address, RTSP on port 554.
- Reference firmware strings in the catalog include camera `UG3300_C_FW_4.9.1_150827`. That catalog is reference only.

A home Wi-Fi network is not treated as the drone.

## Documentation

Wiki: [https://github.com/DutchDrone/Xiro-V-FPV-64-Bit-Updated-2026-Beta/wiki](https://github.com/DutchDrone/Xiro-V-FPV-64-Bit-Updated-2026-Beta/wiki)

- [Home](https://github.com/DutchDrone/Xiro-V-FPV-64-Bit-Updated-2026-Beta/wiki)
- [Installation](https://github.com/DutchDrone/Xiro-V-FPV-64-Bit-Updated-2026-Beta/wiki/Installation)
- [First flight checklist](https://github.com/DutchDrone/Xiro-V-FPV-64-Bit-Updated-2026-Beta/wiki/First-flight-checklist)
- [Screens and settings](https://github.com/DutchDrone/Xiro-V-FPV-64-Bit-Updated-2026-Beta/wiki/Screens-and-settings)
- [HitBox](https://github.com/DutchDrone/Xiro-V-FPV-64-Bit-Updated-2026-Beta/wiki/HitBox)
- [Voice and alerts](https://github.com/DutchDrone/Xiro-V-FPV-64-Bit-Updated-2026-Beta/wiki/Voice-and-alerts)
- [SD card and downloads](https://github.com/DutchDrone/Xiro-V-FPV-64-Bit-Updated-2026-Beta/wiki/SD-card-and-downloads)
- [Wi-Fi tuning](https://github.com/DutchDrone/Xiro-V-FPV-64-Bit-Updated-2026-Beta/wiki/Wi-Fi-tuning)
- [Privacy and safety](https://github.com/DutchDrone/Xiro-V-FPV-64-Bit-Updated-2026-Beta/wiki/Privacy-and-safety)
- [Troubleshooting](https://github.com/DutchDrone/Xiro-V-FPV-64-Bit-Updated-2026-Beta/wiki/Troubleshooting)
- [FAQ](https://github.com/DutchDrone/Xiro-V-FPV-64-Bit-Updated-2026-Beta/wiki/FAQ)
- [Building from source](https://github.com/DutchDrone/Xiro-V-FPV-64-Bit-Updated-2026-Beta/wiki/Building-from-source)
- [Snel starten (Nederlands)](https://github.com/DutchDrone/Xiro-V-FPV-64-Bit-Updated-2026-Beta/wiki/Snel-starten)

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

## Tests & CI

```bash
./gradlew testDebugUnitTest
tools/virtual-drone/run_integration.sh
```

GitHub Actions CI runs the unit tests, assembles a debug APK, and runs the virtual-drone integration suite. That suite is headless: it uses Python 3, ffmpeg, and a loopback mock on the runner. It does not start an Android emulator and does not talk to drone hardware.

`tools/virtual-drone/` is loopback test tooling only. It is not packaged in the APK. The mock emits synthetic Dam Square telemetry.

## Contributing

Issues are welcome. Please include:

- App version
- Phone model and Android version
- What you expected and what happened
- The **Copy all** / **Share all** log from Advanced → Log & telemetry

**Never post real GPS coordinates**, Home position, or an unredacted log. Leave GPS mask and anonymous export on.

## Changelog

See [CHANGELOG.md](CHANGELOG.md) and the release notes in this repository.

## License

[MIT](LICENSE)

## Disclaimer

This is unofficial beta software. Fly responsibly, follow local rules, keep the RC in your hands, and use the app at your own risk.
