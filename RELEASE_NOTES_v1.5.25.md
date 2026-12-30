# XIRO V Companion v1.5.25

Stability & Safety Update. Neemt de v1.5.24-hardening over en voert de acht auditfixes uit. SD-formatteren blijft `cmd=3010&par=1`. Standaard RTSP-transport blijft **Auto (UDP-eerst)**.

## Artifact

| Veld | Waarde |
| --- | --- |
| Bestand | `/opt/cursor/artifacts/xiro-v-companion-v1.5.25-direct.apk` |
| Package | `nl.xiro.xplorerv` |
| versionName | `1.5.25` |
| versionCode | `31` |
| Branch | `cursor/telemetry-virtual-drone-6466` |
| Grootte | `23835148` bytes |
| SHA-256 | `7f001e42265ad10fbdc627dcf3e4826fa411dd850f548bfa859f9d6dfe4031ac` |
| ABI | `arm64-v8a` |
| Signing | APK Signature Scheme v2, `CN=Android Debug`, cert SHA-256 `32c1364e122526c131403ffd43404299eed76b963ae0a561e9235b1f253bc51a` |
| Installatie | over v1.5.23 heen, zelfde package en debug-certificaat |

## Tests

- `./gradlew testDebugUnitTest --offline`: **1008 tests, 0 failures, 0 errors, 0 skipped**
- `tools/virtual-drone/run_integration.sh`: **206 of 206 checks passed**
- `./gradlew assembleRelease --offline`: **BUILD SUCCESSFUL**
- Passieve listener: **0 TCP application bytes**, **0 UDP application bytes**

## v1.5.24 hardening (doorgezet)

1. Ongeldige camera-, FC- en repeater-IP’s vallen in `sanitize` terug op de defaults.
2. HTTP-lezingen zijn begrensd op 4 MiB vóór decoderen.
3. De `cmd=3015`-parser eist `<LIST>`, weigert nesting en overflow, en slaat lege files over.
4. Zie `RELEASE_NOTES_v1.5.24.md`.

## Auditfixes

1. **UDP `:6800`.** `lastPacketReceivedAt` en `lastValidFrameAt` zijn gescheiden. Stale/HUD/spraak volgen alleen een frame na checksum en 98-byte decode. Snapshot telt `receivedPackets`, `validFrames` en `invalidFrames`. Alleen drone/FC/camera/repeater-IP’s, hun `/24`, of loopback worden geaccepteerd. Bind- of receivefout zet de listener direct inactief en herstelt met begrensde exponential backoff zolang `running` waar is.
2. **Wi-Fi.** Default routes (`0.0.0.0/0`, `prefixLength <= 0`, `::/0`) bevestigen geen dronenetwerk. Bind vereist een specifieke subnet/route-match met `prefixLength in 1..32`.
3. **0 FC-bytes.** De 1-byte UDP-probe naar poort `6800` is weg. Poorten `6660`, `6662`, `6666`, `6800` en `7088` krijgen geen applicatie-UDP/TCP-write. Uitgebreide diagnose luistert passief op UDP `:6800`.
4. **GPS.** Android Keystore AES-256-GCM initialiseert encryptie zonder caller-IV, leest `cipher.iv`, en bewaart `[version][iv][ciphertext+tag]`. Schrijven is atomair. `save()` en `clear()` zijn geserialiseerd zodat Wissen een lopende save niet terugzet. Crypto- en opslagfouten gaan naar `DiagnosticLog` en `lastError`.
5. **RTSP.** HUD toont het echte transport: `TCP (fallback)` in Auto, `UDP timeout` in strikte UDP-modus, nooit UDP terwijl TCP actief is.
6. **SD-download.** Hervatten zonder bevestigende `ETag` én `Last-Modified` start opnieuw vanaf byte 0. HTTP 416 bereikt de herstelroute. Tijdelijke 5xx/netwerkfouten wissen het partial niet. Format-status telt alleen als `<Cmd>` `3010` is.
7. **XML en paden.** File-list XML is begrensd op 8 MiB en 512 tekens per tag. Camerapaden weigeren `..`, NUL/controltekens en vreemde schemes, en worden URL-encoded.
8. **HTTP.** Cleartext alleen naar `192.168.1.254`, `192.168.2.254`, `127.0.0.1` en `localhost`. De drone-OkHttp-client volgt geen redirects.

## Invarianten

- `gpsMasked` / `gpsRedacted` blijven standaard aan. Tests gebruiken Dam Square (`52.37310, 4.89250`).
- `cmd=3010&par=1` alleen; format-`par=0` komt niet in de bron of DEX.
- 0 FC-applicatiebytes naar `6660` / `6662` / `6666` / `6800` / `7088`.
- Geen `cmd=3003` of `cmd=3004`.
- User-Agent is `XIRO-V-Companion/1.5.25`.
