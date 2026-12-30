# Privacy and safety

## GPS and Home

- **GPS mask** defaults **On**. The Fly HUD shows `••.•••, •.•••` instead of coordinates.
- Tap the GPS HUD value to toggle mask on this phone.
- **Anonymous export (clear GPS)** defaults **On**. Unified log export redacts GPS while this stays on.
- Last known position is stored encrypted (AES-256-GCM, Android Keystore). It stays hidden until you tap **Reveal** in Advanced. Cloud backup excludes `encrypted_gps.bin` and `flight_log.json`.

## Erase GPS data

**Options → Erase GPS data** (Dutch UI: **Wis GPS-data**). Confirm to delete the encrypted last-known position on this phone. After erase, the position is gone, including after restart.

## Exports

**Copy all** / **Share all** build one report (settings, Wi-Fi radar, camera readbacks, link events, UDP 6800, passive TCP stats). GPS stays redacted while GPS-redact export is on. Share writes a `.txt` file.

## What the app never does

- **No firmware flashing.** System info is reference only. The firmware catalog comment: *This app never flashes.*
- **Never writes camera Wi-Fi credentials.** `cmd=3003` and `cmd=3004` are blocked everywhere, including the custom command field.
- **Never sends application commands to flight-controller ports** `6660`, `6662`, `6666`, UDP `6800`, or `7088`. Diagnostics may complete a TCP handshake; they write 0 application bytes.
- **Gimbal and flight stay with the RC.** Calibration steps on the Advanced card are transmitter-only. The app sends no calibration command.
- SD format is microSD only (`cmd=3010&par=1`).

The Gradle dependency list has no analytics SDK. The app talks to the camera and flight controller on the local drone network.

This project is unofficial and not affiliated with XIRO.
