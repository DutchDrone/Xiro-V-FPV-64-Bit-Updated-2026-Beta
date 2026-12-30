# XIRO V Companion v1.5.24

Hardening-update bovenop v1.5.23. Geen FC- of firmwarewijzigingen. SD-formatteren blijft `cmd=3010&par=1`.

## Artifact

Deze tree gaat verder als v1.5.25. De vier v1.5.24-wijzigingen zitten in die build.

| Veld | Waarde |
| --- | --- |
| versionName | `1.5.24` (doorgezet in `1.5.25`) |
| Package | `nl.xiro.xplorerv` |

## Wijzigingen

1. **`SettingsValidator.sanitize`** valideert `cameraIp`, `flightControllerIp` en `repeaterIp` met `isValidIpv4(...)`. Ongeldige waarden vallen terug op `AppSettings.Defaults`.
2. **`DroneHttpClient`** begrenst HTTP-tekst en bytes **vóór** decoderen via `readLimitedText` / `readLimitedBytes`, plafond 4 MiB. Een te groot camera-antwoord kan de app niet meer laten vollopen.
3. **`NovatekFileListParser`** eist een `<LIST>`-root (`sawList`), weigert geneste `<LIST>` (`parser.depth > 1`) en geneste `<File>`, weigert een niet-gesloten `<LIST>`/`<File>`, slaat lege `<File>`-entries over, en stopt bij 10.000 entries met `LIST exceeded 10000 files`.
4. Deze release notes documenteren die vier punten.

## Invarianten

- `cmd=3010&par=1` alleen.
- 0 FC-applicatiebytes naar `6660` / `6662` / `6666` / `6800`.
- GPS blijft standaard gemaskeerd. Tests gebruiken Dam Square (`52.37310, 4.89250`).
