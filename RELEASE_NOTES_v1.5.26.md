# XIRO V Companion v1.5.26

Audit-fix release on top of v1.5.25 (`49b2154`). Every confirmed v1.5.25 finding has a dedicated regression test. SD-formatteren blijft `cmd=3010&par=1`. Standaard RTSP-transport blijft **Auto (UDP-eerst)**.

## Artifact

| Veld | Waarde |
| --- | --- |
| Bestand | `/opt/cursor/artifacts/xiro-v-companion-v1.5.26-direct.apk` |
| Package | `nl.xiro.xplorerv` |
| versionName | `1.5.26` |
| versionCode | `32` |
| Branch | `cursor/telemetry-virtual-drone-6466` |
| ABI | `arm64-v8a` |
| Signing | zelfde debug-certificaat als eerdere directe APK’s, SHA-256 `32c1364e122526c131403ffd43404299eed76b963ae0a561e9235b1f253bc51a` |
| Installatie | over v1.5.25 heen, zelfde package en certificaat |
| Grootte | 23.847.064 bytes |
| APK SHA-256 | `7afe4b1ae182e9f0b4c25a5af64c098afeddc38b243310d93f08b81292f94cfc` |
| Alignment | alle `.so` LOAD-segmenten `0x4000` (16 KB) |
| APK Sig Block | 42, v2-schema, `unzip -t` zonder fouten |

ZIP-grootte en SHA-256 staan in het opleverrapport van deze build.

## Tests

- `./gradlew testDebugUnitTest --offline`: **1024 tests, 0 failures, 0 errors, 0 skipped**
- `tools/virtual-drone/run_integration.sh`: **209 of 209 checks passed**
- `./gradlew :app:lintAnalyzeDebug --offline`: **16 definite incidents** (was 52). `UnsafeOptInUsageError`, `StateFlowValueCalledInComposition` en `NewApi` (`windowLightNavigationBar`) zijn weg.
- Passieve listener: **0 TCP application bytes**, **0 UDP application bytes**

## Auditfixes

1. **WifiLock.** SD-download neemt de gedeelde flight-lock één keer en geeft die één keer terug. Extra `release()` is een no-op. Na de download volgt `syncFlyWifiLock()`. `onCleared` geeft alleen een download-ref terug.
2. **UDP `:6800` lifecycle.** `pause` / `resume` / `stop` joinen de worker met een begrensde timeout. Er start geen nieuwe `xiro-udp-6800`-thread zolang de vorige worker of `recoverLoop` leeft. 80 pause/resume-cycli laten hoogstens één live worker over.
3. **Cleartext.** De statische allowlist dekt `192.168.1.1`, `192.168.1.3`, `192.168.1.254`, `192.168.2.254`, `127.0.0.1`, `localhost` en beide `/24`-reeksen. Base-config blijft `cleartextTrafficPermitted=false`. Settings weigeren hosts buiten die lijst met een tweetalige melding.
4. **cmd 3003/3004.** `runCommand`, `execute`, FPV-send, custom-send UI en `NovatekUrlBuilder.commandUrl` blokkeren deze commando’s. De UI toont een tweetalige melding.
5. **HTTP 416.** Een complete part wordt afgerond wanneer `Content-Range`-totaal of sidecar-grootte overeenkomt, ook zonder LIST SIZE.
6. **Publiceren.** `finishOrRetry` / `publishIfComplete` publiceren alleen als een bekende grootte gelijk is aan de part-lengte. Anders blijft het `.part`-bestand staan voor hervatten.
7. **GPS.** `reveal`, `hasStoredFix` en `diskBytes` gebruiken dezelfde lock. Key-invalidatie loopt via `clear()`. Atomic-write fallback controleert de geschreven lengte. Legacy-blobs waarvan de IV met versiebyte `1` begint, blijven leesbaar.
8. **Diagnose.** Zolang de live UDP-listener draait of gepauzeerd is, bindt diagnose poort 6800 niet opnieuw en hergebruikt de snapshot.
9. **Compose.** Wi-Fi- en adaptive-bitrate StateFlows worden met lifecycle collected.
10. **Dronenetwerk.** Een `192.168.1.20/24` home-LAN zonder bereikbare camera bevestigt niet. Bevestiging vereist camera-bereikbaarheid op het geconfigureerde IP, of een FC/repeater-route.
11. **Raw XML.** Na `cmd=3015` blijft een tot 64 KiB begrensde ruwe LIST-body beschikbaar.
12. **TextureView.** `AndroidView` koppelt de surface alleen bij view- of size-wissel.
13. **UDP snapshot.** `snapshot()` is read-only. Stale/drop-tellers lopen op de worker onder lock.
14. **RSSI-leeftijd.** `rssiAgeMs` wordt alleen gezet wanneer de RSSI-waarde wijzigt.
15. **RTSP HUD.** Media3 UDP→TCP fallback blijft zichtbaar als `TCP (fallback)`. Anders toont de HUD de gevraagde modus, nooit bevestigde UDP.
16. **IPv4-mapped senders.** `::ffff:x.x.x.x` wordt geaccepteerd wanneer het gemapte adres is toegestaan.
17. **Lint.** `windowLightNavigationBar` staat in `values-v27`. Media3 `UnstableApi` is op de call-sites ge-opt-in.
18. **Taal.** HitBox, downloadfouten, crashlog, telemetry-status, gemaskeerde locatie en Diagnose-labels volgen de app-taal.

## Invarianten

- `gpsMasked` / `gpsRedacted` blijven standaard aan. Tests gebruiken Dam Square (`52.37310, 4.89250`).
- `cmd=3010&par=1` alleen; format-`par=0` komt niet in de bron of DEX.
- 0 FC-applicatiebytes naar `6660` / `6662` / `6666` / `6800` / `7088`.
- Geen `cmd=3003` of `cmd=3004`.
- `photoAutoModeSwitch` blijft standaard uit.
- First-launch picker Simpel/Geavanceerd blijft.
- User-Agent is `XIRO-V-Companion/1.5.26`.
