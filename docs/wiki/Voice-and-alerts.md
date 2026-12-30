# Voice and alerts

The app can speak short alerts with the phone’s text-to-speech engine. Phrases follow the app language (Dutch or English). Unknown `—` values stay silent.

**Voice alerts** default: **On**. Toggle: **Options → Voice alerts**.

Volume, speech rate, and voice picker live under **Advanced & Diagnostics** (Advanced mode only).

v1.5.31 uses one TTS engine on the main thread. **Test** and **Load voices** wait up to 5 seconds for the engine to finish starting. A failed start can retry on the next request, at most once per 10 seconds.

## Defaults (Advanced → Voice alerts)

| Control | Default |
| --- | --- |
| Voice | Automatic (empty name) |
| Alert volume | 80% |
| Speech rate | 0.90 (range 0.60–1.30) |

Tap **Load voices** (Dutch: **Stemmen laden**) to fill the Voice chips (up to 8). Tap **Test** to hear: *Voice alert test. Connection restored.* / *Spraakmelding test. Verbinding hersteld.*

After **Test** or **Load voices**, Advanced shows a status line under those buttons:

- English ready: `Voice ready: <engine>, <n> voices` (`advanced_voice_ready`)
- English unavailable: `Voice unavailable: <reason>` (`advanced_voice_unavailable`)
- Dutch ready: `Spraak klaar: <engine>, <n> stemmen`
- Dutch unavailable: `Spraak niet beschikbaar: <reason>`

The same status text is built in `FlightVoiceAlerts.statusMessage`.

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
4. Wait for the status line under **Test**. Ready means the engine started. Unavailable shows the reason.
5. Raise the phone volume used for navigation/guidance speech. v1.5.31 requests `USAGE_ASSISTANCE_NAVIGATION_GUIDANCE`.

## Log line

**Copy all** / **Share all** include a diagnostics line in the App / settings section:

`voice: engine=<package> init=<Idle|Initializing|Ready|Failed> language=<result> voices=<n> lastError=<reason>`

If language fallback ran, the line also contains `fallback=default`.

## Phone text-to-speech tip

If Test is silent, read the status line, then open the phone’s **Text-to-speech** settings, install or enable a Dutch or English voice, and set that engine as the default. Return to the app and tap **Test** again. If init failed, wait at least 10 seconds before the next retry.
