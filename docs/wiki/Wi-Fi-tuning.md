# Wi-Fi tuning

Live FPV uses RTSP from the camera. Tuning lives in **Advanced → Options → Advanced & Diagnostics → Wi-Fi Tuning**. Simple mode keeps the default transport.

## RTSP transport

Setting label: **RTSP transport**. Default: **Auto**.

| Mode | Behaviour |
| --- | --- |
| **Auto** | Start on UDP. If there is no RTP / first frame after about **2.5 s** (`RTSP_UDP_FALLBACK_MS = 2500`), fall back to TCP. |
| **UDP** | Pure UDP. No fallback. Drops corrupt frames instead of waiting on retransmits. |
| **TCP** | Steadier choice. Waits on retransmits. |

The HUD shows the requested mode, or `TCP (fallback)` after Auto falls back. It does not claim a confirmed UDP picture unless that path is actually active.

Known open issue on v1.5.30: UDP gave no picture within 2.5 s on the owner’s logs, so Auto fell back to TCP.

## Other Wi-Fi Tuning controls

| Control | Default |
| --- | --- |
| Low-latency Wi-Fi lock | On |
| Live Wi-Fi radar | Display only (RSSI, link speed, channel) |
| Wi-Fi badge in Fly HUD | Stored default On; shown only in Advanced |
| Live-stream bitrate slider | **4.5 Mbps** (range 0.5–6.0, step 0.25) |

**Apply bitrate** sends **cmd=2014 only**. It never changes SD recording quality (`cmd=2013`).

The drone is bound only after camera identity (`cmd=3012`) succeeds. **Bind drone Wi-Fi automatically** defaults On.

## Live bitrates 1.5 / 3.0 / 4.5 Mbps

Stream presets (Camera tab and Fly HUD) combine `cmd=2010` + `cmd=2014`:

| Preset | Live bitrate | Notes in code |
| --- | --- | --- |
| **Range** | **1.5 Mbps** (188 KB/s) | `2010=3` · 640×360 |
| **Balanced** | **3.0 Mbps** (375 KB/s) | `2010=2` unconfirmed, fallback `2010=0` |
| **Sharp** (default) | **4.5 Mbps** (563 KB/s) | `2010=0` · 1280×720 |
| **Auto** | Adaptive | Uses the adaptive stream machine |

KB/s = round(Mbps × 125). Playback stays at 1.0×. v1.5.30 does not seek the live RTSP session.

If the picture stutters, try **Range** (1.5 Mbps) or **TCP**, and keep the phone close to the extender. See [Troubleshooting](Troubleshooting.md).
