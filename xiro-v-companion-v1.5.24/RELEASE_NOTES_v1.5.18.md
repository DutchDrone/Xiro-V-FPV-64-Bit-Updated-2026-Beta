# XIRO V Companion v1.5.18

Ronde 1 plus `B5` bovenop v1.5.17. Geen rewrite, geen extra Simpel-HUD, geen FC- of firmwarewijzigingen. De directe APK blijft onder 25 MB (`useLegacyPackaging=true`, `extractNativeLibs=true`, `tflite` ongecomprimeerd). SD-formatteren blijft `cmd=3010&par=1`.

Deze build volgt de geslaagde echte-drone test van v1.5.17 (`[t184u]`, nul crashes) en de goedgekeurde statische audit (`[t186u]`: “Doe ie ding en b5”). Ronde 2/3 blijven buiten deze build: geen OkHttp-pooling (`A6`), geen adaptive rewrite (`B6`), geen low-latency-vlagwijziging (`B7`), geen sharpening (`B10`), geen XML/ETag-rewrite (`D2`/`D3`).

## Artifact

| Veld | Waarde |
| --- | --- |
| Bestand | `/opt/cursor/artifacts/xiro-v-companion-v1.5.18-direct.apk` |
| Package | `nl.xiro.xplorerv` |
| versionName | `1.5.18` |
| versionCode | `24` |
| Git commit | `1b40207261cc560a08fa4d1b0be45a3bef219f2d` |
| Branch | `cursor/telemetry-virtual-drone-6466` |
| Build | R8 + resource shrink, release, zelfde debug-keystore |
| Grootte | `23758112` bytes (~22.66 MB) |
| SHA-256 | `336d2b59b4fb02e16a6b3e623f44396c9ad3503241e41958691f5ebe020d3047` |
| ABI | `arm64-v8a` |
| Native | `useLegacyPackaging=true`, `extractNativeLibs=true`, `PT_LOAD p_align=16384` |
| Model Lite0 | `assets/efficientdet_lite0_int8.tflite` ZIP stored (`compress_type=0`) |
| Model Lite2 | `assets/efficientdet_lite2_int8.tflite` ZIP stored (`compress_type=0`) |
| Signing | APK Signature Scheme v2, `CN=Android Debug`, cert SHA-256 `32c1364e122526c131403ffd43404299eed76b963ae0a561e9235b1f253bc51a` |
| Installatie | over v1.5.17 heen, zelfde package en debug-certificaat |

## Tests

- `./gradlew testDebugUnitTest --offline`: **237 tests, 0 failures, 0 errors, 0 skipped**
- `tools/virtual-drone/run_integration.sh`: **82 of 82 checks passed**
- `./gradlew assembleRelease --offline`: **BUILD SUCCESSFUL**
- Passieve listener: **0 TCP application bytes**, **0 UDP application bytes**

## D1 — gedeelde monotone klok

Duur, leeftijd, time-out en cooldown rekenen met `MonotonicClock` (`SystemClock.elapsedRealtime()` in productie, injecteerbare fake in tests). Wandklok blijft alleen voor leesbare logtijden en kloksync `3005`/`3006`. UDP `:6800` blijft stale na **1500 ms**. Unit tests springen de wandklok `+1 h`, `-1 h` en `-1 d` en houden stale, freeze, cooldown en GPS fail-closed exact.

## A1 / A2 / A4 / A5 / A7 — netwerkpoort

- Wi-Fi gaat `SEARCHING → CANDIDATE → CONFIRMED` met monotone `networkEpoch`. Een willekeurige `192.168.1.*`/`192.168.2.*` LAN is pas de drone na subnet/route-match met de geconfigureerde camera (`192.168.1.254`) of flightcontroller (`192.168.2.254`). Offline/virtual-test blijft werken als die expliciet is gezet.
- Automatisch drone-HTTP/RTSP valt niet terug op de default/cellular route. Ontbreekt het bevestigde netwerk, dan blokkeren sockets. Diagnose meldt `drone Wi-Fi not confirmed` / `drone-Wi-Fi niet bevestigd`. `shouldRunRtsp` eist bevestigde binding. Een nieuwe bevestigde epoch heropent sockets.
- RSSI komt op API 29+ uit `NetworkCapabilities.transportInfo`, anders `WifiManager.connectionInfo`. Alleen `-126..-1` telt; `0`, `-127` en positieve waarden vallen af. `rssiAgeMs` loopt via de monotone klok.
- Eén disconnect geeft één loss-event per epoch, niet zowel “Wi-Fi verloren” als “drone-Wi-Fi verloren, binding vernieuwen”.
- `WifiLock` verhoogt de refcount pas na een geslaagde `acquire()`. Diagnose toont `acquired`, `refCount` en `lastError`.

## B1–B5 — eerlijke videostaat

- `Live` pas na een echt eerste frame. Staten: `CONNECTING` / `DECODER_READY` / `FIRST_FRAME` / `LIVE` / `FROZEN` / `ERROR` (NL/EN). Reconnect telt pas als geslaagd bij een nieuw frame.
- Freeze: `TextureView.onSurfaceTextureUpdated` bewaart alleen monotone tijdstempels. Na **> 2500 ms** zonder nieuw frame, terwijl de speler speelt/klaar is en er al een first frame was, gaat de staat naar `FROZEN`, verdwijnt de groene Live-badge, verdwijnt de HitBox-overlay, en volgt gecontroleerd herstel. Tijdens `RECORD_TRANSITION` / `RTSP_STOP` vuurt freeze niet.
- `=== live stream ===` scheidt declared SDP/format (`declaredFps`, `declaredBitrateBps`) van gemeten render-FPS, p95-interval, decoder drops, `timeToFirstFrameMs` en `recoveryDurationMs`. Onbekende bytes/s blijven `—`. Advanced toont dezelfde gemeten pill; Simpel blijft schoon.
- Diagnose slaat extra `OPTIONS/DESCRIBE` over tijdens live FPV of opname: `overgeslagen — live FPV of opname is actief op LIVE555` / `skipped — live FPV or recording is active on LIVE555`. Zonder FPV/opname geldt een aparte **5000 ms** time-out. Het rapport onderscheidt TCP `:554`, RTSP-statusregel, bruikbare SDP en echte videoframes.
- **B5:** laatste bewezen RTSP-transport (`TCP`/`UDP`) blijft per privacyveilige fingerprint (`SHA-256` van `cameraIp|gateway`, geen GPS/SSID). In `AUTO` start de app met dat bewezen transport. Faalt het eerste frame, dan volgt de andere transport. Expliciet `TCP` of `UDP` wordt niet overschreven. Voorkeur wijzigt alleen na een echt first frame. RTSP media-time-out blijft **9 s**.

## C1 / C3 / C4 / D4 en `cmd=3015 Status=-3`

- `RECORD_TRANSITION` logt `rssiDbm`, `heartbeatLatencyMs`, `hitBoxEnabled`, `hitBoxPaused` en `status3014=[...]` zonder dubbele prefix.
- Link/lifecycle-events en HitBox/perf-logs zitten in twee begrensde buffers. 200+ HitBox-regels duwen Wi-Fi/RTSP-drops niet meer weg. HitBox-info is rate-limited; diagnose toont rolling p50/p95/max.
- User-Agent en app/diagnose-headers komen uit `BuildConfig.VERSION_NAME`: `XIRO-V-Companion/1.5.18`.
- Opslag toont decimale `GB` (1000) én binaire `GiB` (1024), bijvoorbeeld `7,91 GB (7,36 GiB)` voor `7,905,378,304` bytes. `cmd=2001 Status=0` meldt `opname gestart (camera meldt Status=0)`; bestandsverificatie volgt na stop.
- `cmd=3015 Status=-3` tijdens opname: `Bestandenlijst tijdelijk bezet terwijl opname loopt — stop eerst de opname.` / `File list temporarily busy while recording — stop recording first.`

## User-Agent

Novatek/LIVE555 negeert `User-Agent` doorgaans. De camera-compatibiliteit van `XIRO-V-Companion/1.5.18` moet bij de volgende echte-cameracheck worden bevestigd.

## Invarianten

- `gpsRedacted=true` wist beide ranges `b[3..10]` en `b[11..18]`.
- Geen echte gebruikers-GPS; tests gebruiken Dam Square.
- `cmd=3010&par=1` alleen; `cmd=3010&par=0` komt 0 keer voor in de DEX.
- R8 houdt `com.google.common.flogger.**` en `com.google.mediapipe.**`. `Graph.<clinit>` roept ongeobfusceerd `FluentLogger.forEnclosingClass()` aan. Geen `LR/d;` in de DEX.
- `=== Crashlog ===` blijft voor uncaught procescrashes; gevangen HitBox-fouten staan in `=== HitBox ===`.
- Eerste-startkeuze Simpel / Geavanceerd (`NL | EN`, humor, `ⓘ`, App-modus bovenaan Opties) blijft intact.
- Zelfde package `nl.xiro.xplorerv` en debug-certificaat `32c1364e…`.

## Eerlijke beperkingen

- Deze VM heeft geen `/dev/kvm` en geen echte telefoon. Live FPV, freeze-herstel, bewezen TCP-start en de nieuwe User-Agent moeten op de XIRO V worden bevestigd.
- Gemeten bytes/s blijven `—` zolang de speler geen betrouwbare byte-teller geeft.
