# XIRO V Companion v1.5.0

Nederlandstalige build voor de echte XIRO Xplorer V. Deze versie houdt de v1.4.0-privacy, drie tabs en debug-keystore, en voegt verbindingsstabiliteit, camera-instellingen, offline beeldherkenning, Capture 4-decoderupdates, accu-alarmen, SD-galerij, auto tijd-sync, GPS-veiligheid naast `D`, en een drone-launchericoon toe.

## Artifact

| Veld | Waarde |
| --- | --- |
| Bestand | `/opt/cursor/artifacts/xiro-v-companion-v1.5.0.apk` |
| Package | `nl.xiro.xplorerv` |
| versionName | `1.5.0` |
| versionCode | `7` |
| Git commit | `49cf7eeba45437dec3e670b92a94945580f672e8` |
| Branch | `cursor/telemetry-virtual-drone-6466` |
| Build | R8 + resource shrink, release, gesigneerd met dezelfde debug-keystore |
| Grootte v1.4.0 shrunk | `5861656` bytes (~5.59 MB) |
| Grootte v1.5.0 shrunk | `24200804` bytes (~23.08 MB) |
| Delta t.o.v. v1.4.0 | `+18339148` bytes |
| SHA-256 | `ff021a18bd6f3822cd8415a5fb33aed4ffe8e5cd0fabca14609025f4a4be81ad` |
| ABI in APK | `arm64-v8a` |
| Uncompressed DEX | `classes.dex` `8649284` + `classes2.dex` `6011324` bytes |
| Model | `assets/efficientdet_lite0_int8.tflite` `4602795` bytes, SHA-256 `0720bf247bd76e6594ea28fa9c6f7c5242be774818997dbbeffc4da460c723bb` |
| Native | `libmediapipe_tasks_vision_jni.so` `13038992` bytes uncompressed, alleen `arm64-v8a` |
| Signing | APK Signature Scheme v2, `CN=Android Debug`, cert SHA-256 `32c1364e122526c131403ffd43404299eed76b963ae0a561e9235b1f253bc51a` |
| minSdk / targetSdk | 26 / 35 |
| Launcher | `@mipmap/ic_launcher` + `@mipmap/ic_launcher_round`, adaptive + monochrome |

De gepubliceerde APK is de shrunk release. Zelfde debug-certificaat als eerdere installs, dus upgraden zonder deïnstalleren. De APK is groter dan v1.4.0 door het gebundelde TFLite-model en de MediaPipe JNI-bibliotheek.

## Tests

- `./gradlew testDebugUnitTest assembleRelease`: **BUILD SUCCESSFUL**
- Unit/Robolectric/Compose: **89 tests, 0 failures, 0 errors, 0 skipped**
- `tools/virtual-drone/run_integration.sh`: **66 of 66 checks passed**
- Passieve listener: **0 TCP application bytes**, **0 UDP application bytes**
- `aapt`/`apksigner`: `versionName 1.5.0`, `versionCode 7`, alleen `arm64-v8a`, icoon `@mipmap/ic_launcher`, handtekening geldig
- GPS-veiligheidstests: `b[23]==0` rood, NaN-home rood, grote sprong/indoor-drift rood, stabiel `b[23]≥5` groen

## Wat v1.5.0 doet

Behouden uit v1.4.0: Home+GPS standaard gemaskeerd, drie tabs, R8, Home-pijl, accukleuren, compacte foto/REC, volledig scherm, Dam Square-fixtures, 0 bytes naar de drone.

Nieuw:

- Verbindingsstabiliteit: UDP stale-drempel 1,5 s, begrensde RTSP-reconnect, TCP 6660 peer-close telt als reconnect, drop/reconnect-tellers in Tune en Diagnose. Heartbeat cmd=3016 blijft los van HUD-poll.
- Stream/opname: cmd=2010 liveview-grootte, cmd=2014 stream-bitrate `str` KB/s, cmd=2013 opname-bitrate `str` KB/s, plus bestaande 2002/1002/2004/2005. cmd=2023/2025 blijven uit zolang cmd=3002 ze niet noemt. Geen vals succes.
- Offline beeldherkenning, standaard uit. MediaPipe ObjectDetector + EfficientDet-Lite0 int8, Apache-2.0, Nederlandse labels, 2–5 Hz, dunne kaders. Geen nep-kaders.
- Capture 4: `b[69..70]` als u16 LE, Telemetrie toont `b[69..70]: 2324 (~11,62 V?)`. `b[83..84]` als i16 LE. NaN-mux als `—`.
- Accu-trillen + toon bij ~30% en ~20%, hysteresis, Meer-toggles standaard aan. Labels `Laag ~30%` / `Kritiek ~20%`. Geen alarm zonder verse telemetrie.
- SD-galerij: lazy thumbnails cmd=4001, screennail cmd=4002, streamed download, MediaStore `DCIM/XIRO`.
- Auto datum/tijd cmd=3005/3006, standaard aan, één keer per camera-connect. Geen auto-start van opname.
- GPS/afstand-veiligheid naast `D` en in de Telemetrie-GPS-kaart: groene duim (`#4CAF50`) of rood kruis (`#EF5350`). `D` blijft zichtbaar. Groen alleen bij geldige verse drone-GPS én Home, `b[23]≥5`, sprong ≤15 m/s. Rood bij `b[23]<5`, NaN/stale GPS of Home, sprong `>20 m`, of indoor-drift `>25 m`. **De `b[23]`-drempel is voorzichtig en voorlopig tot een buitentest.**
- Adaptief launcher-icoon: donkere slate-achtergrond, witte top-down quadcopter, teal cameradot, safe zone 66 dp in 108 dp, plus monochrome laag voor Android 13+.

## Eerlijke beperkingen

- `b[52]` blijft kandidaat `~%`. `b[69..70]` is een spanningskandidaat, geen bevestigde volt. `b[54]` blijft neutraal.
- `b[23]` is niet buiten geverifieerd als satelliet- of fixwaarde. Indoor GPS kan rood blijven of onterecht afstand tonen; het icoon is een conservatieve waarschuwing, geen vliegadvies.
- Hoogte, satellieten, pitch/roll en snelheid blijven `—`.
- Firmware-`par`/`str` voor 2010/2013/2014 moeten op de echte drone worden getest. De mock accepteert writes; dat bewijst de echte camera niet.
- Beeldherkenning gebruikt een algemeen COCO-model. Kleine of verre objecten kunnen ontbreken. Inferentie blijft in RAM.
- Alleen `arm64-v8a`.
- Deze VM heeft **geen `/dev/kvm`**. Er is geen Android-emulator en geen live FPV- of launcher-screenshot vanaf een toestel. Het icoon is vector-XML; de APK moet op de echte telefoon worden gestart.
- Alleen geanonimiseerde Dam Square-coördinaten in repo en tests.
