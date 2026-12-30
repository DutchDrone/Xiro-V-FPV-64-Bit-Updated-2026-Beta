# XIRO V Companion v1.5.28

Gerichte fix bovenop v1.5.27 (`a7e2240`). De alleen-lezen `cmd=3012`-identiteitsprobe liep synchroon op de thread van de aanroeper. Veel aanroepers, waaronder de 500 ms FPV-watch, zitten op de Android-mainthread. Na het verlopen van de 2 s cache-TTL kon `NetworkOnMainThreadException` als misser tellen, waarna twee missers CONFIRMED lieten vallen en de link ging flapperen.

Deze build is **niet op echte hardware getest**. Er was geen telefoon, camera of `/dev/kvm` beschikbaar.

## Artifact

| Veld | Waarde |
| --- | --- |
| Bestand | `/opt/cursor/artifacts/xiro-v-companion-v1.5.28-direct.apk` |
| Package | `nl.xiro.xplorerv` |
| versionName | `1.5.28` |
| versionCode | `34` |
| Branch | `cursor/telemetry-virtual-drone-6466` |
| ABI | `arm64-v8a` |
| Signing | zelfde debug-certificaat als eerdere directe APK’s, SHA-256 `32c1364e122526c131403ffd43404299eed76b963ae0a561e9235b1f253bc51a` |
| Installatie | over v1.5.27 heen, zelfde package en certificaat |

| Grootte | 23.850.576 bytes |
| APK SHA-256 | `d394fda66c2e3aa393c9038b1d51cddb4a89a22387e39588caf7a4dc1ff7d51e` |
| Alignment | alle `.so` LOAD-segmenten `0x4000` (16 KB) |
| APK Sig Block | 42, v2-schema, `unzip -t` zonder fouten |

ZIP-grootte en SHA-256 staan in het opleverrapport van deze build.

## Tests

- `./gradlew testDebugUnitTest --offline`: **1040 tests, 0 failures, 0 errors, 0 skipped**
- `tools/virtual-drone/run_integration.sh`: **210 of 210 checks passed**
- `./gradlew :app:lintAnalyzeDebug --offline`: **16 definite incidents**
- Nieuwe `V1528IdentityProbeThreadTest`-cases compileren niet op v1.5.27 (injecteerbare probe ontbreekt). De bron-assertie dat `pickBestWifiNetwork()` de probe niet synchroon aanroept, faalt op v1.5.27 en slaagt op v1.5.28.

## Fix

1. `DroneNetworkManager.refresh()` doet geen netwerk-I/O meer op de aanroeper. De identiteitsprobe draait alleen op een eigen single-thread executor, met hoogstens één lopende probe per netwerk.
2. `refresh()` gebruikt het gecachte identiteitsresultaat, plant een probe wanneer de TTL verlopen is, en herberekent daarna bind en snapshot.
3. Alleen echte netwerkuitkomsten tellen als identiteitsmisser: timeout, connection refused/unreachable, of een niet-echt camera-antwoord. `NetworkOnMainThreadException`, `SecurityException`, annulering en andere programmeer- of omgevingsfouten tellen niet als misser en worden één keer in het linklog gezet.
4. Twee opeenvolgende echte missers moeten minstens de cache-TTL uit elkaar liggen voordat CONFIRMED valt.
5. Probe en executor zijn injecteerbaar, zodat tests het echte `refresh()` → probe → beslissing-pad lopen zonder `testBypass()`.

## Self-review main-thread I/O

Andere HTTP-aanroepen vanuit `viewModelScope` (Main) in FPV, Camera, App en Diagnose gaan al via `Dispatchers.IO`. RTSP-handshake, diagnose-poortprobes en passieve listeners doen sockets op IO- of workerthreads. De resterende main-thread `networkManager.refresh()`-aanroepen zijn veilig omdat `refresh()` zelf geen probe meer uitvoert. Er is geen extra synchrone HTTP- of socket-aanroep vanaf Main gevonden die dezelfde fix nodig had.

## Invarianten

- Identiteit blijft alleen-lezen `cmd=3012`. Routes, subnetten, repeater en FC bevestigen niet.
- `gpsMasked` / `gpsRedacted` blijven standaard aan. Tests gebruiken Dam Square (`52.37310, 4.89250`).
- `cmd=3010&par=1` alleen; format-`par=0` komt niet in de bron of DEX.
- 0 FC-applicatiebytes naar `6660` / `6662` / `6666` / `6800` / `7088`.
- Geen `cmd=3003` of `cmd=3004`.
- Geen firmware-upload of flash.
- User-Agent is `XIRO-V-Companion/1.5.28`.
