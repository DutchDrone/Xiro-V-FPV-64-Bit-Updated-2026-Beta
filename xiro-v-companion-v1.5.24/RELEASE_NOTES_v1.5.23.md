# XIRO V Companion v1.5.23

Testuitbreiding bovenop v1.5.22 plus één echte `cmd=3015`-parserfix. Geen FC- of firmwarewijzigingen. De directe APK blijft onder 25 MB. SD-formatteren blijft `cmd=3010&par=1`. Standaard RTSP-transport blijft **Auto (UDP-eerst)**.

## Artifact

| Veld | Waarde |
| --- | --- |
| Bestand | `/opt/cursor/artifacts/xiro-v-companion-v1.5.23-direct.apk` |
| Package | `nl.xiro.xplorerv` |
| versionName | `1.5.23` |
| versionCode | `29` |
| Git commit | `07d9cbaf7a0d473bc91fee8e3e5d7e00f4e25a19` |
| Branch | `cursor/telemetry-virtual-drone-6466` |
| Build | R8 + resource shrink, release, zelfde debug-keystore |
| Grootte | `23828932` bytes (~22.72 MB) |
| SHA-256 | `be9732b6f132db263914fb2ffac30f87c99a7d5e1a1e0751a5cb803dbedde85f` |
| ABI | `arm64-v8a` |
| Native | `useLegacyPackaging=true`, `extractNativeLibs=true`, `PT_LOAD p_align=16384` |
| Model Lite0 | `assets/efficientdet_lite0_int8.tflite` ZIP stored (`compress_type=0`) |
| Model Lite2 | `assets/efficientdet_lite2_int8.tflite` ZIP stored (`compress_type=0`) |
| Signing | APK Signature Scheme v2, `CN=Android Debug`, cert SHA-256 `32c1364e122526c131403ffd43404299eed76b963ae0a561e9235b1f253bc51a` |
| Installatie | over v1.5.22 heen, zelfde package en debug-certificaat |

## Tests

- `./gradlew testDebugUnitTest --offline`: **990 tests, 0 failures, 0 errors, 0 skipped**
- `tools/virtual-drone/run_integration.sh`: **206 of 206 checks passed**
- `./gradlew assembleRelease --offline`: **BUILD SUCCESSFUL**
- Passieve listener: **0 TCP application bytes**, **0 UDP application bytes**

De unit-suite dekt UDP `:6800` lengte- en checksum-fuzzing, GPS-grenzen, batterij-hysterese, strikte GPS-redactie, Novatek-foutcodes en XML/HTTP-fouten, `<Status>6</Status>` versus bitrate-readback, stream-presets, de `cmd=2014`-slider, RTSP Auto/UDP/TCP, live-edge clamping, Wi-Fi-kanaalmapping, WifiLock, foto/SD-veiligheid, unified export en Robolectric UI-invarianten.

De virtual-drone-suite dekt Novatek-foutinjectie, Range/ETag-downloads, preset- en sliderreeksen, RTSP UDP/TCP/fallback, UDP `:6800`-stress inclusief batterijdrain 100%→15%, GPS-redactie, TCP `6660` peer-close en stille `6662`/`6666`-verbindingen.

## Bugfix

`NovatekFileListParser` markeerde een afgekapte `cmd=3015` `<LIST>` als well-formed. Daardoor kon `DroneHttpClient.getFileList()` een incomplete SD-catalogus als succes tonen. Een catalogus zonder sluitende `</LIST>` of met een open `<File>` is nu `wellFormed=false` met `error=truncated LIST`, en de HTTP-laag behandelt dat als mislukking.

## Invarianten

- `gpsMasked` / `gpsRedacted` blijven standaard aan. Tests gebruiken Dam Square (`52.37310, 4.89250`).
- `cmd=3010&par=1` alleen; `cmd=3010&par=0` komt 0 keer voor in de DEX.
- 0 FC-bytes naar `6660` / `6662` / `6666` / `6800`.
- Geen `cmd=3003` of `cmd=3004` in de DEX.
- User-Agent is nu `XIRO-V-Companion/1.5.23`.
- APK Sig Block 42: True. 16 KB zip/`.so`-alignment: verificatie geslaagd.

## Eerlijke beperkingen

- Deze VM heeft geen `/dev/kvm` en geen echte telefoon of camera. Hardwaregedrag van Auto UDP-first, Wi-Fi-lock en live radar blijft onbevestigd tot de volgende toesteltest.
- De virtual-drone RTSP-fallbackchecks oefenen het mock-protocol en een clientnabootsing; ze draaien de Android-speler niet op een echt toestel.
