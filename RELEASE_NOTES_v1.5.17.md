# XIRO V Companion v1.5.17

Hotfix bovenop v1.5.16. De directe APK blijft onder 25 MB (`useLegacyPackaging=true`, `extractNativeLibs=true`, `tflite` ongecomprimeerd). SD-formatteren blijft `cmd=3010&par=1`.

Deze build volgt de echte-telefoon crashlog `[t179u]` plus `[t180u]`–`[t183u]`: HitBox crashte op `xiro-object-detector` met `NoClassDefFoundError: com.google.mediapipe.framework.Graph` / `no caller found on the stack for: R.d`, de live stream bleef leeg ondanks geslaagde RTSP SDP, en de eerste-installatiekeuze Simpel vs Geavanceerd moest intact blijven.

`gpsRedacted=true` uit v1.5.16 werkte op de telefoon: alle 7 UDP-packets hadden `0000000000000000` op zowel `b[3..10]` als `b[11..18]`.

## Artifact

| Veld | Waarde |
| --- | --- |
| Bestand | `/opt/cursor/artifacts/xiro-v-companion-v1.5.17-direct.apk` |
| Package | `nl.xiro.xplorerv` |
| versionName | `1.5.17` |
| versionCode | `23` |
| Git commit | `d64bbed8b01b75a2920a820d1f319eb76edf4f13` |
| Branch | `cursor/telemetry-virtual-drone-6466` |
| Build | R8 + resource shrink, release, zelfde debug-keystore |
| Grootte | `23745724` bytes (~22.65 MB) |
| SHA-256 | `059350d0783b4aaf66bfd881cfef8b3abaabb86e33f37daa90ee559ea4ccabd6` |
| ABI | `arm64-v8a` |
| Native | `useLegacyPackaging=true`, `extractNativeLibs=true`, `PT_LOAD p_align=16384` |
| Model Lite0 | `assets/efficientdet_lite0_int8.tflite` ZIP stored (`compress_type=0`) |
| Model Lite2 | `assets/efficientdet_lite2_int8.tflite` ZIP stored (`compress_type=0`) |
| Signing | APK Signature Scheme v2, `CN=Android Debug`, cert SHA-256 `32c1364e122526c131403ffd43404299eed76b963ae0a561e9235b1f253bc51a` |
| Installatie | over v1.5.16 heen, zelfde package en debug-certificaat |

## Tests

- `./gradlew testDebugUnitTest --offline`: **227 tests, 0 failures, 0 errors, 0 skipped**
- `tools/virtual-drone/run_integration.sh`: **82 of 82 checks passed**
- `./gradlew assembleRelease --offline`: **BUILD SUCCESSFUL**
- Passieve listener: **0 TCP application bytes**, **0 UDP application bytes**

## P0 crash: R8 / Flogger / MediaPipe `Graph.<clinit>`

v1.5.16 `mapping.txt`:

- `com.google.common.flogger.FluentLogger -> R.d`
- `com.google.common.flogger.backend.system.StackBasedCallerFinder -> T.e`
- `com.google.common.flogger.util.CallerFinder -> X.a`
- `com.google.mediapipe.framework.Graph` bleef ongeobfusceerd

`Graph.<clinit>` in de v1.5.16 APK riep `LR/d;.b:()LR/d;` aan (`FluentLogger.forEnclosingClass`, source line 70). Flogger zoekt de loggerklasse op de stack via `Class.getName()`. Na hernoemen naar `R.d` gooide `StackBasedCallerFinder.findLoggingClass`: `IllegalStateException: no caller found on the stack for: R.d`. Dat werd `ExceptionInInitializerError`, daarna `NoClassDefFoundError: com.google.mediapipe.framework.Graph`.

MediaPipe `tasks-vision` **0.10.32** AAR bevat **geen** `proguard.txt` (alleen `R.txt`). `0.10.21` had wel consumer rules, zonder Flogger-keep. De app-regels hielden MediaPipe, maar Flogger niet.

v1.5.17 houdt `com.google.common.flogger.**` en `com.google.mediapipe.**` zonder hernoemen of shrinken, inclusief CallerFinder, StackBasedCallerFinder, DefaultPlatform en JNI.

Release DEX-bewijs:

- mapping: `FluentLogger -> com.google.common.flogger.FluentLogger`
- `Graph.<clinit>`: `invoke-static {}, Lcom/google/common/flogger/FluentLogger;.forEnclosingClass:()Lcom/google/common/flogger/FluentLogger;`
- geen `LR/d;` meer in de DEX

### Waarom de crashlog op `xiro-object-detector` stond

`ObjectDetectorEngine.tryCreate` vangt `Throwable` al, inclusief `NoClassDefFoundError`. Die catch stond nog in de v1.5.16 mapping. De `[t179u]`-stack eindigt op `ThreadPoolExecutor` omdat `printStackTrace` de worp-stack dumpt, niet omdat de catch ontbrak.

`DetectionRuntime.create` / `detect` en `FpvScreen` schreven die **gevangen** HitBox-fout naar `CrashLogStore` met dezelfde kop `XIRO V Companion crash` als de uncaught handler. Daardoor leek een HitBox-initfout op een procescrash. HitBox start pas bij LIVE-video; `detectionEnabled` stond aan op die sessie.

Nu: elke `Throwable` (Error / ExceptionInInitializerError / NoClassDefFoundError / UnsatisfiedLinkError) blijft gevangen, `CancellationException` gaat door, de executor heeft een uncaught handler, HitBox gaat naar `ERROR` met NL/EN-tekst, en de fout komt in HitBox-status plus `=== HitBox ===` in de diagnosebundel. De proces-crashlog blijft voor echte uncaught crashes. FPV blijft live. HitBox zelf moet in release werken door de R8-keeps; de catch is alleen extra.

## P0 video: `geen beeld` ondanks RTSP SDP

Git-vergelijking:

- v1.5.10 (`ed836c7`, “Heb beeld gek!”): `FpvScreen` bezat de ExoPlayer en zette `setVideoTextureView` bij surface available én in `AndroidView` update.
- v1.5.15 (`53383b1`): player verhuisde naar `RtspSessionHolder`, VideoFit 16:9 FIT, TextureView bleef attached over tabs.
- v1.5.16 (`1fa4161`): `start()` / listeners / `restartAfterError()` vingen exceptions; `attach()` sloeg `setVideoTextureView` over als dezelfde view al `surfaceAttached` was. `onSurfaceTextureSizeChanged` deed niets.

Oorzaken die de bundel kan verklaren:

1. **Crash/herstart.** `[t179u]` bevat de HitBox-crashlog. `StreamStatsStore.last` is procesgeheugen en wordt alleen bijgewerkt terwijl `FpvScreen` composeert. Na procesdood is `=== live stream ===` weer `— · — fps · — kbps · drop 0 · UDP`. SDP is een aparte TCP OPTIONS/DESCRIBE en kan slagen terwijl ExoPlayer niet meer draait.
2. **Te dunne live-streamregel.** De oude pill toonde geen player state, firstFrame, surface-grootte of videoSize. Een speler in BUFFERING/IDLE/ERROR zag er hetzelfde uit als “geen sessie”.
3. **TextureView 0×0 / gemiste rebind.** VideoFit in portret kan eerst 0×0 layouten. v1.5.16 sloeg latere attaches over zolang dezelfde view `surfaceAttached` was, en size-changed bond niet opnieuw.
4. **UDP RTP vs SDP.** SDP over TCP bewijst geen RTP-UDP. AUTO start UDP; fallback naar TCP gebeurde pas na een fatale fout.
5. **R8 / Media3.** `RtspMediaSource` en `RtpExtractor` bleven ongeobfusceerd; Media3-keep stond al in `proguard-rules.pro`. Media3 is niet de Graph/Flogger-crash.
6. **HitBox vs RTSP.** HitBox start pas bij LIVE en draait op `xiro-object-detector`, dus hij start RTSP niet. Een procescrash nam wel de hele FPV-sessie mee.

v1.5.17: TextureView opnieuw binden bij size-change en als er nog geen first frame is; firstFrame + surface WxH + transport + retry in `RtspUiState`; diagnose leest `RtspSessionHolder` rechtstreeks; AUTO valt na 4 s zonder frames/videoSize terug van UDP naar TCP, zonder werkende UDP (firstFrame of videoSize) te onderbreken; HitBox blijft van de RTSP-start af.

## Eerste installatie Simpel vs Geavanceerd

De picker is intact. Verse install (`hasChosenAppMode=false`) toont `Simpel` (“Gewoon vliegen, nul drama.” / “Just fly, zero drama.”) vs `Geavanceerd` (“Alle toeters en bellen.” / “All the bells and whistles.”), `NL | EN`, `ⓘ` vergelijkingssheet, lichte humor, veiligheidsfuncties altijd aan. Upgrades bewaren de eerdere keuze. Wisselen kan altijd via **App-modus** bovenaan Opties zonder settings te wissen. v1.5.15–v1.5.16 verborgen de picker of de switch niet. Robolectric: `firstLaunchShowsPickerAndPersistsSimpleChoice` plus NL|EN-tags.

## Diagnose

- Crashlog-tijd is ISO-8601 met offset: `yyyy-MM-dd'T'HH:mm:ss.SSSXXX` (bijv. `+01:00`). `last_crash.txt` wordt overschreven met de laatste crash.
- UDP `:6800` `hz` komt uit het actieve packetvenster (laatste 20 JSONL-packets), `Locale.US`. De v1.5.16-waarde `0.5` kwam van `recentValid.size == 1` na het 2 s-venster, terwijl packets ~200 ms uit elkaar lagen.

## Invarianten

- `gpsRedacted=true` blijft beide ranges `b[3..10]` en `b[11..18]` wissen.
- Geen echte gebruikers-GPS; tests gebruiken Dam Square.
- `cmd=3010&par=1` alleen; `cmd=3010&par=0` komt 0 keer voor in de DEX.
- Zelfde package `nl.xiro.xplorerv` en debug-certificaat `32c1364e…`.

## Eerlijke beperkingen

- Deze VM heeft geen `/dev/kvm` en geen echte telefoon. De crashfix is DEX/mapping-bewezen; live FPV op de XIRO V moet op de telefoon worden bevestigd.
- UDP→TCP-fallback is time-out gebaseerd; een werkende UDP-stream met first frame of videoSize blijft UDP.
