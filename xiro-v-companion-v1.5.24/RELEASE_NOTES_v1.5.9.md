# XIRO V Companion v1.5.9

Gecombineerde release bovenop v1.5.7. Alle v1.5.8-werk zit in deze APK: concrete instelwaarden plus `ⓘ` op elke instelling, `FLAG_KEEP_SCREEN_ON` op Vliegen, haptiek, `REC MM:SS`, `~Xm` resterende SD, cmd=3014 Sync-readback, beeldstandaard herstellen, volledige Android Back-navigatie met dubbel-terug / opnamebevestiging. Daarbij spraakmeldingen, versleutelde lokale GPS + mini-vluchtlog, HitBox-overlay zonder HUD-overlap, en gebruikerslabels **HitBox**. Geen kaart in de app.

## Artifact

| Veld | Waarde |
| --- | --- |
| Bestand | `/opt/cursor/artifacts/xiro-v-companion-v1.5.9.apk` |
| Package | `nl.xiro.xplorerv` |
| versionName | `1.5.9` |
| versionCode | `15` |
| Git commit | `8cd0deaf5c5ae338c16077ee64b2b91a9a07e0f2` |
| Branch | `cursor/telemetry-virtual-drone-6466` |
| Build | R8 + resource shrink, release, gesigneerd met dezelfde debug-keystore |
| Grootte v1.5.7 shrunk | `21828353` bytes (~20.82 MB) |
| Grootte v1.5.9 shrunk | `21895601` bytes (~20.88 MB) |
| Delta t.o.v. v1.5.7 | `+67248` bytes |
| SHA-256 | `67ae395250694953da97c29c1f189a66b9fcda43dc81f78291819c1b06a5b637` |
| ABI in APK | `arm64-v8a` |
| Uncompressed DEX | `classes.dex` `8665676` + `classes2.dex` `6443544` bytes |
| Model | `assets/efficientdet_lite0_int8.tflite` `4602795` bytes |
| Native | `libmediapipe_tasks_vision_jni.so` `10325016` bytes uncompressed, alleen `arm64-v8a`, ELF `PT_LOAD` `p_align=16384` |
| MediaPipe | `com.google.mediapipe:tasks-vision:0.10.32` |
| Signing | APK Signature Scheme v2, `CN=Android Debug`, cert SHA-256 `32c1364e122526c131403ffd43404299eed76b963ae0a561e9235b1f253bc51a` |
| minSdk / targetSdk | 26 / 35 |
| Installatie | over v1.5.7 heen, zelfde package en debug-certificaat |

De gepubliceerde APK is de shrunk release. Er is geen aparte v1.5.8-APK.

## Tests

- `./gradlew testDebugUnitTest assembleRelease`: **BUILD SUCCESSFUL**
- Unit/Robolectric/Compose: **157 tests, 0 failures, 0 errors, 0 skipped**
- `tools/virtual-drone/run_integration.sh`: **81 of 81 checks passed**
- Passieve listener: **0 TCP application bytes**, **0 UDP application bytes**
- `aapt`/`apksigner`: `versionName 1.5.9`, `versionCode 15`, alleen `arm64-v8a`, handtekening geldig
- R8: `ObjectDetector`, `DetectionProto$Detection` (inclusief `<clinit>` en `DEFAULT_INSTANCE`) blijven in de release-DEX
- `extractNativeLibs=false`
- Nieuwe tests: spraak-state-machine + cooldown, vrouwelijke/locale stemkeuze, EncryptedGpsStore round-trip, backup-XML, Wis GPS-data onder Opties → Veiligheid, HitBox-statusslot zonder overlap, label-clamp tegen HUD-insets, plus alle v1.5.8-tests (waarden/`ⓘ`, `~Xm`, cmd=3014, reset, KeepScreenOn, Back-stack)

## Wat v1.5.9 doet

Behouden uit v1.5.7: vier tabs, DataStore, lazy Throwable-veilige HitBox/MediaPipe, EN/NL, `gpsMasked`/`gpsRedacted` standaard aan, geen speculatieve FC-writes, Kalibratie alleen in Advanced.

### v1.5.8-werk in deze APK

- Elke Camera/Opties/Advanced-instelling toont de actieve concrete waarde plus compacte `ⓘ`-sheet (NL+EN).
- Fotoformaat blijft `par=N` met *exacte mapping niet bevestigd op UG3300*. Video mag named preset-pixels tonen met dezelfde caveat. Bitrate in Mbps én KB/s. Stream toont 2010-par + 2014 KB/s. Buffer toont alle 4 ms-waarden. Anti-flicker `50 Hz (EU)` / `60 Hz (US)` met caveat. Sharpening Uit/0 Laag/1 Middel/2. Pro-beeld `par=N`. Zoom 1.0×–4.0× met caveat.
- Vliegen: keep-screen-on alleen op Fly-voorgrond, haptiek bij sluiter/opname/eerste CRITICAL, `REC MM:SS`, SD-regel met `~Xm`.
- Camera/Advanced: Sync leest cmd=3014 en toont ✓ / != / ?. Beeldstandaard herstellen bewaart taal, GPS-masker, GPS-redactie en accu-alarm.
- Android Back: overlay/sheet eerst, daarna nested scherm, Camera/SD/Opties terug naar Vliegen. Op Vliegen: dubbel-terug binnen 2 s, of bij opname Blijven vs Stoppen & sluiten.

### Spraakmeldingen

- On-device `TextToSpeech`, geen internet, geen cloud, geen meegeleverde audio.
- Edge-triggered met ≥18 s cooldown per categorie; herstel reset de categorie. Onbekende `—`-waarden blijven stil.
- GPS uit echte UDP `:6800` (`b[23]` + geldige coördinaten): matig / slecht / weg / hersteld. Geen verzonnen satellietbalken.
- Verbinding: matig / slecht / verbroken / opnieuw verbinden / hersteld (RSSI, RTSP-stall, Auto-stap, heartbeat 3016, UDP-timeout).
- Accu: 30%, 20%, kritiek ≤15% en eenmaal bij ≤10%.
- SD/camera: bijna vol `<1.5 GB`, kritiek `<500 MB`, vol/ontbreekt, opname onverwacht gestopt, camerafout.
- Standaard aan. **Opties → Veiligheid** toont `Aan · NL/EN` of `Uit` plus `ⓘ`.
- **Geavanceerd**: stemkeuze, volume 0–100%, spreeksnelheid (standaard 0.90), Test-knop. Zachte pitch 0.96, `USAGE_ASSISTANCE_ACCESSIBILITY`, transient ducking. Kiest een geïnstalleerde vrouwelijke stem voor de actieve taal; valt terug op de locale-standaard. Crash-veilig zonder TTS-engine; TTS start niet tijdens Opties-scrollen.

### Versleutelde GPS + mini-vluchtlog

- `EncryptedGpsStore`: 256-bit AES-sleutel in Android Keystore, AES/GCM/NoPadding, random 12-byte IV per write, IV vóór ciphertext, 128-bit tag. Geen hardcoded sleutel. Geen plaintext-coördinaten in DataStore/SharedPreferences/JSON/logcat/exports.
- Keystore-fout of `KeyPermanentlyInvalidatedException`: blob wissen, geen crash.
- `backup_rules.xml` + `data_extraction_rules.xml` sluiten `encrypted_gps.bin` en `flight_log.json` uit van cloudback-up en device-transfer.
- Ontsleutelen alleen in RAM na expliciet **Tonen**. Verbergen wist de RAM-kopie. **Kopiëren** / **Openen in Maps** alleen na tonen. Geen ingebouwde kaart.
- Mini-vluchtlog in Geavanceerd: start/einde, duur, max SPD km/u bij GPS-fix, laagste bevestigde accu `%` of `—`, piekalarm en tellers. Alleen na ≥20 s live UDP-telemetrie.
- **Wis GPS-data** staat in **Opties → Veiligheid**, direct onder GPS-maskering. Toont `Opgeslagen: 1 positie (AES-256)` of `Leeg`, plus `ⓘ`. Bevestiging `Wis opgeslagen GPS?` → Wis / Annuleren, daarna `GPS-data gewist`.

### HitBox-overlay

- Gebruikerslabels NL+EN: **HitBox** (Opties-toggle, Fly-status, `ⓘ`-titel, wacht/foutstatus). De `ⓘ`-sheet legt uit dat HitBox live objectkaders lokaal op de telefoon tekent.
- HitBox-status staat in de bovenste HUD-kolom onder de primaire telemetrie en streamstats, zonder hardcoded offset. Geen tweede AI-chip in de topbalk.
- Bounding-boxlabels blijven in het vrije middenvlak: inset van gemeten top-HUD en bottom-controls. Raakt de box de bovenrand, dan klapt het label onder de bovenkant van de box.

## Eerlijke beperkingen

- `par`/`str` voor 2002/2010/2013/2014/2031/3080 blijven firmware-afhankelijk. Status=0 bewijst niet dat de camera de waarde overnam. Fotoformaat blijft `par=N` tot de UG3300-mapping bevestigd is.
- Mid-stream cmd=2010 kan op de UG3300 1–2 s beeldhik geven.
- Snelheid is GPS-afgeleid, geen bevestigde FC-offset. `b[23]` blijft een voorzichtige, onbevestigde fixdrempel.
- Deze VM heeft **geen `/dev/kvm`**. Er is geen Android-emulator en geen echte-drone FPV-test. De APK moet op de echte telefoon + Xplorer V worden gezet.
- Alleen geanonimiseerde Dam Square-coördinaten in repo en tests.
