# XIRO V Companion v1.5.20

Hardware-hotfix bovenop v1.5.19 na de echte XIRO Xplorer V-test (`UG3300_C_FW_4.9.1_150827_H`) plus live feedback over streamvertraging, NASA-grade netwerk/stream-tweaks, en Opties-polish. Geen FC- of firmwarewijzigingen. De directe APK blijft onder 25 MB (`useLegacyPackaging=true`, `extractNativeLibs=true`, `tflite` ongecomprimeerd). SD-formatteren blijft `cmd=3010&par=1`. RTSP-stabiliteit, `B5`, `D1`, `A1`–`A7` en `B1`–`B4` blijven intact.

## Artifact

| Veld | Waarde |
| --- | --- |
| Bestand | `/opt/cursor/artifacts/xiro-v-companion-v1.5.20-direct.apk` |
| Package | `nl.xiro.xplorerv` |
| versionName | `1.5.20` |
| versionCode | `26` |
| Git commit | `fb8907ecb92ee4b30743e0561a4d5feff2263dd4` |
| Branch | `cursor/xiro-v-companion-6466` |
| Build | R8 + resource shrink, release, zelfde debug-keystore |
| Grootte | `23801724` bytes (~22.70 MB) |
| SHA-256 | `dabbda4107c432ddb9deef97709d2a4ffb331fef8b379c2eab631143f431ad6f` |
| ABI | `arm64-v8a` |
| Native | `useLegacyPackaging=true`, `extractNativeLibs=true`, `PT_LOAD p_align=16384` |
| Model Lite0 | `assets/efficientdet_lite0_int8.tflite` ZIP stored (`compress_type=0`) |
| Model Lite2 | `assets/efficientdet_lite2_int8.tflite` ZIP stored (`compress_type=0`) |
| Signing | APK Signature Scheme v2, `CN=Android Debug`, cert SHA-256 `32c1364e122526c131403ffd43404299eed76b963ae0a561e9235b1f253bc51a` |
| Installatie | over v1.5.19 heen, zelfde package en debug-certificaat |

## Tests

- `./gradlew testDebugUnitTest --offline`: **263 tests, 0 failures, 0 errors, 0 skipped**
- `tools/virtual-drone/run_integration.sh`: **82 of 82 checks passed**
- `./gradlew assembleRelease --offline`: **BUILD SUCCESSFUL**
- Passieve listener: **0 TCP application bytes**, **0 UDP application bytes**

## Foto (`cmd=1001` / `2017` / `3001`)

- Officiële Novatek-naam voor `Status=-5` is `WIFIAPP_RET_FILE_ERROR`. Note 1: `cmd=1001` hoort in fotomodus; eerst `cmd=3001`.
- Standaard aan: **Auto fotomoduswissel**. Alleen ná een mislukte idle `1001` met `-5` of `-13`, nooit tijdens opname of Record-wissel.
- Volgorde: `1001` (≥8 s) → bij `-5`/`-13` RTSP stoppen → `3001&par=<foto>` (standaard `0`, omschakelbaar naar `1`) → 700 ms → optioneel `1003` → `1001` opnieuw → in `finally` filmmodus terugzetten en RTSP herstarten. Elke stap gaat naar `=== Link-events ===`.
- `3001`-polariteit is firmware-afhankelijk (`0=foto/1=film` of omgekeerd) en blijft een schakelaar. Deze VM heeft de echte camera niet; of foto ná de wissel lukt, is **niet bevestigd**.
- Blijft `-5`, dan toont de app `WIFIAPP_RET_FILE_ERROR (-5)` plus polariteit/SD-hint. Nooit `par=0` formatteren.
- Tijdens opname (`2016>0`) blijft foto `cmd=2017`. Camera-tab toont de `-5`-hint.

## Stream, fps/kbps en latency

- Live screenshot: Scherp + `2010=0` + `1280×720`. Op deze firmware is **`2010=0` = 1280×720** en **`2010=3` = 640×360** bevestigd. `par=1` en `par=2` blijven onbevestigd.
- v1.5.19 Scherp stuurde `liveSizePar="1"` en `2014 str=1200`. De camera rapporteerde daarna `2010=0` en 1280×720. v1.5.20 Scherp stuurt **`par=0` + 600 KB/s** (4,8 Mbps). `cmd=2014 str` is KB/s; 1200 KB/s = 9,6 Mbps en kan de 2,4 GHz-link belasten. Of 9,6 Mbps de echte stalls veroorzaakte, is niet gemeten omdat v1.5.19 geen inkomende kbps toonde.
- HUD `— fps · — kbps` kwam doordat `measuredBytesPerSec` altijd `null` was, en fps alleen uit TextureView-tijden kwam terwijl Live al via `onRenderedFirstFrame` gezet werd. Nu: TCP-byteteller op de RTSP-socket, TextureView- of decoder-fps, `—` alleen vóór echte samples.
- SDP `b=AS` en gemeten kbps staan in HUD-streamstats, Diagnose en de bundel.
- RTSP-time-out 4 s. Live-edge catch-up bij buffer ≥800 ms. Stalls >1000 ms gaan naar Link-events.
- HitBox `getBitmap()` schaalt naar max. 448 px, niet meer de volle 1280×720.
- **Low-latency decoder** (`KEY_LOW_LATENCY`, API 30+) staat standaard **uit**. Als de codec de vlag weigert, valt de app terug zonder crash.
- Auto stapt eerst `2014`-bitrate, daarna `2010` 720p→360p, met hysteresis. Auto-vloer is 640×360 · 200 KB/s.

## Netwerk en SD

- Eén gedeelde OkHttp-pool/dispatcher (max 2 / 1 per host), per actie `newBuilder()` timeouts, gebonden aan drone-Wi-Fi. Epoch-wissel gooit idle sockets weg.
- Camera-HTTP, RTSP en UDP :6800 herstellen onafhankelijk. Een RTSP-freeze stopt de andere twee niet.
- `cmd=3015` wordt met XmlPullParser uit de stream gelezen.
- SD-hervatten bewaart ETag/Last-Modified. 200 i.p.v. 206, of een gewijzigde validator, start opnieuw vanaf byte 0.

## UI

- Edge-to-edge: tab-schermen blijven in Scaffold `systemBars`. Fullscreen Fly-HUD gebruikt `statusBars`/`navigationBars`/`displayCutout`.
- Foutbanner staat onder de top-HUD, met ruimte voor de rechter sluiter. `CAM FOUT` blijft weg zolang de banner de details toont.
- EV-labels volgen de rgov-tabel: `0 = +2.0? · 6 = 0.0 · 12 = -2.0?`. Sommige firmwares keren dit om.
- Opties (`MeerScreen`): sectiekoppen, 1-regelige NL/EN-uitleg, waarde-pill. Simpel blijft kort; Geavanceerd toont 3001, polariteit, low-latency decoder en adaptieve stream. GPS-label, crashlog, vluchtlog, stemmen en GPS-reveal lopen niet meer op de main thread.

## `[t204u]` FC-poorten

- `192.168.2.254:6666` en `:6662` bleven 46 s open. `:6660` sloot elke 5,01–5,05 s (7×), reconnect ~1,5 s, 0 passieve frames. Geen speculatieve FC-bytes.

## Invarianten

- `gpsRedacted=true` wist beide ranges `b[3..10]` en `b[11..18]`.
- Geen echte gebruikers-GPS; tests gebruiken Dam Square.
- `cmd=3010&par=1` alleen; `cmd=3010&par=0` komt 0 keer voor in de DEX.
- R8 houdt `com.google.common.flogger.**` en `com.google.mediapipe.**`. `FluentLogger` blijft. Geen `LR/d;` in de DEX.
- `=== Crashlog ===` blijft voor uncaught procescrashes; HitBox en Link-events blijven gescheiden.
- Zelfde package `nl.xiro.xplorerv` en debug-certificaat `32c1364e…`.

## Eerlijke beperkingen

- Deze VM heeft geen `/dev/kvm` en geen echte telefoon. Of `1001` ná `3001` op de echte camera lukt, welke `3001`-polariteit klopt, EV-polariteit, ISO-par, en of 9,6 Mbps de v1.5.19-stalls veroorzaakte, blijven onbevestigd tot de volgende hardwaretest.
- User-Agent is nu `XIRO-V-Companion/1.5.20`.
