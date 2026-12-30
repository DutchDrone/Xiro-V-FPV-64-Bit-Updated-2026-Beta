# XIRO V Companion: Changelog (fixed issues since v1.5.25)

Covers v1.5.26 → v1.5.32. Every fix has a dedicated regression test. Safety rules did not change in any release: SD format only via `cmd=3010&par=1`, `cmd=3003`/`3004` never sent, 0 application bytes to flight-controller ports (6660/6662/6666/6800/7088), no firmware upload, GPS and Home masked by default.

---

## v1.5.32

HitBox and stream/signal warnings on top of v1.5.31. Streaming and reconnect behavior are unchanged.

- HitBox categories are multi-select groups over the 80 COCO labels: People, Vehicles, Air & water, Animals, Street, Sport, Belongings, Other. Default is all on. Old `people` / `animals` / `vehicles` values migrate. An empty selection falls back to all.
- Overlay labels use Dutch names when the app is Dutch, English otherwise.
- Extra thin (1 dp) stroke is the first line-width option. Default stays Normal 2.5 dp.
- Tracker holds unmatched boxes 600 ms, smooths with alpha 0.50, keeps stable track ids, and uses score hysteresis for established tracks.
- Direction arrow is visual only: when a highlighted box sits outside the central 15% deadzone, a small edge arrow points toward it. Default on. Never sends a command.
- FPV shows a thin top banner: yellow after 1 s without a new frame, red after 2 s or link-critical loss, green for 2 s after recovery. No banner before the first live frame.
- Red loss plays one beep and one short vibration, plus the voice phrase. Yellow and recovery speak once. Cooldown 20 s per level, re-armed only after recovery. Beep and vibration have Options toggles, default on.
- HitBox person speech now respects Voice alerts and the person-alert toggle.
- Stream warnings stay silent on intentional RTSP stops (background, record start/stop, SD download) and do not say `Beeld hersteld` afterwards.
- After live video, a restart that has not rendered a new frame stays lost. The gap is measured from the last real frame, kept across `stopRelease()` / `start()`. `Beeld hersteld` plays only after a new rendered frame.
- The alert observer reads the frame timestamp directly and ticks every 200 ms.
- A tap locks the HitBox highlight on that track until tapped again, tapped elsewhere, or the track is gone for more than 600 ms.

## v1.5.31

Voice-alert (TTS) fix only. Streaming, transport, and other features are unchanged.

- #31-1 One TTS engine is owned by `FlightVoiceAlerts`. Engine access is confined to the main thread, with Idle / Initializing / Ready / Failed state.
- #31-2 Advanced Test and Load voices no longer start two engines at once. Test waits for init (5 s) and then speaks. Load waits for init (5 s) before reading voices.
- #31-3 A failed init is no longer sticky for the whole session. The next request retries, at most once per 10 s.
- #31-4 Audio focus requested for ducking is abandoned in the utterance `onDone` / `onError` callbacks.
- #31-5 Speech uses `USAGE_ASSISTANCE_NAVIGATION_GUIDANCE`. A missing nl/en language falls back to the default locale or the engine default voice instead of staying silent.
- #31-6 After Test or Load, Advanced shows a short NL/EN status line. The unified Copy/Share export includes a `voice:` diagnostics line.

## v1.5.30 (versionCode 36): clean stream

- **#30-1 Frequent video freezes caused by live-edge catch-up.** The app jumped in the RTSP stream (`seekToDefaultPosition`), which made the camera's old RTSP server (LIVE555 2013) stall. In the second real-drone log, 17 of 22 freezes started about 1 s after such a jump. Catch-up is removed completely: no seeking and no speed changes, so the stream simply plays at 1.0x. The live-edge slider is removed and the log export shows `liveCatchUp=off`.

## v1.5.29 (versionCode 35): first real-drone log fixes

Based on the first real-drone log (v1.5.28, Nothing A065, Android 16). That log confirmed that drone detection, telemetry (UDP 6800 at ~4.8 Hz), GPS masking and HitBox work on real hardware.

- **#29-1 Video could freeze permanently.** After a freeze, the reconnect could stay in "Connecting" forever, with no picture and no error. A 6 s connect watchdog now always triggers a retry with growing backoff.
- **#29-2 Stream settings sent before the drone was confirmed.** Stream setup (`2015`/`2010`/`2014`) and RTSP start now wait for drone confirmation (max 15 s) and retry automatically once it arrives.
- **#29-3 No visibility into drone detection.** Every camera identity check (success/miss/ignored, duration, HTTP code) is now logged, rate-limited, with no GPS.
- **#29-4 Empty diagnostic fields.** The log export now fills fps, SDP bitrate, the `2014` readback and the last camera writes.
- **#29-5 Crash when sharing large logs** (TransactionTooLargeException, ~2.7 MB). Logs are now shared as a file (FileProvider), and clipboard copies are capped.
- **#29-6 Old crash reports stuck in the log.** Crash records now store the app version. Crashes from an older version are labelled and cleared after an update.

## v1.5.28 (versionCode 34)

- **#28-1 Connection could drop while the camera was fine.** The camera identity check ran on Android's main thread and was blocked (`NetworkOnMainThreadException`), which counted as a missed camera. The check now always runs on a background thread, Android/internal errors never count as a miss, and 2 real misses at least 2 s apart are needed before disconnecting.

## v1.5.27 (versionCode 33)

- **#27-1 Home Wi-Fi detected as the drone network.** Home networks on `192.168.1.x`/`192.168.2.x` matched the default repeater/FC addresses, and an open port 80 also counted. The drone is now only confirmed when the camera itself answers a read-only `cmd=3012` with a genuine Novatek/XIRO firmware ID (`UG3300…`/`NT966`). Routes, subnets and open ports never confirm. (The fix attempted in v1.5.26, #26-10, was incomplete.)

## v1.5.26 (versionCode 32): audit release

- **#26-1 Wi-Fi lock released twice after an SD download.** Now acquired and released exactly once.
- **#26-2 Extra telemetry threads** (up to 31) after pause/resume of UDP 6800. Now at most one worker.
- **#26-3 Cleartext allowlist missed presets** (`192.168.1.1`, repeater `192.168.1.3`). All defaults/presets are covered, and custom IPs outside the list are rejected with a clear message.
- **#26-4 `cmd=3003`/`3004` (camera Wi-Fi SSID/password) could be sent** via the custom command field. Now blocked everywhere.
- **#26-5 SD resume restarted from 0 on HTTP 416.** Now completes when the size is known from Content-Range or the sidecar.
- **#26-6 Incomplete downloads could be published.** Files are only published when the size matches; otherwise the `.part` file is kept for resume.
- **#26-7 GPS store race conditions.** Single lock, safe key invalidation, verified atomic write, legacy data still readable.
- **#26-8 Diagnostics bound UDP 6800 next to the live listener.** Now reuses the live snapshot.
- **#26-9 UI state read incorrectly in Compose.** StateFlows are now collected lifecycle-aware.
- **#26-10 Home Wi-Fi treated as the drone network** (partial fix, completed in v1.5.27).
- **#26-11 Raw XML view empty after `cmd=3015`.** A capped raw body (64 KB) is kept.
- **#26-12 Video surface re-attached on every recomposition.** Now only on view/size change.
- **#26-13 Telemetry snapshot mutated counters.** Snapshot is read-only now.
- **#26-14 RSSI age always ~0.** Only updated when RSSI changes.
- **#26-15 HUD could claim confirmed UDP.** Shows `TCP (fallback)` or the requested mode, never an unverified "UDP".
- **#26-16 IPv4-mapped telemetry senders rejected** (`::ffff:x.x.x.x`). Now accepted when allowed.
- **#26-17 Lint issues** (52 → 16): StateFlow in composition, NewApi theme attribute, Media3 opt-in.
- **#26-18 Dutch text in English mode** (e.g. `HitBox · Wacht` → `HitBox · Wait`). HitBox, download errors, crash log, telemetry status, masked location and Diagnose labels now follow the app language.

---

## Known open issues

- **v1.5.30 not yet flight-tested.** Whether the freezes are gone (#30-1) still needs a real flight log.
- **UDP gave no picture within 2.5 s**, so AUTO falls back to TCP. Under investigation (UDP-only test pending).
- Builds are verified with unit tests (1052) and a virtual drone (213 checks). Real-hardware validation so far comes from the owner's flight logs only.
