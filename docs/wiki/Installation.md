# Installation

## What you need

- An **arm64-v8a** Android phone
- **Android 8.0 (API 26)** or newer (`minSdk = 26` in `app/build.gradle.kts`)
- The XIRO Xplorer V and its Range Extender / drone Wi-Fi

The APK is built with `abiFilters += "arm64-v8a"` only. 32-bit phones cannot install it.

## Download the APK

1. Open [GitHub Releases (latest)](https://github.com/DutchDrone/Xiro-V-FPV-64-Bit-Updated-2026-Beta/releases/latest).
2. Download the APK attached to that release (for v1.5.31 the file is `xiro-v-companion-v1.5.31-direct.apk`).
3. On the phone, allow installs from the browser or file manager you used (**unknown sources** / **Install unknown apps**). The exact menu name depends on the Android version.
4. Open the APK and install it.

## Updates

Newer builds install **over** earlier ones when they share the same package (`nl.xiro.xplorerv`) and signing certificate. The v1.5.31 release notes list signing certificate SHA-256 `32c1364e122526c131403ffd43404299eed76b963ae0a561e9235b1f253bc51a`. You do not need to uninstall first if that certificate matches.

## Connect to the drone Wi-Fi

1. Power on the drone / Range Extender.
2. On the phone, join the **Range Extender** Wi-Fi. The Diagnostics screen says: *Connect to the extender Wi-Fi. Green transmitter LED = camera linked.*
3. Open **XIRO V Companion**. The first launch asks you to pick **Simple** or **Advanced**.
4. Grant the Wi-Fi permission the app requests (Nearby Wi-Fi devices on Android 13+, or location on older Android). The app uses that permission to read Wi-Fi state.

The app confirms the drone only when the camera answers read-only `cmd=3012` with a Novatek/XIRO firmware identity (`UG3300…` or `NT966`). A home Wi-Fi network is not treated as the drone.

Default addresses in Settings:

- Camera IP: `192.168.1.254`
- Flight controller IP: `192.168.2.254`
- RTSP URL: `rtsp://192.168.1.254:554/xxx.mov`

Next: [First flight checklist](First-flight-checklist.md).
