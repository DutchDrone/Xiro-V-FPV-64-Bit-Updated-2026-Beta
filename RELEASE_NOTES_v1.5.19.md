# XIRO V Companion v1.5.19

Audit-hotfix bovenop v1.5.18 na de echte XIRO Xplorer V-test (`UG3300_C_FW_4.9.1_150827_H`). Geen FC- of firmwarewijzigingen. De directe APK blijft onder 25 MB (`useLegacyPackaging=true`, `extractNativeLibs=true`, `tflite` ongecomprimeerd). SD-formatteren blijft `cmd=3010&par=1`. RTSP-stabiliteit, `B5`, `D1`, `A1`–`A7` en `B1`–`B4` blijven intact.

## Artifact

| Veld | Waarde |
| --- | --- |
| Bestand | `/opt/cursor/artifacts/xiro-v-companion-v1.5.19-direct.apk` |
| Package | `nl.xiro.xplorerv` |
| versionName | `1.5.19` |
| versionCode | `25` |
| Git commit | `440322c46db7c4865ae063830d46f413d4121384` |
| Branch | `cursor/telemetry-virtual-drone-6466` |
| Build | R8 + resource shrink, release, zelfde debug-keystore |
| Grootte | `23768816` bytes (~22.67 MB) |
| SHA-256 | `9e0d0e3f8a2877ef0fb6738f90947b1f978fce2bcb2d29ff1e298c1b8813338a` |
| ABI | `arm64-v8a` |
| Native | `useLegacyPackaging=true`, `extractNativeLibs=true`, `PT_LOAD p_align=16384` |
| Model Lite0 | `assets/efficientdet_lite0_int8.tflite` ZIP stored (`compress_type=0`) |
| Model Lite2 | `assets/efficientdet_lite2_int8.tflite` ZIP stored (`compress_type=0`) |
| Signing | APK Signature Scheme v2, `CN=Android Debug`, cert SHA-256 `32c1364e122526c131403ffd43404299eed76b963ae0a561e9235b1f253bc51a` |
| Installatie | over v1.5.18 heen, zelfde package en debug-certificaat |

## Tests

- `./gradlew testDebugUnitTest --offline`: **249 tests, 0 failures, 0 errors, 0 skipped**
- `tools/virtual-drone/run_integration.sh`: **82 of 82 checks passed**
- `./gradlew assembleRelease --offline`: **BUILD SUCCESSFUL**
- Passieve listener: **0 TCP application bytes**, **0 UDP application bytes**

## Foto (`cmd=1001` / `2017` / `3001`)

- Fly-foto en Camera-foto gebruiken idle `cmd=1001` en tijdens opname `cmd=2017`. Tijdens een opnamewissel blijft foto geblokkeerd, met zichtbare melding.
- `2016=0` wist `recordingGuess`. Een oude sticky-OR stuurde na een eerdere opname later `cmd=2017`, en de mock/camera antwoordt dan `Status=-13`.
- Foto-timeout is minstens **8 s** (was de algemene 2 s).
- Elke foto-uitkomst toont HTTP-code, Novatek `Status`, time-out, netwerkpoort of busy/recording, in NL/EN, en gaat naar `=== Link-events ===`. Ontbrekende `<Status>` telt niet als succes.
- Als `cmd=1001` faalt terwijl de camera nog opneemt en `cmd=2017` bekend of nog onbekend is, volgt één schone `2017`-fallback. Beide fouten blijven zichtbaar.

## Streamkwaliteit

- Standaard streampreset is nu **Scherp** (`2010 par=1?` + `2014 1200 KB/s`). Een eenmalige migratie zet opgeslagen `balanced` om naar `sharp`; daarna kan de gebruiker Gebalanceerd opnieuw kiezen.
- Camera-tab stuurde `2010`/`2014` zonder RTSP-herstart. Wijzigen loopt nu via dezelfde sequencer als Vliegen: RTSP stop → `2010`/`2014` → RTSP start.
- Als Vliegen Live is en `cmd=3014` een andere `2010` toont dan de gekozen preset, past de app die preset één keer toe.
- De Fly-chip toont preset, echte H.264-SPS, `2010` en gemeten bitrate. Auto-verlaging toont `Auto: 640×360 (verlaagd)`.
- Adaptive blijft alleen actief bij preset `auto`. `par`-mapping blijft gemarkeerd als onbevestigd op de UG3300.

## Donker beeld en EV / HDR / ISO

- Er zat geen full-screen scrim over de `TextureView`. Alleen de HUD-banden hebben een verloop. Geen lokale preview-helderheid: HitBox gebruikt `TextureView.getBitmap()`.
- v1.5.18 Camera-tab (`CameraFlightScreen.kt`) had geen EV, HDR of ISO. Die stonden alleen in Advanced → Camera-techniek, ISO achter een dichtgeklapte Pro-sectie.
- Camera-tab toont nu bovenaan **Belichting (EV)** (`2005`) en **HDR/WDR** (`2004`) in Simpel én Geavanceerd, plus streamkwaliteit. ISO (`2030`, `par onbevestigd op HW`), WB, camerascherpte, lichtmeting en anti-flicker staan in Geavanceerd, met `3014`-teruglezing.

## Invarianten

- `gpsRedacted=true` wist beide ranges `b[3..10]` en `b[11..18]`.
- Geen echte gebruikers-GPS; tests gebruiken Dam Square.
- `cmd=3010&par=1` alleen; `cmd=3010&par=0` komt 0 keer voor in de DEX.
- R8 houdt `com.google.common.flogger.**` en `com.google.mediapipe.**`. `Graph.<clinit>` roept ongeobfusceerd `FluentLogger.forEnclosingClass()` aan. Geen `LR/d;` in de DEX.
- `=== Crashlog ===` blijft voor uncaught procescrashes; gevangen HitBox-fouten staan in `=== HitBox ===`.
- Zelfde package `nl.xiro.xplorerv` en debug-certificaat `32c1364e…`.

## Eerlijke beperkingen

- Deze VM heeft geen `/dev/kvm` en geen echte telefoon. De exacte `cmd=1001`-Status op de echte camera, of `1001` movie-mode/`3001`/`2015` nodig heeft, de echte `2010 par→resolutie`-kaart, EV-polariteit en ISO-par blijven onbevestigd tot de volgende hardwaretest.
- User-Agent is nu `XIRO-V-Companion/1.5.19`. Novatek negeert die header doorgaans; de live stream van v1.5.18 werkte al.
