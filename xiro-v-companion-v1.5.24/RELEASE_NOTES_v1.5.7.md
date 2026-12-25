# XIRO V Companion v1.5.7

Stabiliteitsrelease voor de drie telefoonbugs uit v1.5.6, plus een opgeschoonde vier-tab UI. Instellingen blijven bewaard, objectherkenning crasht niet meer bij aanzetten zonder verbinding, en Opties blijft licht. Kalibratie staat alleen als read-only checklist onder **Geavanceerd & Diagnose**.

## Artifact

| Veld | Waarde |
| --- | --- |
| Bestand | `/opt/cursor/artifacts/xiro-v-companion-v1.5.7.apk` |
| Package | `nl.xiro.xplorerv` |
| versionName | `1.5.7` |
| versionCode | `13` |
| Git commit | `06e4ded1511302e19c436d5acc454985e2b68272` |
| Branch | `cursor/telemetry-virtual-drone-6466` |
| Build | R8 + resource shrink, release, gesigneerd met dezelfde debug-keystore |
| Grootte v1.5.6 shrunk | `24456396` bytes (~23.32 MB) |
| Grootte v1.5.7 shrunk | `21828353` bytes (~20.82 MB) |
| Delta t.o.v. v1.5.6 | `-2628043` bytes |
| SHA-256 | `e3aeb3e8f93c9b0701f9885dc9cb1d0b9d12595ffe91459ed49968676143b10c` |
| ABI in APK | `arm64-v8a` |
| Uncompressed DEX | `classes.dex` `8663520` + `classes2.dex` `6339900` bytes |
| Model | `assets/efficientdet_lite0_int8.tflite` `4602795` bytes |
| Native | `libmediapipe_tasks_vision_jni.so` `10325016` bytes uncompressed, alleen `arm64-v8a`, ELF `PT_LOAD` `p_align=16384` |
| MediaPipe | `com.google.mediapipe:tasks-vision:0.10.32` |
| Signing | APK Signature Scheme v2, `CN=Android Debug`, cert SHA-256 `32c1364e122526c131403ffd43404299eed76b963ae0a561e9235b1f253bc51a` |
| minSdk / targetSdk | 26 / 35 |
| Installatie | over v1.5.6 heen, zelfde package en debug-certificaat |

De gepubliceerde APK is de shrunk release.

## Tests

- `./gradlew testDebugUnitTest assembleRelease`: **BUILD SUCCESSFUL**
- Unit/Robolectric/Compose: **129 tests, 0 failures, 0 errors, 0 skipped**
- `tools/virtual-drone/run_integration.sh`: **81 of 81 checks passed**
- Passieve listener: **0 TCP application bytes**, **0 UDP application bytes**
- `aapt`/`apksigner`: `versionName 1.5.7`, `versionCode 13`, alleen `arm64-v8a`, handtekening geldig
- R8: `ObjectDetector`, `BaseOptions`, `DetectionProto$Detection` (inclusief `<clinit>` en `DEFAULT_INSTANCE`) blijven in de release-DEX
- Nieuwe tests: settings-roundtrip, herkenning aan/uit zonder verbinding, HUD-alerts, Adaptive Stream Auto, GPS-snelheid, Kalibratie alleen in Advanced

## Oorzaken van de v1.5.6-telefoonbugs

1. **Instellingen verdwenen na herstart.** Crosshair, herkenning, GPS-masker en streamstats zaten in `remember` op het FPV-scherm en verdwenen bij tabwissel. `AppViewModel`/`SettingsViewModel` schreven daarna soms de default-snapshot terug over DataStore `xiro_v_settings`. v1.5.7 bewaart deze velden in DataStore; elke save leest eerst de huidige prefs. Schrijffouten tonen een snackbar/logregel.
2. **Crash bij objectherkenning, ook zonder drone.** De crash gebeurde bij de toggle, niet bij framedecode. v1.5.6 maakte `ObjectDetectorEngine` meteen aan, ving alleen `Exception` (geen `UnsatisfiedLinkError`/`NoClassDefFoundError`), en R8 haalde protobuf-`<clinit>` weg. MediaPipe 0.10.21 `.so` had 4 KB `p_align`, wat op Android 15 16 KB-pages faalt. v1.5.7 start de detector pas als herkenning aan staat **en** er Live-video is, op een achtergrondthread, vangt `Throwable`, zet herkenning uit en schrijft het crashlog. `extractNativeLibs=false`, MediaPipe 0.10.32 met 16 KB alignment, keep-rules voor MediaPipe/protobuf/`<clinit>`.
3. **Traagheid in Opties.** Meer opende het oude Camera-instellingenscherm. Wi-Fi-rssi liet `MainActivity` recomposen. Extra cmd=2009/3017-polls. v1.5.7 gebruikt vier tabs, `LazyColumn`, geen rssi-collect in `MainActivity`, FPV unmount buiten Vliegen, Balanced LoadControl 500/1500/200/400, en geen detector/sharpening-werk als die uit staan.

## Wat v1.5.7 doet

Behouden uit v1.5.6: EN/NL, firmware-referentie zonder flash, opnamebitrates, 480p120-concept, RTSP, zoom, diagnosebundel, `gpsMasked`/`gpsRedacted` standaard aan, geen speculatieve FC/gimbal-writes.

Navigatie:

- **Vliegen / Fly:** live beeld, foto, opname, foto tijdens opname, zoom 1×–4×, HUD, optionele stats-pill.
- **Camera:** video 1080p30/720p60/720p30/480p120, opnamebitrate, anti-flicker, sharpening, stream Range/Balanced/Sharp/**Auto**, camera-zoom 2031.
- **SD:** bestanden, thumbnails, download, vrije SD.
- **Opties / Options:** Crosshair, herkenning, streamstats, accu-alarm, GPS-masker, taal, daarna **Geavanceerd & Diagnose**.
- **Geavanceerd & Diagnose:** systeeminfo/firmware, Pro-beeld, RTSP-transport/buffer, tijd-sync, GPS-redactie, crashlog, diagnosebundel, plus de kalibratiekaart.

Keep-alive en Auto:

- Heartbeat cmd=3016 en RTSP keep-alive alleen tijdens Live. Pauze bij disconnect, achtergrond of andere tabs.
- Reconnect-backoff 0,5 → 1 → 2 → 4 s. Wi-Fi-bind blijft staan als mobiele data aan is.
- Auto gebruikt alleen cmd=2014 (live bitrate) en cmd=2010 (live resolutie). Geen cmd=2002/2013. Bij weigering stopt Auto tot reconnect.
- HUD toont `Stream: Auto (Range/Balanced/Sharp)`.

HUD:

- NORMAL / WARNING / CRITICAL voor accu, GPS, link, SD en camera-write. Onbekende accu blijft NORMAL. Onbevestigde UDP-temperatuur/spanning alarmeren niet.
- Alleen de accubadge knippert bij CRITICAL ≤20% (alpha 1↔0,35, ~1,25 Hz).
- Compacte **SPD** in km/u uit GPS Haversine/Δt, EMA, pieken >25 m/s genegeerd, `—` zonder fix. Werkt met `gpsMasked`. Geen CRITICAL op SPD `—`.

**Kalibratie / Calibration** (alleen Advanced, standaard dicht, read-only):

- Subtitel: alleen via zender, geen app-commando.
- Kompas: 5 stappen (vlak, gas omlaag + 6× `IOC`, horizontaal 720°, neus omlaag + verticaal 720°, herstarten) + officiële video `https://www.youtube.com/watch?v=PWkHb3QAMxQ`.
- Gimbal: vlak zetten, gimbalklem, officiële video, gimbal-FW 20150521. Geen verzonnen knoppenreeks. Video `https://www.youtube.com/watch?v=bai7wJIoGM0`.
- Links openen met `Intent.ACTION_VIEW` in `runCatching`. Nul packets naar poorten 6660/6662/6666/6800/7088.

## Eerlijke beperkingen

- `par`/`str` voor 2002/2010/2013/2014/2031/3080 blijven firmware-afhankelijk. Status=0 bewijst niet dat de camera de waarde overnam.
- Mid-stream cmd=2010 kan op de UG3300 1–2 s beeldhik geven.
- Snelheid is GPS-afgeleid, geen bevestigde FC-offset.
- Deze VM heeft **geen `/dev/kvm`**. Er is geen Android-emulator en geen echte-drone FPV-test. De APK moet op de echte telefoon + Xplorer V worden gezet.
- Alleen geanonimiseerde Dam Square-coördinaten in repo en tests.
