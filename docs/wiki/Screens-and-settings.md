# Screens and settings

Bottom tabs (English / Dutch):

| Tab | Dutch |
| --- | --- |
| **Fly** | Vliegen |
| **Camera** | Camera |
| **SD** | SD |
| **Options** | Opties |

On first launch you choose **Simple** or **Advanced**. You can switch later in **Options → App mode**. Settings are kept when you switch.

## Simple vs Advanced

**Simple** (picker badge: Recommended): live FPV, 1-tap HitBox, resumable SD downloads, short Options. No Advanced & Diagnostics, no SD Format button.

**Advanced**: full Camera / NT96655 controls, full HitBox settings, SD Format, calibration guide, diagnostics/logs, firmware/system info, TTS voice picker, mini flight log.

Safety stays on in both modes: GPS mask, encryption, battery alerts, exit guard.

## Fly

Live RTSP preview. HUD (when visible) shows Wi-Fi, RTSP transport, UDP 6800 rate, heading, candidate battery, distance to home, GPS (masked by default as `••.•••, •.•••`), speed, SD remaining, and resolution.

- Left: **HitBox** toggle (1-tap).
- Right, when the camera is online: photo, record, and (while recording) photo-during-recording.
- Pinch: preview zoom 1×–4×. Double-tap resets to 1×. This does not send camera `cmd=2031`.
- Stream presets on the HUD: **Auto**, **Range**, **Balanced**, **Sharp**.
- Advanced only: **Controls** sheet (HUD, Crosshair, preview zoom, Home line) and stream stats.
- Fullscreen hides the tab bar. Tap to leave fullscreen.

Default stream preset: **Sharp** (`streamPreset = "sharp"`).

## Camera

Shows free SD and remaining record estimate.

**Both modes:** Exposure (EV), HDR/WDR, Stream preset, Take photo, Photo size, Video (`1080p30` / `720p60` / `720p30` / `480p120`). Recording `par` values are firmware-dependent; the app re-reads status after a write.

**Simple also:** Auto time sync, and a shortcut to switch to Advanced.

**Advanced also:** Sync, experimental 3001 switch (default Off), 3001 polarity, ISO, white balance, camera sharpness (`cmd=2033`), metering, recording bitrate (`cmd=2013`), anti-flicker, preview sharpening (default Off), camera zoom (`cmd=2031`, 1.0×–4.0×).

Many `par` labels are marked unconfirmed in the app. Trust the status readback, not the chip label.

## SD

File list with thumbnails, filters **All / Videos / Photos**, **Refresh**, **Download**. Interrupted downloads can **Resume** or **Delete** the partial file. Details: [SD card and downloads](SD-card-and-downloads.md).

**Format SD** appears only in Advanced. Two-step confirm. Blocked while recording, offline, or busy.

## Options

Always:

- **App mode:** Simple / Advanced
- **HitBox** On/Off (default Off). Simple also has HitBox **Color**. Advanced opens **HitBox settings**.
- **Battery alert**, **GPS mask** (default On), **Erase GPS data**, **Voice alerts** (default On)
- **Language:** NL / EN / System (default System)

Simple also: Auto time sync, *Need more settings? Switch to Advanced*.

Advanced also: Crosshair (default Off), Stream stats (default On), **HitBox settings**, **Advanced & Diagnostics**.

## Advanced & Diagnostics

Opened from Options in Advanced mode. Includes:

- **Log & telemetry:** **Copy all** / **Share all** (Share writes a `.txt` file)
- Start/stop passive capture
- **Sync**
- **System info**, **Camera tools**, **Settings** (IPs, RTSP URL, timeout), **Diagnostics**, **Telemetry**
- Calibration card (RC only; the app sends no calibration command)
- **Wi-Fi Tuning** — [Wi-Fi tuning](Wi-Fi-tuning.md)
- Buffer (default Balanced), low-latency decoder (default Off)
- Auto time sync (default On)
- **Anonymous export (clear GPS)** (default On)
- Voice picker, **Load voices**, alert volume (default 80%), speech rate (default 0.90), **Test**, and a status line after Test or Load
- Flight log, last known position (hidden until Reveal)
- Pro image controls, **Reset image defaults**
- Crash log, diagnostic bundle

**Reset image defaults** restores camera/stream tuning. Language, GPS mask, GPS-redact, and battery alerts stay as they are.
