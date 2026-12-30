# XIRO V Companion v1.5.29

Gerichte fix bovenop v1.5.28 (`e8b8b9e`). Aanleiding is het eerste echte-drone-log van de eigenaar op 2026-12-30, v1.5.28 op een Nothing A065 (SDK 36).

Deze build is **slechts gedeeltelijk op hardware gevalideerd**, via dat eigenaarslog. Er was geen telefoon, camera of `/dev/kvm` beschikbaar om v1.5.29 zelf opnieuw te vliegen.

## Wat het eigenaarslog al bevestigde (v1.5.28)

- Alleen-lezen `cmd=3012` bevestigt de echte camera.
- UDP `:6800` liep op 4,8 Hz.
- 0 applicatiebytes naar de FC.
- GPS was geredigeerd.
- HitBox was in orde (p50 70 ms). HitBox is in v1.5.29 niet gewijzigd.

## Artifact

| Veld | Waarde |
| --- | --- |
| Bestand | `/opt/cursor/artifacts/xiro-v-companion-v1.5.29-direct.apk` |
| Package | `nl.xiro.xplorerv` |
| versionName | `1.5.29` |
| versionCode | `35` |
| Branch | `cursor/telemetry-virtual-drone-6466` |
| ABI | `arm64-v8a` |
| Signing | zelfde debug-certificaat als eerdere directe APK’s, SHA-256 `32c1364e122526c131403ffd43404299eed76b963ae0a561e9235b1f253bc51a` |
| Installatie | over v1.5.28 heen, zelfde package en certificaat |

| Grootte | 23.860.628 bytes |
| APK SHA-256 | `3bc47dfcbfaf6d40c12899d8cbd1ea7b77759928c011cda995ac72e6d9a093aa` |
| Alignment | alle `.so` LOAD-segmenten `0x4000` (16 KB) |
| APK Sig Block | 42, v2-schema, `unzip -t` zonder fouten |

ZIP-grootte en SHA-256 staan in het opleverrapport van deze build.

## Tests

- `./gradlew testDebugUnitTest --offline`: **1048 tests, 0 failures, 0 errors, 0 skipped**
- `tools/virtual-drone/run_integration.sh`: **211 of 211 checks passed**
- `./gradlew :app:lintAnalyzeDebug --offline`: **16 definite incidents**
- Nieuwe `V1529OwnerLogRegressionTest`-cases compileren niet op v1.5.28. De hang-replay met alleen v1.5.28-API’s toont dat Connecting zonder first frame daar niet herstelt. Dezelfde hang herstelt op v1.5.29 na 6 s, en de backoff groeit bij herhaling.

## Fixes

1. **RTSP-hang.** Na `recoverFrozen()` → `start()` stond de speler op Connecting zonder first frame en zonder error. De bestaande watch dekte die toestand niet. Een connect-watchdog markeert na 6 s zonder first frame `PLAYER_ERROR`, zodat de bestaande backoff-herstart loopt. UDP→TCP-fallback na 2,5 s blijft eerst. `reconnectAttempt` reset alleen bij een echte first frame.
2. **Startvolgorde.** `StreamChangeSequencer` en RTSP-start wachten tot de drone-Wi-Fi CONFIRMED is (maximaal 15 s). Bij timeout volgt een gelogde abort; na CONFIRMED wordt opnieuw geprobeerd. Writes falen niet meer lokaal met `drone Wi-Fi not confirmed`.
3. **Identiteitsprobe-log.** Elke probe-uitkomst (Success / Miss / Ignored) gaat naar het linklog met duur en HTTP-code, bij toestandswissel en verder hoogstens eens per 10 s. Geen GPS in die regels.
4. **Lege diagnosevelden.** Export vult fps, SDP `b=AS`, `cmd=2014`-readback en laatste camera-writes, inclusief geslaagde sequencer-writes. `—` alleen als er echt geen data is.
5. **Delen en oude crash.** Grote logs gaan via een FileProvider-URI, niet als grote `EXTRA_TEXT`. Klembord is begrensd. Crashrecords bewaren versie en tijd. Een crash van een oudere `versionCode` wordt als oudere versie gelabeld en bij de eerste start van een nieuwere versie gewist, met één regel in het log. Handmatig wissen blijft.

## Invarianten

- Identiteit blijft alleen-lezen `cmd=3012`. Routes, subnetten, repeater en FC bevestigen niet.
- De probe blijft van de mainthread af.
- `gpsMasked` / `gpsRedacted` blijven standaard aan. Tests gebruiken Dam Square (`52.37310, 4.89250`).
- `cmd=3010&par=1` alleen; format-`par=0` komt niet in de bron of DEX.
- 0 FC-applicatiebytes naar `6660` / `6662` / `6666` / `6800` / `7088`.
- Geen `cmd=3003` of `cmd=3004`.
- Geen firmware-upload of flash.
- `photoAutoModeSwitch` blijft standaard uit.
- User-Agent is `XIRO-V-Companion/1.5.29`.

## Niet opnieuw op hardware getest

De 6 s Connecting-watchdog, de 15 s confirm-wacht, de nieuwe probe-logregels, de gevulde exportvelden en het FileProvider-delen zijn in deze VM alleen met unit tests en de virtuele drone gecontroleerd. Of een echte Xplorer V na een freeze-reconnect weer live gaat, moet de volgende telefoonvlucht laten zien.
