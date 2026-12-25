# XIRO V Companion v1.5.22

Wi-Fi Tuning, unified log/telemetry-export (SAM-13) en layoutpolish bovenop v1.5.21. Geen FC- of firmwarewijzigingen. De directe APK blijft onder 25 MB. SD-formatteren blijft `cmd=3010&par=1`. Standaard RTSP-transport is **Auto (UDP-eerst)**.

## Artifact

| Veld | Waarde |
| --- | --- |
| Bestand | `/opt/cursor/artifacts/xiro-v-companion-v1.5.22-direct.apk` |
| Package | `nl.xiro.xplorerv` |
| versionName | `1.5.22` |
| versionCode | `28` |
| Git commit | `b04dd982c5ff442e7bdd03c1b2fd5b027a6c3682` |
| Branch | `cursor/telemetry-virtual-drone-6466` |
| Build | R8 + resource shrink, release, zelfde debug-keystore |
| Grootte | `23829176` bytes (~22.72 MB) |
| SHA-256 | `8d225dea282b4f232e57d9aab4020de60d16d6bb97c52c1eb601af33e34f20d1` |
| ABI | `arm64-v8a` |
| Native | `useLegacyPackaging=true`, `extractNativeLibs=true`, `PT_LOAD p_align=16384` |
| Model Lite0 | `assets/efficientdet_lite0_int8.tflite` ZIP stored (`compress_type=0`) |
| Model Lite2 | `assets/efficientdet_lite2_int8.tflite` ZIP stored (`compress_type=0`) |
| Signing | APK Signature Scheme v2, `CN=Android Debug`, cert SHA-256 `32c1364e122526c131403ffd43404299eed76b963ae0a561e9235b1f253bc51a` |
| Installatie | over v1.5.21 heen, zelfde package en debug-certificaat |

## Tests

- `./gradlew testDebugUnitTest --offline`: **281 tests, 0 failures, 0 errors, 0 skipped**
- `tools/virtual-drone/run_integration.sh`: **95 of 95 checks passed**
- `./gradlew assembleRelease --offline`: **BUILD SUCCESSFUL**
- Passieve listener: **0 TCP application bytes**, **0 UDP application bytes**

## Wi-Fi Tuning

Nieuwe sectie onder **Opties → Geavanceerd & Diagnose**.

- **RTSP-transport**: chips **Auto | UDP | TCP**. Standaard `rtspTransportMode=AUTO`. Auto start UDP en valt na ~2,5 s zonder RTP/first frame terug op TCP; de fallback staat in `=== Link-events ===`. **UDP** is puur UDP zonder fallback. **TCP** blijft de stabiele keuze. Wisselen heropent RTSP. De Fly-HUD-statuspil toont het actieve `TCP` of `UDP`.
- **Low-latency Wi-Fi-lock & netwerkpin**: standaard aan. Op API 29+ `WIFI_MODE_FULL_LOW_LATENCY`, anders `WIFI_MODE_FULL_HIGH_PERF`. Lock en `bindProcessToNetwork()` volgen drone/extender-wifi en gaan los bij stop/disconnect. Statuspil in Wi-Fi Tuning; lock/bind in `=== Link-events ===`.
- **Live Wi-Fi-radar**: ~1 Hz RSSI, link speed en kanaal uit frequentie (`2412..2484 MHz` → `ch 1..14`, plus 5 GHz). Optionele HUD-badge `−58 dBm · ch 6`, standaard aan in Geavanceerd en uit in Simpel. Ontbrekende `WifiInfo` of `SecurityException` toont `— dBm`. Geen extra locatiepermissie; SSID/BSSID komen niet in logs.
- **Live-stream bitrate (`cmd=2014` only)** plus **live-edge drempel**: slider `0.5`–`6.0 Mbps`, stap `0.25`. Apply stuurt `round(mbps * 125)` KB/s via `2015=0 → 2014 → 2015=1 → RTSP reopen`. Slepen spamt geen HTTP. Label: alleen live FPV (`cmd=2014`), nooit SD-opnamekwaliteit (`cmd=2013`). Live-edge catch-up `200`–`1500 ms`, stap `100`, standaard `800`.

v1.5.21-fixes blijven: `photoAutoModeSwitch` standaard uit, presets Auto | Bereik (1.5 Mbps) | Gebalanceerd (3.0 Mbps) | Scherp (4.5 Mbps), `cmd=2014` `<String>`/`<Value>`-readback, enkele HUD-kolom zonder overlap.

## SAM-13 unified export

Bovenaan Geavanceerd & Diagnose staat één kaart **Log en telemetrie / Log & telemetry**:

- **Kopieer alles / Copy all** naar het klembord
- **Deel alles / Share all** via de Android Share Sheet als `.txt` (`FileProvider`)
- Direct daaronder de **passieve capture**-knop (start/stop TCP `6660`/`6662`/`6666` + UDP `:6800`, 0 TX)

Het rapport wordt off-main-thread gemaakt en bevat: app/build/device + huidige settings, live Wi-Fi-radar, camera-capabilities/readbacks (`cmd=3002`, `3014`, `2010`/`2014`, SD vrij), volledige `=== Link-events ===`, UDP `:6800`-snapshot, en passieve TCP-stats. `gpsRedacted` blijft standaard aan: echte drone/home-GPS en `b[3..18]` worden gewist. SSID/BSSID lekken niet.

## Invarianten

- `gpsMasked` / `gpsRedacted` blijven standaard aan. Tests gebruiken Dam Square.
- `cmd=3010&par=1` alleen; `cmd=3010&par=0` komt 0 keer voor in de DEX.
- 0 FC-bytes naar `6660` / `6662` / `6666` / `6800`.
- Geen `cmd=3003` of `cmd=3004` in de DEX.
- R8 houdt `FluentLogger` en MediaPipe. Geen `LR/d;` in de DEX.
- Zelfde package `nl.xiro.xplorerv` en debug-certificaat `32c1364e…`.
- User-Agent is nu `XIRO-V-Companion/1.5.22`.
- APK Sig Block 42: True. 16 KB zip/`.so`-alignment: verificatie geslaagd.

## Eerlijke beperkingen

- Deze VM heeft geen `/dev/kvm` en geen echte telefoon of camera. Of Auto op de echte LIVE555-stream UDP houdt, of de 2,5 s fallback nodig is, of de low-latency Wi-Fi-lock op het toestel wordt toegekend, en of de radar-RSSI zonder extra permissie binnenkomt, blijven onbevestigd tot de volgende hardwaretest.
- `cmd=3001` blijft experimenteel. Polariteit is niet bevestigd.
- `2010=2` voor Gebalanceerd is onbevestigd; bij weigering valt de app terug naar `2010=0`.
