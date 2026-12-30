# XIRO V Companion v1.5.30

Gerichte fix bovenop v1.5.29 (`5137a42`). Aanleiding is het tweede echte-drone-log van de eigenaar op 2026-12-30, 09:56–10:02, nog op v1.5.28, Nothing A065 (SDK 36).

Deze build is **gebaseerd op de logs van de eigenaar** en is **niet opnieuw op hardware getest**. Er was geen telefoon, camera of `/dev/kvm` beschikbaar om v1.5.30 zelf te vliegen.

## Wat het tweede eigenaarslog liet zien (v1.5.28)

- De eigenaar noemde het beeld onbruikbaar: 23 RTSP-freezes in ongeveer 6 minuten, allemaal op TCP. UDP gaf geen first frame, dus de app viel bij start terug op TCP.
- Wi-Fi was uitstekend (−27 dBm, 144 Mbps). Elke freeze herstelde in 1 poging.
- In dat log stonden 18 `RTSP live-edge catch-up`-events (buffer ongeveer 818–1033 ms, gap ongeveer 405–424 ms, drempel 800 ms, transport TCP). 17 van de 22 stall-episodes begonnen ongeveer 1,0 s na een catch-up. Slechts 1 van de 18 catch-ups werd niet gevolgd door een stall.
- Voorbeelden: catch-up 09:57:19.921 → stall 09:57:20.982 → FROZEN 09:57:22.534; catch-up 10:02:01.744 → stall 10:02:02.790 → FROZEN 10:02:03.843.
- In v1.5.29 riep `maybeCatchUpLiveEdge` `seekToDefaultPosition()` aan. Op een Media3 RTSP-bron stuurt een seek PAUSE + PLAY met Range naar LIVE555 v2013.07.03 op de Novatek NT96655. Dat past bij de stall van ongeveer 1 s, daarna FROZEN en een volledige reconnect.

De eigenaar wil een schone stream en een schone verbinding. v1.5.30 zet live-edge catch-up daarom helemaal uit: geen seek en geen snelheidswijziging. De speler blijft op 1,0x.

## Artifact

| Veld | Waarde |
| --- | --- |
| Bestand | `/opt/cursor/artifacts/xiro-v-companion-v1.5.30-direct.apk` |
| Package | `nl.xiro.xplorerv` |
| versionName | `1.5.30` |
| versionCode | `36` |
| Branch | `cursor/telemetry-virtual-drone-6466` |
| ABI | `arm64-v8a` |
| Signing | zelfde debug-certificaat als eerdere directe APK’s, SHA-256 `32c1364e122526c131403ffd43404299eed76b963ae0a561e9235b1f253bc51a` |
| Installatie | over v1.5.29 heen, zelfde package en certificaat |

| Grootte | 23.859.724 bytes |
| APK SHA-256 | `c4007e5050dda49b309e7720ed5743c70082dca9a283a043c3e8fabe93a3cc7b` |
| Alignment | alle `.so` LOAD-segmenten `0x4000` (16 KB) |
| APK Sig Block | 42, v2-schema, `unzip -t` zonder fouten |

ZIP-grootte en SHA-256 staan in het opleverrapport van deze build.

## Tests

- `./gradlew testDebugUnitTest --offline`: **1052 tests, 0 failures, 0 errors, 0 skipped**
- `tools/virtual-drone/run_integration.sh`: **213 of 213 checks passed**
- `./gradlew :app:lintAnalyzeDebug --offline`: **16 definite incidents**
- `V1529CatchUpSeekReplayTest` faalt op v1.5.29 omdat `maybeCatchUpLiveEdge` `seekToDefaultPosition()` aanroept. Dezelfde test slaagt op v1.5.30.
- `V1530OwnerLogRegressionTest` compileert niet op v1.5.29. Op v1.5.30 blijft de replay met buffer 1033 ms, gap 405 ms en TCP zonder seek, en de snelheid blijft 1,0.

## Fixes

1. **Geen live-edge catch-up meer.** `maybeCatchUpLiveEdge` en de seek zijn weg. De productiestats lezen nog wel de gebufferde duur. De RTSP-speler krijgt geen `seekTo`, `seekToDefaultPosition` of `setPlaybackParameters`.
2. **Slider weg.** De live-edge-drempelrij is uit Advanced → Wi-Fi Tuning gehaald. De oude `liveEdgeCatchUpMs`-sleutel blijft leesbaar voor bestaande installaties en wordt niet meer gebruikt. De unified export toont `liveCatchUp=off`.
3. **v1.5.29 blijft staan.** De 6 s connect-watchdog, confirm-wait, probe-logging, diagnosevelden, FileProvider-share en versioned crash zijn ongewijzigd. HitBox is niet gewijzigd.

## Invarianten

- Identiteit blijft alleen-lezen `cmd=3012`. Routes, subnetten, repeater en FC bevestigen niet.
- De probe blijft van de mainthread af.
- `gpsMasked` / `gpsRedacted` blijven standaard aan. Tests gebruiken Dam Square (`52.37310, 4.89250`).
- `cmd=3010&par=1` alleen; format-`par=0` komt niet in de bron of DEX.
- 0 FC-applicatiebytes naar `6660` / `6662` / `6666` / `6800` / `7088`.
- Geen `cmd=3003` of `cmd=3004`.
- Geen firmware-upload of flash.
- `photoAutoModeSwitch` blijft standaard uit.
- User-Agent is `XIRO-V-Companion/1.5.30`.

## Niet opnieuw op hardware getest

Het uitzetten van live-edge catch-up is in deze VM alleen met unit tests en de virtuele drone gecontroleerd. De virtuele RTSP-server zag bij een gewone PLAY geen extra PAUSE. Of een echte Xplorer V zonder die seek-catch-up minder freezes heeft, moet de volgende telefoonvlucht laten zien.
