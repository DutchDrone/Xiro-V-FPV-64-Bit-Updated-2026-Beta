# FAQ

## Why is there no gimbal control?

Flight and gimbal stay with the physical RC. The companion is an FPV/camera app. An app write to the FC/gimbal is unconfirmed and stays off. The Advanced calibration card is a transmitter guide only; the app sends no calibration command. Unconfirmed gimbal telemetry stays `—`.

The app listens passively to flight-controller ports. It does not send flight or gimbal commands.

## Why is there no map?

The Fly HUD shows heading, masked GPS, distance to home, and a home-relative arrow when those values are live. There is no in-app map. After you reveal the last known position in Advanced, **Open in Maps** hands the coordinates to the phone’s maps app.

GPS and Home stay masked by default.

## Why a 64-bit rebuild?

The original XIRO Xplore app is 32-bit and does not install on modern Android phones. This project rebuilds a companion as **arm64-v8a** so current 64-bit phones can install it. The APK is arm64 only (`abiFilters += "arm64-v8a"`).

## Is this official?

No. Unofficial project, not affiliated with XIRO.

## Why does UDP fall back to TCP?

Default transport is **Auto**: start on UDP, fall back to TCP after about 2.5 s without RTP. On the owner’s v1.5.30 logs, UDP gave no picture in that window, so Auto used TCP. That UDP path is still under investigation.

## Why is battery shown as ~%?

The HUD uses candidate byte `b[52]` from UDP 6800. The app labels it as approximate until a full-charge capture confirms it.
