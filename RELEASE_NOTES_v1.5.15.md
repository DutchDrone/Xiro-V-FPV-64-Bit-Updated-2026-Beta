# XIRO V Companion v1.5.15

Gecombineerde release bovenop v1.5.10. Alle v1.5.10-functies blijven: vier tabs, DataStore, lazy Throwable-veilige MediaPipe, concrete waarden plus `ⓘ`, KeepScreenOn, haptiek, `REC MM:SS` + `~Xm`, cmd=3014 Sync, beeldstandaard herstellen, Android Back-stack, spraakmeldingen, versleutelde GPS, mini-vluchtlog, Kalibratie alleen in Advanced, HitBox-instellingen, hervatbare SD-downloads, Simpel vs Geavanceerd. Geen kaart. Geen speculatieve FC-writes.

Nieuw in deze APK: stabielere camera/HTTP/RTSP rond Record, RTSP blijft staan bij tabwissel, portret 16:9 FIT zonder uitrekken, 1-tik Stream-resolutie op Vliegen, HitBox-pipeline die echt frames pakt, en een kiesbaar **EfficientDet-Lite2**-model naast Lite0.

## Artifact

| Veld | Waarde |
| --- | --- |
| Bestand | `/opt/cursor/artifacts/xiro-v-companion-v1.5.15.apk` |
| Package | `nl.xiro.xplorerv` |
| versionName | `1.5.15` |
| versionCode | `21` |
| Git commit | `53383b1114948c921e8edacbe4556e97841a2f1c` |
| Branch | `cursor/telemetry-virtual-drone-6466` |
| Build | R8 + resource shrink, release, gesigneerd met dezelfde debug-keystore |
| Grootte v1.5.10 shrunk | `21957733` bytes (~20.94 MB) |
| Grootte v1.5.15 shrunk | `29507176` bytes (~28.14 MB) |
| Delta t.o.v. v1.5.10 | `+7549443` bytes |
| SHA-256 | `32088d1688eaacb08b3d097e08bc96c2cf77ac2f1a84271d5f708dcf025eb4e9` |
| ABI in APK | `arm64-v8a` |
| Uncompressed DEX | `classes.dex` `8667000` + `classes2.dex` `6633352` bytes |
| Model Lite0 | `assets/efficientdet_lite0_int8.tflite` `4602795` bytes, ZIP stored, SHA-256 `0720bf247bd76e6594ea28fa9c6f7c5242be774818997dbbeffc4da460c723bb` |
| Model Lite2 | `assets/efficientdet_lite2_int8.tflite` `7515971` bytes, ZIP stored, SHA-256 `b3f50554cb0ea559e90328845f7d9ba4d13c8bff372914d24e06bc8bb72fa896` |
| Native | `libmediapipe_tasks_vision_jni.so` `10325016` bytes uncompressed, alleen `arm64-v8a`, ELF `PT_LOAD` `p_align=16384` |
| MediaPipe | `com.google.mediapipe:tasks-vision:0.10.32` |
| Signing | APK Signature Scheme v2, `CN=Android Debug`, cert SHA-256 `32c1364e122526c131403ffd43404299eed76b963ae0a561e9235b1f253bc51a` |
| minSdk / targetSdk | 26 / 35 |
| Installatie | over v1.5.10 heen, zelfde package en debug-certificaat |

De gepubliceerde APK is de shrunk release. `tflite` blijft ongecomprimeerd (`noCompress += "tflite"`).

## Tests

- `./gradlew testDebugUnitTest assembleRelease`: **BUILD SUCCESSFUL**
- Unit/Robolectric/Compose: **219 tests, 0 failures, 0 errors, 0 skipped** (drie opeenvolgende `--rerun-tasks`-runs groen)
- `tools/virtual-drone/run_integration.sh`: **82 of 82 checks passed**
- Passieve listener: **0 TCP application bytes**, **0 UDP application bytes**
- `aapt`/`apksigner`: `versionName 1.5.15`, `versionCode 21`, alleen `arm64-v8a`, handtekening geldig
- R8: `ObjectDetector`, `BitmapImageBuilder`, `DetectionProto$Detection`, `ClassificationProto$Classification`, `LocationDataProto$LocationData` blijven in de release-DEX
- `extractNativeLibs=false`
- Lite0 + Lite2 in de release-APK, beide uncompressed, Lite2 exact `7515971` bytes en SHA-256 `b3f50554…72fa896`
- Nieuwe tests: RecordTransitionSequencer, CameraCommandGuard/poll-policy, RTSP-retain over tabs, Stream-resolutiechip, VideoFit 16:9, HitBox capture/NMS/tracker/pacing/runtime, HitBoxModel-persistentie, Lite2-asset SHA-256, plus alle v1.5.10-tests

## Gevonden bugs en risico’s, en wat deze APK doet

### Camera, Record, HTTP

- **Risico:** de Novatek-httpd viel om bij parallelle polls, Record-wissels en writes. Camera-HTTP gaat nu door één gate met `maxRequestsPerHost=1`.
- **Risico:** Record zette stream en LED rood en de verbinding viel na ~2 minuten. `RecordTransitionSequencer` volgt exact: polls pauzeren → RTSP stoppen → bij start `cmd=2009` → `cmd=2001` → settle → RTSP één keer herstarten → polls hervatten. `cmd=2009` Value `0` breekt start af met een SD-melding en herstelt de stream.
- Tijdens opname of Record-wissel gaan `2010/2014/2002/2013/3001/1001/3010/3011` en de overige geblokkeerde writes **niet** naar de camera.
- Foto tijdens opname alleen via `cmd=2017` als de camera die commandolijst toont. Anders een duidelijke melding; `cmd=1001` gaat tijdens opname niet de lucht in.
- Automatische tijd-sync `cmd=3005/3006` hoogstens één keer per camera-connect-epoch.
- SD-formatteren blijft alleen **SD → Formatteer SD**, altijd `cmd=3010&par=1`.
- Heartbeat `cmd=3016` elke 15 s, HUD-poll elke 10 s, 3 s stilte na een write, 15 s adaptive-cooldown na Record.
- Ref-counted `FlightWifiLock` voor Fly-RTSP en SD-downloads.
- Geen speculatieve flightcontroller-writes.

### RTSP

- **Bug:** Vliegen ↔ Camera/Opties sloopte de RTSP-sessie, met micro-disconnects. De speler blijft nu in `RtspSessionHolder` over tabwissels. Tear-down alleen bij `onStop`/achtergrond, `cmd=2001`, SD-download, URL/resolutie-wissel of expliciete reconnect.
- HitBox pauzeert buiten Vliegen; de stream blijft lopen.
- RTSP-timeout 9 s. Balanced LoadControl `1000 / 2500 / 250 / 500` ms. Stall-herstel en backoff 1 s → 15 s.
- Stream-resolutie wisselen alleen idle: polls pauzeren → RTSP stop → `2010` (+ optioneel `2014`) → RTSP één keer terug. Geweigerd tijdens opname.

### Beeld en Stream-chip

- **Bug:** portret rekte `640×360` uit. Video is nu 16:9 FIT in de beschikbare ruimte. HitBox-kaders en tik-markering mappen op die fitted rechthoek, niet op het hele scherm.
- 1-tik chip **Stream · Auto/Bereik/Scherp/Gebalanceerd** op Vliegen, in Simpel én Geavanceerd. Keuze blijft in DataStore. Tijdens opname geweigerd.

### HitBox-pipeline

- **Bug/risico:** HitBox leek niet te werken. De lus wacht nu op een LIVE-frame, toont `HitBox · Wacht` / `Model laden…` / `Geen beeldframe` / `HitBox · Fout`, en slikt init/detect-fouten als `Throwable` zonder crash.
- Capture volgt de live VideoSize, `maxEdge = 1280`, hergebruikte ARGB_8888-bitmap. Geen harde `640×360`.
- NMS IoU 0.50, class-aware tracker met EMA en één frame grace, één inference tegelijk, adaptive pacing op gemeten `inferenceMs`.
- GPU-delegate blijft uit: int8 EfficientDet crasht op veel telefoons. Inferentie op CPU/XNNPACK, één achtergrondthread.

### EfficientDet-Lite2

Officieel Google-bestand gebundeld naast Lite0:

- Bron: `https://storage.googleapis.com/mediapipe-models/object_detector/efficientdet_lite2/int8/1/efficientdet_lite2.tflite`
- Bestand: `app/src/main/assets/efficientdet_lite2_int8.tflite`
- Grootte: **7,515,971 bytes**
- SHA-256: **`b3f50554cb0ea559e90328845f7d9ba4d13c8bff372914d24e06bc8bb72fa896`**
- Download in deze VM is gelukt; het bestand is niet nagemaakt.

In **Geavanceerd → HitBox-instellingen → Model**, DataStore, NL+EN, concrete waarden plus `ⓘ`:

- **`Snel (Lite0)` / `Fast (Lite0)`** (standaard): `4.4 MB · 320×320 · ~37 ms · lager accu-/CPU-verbruik`. COCO AP 25.7%.
- **`Scherp (Lite2)` / `Sharp (Lite2)`**: `7.5 MB · 448×448 · ~71 ms · veel scherper voor kleine/verre objecten (34% vs 25.7% AP)`.

De ~37 ms / ~71 ms en AP-cijfers komen van de MediaPipe/Google-modelkaart (CPU). Deze VM heeft geen telefoonmeting. Live `~ms` staat in de previewkaart van HitBox-instellingen, samen met het actieve model.

Wisselen sluit het oude `ObjectDetector` op de ene inferentie-thread, reset `HitBoxTracker`, en laadt het nieuwe asset. Init-fout: `catch (Throwable)` + `HitBox · Fout`, geen crash, geen UI-freeze. Lite2 blijft op CPU/XNNPACK, dezelfde `maxEdge = 1280` capture, één in-flight inference, adaptive pacing.

Simpel houdt de standaard Lite0. Modelkeuze zit in HitBox-instellingen, en die pagina is Advanced.

## Eerlijke beperkingen

- `par`/`str` voor 2002/2010/2013/2014/2031/3080 blijven firmware-afhankelijk. Status=0 bewijst niet dat de camera de waarde overnam. Fotoformaat blijft `par=N` tot de UG3300-mapping bevestigd is.
- SD-downloadhervatten hangt af van HTTP Range op de camera. Zonder Range herstart de app de download in plaats van te plakken.
- Lite2 is zwaarder (~71 ms vs ~37 ms op de Google-CPU-kaart) en kan de telefoon warmer maken. Standaard blijft Lite0.
- HitBox blijft een COCO-model: kleine of verre objecten kunnen ontbreken, ook met Lite2.
- Deze VM heeft **geen `/dev/kvm`**. Er is geen Android-emulator en geen echte-drone FPV-test. De APK moet op de echte telefoon + Xplorer V worden gezet.
- Alleen geanonimiseerde Dam Square-coördinaten in repo en tests.
