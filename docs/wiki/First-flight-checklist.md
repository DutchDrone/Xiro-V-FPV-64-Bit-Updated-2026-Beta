# First flight checklist

This is a beta companion. It does **not** fly the drone. Keep the RC in your hands.

## Before you leave the ground

1. Install the latest APK ([Installation](Installation.md)).
2. Charge the flight battery. The HUD battery value is a **candidate** from UDP 6800 byte `b[52]`, shown as `~%` until a full-charge capture. Treat it as a hint, not a certified gauge.
3. Insert a writable microSD card. Format only from the app’s **Format SD** flow if you need to (Advanced mode). That flow uses `cmd=3010&par=1` and never formats internal flash.
4. Power the drone and Range Extender. Join the extender Wi-Fi. Wait until the app confirms the camera (`cmd=3012`).
5. On **Fly**, wait for live video. If the camera is unreachable, the Fly screen shows *Camera unreachable — check the Wi-Fi LED on the transmitter*.
6. Optional ground check in Advanced: **Options → Advanced & Diagnostics → Diagnostics → Full drone test**.
7. Optional: record one short clip on the ground. The Camera screen notes that the encoder/RAM buffer may cap or reject very high recording bitrates.

## Propellers-off tests

Do these with **propellers removed**:

- Confirm live video on **Fly**.
- Tap the photo and record buttons and confirm the camera answers.
- Open **SD**, refresh the file list, and download one file.
- Turn **HitBox** on and confirm boxes appear only after live video exists.
- If you use voice alerts, switch to Advanced and tap **Test** under **Voice alerts**.
- Confirm **GPS mask** is On (default) if other people can see the screen.

The app has no propeller interlock. You are responsible for keeping props off during these checks.

## Battery alerts

Defaults: **Battery alert** On (`On (30%/20%)`). Vibrate and tone are both on by default.

- HUD warning at **≤ 30%**, critical at **≤ 20%** (candidate `b[52]`).
- Vibrate/tone fire only on a real drop through ~30% or ~20% on fresh telemetry.
- Voice (if **Voice alerts** is On) can speak *Battery 30 percent*, *Battery 20 percent*, and *Warning, battery critical* at 15% / 10%.

Unknown battery stays silent.

## What the app does **not** do

- It does **not** fly the drone or move the gimbal. Those stay with the RC.
- It does **not** flash firmware. System info is reference only.
- It does **not** write camera Wi-Fi name or password (`cmd=3003` / `cmd=3004` are blocked).
- It does **not** send application commands to flight-controller ports `6660`, `6662`, `6666`, UDP `6800`, or `7088`.
- It does **not** show a live map. GPS and Home are masked by default.
- Unconfirmed UDP 6800 fields stay `—`. The Diagnostics note lists altitude, satellites, pitch/roll, and speed that way until those fields are confirmed. Fly **SPD** is GPS ground speed from consecutive UDP 6800 positions, not a confirmed FC speed field.

See [Privacy and safety](Privacy-and-safety.md).
