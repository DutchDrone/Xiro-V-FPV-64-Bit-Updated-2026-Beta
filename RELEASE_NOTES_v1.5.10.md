# XIRO V Companion v1.5.10

Gecombineerde release bovenop v1.5.9. Alle v1.5.9-functies blijven: vier tabs, DataStore, lazy Throwable-veilige MediaPipe, concrete waarden plus `ⓘ`, KeepScreenOn, haptiek, `REC MM:SS` + `~Xm`, cmd=3014 Sync, beeldstandaard herstellen, Android Back-stack, spraakmeldingen, versleutelde GPS, mini-vluchtlog, Kalibratie alleen in Advanced. Geen kaart. Geen speculatieve FC-writes.

Nieuw in deze APK: HitBox-icoon terug op Vliegen, volledige HitBox-instellingen, optionele tik-markering, SD-formatteren via `cmd=3010&par=1`, hervatbare SD-downloads, eerste-startkeuze **Simpel vs Geavanceerd**, en oriëntatie-afhankelijke HitBox-HUD.

## Artifact

| Veld | Waarde |
| --- | --- |
| Bestand | `/opt/cursor/artifacts/xiro-v-companion-v1.5.10.apk` |
| Package | `nl.xiro.xplorerv` |
| versionName | `1.5.10` |
| versionCode | `16` |
| Git commit | `ed836c728a95c4934d620f573b64ef9b40ffeae9` |
| Branch | `cursor/telemetry-virtual-drone-6466` |
| Build | R8 + resource shrink, release, gesigneerd met dezelfde debug-keystore |
| Grootte v1.5.9 shrunk | `21895601` bytes (~20.88 MB) |
| Grootte v1.5.10 shrunk | `21957733` bytes (~20.94 MB) |
| Delta t.o.v. v1.5.9 | `+62132` bytes |
| SHA-256 | `7ce3c4af6e1e974410104b6024e75e16e81a38a84351a8500d6f457e82c47725` |
| ABI in APK | `arm64-v8a` |
| Uncompressed DEX | `classes.dex` `8662392` + `classes2.dex` `6566072` bytes |
| Model | `assets/efficientdet_lite0_int8.tflite` `4602795` bytes |
| Native | `libmediapipe_tasks_vision_jni.so` `10325016` bytes uncompressed, alleen `arm64-v8a`, ELF `PT_LOAD` `p_align=16384` |
| MediaPipe | `com.google.mediapipe:tasks-vision:0.10.32` |
| Signing | APK Signature Scheme v2, `CN=Android Debug`, cert SHA-256 `32c1364e122526c131403ffd43404299eed76b963ae0a561e9235b1f253bc51a` |
| minSdk / targetSdk | 26 / 35 |
| Installatie | over v1.5.9 heen, zelfde package en debug-certificaat |

De gepubliceerde APK is de shrunk release.

## Tests

- `./gradlew testDebugUnitTest assembleRelease`: **BUILD SUCCESSFUL**
- Unit/Robolectric/Compose: **183 tests, 0 failures, 0 errors, 0 skipped**
- `tools/virtual-drone/run_integration.sh`: **82 of 82 checks passed**
- Passieve listener: **0 TCP application bytes**, **0 UDP application bytes**
- `aapt`/`apksigner`: `versionName 1.5.10`, `versionCode 16`, alleen `arm64-v8a`, handtekening geldig
- R8: `ObjectDetector`, `DetectionProto$Detection` (inclusief `<clinit>` en `DEFAULT_INSTANCE`) blijven in de release-DEX
- `extractNativeLibs=false`
- Nieuwe tests: HitBox-persistentie en layout (portret/landschap), SD-formaat `par=1`, HTTP Range-hervatten, App-modus persistentie/picker, plus alle v1.5.9-tests

## Wat v1.5.10 doet

### HitBox

- 1-tik AI/HitBox-icoon terug op Vliegen, bereikbaar in portret en landschap, zonder overlap met HUD of sluiter.
- Volledige HitBox-instellingen in Geavanceerd: kleur, kaderstijl, lijndikte, labels, middelpunt, drempel, categorie, max kaders, FPS, persoonsmelding, tik-markering. Alles in DataStore, NL+EN.
- Optionele tik-markering is puur visueel: geen dronecommando’s.
- **Portret:** HitBox-statuschip blijft in het eigen slot onder de bovenste HUD, niet in de smalle telemetriebalk.
- **Landschap:** dezelfde groene chip schuift omhoog in de bovenste `FlowRow` naast Wi-Fi, GPS, accu, hoogte en snelheid.

### SD-kaart

- Formatteren alleen via **SD → Formatteer SD**, altijd `cmd=3010&par=1`, nooit `par=0`. Twee stappen, geblokkeerd tijdens opname of offline.
- Video/foto downloaden van de SD-tab naar `Movies/XIRO V` / `Pictures/XIRO V`.
- Onderbroken downloads hervatten met `.part` + HTTP Range: 206 plakt alleen bij kloppende Content-Range; 200 herstart zonder te plakken; 416 publiceert bij juiste grootte, anders reset. `.part` blijft bij drop/pauze; wissen alleen na geverifieerde MediaStore-publicatie of expliciet Annuleren/Wissen. Auto-hervat 1s→2s→4s→8s, max 3, plus knop **Hervat**.
- Snelheid: één sequentiële stream, 128–256 KB buffers, `SO_RCVBUF` ≥256 KB, `tcpNoDelay`, `Accept-Encoding: identity`, Wi-Fi-bind, WifiLock, pauze van concurrerend 4001/4002- en 3014/3017-verkeer. Snelheid blijft hardware-beperkt.

### Simpel vs Geavanceerd

- Eerste start vraagt **Simpel** of **Geavanceerd**. Keuze blijft bewaard. Later wisselen in **Opties → App-modus** wist geen instellingen.
- Simpel: schone stream, 1-tik HitBox, SD-downloads, minimale Opties. Geen tuning, geen Geavanceerd & Diagnose, geen SD-formatteren.
- Geavanceerd: alles uit v1.5.9 plus HitBox-instellingen, SD-formaat en App-modus-schakelaar.
- Veiligheid (GPS-masker, versleuteling, accu-alerts, afsluitbeveiliging) blijft in beide modi aan.
- Toon NL/EN, licht en duidelijk:
  - Simpel: *Gewoon vliegen, nul drama.* / *Aanbevolen*
  - Geavanceerd: *Alle toeters en bellen.* / *Voor de knutselaar*
  - Voetnoot: switchen kan altijd in Opties zonder dat instellingen verdwijnen.
  - `ⓘ`: veiligheid staat in allebei aan — zelfs op eigenwijs.

## Eerlijke beperkingen

- `par`/`str` voor 2002/2010/2013/2014/2031/3080 blijven firmware-afhankelijk. Status=0 bewijst niet dat de camera de waarde overnam. Fotoformaat blijft `par=N` tot de UG3300-mapping bevestigd is.
- SD-downloadhervatten hangt af van HTTP Range op de camera. Zonder Range herstart de app de download in plaats van te plakken.
- Deze VM heeft **geen `/dev/kvm`**. Er is geen Android-emulator en geen echte-drone FPV-test. De APK moet op de echte telefoon + Xplorer V worden gezet.
- Alleen geanonimiseerde Dam Square-coördinaten in repo en tests.
