# Voice and alerts

The app can speak short alerts with the phone’s text-to-speech engine. Phrases follow the app language (Dutch or English). Unknown `—` values stay silent.

**Voice alerts** default: **On**. Toggle: **Options → Voice alerts**.

Volume, speech rate, and voice picker live under **Advanced & Diagnostics** (Advanced mode only).

## Defaults (Advanced → Voice alerts)

| Control | Default |
| --- | --- |
| Voice | Automatic (empty name) |
| Alert volume | 80% |
| Speech rate | 0.90 (range 0.60–1.30) |

Tap **Load voices** to fill the Voice chips (up to 8). Tap **Test** to hear: *Voice alert test. Connection restored.* / *Spraakmelding test. Verbinding hersteld.*

## What it can say

Spoken when the matching live value actually changes. Each category has an 18 s cooldown.

- **GPS:** moderate / poor / lost / restored
- **Link:** moderate / poor / reconnecting / lost / restored
- **Battery:** *Battery 30 percent*, *Battery 20 percent*, *Warning, battery critical* (15% and 10%)
- **SD:** almost full, critically low, full or missing
- **Camera:** *Camera error*, *Recording stopped unexpectedly*
- **HitBox person alert** (separate setting, default Off): *Person detected*

## Battery 30% / 20% (HUD, vibrate, tone)

Independent of voice:

- **Options → Battery alert** default On, labelled `On (30%/20%)`. Turning it On enables both vibrate and tone.
- HUD: warning at ≤ 30%, critical at ≤ 20%, using candidate `b[52]`.
- `BatteryAlertMachine` fires vibrate/tone only when a fresh sample drops through 30% or 20%.

## HUD alerts

The Fly HUD colours battery, GPS, link, SD, and camera-write state. Unknown values stay normal (no alarm). After live video, a lost picture can show **NO VIDEO**. Critical battery can blink.

## How to test voice

1. Switch to **Advanced**.
2. Open **Options → Advanced & Diagnostics**.
3. Under **Voice alerts**, tap **Load voices**, pick a voice if you want, then tap **Test**.
4. Turn the phone media/accessibility volume up. The engine uses accessibility speech audio.

## Phone text-to-speech tip

If Test is silent, open the phone’s **Text-to-speech** settings, install or enable a Dutch or English voice, and set that engine as the default. Then return to the app and tap **Test** again.

v1.5.30 is the version on `main`. A later voice-engine fix (v1.5.31) was not merged when this page was written.
