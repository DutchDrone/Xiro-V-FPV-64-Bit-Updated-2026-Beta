# XIRO V Companion v1.5.6

Gecombineerde release: English + Dutch UI, System info-firmware, hogere opname-bitrates, 480p120-concept, RTSP low-latency, digitale zoom, compacte cmd=3002-extras, en een 1-tik diagnosebundel. Geen aparte v1.5.1- of v1.5.2-APK.

## Artifact

| Veld | Waarde |
| --- | --- |
| Bestand | `/opt/cursor/artifacts/xiro-v-companion-v1.5.6.apk` |
| Package | `nl.xiro.xplorerv` |
| versionName | `1.5.6` |
| versionCode | `12` |
| Git commit | `ac92ca5592e5d98990c0f91f760f44f66e6d654a` |
| Branch | `cursor/telemetry-virtual-drone-6466` |
| Build | R8 + resource shrink, release, gesigneerd met dezelfde debug-keystore |
| Grootte v1.5.0 shrunk | `24200804` bytes (~23.08 MB) |
| Grootte v1.5.6 shrunk | `24456396` bytes (~23.32 MB) |
| Delta t.o.v. v1.5.0 | `+255592` bytes |
| SHA-256 | `34ca38f50010fb38eaa5b8e19392cafa59341a6996624424be0ca4f2b2c3734f` |
| ABI in APK | `arm64-v8a` |
| Uncompressed DEX | `classes.dex` `8655772` + `classes2.dex` `6125780` bytes |
| Model | `assets/efficientdet_lite0_int8.tflite` `4602795` bytes |
| Native | `libmediapipe_tasks_vision_jni.so` `13038992` bytes uncompressed, alleen `arm64-v8a` |
| Signing | APK Signature Scheme v2, `CN=Android Debug`, cert SHA-256 `32c1364e122526c131403ffd43404299eed76b963ae0a561e9235b1f253bc51a` |
| minSdk / targetSdk | 26 / 35 |
| Launcher | `@mipmap/ic_launcher` + `@mipmap/ic_launcher_round` |

De gepubliceerde APK is de shrunk release. Zelfde debug-certificaat als eerdere installs.

## Tests

- `./gradlew testDebugUnitTest assembleRelease`: **BUILD SUCCESSFUL**
- Unit/Robolectric/Compose: **107 tests, 0 failures, 0 errors, 0 skipped**
- `tools/virtual-drone/run_integration.sh`: **81 of 81 checks passed**
- Passieve listener: **0 TCP application bytes**, **0 UDP application bytes**
- `aapt`/`apksigner`: `versionName 1.5.6`, `versionCode 12`, alleen `arm64-v8a`, icoon `@mipmap/ic_launcher`, handtekening geldig
- Nieuwe helpers: KB/s↔Mbps, cmd=2009-delta/cap, 480p120-presets, UDP→TCP fallback, streamstats, SPS-parser (`640×360`, Main, level 3.1, 1 ref, VUI timing 0), zoomklem 1×–4×, 2031/3080/2017/2030/2032/2033/2034/2035/1020-formattering, EN/NL string-pariteit

## Wat v1.5.6 doet

Behouden uit v1.5.0: verbindingsstabiliteit, objectherkenning standaard uit, accu-alarmen 30%/20%, SD 4001/4002, auto tijd-sync 3005/3006, GPS-veiligheidsicoon naast `D`, Capture 4 u16/i16/NaN, drone-icoon, `gpsMasked`/`gpsRedacted` standaard aan.

Nieuw:

- Volledige English (`values/strings.xml`) + Dutch (`values-nl/strings.xml`) UI, in-app Language-picker `System / Nederlands / English`, EN/NL EfficientDet-Lite0-labels.
- Firmwareversies in **System info / Systeeminfo** onder Meer: live camera cmd=3012 + last-seen, eerlijke `—` plus optionele handmatige invoer voor FC/gimbal/extender, SAM-7-catalogus (`UG3300_C_FW_4.9.1_150827`, `UA3500_FCU_FW_1.0.0_20160913.bin`, `UG3300 V_PTZ_FW_1.0.0_20150521.bin`, extender geen officiële FW). `_H` wordt genegeerd bij camera-match. Veiligheidsnoot, **geen flash-knop**.
- Opname-bitrate cmd=2013 bovenaan Video-instellingen: 12/16/20/24/30/36 Mbps (1500–4500 KB/s) + custom KB/s met live Mbps (`KB/s × 8 / 1000`). Automatische cmd=2009 voor/na plus resterende minuten en cmd=3017 vrije SD. Ground-testwaarschuwing.
- cmd=2002-presets: 1080p30, 720p60, 720p30, **480p 120 fps (Slow-Mo)**. Geen 1080p60. NT96655-voetnoot `1080p30 / 720p60 / 480p120`. UG3300EN.bin-leesbare strings tonen alleen `640x480p60`. par blijft bewerkbaar; na write volgt cmd=3014 + cmd=2009.
- RTSP: LoadControl 250/800/150/250 ms voor LIVE555 `640×360` Main L3.1, 1 ref, `b=AS:2000`, VUI timing 0. RTP/UDP preferred, Auto `(UDP→TCP)` default, plus UDP/TCP. MediaCodec `KEY_LOW_LATENCY` (API 30+) en realtime priority. Optionele preview-verscherping Off/Low/Medium, standaard Off, gelabeld als sharpening. Streamstats-pill + Range/Balanced/Sharp (2010+2014, par/str unconfirmed).
- Digitale zoom cmd=2031 (camera) plus client-side pinch 1×–4× en dubbeltik-reset, apart gelabeld Preview zoom vs Camera 2031.
- Anti-flicker cmd=3080, foto tijdens opname cmd=2017 (firmwarefout zoals `-13` blijft zichtbaar). Ingeklapte **Pro image / Pro-beeld**: 2033/2030/2032/2034/2035/1020. Geen 2023/2024/2025/3030, geen 3010/3081/4004/2003/2008.
- 1-tik diagnosebundel in Diagnose en System info: cmd=3002/3014/2009/3017, RTSP SDP + SPS, laatste 2002/2010/2013/2014 met 2009, streamtransport/FPS/bitrate, GPS-gewiste UDP :6800-samenvatting (`gpsRedacted=true`).

## Eerlijke beperkingen

- `par`/`str` voor 2002/2010/2013/2014/2031/3080/2030/2032/2033/2034/2035/1020 zijn firmware-afhankelijk en niet op de echte drone bevestigd. Status=0 is geen bewijs dat de camera de waarde overnam; cmd=2009/3014 blijven de check.
- 480p120 staat niet als leesbare string in UG3300EN.bin. 720p30 kan ontbreken op 150827.
- RTSP-tuning is gebaseerd op de bekende LIVE555-SDP, niet op een live glas-tot-glas meting op deze VM.
- Deze VM heeft **geen `/dev/kvm`**. Er is geen Android-emulator en geen echte-drone FPV- of bitrate-test. De APK moet op de echte telefoon + Xplorer V worden gezet.
- Alleen geanonimiseerde Dam Square-coördinaten in repo en tests. Geen speculatieve FC/gimbal/extender-writes.
