# XIRO V Companion v1.5.16

Hotfix bovenop v1.5.15. De directe APK blijft onder 25 MB (`useLegacyPackaging=true`, `tflite` ongecomprimeerd). SD-formatteren blijft `cmd=3010&par=1`.

Deze build volgt de echte-telefoon diagnosebundel `[t177u]` / `[t178u]`: de app crashte ook **zonder** bereikbare camera `192.168.1.254`, terwijl UDP `:6800` vanaf `192.168.2.254` 98-byte frames op ~5 Hz bleef sturen en `b[11..18]` rond `t=1.102s` van nul naar Home-GPS ging.

## Artifact

| Veld | Waarde |
| --- | --- |
| Bestand | `/opt/cursor/artifacts/xiro-v-companion-v1.5.16-direct.apk` |
| Package | `nl.xiro.xplorerv` |
| versionName | `1.5.16` |
| versionCode | `22` |
| Git commit | `1fa41618df8f8216ed7c4e3ce58e2b33d84a0007` |
| Branch | `cursor/telemetry-virtual-drone-6466` |
| Build | R8 + resource shrink, release, zelfde debug-keystore |
| Grootte | `23714592` bytes (~22.62 MB) |
| SHA-256 | `73cc4c83b1a1d851707a5ffdd568dca24cacd6945dcba816bccea139f90f5f97` |
| ABI | `arm64-v8a` |
| Native | `useLegacyPackaging=true`, `extractNativeLibs=true`, `PT_LOAD p_align=16384` |
| Model Lite0 | `assets/efficientdet_lite0_int8.tflite` ZIP stored (`compress_type=0`) |
| Model Lite2 | `assets/efficientdet_lite2_int8.tflite` ZIP stored (`compress_type=0`) |
| Signing | APK Signature Scheme v2, `CN=Android Debug`, cert SHA-256 `32c1364e122526c131403ffd43404299eed76b963ae0a561e9235b1f253bc51a` |
| Installatie | over v1.5.15 heen, zelfde package en debug-certificaat |

## Tests

- `./gradlew testDebugUnitTest --offline`: **223 tests, 0 failures, 0 errors, 0 skipped**
- `tools/virtual-drone/run_integration.sh`: **82 of 82 checks passed**
- `./gradlew assembleRelease --offline`: **BUILD SUCCESSFUL**
- Passieve listener: **0 TCP application bytes**, **0 UDP application bytes**

## Fixes

### P0 privacy: `gpsRedacted` wiste Home-bytes niet altijd

`GpsRedactor` zette `b[3..10]` op `00`, maar liet `b[11..18]` staan wanneer `utcSecond % 3 == 0`. Daardoor stond Home-GPS in de geëxporteerde hex vanaf packet 6, terwijl `gps_redacted: true` was.

Nu gaan **beide** ranges `b[3..10]` én `b[11..18]` altijd naar `00` bij `gpsRedacted=true`, ook bij een foute checksum. Preview, JSONL, hex-log, crashlog en de diagnosebundel gebruiken dezelfde redactie. Indexen zijn 0-based: drone `3..10`, home `11..18`.

### Crashlog bovenaan de diagnosebundel

`CrashLogStore.install()` blijft de eerste stap in `XiroApp.onCreate()` na `super.onCreate()`. De handler schrijft synchroon naar schijf (`flush` + `fd.sync`) en ketent daarna de vorige handler. De bundel begint met `=== Crashlog ===`. Diagnose toont dezelfde crashlog. GPS in crashtekst wordt gewist.

### UDP `:6800` header `listening=false packets=80 hz=0,0`

Twee oorzaken:

1. Diagnose/Telemetry stopte de listener bij het verlaten van Vliegen, terwijl de JSONL de 80 packets bewaarde. Snapshot daarna: `listening=false`.
2. `hz` werd over een 2 s-venster berekend ná de camera-timeouts, en `"%.1f".format` gebruikte de Nederlandse komma (`0,0`).

UDP blijft nu lopen zolang de activity started is. De bundel snapshot UDP **vóór** de camera-probes. `hz` valt terug op JSONL-tijden als het live venster leeg is, en wordt met `Locale.US` als `5.0` geschreven.

### Crash zonder camera / Home-GPS 0 → non-zero

Camera HTTP/RTSP naar `192.168.1.254` time-out mag de app niet meer meenemen:

- `RtspSessionHolder.start()` / listeners / `restartAfterError()` vangen fouten en zetten `PLAYER_ERROR` in plaats van de coroutine te laten knallen.
- `startRtspWatch()` blijft lopen na een reconnect-fout.
- `FlightWifiLock.acquire()` is guarded.
- UDP-decodefouten stoppen de listener niet meer.
- Keystore GPS-save loopt op een achtergrondthread, ook wanneer Home voor het eerst binnenkomt.
- Heading/cardinal/home-bearing zijn NaN-veilig; `GpsFixSafetyTracker` gebruikt geen `!!` meer op Home.

Camera/RTSP-timeouts blijven zichtbaar als fout in HUD en bundel. HitBox start pas bij LIVE-video.

Robolectric HUD-test: Home-GPS van leeg naar gevuld terwijl RTSP in `Error`/`Buffering` staat, zonder Compose-crash. EncryptedGpsStore ving Keystore-fouten al af; de save loopt nu van de main thread af. `extractNativeLibs=true` en `libdatastore_shared_counter.so` `p_align=16384` waren al in orde.

## Eerlijke beperkingen

- Deze VM heeft geen `/dev/kvm` en geen echte telefoon. De crashfix is gebaseerd op de `[t177u]`/`[t178u]`-bundel plus code-audit, unit tests en de virtual-drone mock.
- Zonder stacktrace van de telefoon blijft een resterende native crash mogelijk; de crashlog in de volgende bundel is daarvoor bedoeld.
- Alleen geanonimiseerde Dam Square-coördinaten in repo en tests. Geen ruwe GPS-bytes in logs.
