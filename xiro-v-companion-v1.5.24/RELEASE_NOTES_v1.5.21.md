# XIRO V Companion v1.5.21

Hardware-hotfix bovenop v1.5.20 na de echte XIRO Xplorer V-test (`UG3300_C_FW_4.9.1_150827_H` / `NT96655` / `LIVE555 v2013.07.03`). Drie regressies plus de SAM-12-bitrates. Geen FC- of firmwarewijzigingen. De directe APK blijft onder 25 MB. SD-formatteren blijft `cmd=3010&par=1`.

## Artifact

| Veld | Waarde |
| --- | --- |
| Bestand | `/opt/cursor/artifacts/xiro-v-companion-v1.5.21-direct.apk` |
| Package | `nl.xiro.xplorerv` |
| versionName | `1.5.21` |
| versionCode | `27` |
| Git commit | `f8624145898fd69cc8747c135ef47f172b6a4071` |
| Branch | `cursor/telemetry-virtual-drone-6466` |
| Build | R8 + resource shrink, release, zelfde debug-keystore |
| Grootte | `23807028` bytes (~22.70 MB) |
| SHA-256 | `98b795e0e9c173cdb7101c964fb803486e4f8c09a5348e2a2c1c95cbdb281ca4` |
| ABI | `arm64-v8a` |
| Native | `useLegacyPackaging=true`, `extractNativeLibs=true`, `PT_LOAD p_align=16384` |
| Model Lite0 | `assets/efficientdet_lite0_int8.tflite` ZIP stored (`compress_type=0`) |
| Model Lite2 | `assets/efficientdet_lite2_int8.tflite` ZIP stored (`compress_type=0`) |
| Signing | APK Signature Scheme v2, `CN=Android Debug`, cert SHA-256 `32c1364e122526c131403ffd43404299eed76b963ae0a561e9235b1f253bc51a` |
| Installatie | over v1.5.20 heen, zelfde package en debug-certificaat |

## Tests

- `./gradlew testDebugUnitTest --offline`: **273 tests, 0 failures, 0 errors, 0 skipped**
- `tools/virtual-drone/run_integration.sh`: **90 of 90 checks passed**
- `./gradlew assembleRelease --offline`: **BUILD SUCCESSFUL**
- Passieve listener: **0 TCP application bytes**, **0 UDP application bytes**

## Foto (`cmd=1001` / `2017` / `3001`)

- v1.5.20 zette **Auto fotomoduswissel** standaard aan. Op deze firmware volgde na Photo automatisch `cmd=3001`, daarna `ConnectException` naar `192.168.1.254:80`, `Camera niet bereikbaar` en `BEELD WEG`, terwijl UDP `:6800` live bleef.
- Standaard is `photoAutoModeSwitch` nu **uit**. Een eenmalige migratie zet een opgeslagen v1.5.20-waarde terug naar uit.
- Idle foto gebruikt alleen `cmd=1001`. Tijdens een bevestigde opname blijft foto `cmd=2017`. Een mislukte `1001` stuurt **geen** automatische `3001` en stopt RTSP niet.
- De experimentele 3001-schakelaar blijft in Camera en Geavanceerd, standaard uit, met NL/EN-waarschuwing dat `cmd=3001` op deze firmware camera-wifi/HTTP kan laten wegvallen.
- Eerlijke Novatek-fouten blijven: HTTP-code, `Status=-5` (`WIFIAPP_RET_FILE_ERROR`) of `Status=-13`. Nooit `par=0` formatteren.

## Stream-presets, Auto en `cmd=2015`

- Fly-HUD toont weer **Auto | Bereik | Gebalanceerd | Scherp**. Camera-tab zet Auto vooraan.
- SAM-12-doelen, allemaal verschillend:
  - **Bereik**: `2010=3` · 640×360 · `cmd=2014&str=188` · **1,5 Mbps**
  - **Gebalanceerd**: `2010=2` (onbevestigd, fallback `2010=0`) · `cmd=2014&str=375` · **3,0 Mbps**
  - **Scherp**: `2010=0` · 1280×720 · `cmd=2014&str=563` · **4,5 Mbps**
- HUD-labels, sheet, Camera-waarde, info-teksten en `2014`-payloads gebruiken deze drie waarden. Er is geen gedeelde bitrateconstante meer.
- Oorzaak van “alle 3 tonen 6”: `cmd=2013`/`2014`-readback las `<Status>` als KB/s. `Status=6` is de Novatek-resultaatcode, niet de bitrate. Readback gebruikt nu `<String>` of `<Value>` en negeert Status. Sync verkiest de aparte 2014-readback boven een 3014-Status.
- Op NT96655 gelden `2010`/`2014` vaak pas rond een liveview-herstart: `cmd=2015&par=0` → `2010` → `2014&str=<KB/s>` → `2015&par=1` → RTSP opnieuw openen. Als `2015=0` mislukt, volgen toch `2015=1` en RTSP-heropening.
- Elke stap logt HTTP-code en Novatek Status in `=== Link-events ===`.
- HUD-resolutie, kbps, fps en SDP komen uit de live RTSP-sessie. `stopRelease()` wist breedte, hoogte, fps, kbps en SDP, zodat na presetwissel of disconnect geen oude 1280×720 / SDP 2000 blijft staan.
- Een presetwissel stuurt altijd zowel `2010` als `2014`, ook als 2010 al klopte.

## Landscape-HUD

- Statuspil, presetstrook en tijdelijke foutbanner staan in één verticale kolom met WindowInsets.
- De banner staat altijd onder de presets en overlapt in portret noch landschap de presets, de toptelemetrie of de rechter sluiter.

## Invarianten

- `gpsMasked` / `gpsRedacted` blijven standaard aan. Tests gebruiken Dam Square.
- `cmd=3010&par=1` alleen; `cmd=3010&par=0` komt 0 keer voor in de DEX.
- 0 FC-bytes naar `6660` / `6662` / `6666` / `6800`.
- R8 houdt `FluentLogger` en MediaPipe. Geen `LR/d;` in de DEX.
- Zelfde package `nl.xiro.xplorerv` en debug-certificaat `32c1364e…`.
- User-Agent is nu `XIRO-V-Companion/1.5.21`.

## Eerlijke beperkingen

- Deze VM heeft geen `/dev/kvm` en geen echte telefoon. Of `2010=2` op de echte camera  bestaat, of `2015` liveview op deze firmware echt stopt/start, of de drie bitrates in de SDP terugkomen, en of `1001` zonder `3001` een foto oplevert, blijven onbevestigd tot de volgende hardwaretest.
- `cmd=3001` blijft experimenteel. Polariteit is niet bevestigd.
- `2010=2` voor Gebalanceerd is onbevestigd; bij weigering valt de app terug naar `2010=0`.
