WARNING!! THIS APP NEEDS SOME GOOD TESTING BEFORE YOU FLY! MAYBE IT WORKS FINE, OR NOT! PLEASE BE SAFE! 


This is my first ever app created with AI. I am no coder or anything, just wanted to bring my drone back to life and share it with my drone friends!!! It must/can have issues or errors, but i have tested it on my phone and seemed to work in my living room without gps. I will very slowly make updates unless someone else likes to finish the job properly! distance and speed not tested for sure.

:D Enjoy




[XIRO-V-Companion-README.txt](https://github.com/user-attachments/files/36850343/XIRO-V-Companion-README.txt)
# XIRO V Companion (64-bit Android)

A modern, open-source 64-bit (arm64-v8a) Android FPV, camera, and telemetry companion app for the XIRO Xplorer V drone (Novatek NT96655 camera + UI2600 Wi-Fi Range Extender). Built from scratch to replace the discontinued 32-bit stock XIRO Xplore app on modern Android phones (including 16 KB page-size devices).

## Why This Exists

The original XIRO Xplore APK is 32-bit-only and refuses to install or run on modern Android devices. XIRO V Companion brings the Xplorer V back to life with low-latency FPV, full Novatek camera control, passive flight telemetry, on-device object detection, and SD card management—while keeping flight safety strictly with the physical RC controller.

## Key Features

- Low-Latency FPV (rtsp://192.168.1.254/xxxx.mov)
  - Auto (UDP-first), Pure UDP, and TCP RTSP transport modes.
  - Stream presets (Auto, Range 640x360 @ 1.5 Mbps, Balanced 3.0 Mbps, Sharp 1280x720 @ 4.5 Mbps) plus a custom live-stream bitrate slider (0.5-6.0 Mbps, cmd=2014 only—never alters SD recording quality).
  - Real live fps, kbps, SDP b=AS: readout, and adjustable live-edge catch-up threshold (200-1500 ms).
- Wi-Fi Tuning (Advanced Mode)
  - Android WIFI_MODE_FULL_LOW_LATENCY lock + process network pinning so Android never falls back to cellular or sleeps the Wi-Fi radio.
  - Live Wi-Fi radar (dBm, link speed Mbps, 2.4 GHz channel) with optional HUD badge.
- Full Novatek NT96655 Camera Control (192.168.1.254:80)
  - Video record start/stop, photo shutter (cmd=1001, recording snapshot cmd=2017), digital zoom (cmd=2031), EV (2005), HDR (2004), ISO (2030), WB, sharpness, metering, anti-flicker, and automatic date/time sync (3005/3006).
- Passive UDP :6800 Telemetry HUD
  - Decodes live 98-byte ~5 Hz checksum-verified frames: battery %, satellite count, GPS lock, compass/heading, speed, and flight status—with 30% / <=20% blinking battery alerts and calm voice alerts.
  - Privacy by default: GPS coordinates and Home position are masked on screen and redacted in exports (gpsMasked = true, gpsRedacted = true).
- HitBox (On-Device Object Detection)
  - Bundled EfficientDet-Lite0 (fast) and EfficientDet-Lite2 (accurate) TFLite models with customizable box colors, tap-to-highlight, and orientation-aware HUD.
- SD Card Manager
  - Streaming XML file browser (cmd=3015), thumbnails (4001/4002), resumable fast downloads (Range + ETag/Last-Modified validation), and safe microSD formatting.
- Simple / Advanced Mode + All-in-One Diagnostics
  - First-launch Simple / Advanced picker (full English & Dutch UI).
  - One-tap Copy All / Share All debug bundle (settings, Wi-Fi radar, camera readbacks, HTTP/RTSP events, GPS-redacted UDP :6800 telemetry, and passive TCP stats) + passive capture toggle.

## Architecture & Network Map

- 192.168.1.254:80 (HTTP / Novatek XML): Camera settings, photo/video, SD file list & downloads
- 192.168.1.254:554 (RTSP / LIVE555): Live H.264 FPV video stream (UDP-first / UDP / TCP)
- 0.0.0.0:6800 (UDP Passive RX): 98-byte telemetry frames (sum(b[0..96]) & 0xFF == b[97])
- 192.168.2.254:6660 / 6662 / 6666 (TCP Passive only): Diagnostic listener only — 0 bytes ever transmitted

## Hard Safety Invariants

1. 0 bytes to the Flight Controller: The app never sends commands to FC/gimbal ports (6660, 6662, 6666, 6800). Your physical RC controller always stays in full control of flight and gimbal.
2. Safe SD Format Only: Formatting is hardcoded to cmd=3010&par=1 (microSD). par=0 (internal camera flash) is strictly forbidden and verified absent from the compiled DEX.
3. No Wi-Fi Pairing Breakage: cmd=3003 / cmd=3004 (camera SSID/password writes) are never called, protecting the camera-to-extender bridge.
4. No Automatic cmd=3001 Camera Crashes: Experimental mode switching (cmd=3001) is OFF by default so pressing Photo never drops the camera HTTP/RTSP link.
5. Privacy First: GPS masking and export redaction default to ON; no analytics, no accounts, no cloud calls.

## Build & Test

Requirements: JDK 17+, Android SDK (compileSdk 35, arm64-v8a), Python 3 (for the virtual drone harness).

  # Run all 990 unit & Robolectric tests
  ./gradlew testDebugUnitTest

  # Run all 206 virtual-drone integration checks (Novatek HTTP, RTSP, UDP :6800, passive TCP)
  ./tools/virtual-drone/run_integration.sh

  # Build release APK (R8 + resource shrinking, 16 KB aligned .so, <25 MB)
  ./gradlew assembleRelease

## Known Hardware Limitations

- Gimbal & FC settings: The proprietary XIRO Xplorer V binary FC protocol (6660/6662/6666) is not publicly documented; until clean packet captures from an original 32-bit device exist, the app remains strictly read-only toward the FC.
- Photo (cmd=1001) on UG3300_C_FW_4.9.1_150827_H: Some firmware states return Status=-5 (WIFIAPP_RET_FILE_ERROR) in movie mode; recording snapshots use cmd=2017.
- Stream 2010=2 & RTSP UDP: Verified in the virtual harness; exact behavior depends on your camera firmware and extender link.

## License

MIT License — see LICENSE.
# XIRO V Companion v1.5.24 stability source

This branch/repository version includes the improved v1.5.24 source archive and release notes. The stability update hardens SD-list parsing, HTTP response limits, and persisted network-address validation. The previously published v1.5.23 APK remains the last built artifact and is not represented as a v1.5.24 APK.

