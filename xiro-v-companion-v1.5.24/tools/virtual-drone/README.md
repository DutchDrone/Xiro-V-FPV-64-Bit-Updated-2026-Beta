# Virtuele XIRO Xplorer V (alleen testgereedschap)

Deze map hoort **niet** bij de productie-app. De APK bevat geen mock-URL’s en geen neptelemetrie.

## Starten

Zonder root (hoge poorten):

```bash
python3 tools/virtual-drone/mock_xplorer_v.py --http-port 18080 --repeater-http-port 18080 --flight-http-port 18081 --rtsp-port 18554
```

Met root, zodat HTTP 80 en RTSP 554 werken zoals de echte drone:

```bash
tools/virtual-drone/run_harness.sh
```

Loopback-adressen:

| Rol | Adres |
| --- | --- |
| Camera HTTP / RTSP / flight TCP | `127.0.0.1` |
| Flightcontroller HTTP (`index.htm`) | `127.0.0.1` op `--flight-http-port` |
| Range Extender | `127.0.0.2` |

De Android-app houdt standaard de echte Xplorer V-adressen. Alleen voor een lokale telefoon- of emulatortest zet je in Instellingen tijdelijk `127.0.0.1` / `127.0.0.2` (emulator: `10.0.2.2`).

## Wat de mock doet

- Firmware `UG3300_C_FW_4.9.1_150827_H`
- Exacte 61 `cmd=3002`-commando’s van de echte Xplorer V, zonder `2023`/`2025`, met `2013`
- `cmd=3017=7131168768`, `cmd=1003=1958`, `cmd=3019=1`, echte `cmd=3014`-statuswaarden
- Vier `.MOV`-bestanden zoals in de live log
- FC `GET /` met meta-refresh naar `index.htm` en `<title>XIRO</title>`
- RTSP Date `Wed, Dec 31 1969 23:59:59 GMT`, LIVE555 H.264 `profile-level-id=4D001F`
- TCP `6666`/`6662`/`6660` open; TCP `7088` dicht
- Repeater `GET /` en `404` op `/get_xplorer_4k_zhongji_version.json`
- **Synthetische** TCP-frames en UDP 7088/8666-frames, duidelijk gemarkeerd met `SYNTHETIC`
- Checksum-geldige UDP 6800-frames (~5 Hz) met geanonimiseerde Dam Square-coördinaten, mux `1..5`, `utcSec % 3`, RC-sweep en onafhankelijke b[54]/b[83]
- TCP `6660` sluit de peer ongeveer elke 5,1 s, zoals de live capture. Op de echte drone kwamen daarbij 0 bytes binnen; de mock stuurt nog gelabelde synthetische frames zodat de listener getest kan worden
- Telt ontvangen applicatiebytes, zodat een passieve listener op 0 bytes verzonden gecontroleerd kan worden

`GET /virtual/stats` op de camera-mock toont die tellers.

## Integratie

```bash
tools/virtual-drone/run_integration.sh
python3 tools/virtual-drone/probe_telemetry.py listen --seconds 10 --out /tmp/xiro_listen
```

`probe_telemetry.py` is hetzelfde passieve hulpmiddel als in de voorbereidingsmap: geen `send`/`sendto` van applicatiebytes.
