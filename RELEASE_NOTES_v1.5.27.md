# XIRO V Companion v1.5.27

Gerichte fix bovenop v1.5.26 (`5a46118`). Een home-LAN op `192.168.1.x` of `192.168.2.x` werd met de standaard repeater- en FC-adressen nog als drone-netwerk bevestigd. Bevestiging vereist nu een gevalideerd, alleen-lezen `cmd=3012`-antwoord van de camera zelf.

Deze build is **niet op echte hardware getest**. Er was geen telefoon, camera of `/dev/kvm` beschikbaar.

## Artifact

| Veld | Waarde |
| --- | --- |
| Bestand | `/opt/cursor/artifacts/xiro-v-companion-v1.5.27-direct.apk` |
| Package | `nl.xiro.xplorerv` |
| versionName | `1.5.27` |
| versionCode | `33` |
| Branch | `cursor/telemetry-virtual-drone-6466` |
| ABI | `arm64-v8a` |
| Signing | zelfde debug-certificaat als eerdere directe APK’s, SHA-256 `32c1364e122526c131403ffd43404299eed76b963ae0a561e9235b1f253bc51a` |
| Installatie | over v1.5.26 heen, zelfde package en certificaat |

| Grootte | 23.848.152 bytes |
| APK SHA-256 | `59a492ab1b0573256b797af141635f479b1580ca13f678e283a11b34f84c3006` |
| Alignment | alle `.so` LOAD-segmenten `0x4000` (16 KB) |
| APK Sig Block | 42, v2-schema, `unzip -t` zonder fouten |

ZIP-grootte en SHA-256 staan in het opleverrapport van deze build.

## Tests

- `./gradlew testDebugUnitTest --offline`: **1031 tests, 0 failures, 0 errors, 0 skipped**
- `tools/virtual-drone/run_integration.sh`: **210 of 210 checks passed**
- `./gradlew :app:lintAnalyzeDebug --offline`: **16 definite incidents**
- Nieuwe `V1527AuditFixesTest`-cases faalden op v1.5.26-productiecode en slagen op v1.5.27

## Fix

1. Routes, subnetten, repeater-IP `192.168.1.3` en FC-IP `192.168.2.254` maken een Wi-Fi-netwerk hoogstens **CANDIDATE**.
2. **CONFIRMED** alleen wanneer de camera op dat netwerk `cmd=3012` beantwoordt met `<Function>`, `<Cmd>3012</Cmd>`, `Status 0` en firmware die met `UG3300` begint of `NT966` bevat.
3. Een open poort 80, HTTP 200 of HTML-pagina bevestigt niet. De probe volgt geen redirects en stuurt geen ander commando.
4. Het identiteitsresultaat wordt per netwerk gecachet. Twee opeenvolgende missers laten CONFIRMED terugvallen naar CANDIDATE/SEARCHING en heffen de bind op.
5. De virtuele camera blijft een geldig `cmd=3012`-antwoord geven.

## Invarianten

- `gpsMasked` / `gpsRedacted` blijven standaard aan. Tests gebruiken Dam Square (`52.37310, 4.89250`).
- `cmd=3010&par=1` alleen; format-`par=0` komt niet in de bron of DEX.
- 0 FC-applicatiebytes naar `6660` / `6662` / `6666` / `6800` / `7088`.
- Geen `cmd=3003` of `cmd=3004`.
- Geen firmware-upload of flash.
- `photoAutoModeSwitch` blijft standaard uit.
- First-launch picker Simpel/Geavanceerd blijft.
- User-Agent is `XIRO-V-Companion/1.5.27`.
