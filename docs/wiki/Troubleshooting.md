# Troubleshooting

## Copy / Share the log

In **Advanced**:

1. **Options → Advanced & Diagnostics**
2. Under **Log & telemetry**, tap **Copy all** or **Share all**

The buttons are labelled **Copy all** and **Share all** (Dutch: **Kopieer alles** / **Deel alles**). Share writes `xiro-v-companion-log.txt`.

The report includes:

- App / settings (version, mode, transport, GPS mask flags, `liveCatchUp=off`, and a `voice:` diagnostics line)
- Wi-Fi radar / network (RSSI, link speed, channel, lock, bind, RTSP transport, resolution, fps, bitrate)
- Camera capabilities / readbacks (`cmd=3002`, `3014`, `2010`, `2014`, `3017`, recent writes)
- Link events
- UDP `:6800` summary (GPS redacted when export redact is on)
- Passive TCP listener stats and application bytes sent
- Crash log, if one is stored

SSID/BSSID and MAC-looking strings are stripped. Device manufacturer, model, and Android SDK are included.

You can also open **Diagnostics** for Wi-Fi details and **Full drone test**, and **Crash log** on the same Advanced screen.

## No video

- Join the **Range Extender** Wi-Fi. Green transmitter LED = camera linked.
- Wait for camera confirm (`cmd=3012`). Home Wi-Fi is not treated as the drone.
- On Fly, *Camera unreachable — check the Wi-Fi LED on the transmitter* means the camera HTTP/RTSP path is down.
- Auto starts on UDP and falls back to TCP after ~2.5 s without a first frame. If UDP never paints, wait for the TCP fallback or set **RTSP transport** to **TCP**.
- A 6 s connect watchdog retries with backoff if the player stays in Connecting.
- v1.5.30 removed live-edge seeking because seeks stalled the camera RTSP server. This build is not yet flight-tested.

## Stutter / freezes

- Try **Range** (1.5 Mbps) or **TCP**.
- Keep the phone close to the extender. Watch RSSI on Diagnostics or the Advanced HUD badge.
- Leave HitBox Off if the phone is CPU-bound.
- Playback is 1.0× with no live-edge catch-up.

## Voice silent

- Confirm **Options → Voice alerts** is On.
- Switch to Advanced and open **Options → Advanced & Diagnostics → Voice alerts**.
- Tap **Test**. Wait for the status line under the button:
  - `Voice ready: <engine>, <n> voices` / `Spraak klaar: <engine>, <n> stemmen`
  - `Voice unavailable: <reason>` / `Spraak niet beschikbaar: <reason>`
- Tap **Load voices** / **Stemmen laden** if the voice list is empty. That also writes the same status line.
- If init failed, wait at least 10 seconds and tap **Test** again. v1.5.31 retries a failed engine start at most once per 10 seconds.
- Export **Copy all** / **Share all** and read the `voice:` line (`engine`, `init`, `language`, `voices`, `lastError`).
- Raise alert volume (default 80%) and the phone volume.
- Open the phone’s **Text-to-speech** settings, install or enable a Dutch or English voice, and set that engine as the default.
- Unknown telemetry stays silent on purpose.

## Other

- Photo/record/format blocked: stop recording first.
- Format SD missing: switch to Advanced.
- Download stuck: stay on drone Wi-Fi, then **Resume**.
- Need more controls: **Options → App mode → Advanced**.
