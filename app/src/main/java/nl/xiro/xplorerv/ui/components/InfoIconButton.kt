package nl.xiro.xplorerv.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.xiro.xplorerv.R
import nl.xiro.xplorerv.data.UiLanguage
import nl.xiro.xplorerv.ui.theme.Cyan
import nl.xiro.xplorerv.ui.theme.TextMuted
import nl.xiro.xplorerv.ui.theme.TextPrimary

data class SettingInfo(
    val title: String,
    val does: String,
    val tradeoff: String,
    val firmware: String? = null,
    val summary: String? = null,
) {
    fun line(): String {
        val source = (summary ?: does).trim()
        val first = source.substringBefore('\n').let { text ->
            val dot = text.indexOf(". ")
            if (dot in 1..140) text.substring(0, dot + 1) else text
        }
        return if (first.length <= 128) first else first.take(125).trimEnd() + "…"
    }
}

@Composable
fun InfoIconButton(
    info: SettingInfo,
    tag: String,
) {
    var open by remember { mutableStateOf(false) }
    Text(
        text = "ⓘ",
        color = Cyan,
        fontSize = 16.sp,
        modifier = Modifier
            .clickable { open = true }
            .padding(horizontal = 6.dp, vertical = 2.dp)
            .testTag("$tag-info"),
    )
    if (open) {
        BackHandler { open = false }
        AlertDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = { open = false }, modifier = Modifier.testTag("$tag-info-close")) {
                    Text(stringResource(R.string.info_close))
                }
            },
            title = { Text(info.title, color = TextPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("$tag-info-sheet"),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(stringResource(R.string.info_does), color = Cyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(info.does, color = TextPrimary, fontSize = 14.sp)
                    Text(stringResource(R.string.info_tradeoff), color = Cyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(info.tradeoff, color = TextPrimary, fontSize = 14.sp)
                    if (!info.firmware.isNullOrBlank()) {
                        Text(stringResource(R.string.info_firmware), color = Cyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text(info.firmware, color = TextMuted, fontSize = 13.sp)
                    }
                }
            },
        )
    }
}

object SettingInfos {
    fun photo(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = if (dutch) "Fotoformaat" else "Photo size",
        does = if (dutch) {
            "cmd=1002 zet de fotoresolutie. Grotere foto’s zijn scherper en groter op de SD-kaart."
        } else {
            "cmd=1002 sets photo resolution. Larger photos are sharper and take more SD space."
        },
        tradeoff = if (dutch) {
            "Hogere resolutie kost meer SD-ruimte en de camera is langer bezig met wegschrijven."
        } else {
            "Higher resolution uses more SD space and keeps the camera busy writing longer."
        },
        firmware = if (dutch) {
            "par-index naar MP/pixels is ${nl.xiro.xplorerv.net.SettingValueFormat.UNCONFIRMED_UG3300_NL}."
        } else {
            "par index to MP/pixels is ${nl.xiro.xplorerv.net.SettingValueFormat.UNCONFIRMED_UG3300_EN}."
        },
        summary = if (dutch) {
            "Kiest de fotogrootte op de SD-kaart. Groter is scherper en neemt meer ruimte."
        } else {
            "Chooses photo size on the SD card. Larger is sharper and uses more space."
        },
    )

    fun video(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = if (dutch) "Videoresolutie" else "Video resolution",
        does = if (dutch) {
            "cmd=2002 zet opnamegrootte en fps op de SD-kaart. Live preview blijft de RTSP-stream."
        } else {
            "cmd=2002 sets SD recording size and fps. Live preview stays on the RTSP stream."
        },
        tradeoff = if (dutch) {
            "Hogere resolutie of fps geeft meer detail, maar vraagt meer bitrate en SD-ruimte."
        } else {
            "Higher resolution or fps keeps more detail, but needs more bitrate and SD space."
        },
        firmware = if (dutch) {
            "Presetnamen volgen de bestaande par-kaart. 480p120 en 720p30 blijven ${nl.xiro.xplorerv.net.SettingValueFormat.UNCONFIRMED_UG3300_NL}. UG3300EN.bin toont alleen 640x480p60."
        } else {
            "Preset names follow the existing par map. 480p120 and 720p30 stay ${nl.xiro.xplorerv.net.SettingValueFormat.UNCONFIRMED_UG3300_EN}. UG3300EN.bin only lists 640x480p60."
        },
        summary = if (dutch) {
            "Kiest opnamegrootte en fps op de SD-kaart. De live preview blijft apart."
        } else {
            "Chooses SD recording size and fps. Live preview stays separate."
        },
    )

    fun bitrate(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = if (dutch) "Opname-bitrate" else "Recording bitrate",
        does = if (dutch) {
            "cmd=2013 stuurt str in KB/s. Mbps = KB/s × 8 / 1000. MB/min ≈ Mbps × 60 / 8."
        } else {
            "cmd=2013 sends str in KB/s. Mbps = KB/s × 8 / 1000. MB/min ≈ Mbps × 60 / 8."
        },
        tradeoff = if (dutch) {
            "Hogere bitrate is scherper, maar vult de SD sneller en belast schrijfsnelheid en warmte."
        } else {
            "Higher bitrate looks sharper, but fills the SD faster and stresses write speed and heat."
        },
        firmware = if (dutch) {
            "Novatek-docs noemen 1450 KB/s (~11,6 Mbps) als 1080p-referentie. Of de UG3300 de gekozen waarde overneemt, check je met cmd=2009/2013."
        } else {
            "Novatek docs mention 1450 KB/s (~11.6 Mbps) as a 1080p reference. Whether the UG3300 keeps the chosen value is checked with cmd=2009/2013."
        },
        summary = if (dutch) {
            "Opnamekwaliteit op de SD-kaart. Hoger is scherper, maar vult de kaart sneller."
        } else {
            "SD recording quality. Higher is sharper, but fills the card faster."
        },
    )

    fun stream(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = if (dutch) "Streampreset" else "Stream preset",
        does = if (dutch) {
            "Alleen live preview: cmd=2010 (par) plus cmd=2014 (KB/s). Auto stapt eerst de bitrate omlaag, daarna de resolutie, bij een slechte link."
        } else {
            "Live preview only: cmd=2010 (par) plus cmd=2014 (KB/s). Auto lowers bitrate first, then resolution, when the link degrades."
        },
        tradeoff = if (dutch) {
            "Lagere live-bitrate is stabieler op zwakke wifi. Dit wijzigt de SD-opname niet."
        } else {
            "Lower live bitrate is steadier on weak Wi-Fi. This does not change SD recording."
        },
        summary = if (dutch) {
            "Kiest live-beeldkwaliteit. Auto verlaagt eerst de bitrate, daarna 720p naar 360p."
        } else {
            "Chooses live picture quality. Auto lowers bitrate first, then 720p to 360p."
        },
        firmware = if (dutch) {
            "Op UG3300_C_FW_4.9.1_150827_H is 2010=0 = 1280×720 en 2010=3 = 640×360 bevestigd. par=1 en par=2 blijven onbevestigd. Bereik 188 KB/s (1,5 Mbps), Gebalanceerd 375 KB/s (3,0 Mbps), Scherp 563 KB/s (4,5 Mbps). Wisselen stopt liveview met cmd=2015, zet 2010/2014, start liveview opnieuw en heropent RTSP."
        } else {
            "On UG3300_C_FW_4.9.1_150827_H, 2010=0 = 1280×720 and 2010=3 = 640×360 are confirmed. par=1 and par=2 stay unconfirmed. Range 188 KB/s (1.5 Mbps), Balanced 375 KB/s (3.0 Mbps), Sharp 563 KB/s (4.5 Mbps). Switching stops live view with cmd=2015, applies 2010/2014, starts live view again, and reopens RTSP."
        },
    )

    fun buffer(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = if (dutch) "Videobuffer" else "Video buffer",
        does = if (dutch) {
            "LoadControl-waarden: min / max / start / rebuffer in milliseconden."
        } else {
            "LoadControl values: min / max / start / rebuffer in milliseconds."
        },
        tradeoff = if (dutch) {
            "Lagere ms geeft minder vliegvertraging, maar is gevoeliger voor wifi-hikjes. Hogere ms is vloeiender met iets meer delay. Standaard Balanced is 1000 / 2500 / 250 / 500 ms."
        } else {
            "Lower ms means less flight delay, but more sensitivity to Wi-Fi hiccups. Higher ms is smoother with slightly more delay. Default Balanced is 1000 / 2500 / 250 / 500 ms."
        },
        summary = if (dutch) {
            "Hoeveel video de telefoon buffert. Lager is sneller, hoger is stabieler bij hikjes."
        } else {
            "How much video the phone buffers. Lower is snappier, higher is steadier on hiccups."
        },
    )

    fun transport(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = "RTSP",
        does = if (dutch) {
            "Auto is de standaard: start op UDP voor de laagste latency en valt na ongeveer 2,5 s zonder RTP terug naar TCP. UDP blijft puur UDP zonder fallback. TCP wacht op herhaling."
        } else {
            "Auto is the default: start on UDP for the lowest latency and fall back to TCP after about 2.5 s without RTP. UDP stays pure UDP with no fallback. TCP waits on retransmits."
        },
        tradeoff = if (dutch) {
            "UDP heeft de laagste latency maar kan frames laten vallen of uitsmeren. TCP is stabieler op slechte wifi, met hogere latency."
        } else {
            "UDP has the lowest latency but can drop or smear frames. TCP is steadier on lossy Wi-Fi, with higher latency."
        },
        summary = if (dutch) {
            "Auto is de standaard. UDP is sneller en valt niet terug. TCP is stabieler. Auto start op UDP en valt terug naar TCP."
        } else {
            "Auto is the default. UDP is faster and does not fall back. TCP is steadier. Auto starts on UDP and falls back to TCP."
        },
    )

    fun flicker(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = "Anti-flicker",
        does = if (dutch) {
            "cmd=3080 onderdrukt indoor/LED-flikker. 50 Hz is gangbaar in Europa, 60 Hz in de VS."
        } else {
            "cmd=3080 suppresses indoor/LED flicker. 50 Hz is common in Europe, 60 Hz in the US."
        },
        tradeoff = if (dutch) {
            "Verkeerde netfrequentie laat lampen in beeld pulseren."
        } else {
            "The wrong mains frequency makes lamps pulse in the image."
        },
        firmware = if (dutch) {
            "par 0=50 Hz en par 1=60 Hz is ${nl.xiro.xplorerv.net.SettingValueFormat.UNCONFIRMED_UG3300_NL}."
        } else {
            "par 0=50 Hz and par 1=60 Hz is ${nl.xiro.xplorerv.net.SettingValueFormat.UNCONFIRMED_UG3300_EN}."
        },
        summary = if (dutch) {
            "Voorkomt knipperende lampen. Kies 50 Hz in Europa, 60 Hz in de VS."
        } else {
            "Stops flickering lamps. Choose 50 Hz in Europe, 60 Hz in the US."
        },
    )

    fun sharpening(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = if (dutch) "Verscherping" else "Sharpening",
        does = if (dutch) {
            "Alleen de telefoonpreview: Uit/0, Laag/1 (contrast 1,08), Middel/2 (contrast 1,18)."
        } else {
            "Phone preview only: Off/0, Low/1 (contrast 1.08), Medium/2 (contrast 1.18)."
        },
        tradeoff = if (dutch) {
            "Meer verscherping maakt randen harder, maar kan ruis en CPU-werk verhogen."
        } else {
            "More sharpening hardens edges, but can raise noise and CPU cost."
        },
        summary = if (dutch) {
            "Verscherpt alleen het telefoonbeeld. Zet hoger als de preview zacht oogt."
        } else {
            "Sharpens only the phone preview. Raise it if the preview looks soft."
        },
    )

    fun cameraZoom(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = if (dutch) "Camerazoom" else "Camera zoom",
        does = if (dutch) {
            "cmd=2031 is camera/sensor-crop zoom, 1.0×–4.0×. Preview-pinch op Vliegen is alleen telefoonzijdig."
        } else {
            "cmd=2031 is camera/sensor-crop zoom, 1.0×–4.0×. Preview pinch on Fly is phone-side only."
        },
        tradeoff = if (dutch) {
            "Camerazoom verandert wat de sensor/encoder ziet. Previewzoom vergroot alleen het beeld op de telefoon."
        } else {
            "Camera zoom changes what the sensor/encoder sees. Preview zoom only enlarges the phone image."
        },
        firmware = if (dutch) {
            "par 0–3 → 1×–4× is ${nl.xiro.xplorerv.net.SettingValueFormat.UNCONFIRMED_UG3300_NL}."
        } else {
            "par 0–3 → 1×–4× is ${nl.xiro.xplorerv.net.SettingValueFormat.UNCONFIRMED_UG3300_EN}."
        },
        summary = if (dutch) {
            "Zoomt in de camera zelf. Gebruik dit als je dichterbij wilt opnemen."
        } else {
            "Zooms in the camera itself. Use this when you want to record closer."
        },
    )

    fun previewZoom(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = if (dutch) "Previewzoom" else "Preview zoom",
        does = if (dutch) {
            "Digitale zoom op de telefoon, 1.0×–4.0×. Dubbeltik zet terug naar 1.0×."
        } else {
            "Digital zoom on the phone, 1.0×–4.0×. Double-tap resets to 1.0×."
        },
        tradeoff = if (dutch) {
            "Dit wijzigt de camera of SD-opname niet."
        } else {
            "This does not change the camera or SD recording."
        },
        summary = if (dutch) {
            "Vergroot alleen het beeld op de telefoon. Dubbeltik zet terug naar 1×."
        } else {
            "Enlarges only the phone picture. Double-tap resets to 1×."
        },
    )

    fun ev(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = if (dutch) "Belichting (EV)" else "Exposure (EV)",
        does = if (dutch) {
            "cmd=2005 zet de belichtingscompensatie. cmd=3014 meldde eerder Status=6, de gangbare Novatek-neutrale stand 0.0 EV."
        } else {
            "cmd=2005 sets exposure compensation. cmd=3014 previously reported Status=6, the common Novatek neutral 0.0 EV."
        },
        tradeoff = if (dutch) {
            "Hogere EV maakt het beeld helderder, maar kan highlights uitbijten. Lagere EV maakt het donkerder."
        } else {
            "Higher EV brightens the image, but can clip highlights. Lower EV darkens it."
        },
        firmware = if (dutch) {
            "rgov-tabel: 0 = +2.0? · 6 = 0.0 · 12 = -2.0?. Sommige firmwares keren dit om; als + donkerder wordt, is de polariteit omgekeerd."
        } else {
            "rgov table: 0 = +2.0? · 6 = 0.0 · 12 = -2.0?. Some firmwares invert this; if + gets darker, polarity is reversed."
        },
        summary = if (dutch) {
            "Maakt het beeld lichter of donkerder. 6 is meestal neutraal; polariteit kan omkeren."
        } else {
            "Brightens or darkens the picture. 6 is usually neutral; polarity can invert."
        },
    )

    fun hdr(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = "HDR/WDR",
        does = if (dutch) {
            "cmd=2004 zet HDR/WDR. De rij toont de teruggelezen 3014-waarde."
        } else {
            "cmd=2004 sets HDR/WDR. The row shows the read-back 3014 value."
        },
        tradeoff = if (dutch) {
            "HDR kan schaduwpartijen oplichten, maar kan ook contrast of ruis veranderen."
        } else {
            "HDR can lift shadows, but can also change contrast or noise."
        },
        firmware = if (dutch) {
            "par 0/1 is ${nl.xiro.xplorerv.net.SettingValueFormat.UNCONFIRMED_UG3300_NL}."
        } else {
            "par 0/1 is ${nl.xiro.xplorerv.net.SettingValueFormat.UNCONFIRMED_UG3300_EN}."
        },
        summary = if (dutch) {
            "Licht schaduwen op bij fel contrast. Zet aan bij tegenlicht of felle lucht."
        } else {
            "Lifts shadows in high contrast. Turn on for backlight or a bright sky."
        },
    )

    fun iso(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = "ISO",
        does = if (dutch) {
            "cmd=2030 zet ISO. De rij toont de teruggelezen 3014-waarde. par is onbevestigd op HW."
        } else {
            "cmd=2030 sets ISO. The row shows the read-back 3014 value. par is unconfirmed on HW."
        },
        tradeoff = if (dutch) {
            "Hogere ISO maakt het beeld helderder in het donker, maar voegt ruis toe."
        } else {
            "Higher ISO brightens a dark scene, but adds noise."
        },
        firmware = if (dutch) {
            "par-index naar ISO-waarde is ${nl.xiro.xplorerv.net.SettingValueFormat.UNCONFIRMED_UG3300_NL}."
        } else {
            "par index to ISO value is ${nl.xiro.xplorerv.net.SettingValueFormat.UNCONFIRMED_UG3300_EN}."
        },
        summary = if (dutch) {
            "Lichtgevoeligheid van de camera. Hoger helpt in het donker, maar geeft ruis."
        } else {
            "Camera light sensitivity. Higher helps in the dark, but adds noise."
        },
    )

    fun pro(cmd: Int, dutch: Boolean = UiLanguage.dutch): SettingInfo {
        val name = nl.xiro.xplorerv.net.NovatekCommands.label(cmd, dutch)
        return SettingInfo(
            title = name,
            does = if (dutch) {
                "$name wijzigt alleen dit cameraregister. De rij toont de teruggelezen par-waarde."
            } else {
                "$name changes only this camera register. The row shows the read-back par value."
            },
            tradeoff = if (dutch) {
                "Verkeerde par kan het beeld donkerder, koeler of zachter maken tot je terugzet."
            } else {
                "A wrong par can make the image darker, cooler, or softer until you revert it."
            },
            firmware = if (dutch) {
                "Betekenis van par=N is ${nl.xiro.xplorerv.net.SettingValueFormat.UNCONFIRMED_UG3300_NL}."
            } else {
                "The meaning of par=N is ${nl.xiro.xplorerv.net.SettingValueFormat.UNCONFIRMED_UG3300_EN}."
            },
            summary = if (dutch) {
                "$name wijzigt alleen dit camerabeeld. Zet terug als het beeld slechter wordt."
            } else {
                "$name changes only this camera look. Revert it if the picture gets worse."
            },
        )
    }

    fun detection(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = "HitBox",
        does = if (dutch) {
            "HitBox tekent live objectkaders lokaal op de telefoon, en pas als er Live-video is."
        } else {
            "HitBox draws live object-detection boxes locally on the phone, and only after Live video exists."
        },
        tradeoff = if (dutch) {
            "Gebruikt extra batterij en CPU. Uit blijft de standaard."
        } else {
            "Uses extra battery and CPU. Off remains the default."
        },
        summary = if (dutch) {
            "Tekent objectkaders op de live video. Zet aan als je personen of objecten wilt zien."
        } else {
            "Draws object boxes on the live video. Turn on when you want to see people or objects."
        },
    )

    fun voiceAlerts(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = if (dutch) "Spraakmeldingen" else "Voice alerts",
        does = if (dutch) {
            "Spreekt korte GPS-, verbindings-, accu- en SD-meldingen in de app-taal. Alleen bevestigde live-waarden."
        } else {
            "Speaks short GPS, link, battery, and SD alerts in the app language. Only confirmed live values."
        },
        tradeoff = if (dutch) {
            "Onbekende — waarden blijven stil. Volume en stem staan onder Geavanceerd."
        } else {
            "Unknown — values stay silent. Volume and voice live under Advanced."
        },
        summary = if (dutch) {
            "Spreekt korte GPS-, link-, accu- en SD-meldingen. Handig als je het scherm niet kunt kijken."
        } else {
            "Speaks short GPS, link, battery, and SD alerts. Useful when you cannot watch the screen."
        },
    )

    fun eraseGps(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = if (dutch) "Wis GPS-data" else "Erase GPS data",
        does = if (dutch) {
            "Wist de AES-256-GCM positie uit Android Keystore-opslag. Cloudback-up sluit dit bestand uit."
        } else {
            "Deletes the AES-256-GCM position from Android Keystore storage. Cloud backup excludes this file."
        },
        tradeoff = if (dutch) {
            "Na wissen is de laatst bekende positie weg, ook na herstart."
        } else {
            "After erase the last-known position is gone, including after restart."
        },
        summary = if (dutch) {
            "Wist de opgeslagen laatst bekende positie van deze telefoon."
        } else {
            "Deletes the stored last-known position from this phone."
        },
    )

    fun voiceVolume(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = if (dutch) "Alarmvolume" else "Alert volume",
        does = if (dutch) "Zet het spraakvolume van 0 tot 100%." else "Sets spoken-alert volume from 0 to 100%.",
        tradeoff = if (dutch) "0% houdt meldingen stil zonder de schakelaar uit te zetten." else "0% keeps alerts silent without turning the switch off.",
        summary = if (dutch) {
            "Volume van gesproken meldingen. 0% houdt ze stil zonder de schakelaar uit te zetten."
        } else {
            "Volume of spoken alerts. 0% keeps them silent without turning the switch off."
        },
    )

    fun voiceRate(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = if (dutch) "Spreeksnelheid" else "Speech rate",
        does = if (dutch) "Standaard 0.90 voor een rustige stem." else "Default 0.90 for a calm voice.",
        tradeoff = if (dutch) "Hogere waarden spreken sneller." else "Higher values speak faster.",
        summary = if (dutch) {
            "Hoe snel de stem spreekt. 0.90 is de rustige standaard."
        } else {
            "How fast the voice speaks. 0.90 is the calm default."
        },
    )

    fun lastPosition(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = if (dutch) "Laatst bekende positie" else "Last known position",
        does = if (dutch) {
            "Ontsleutelt de positie alleen in RAM na een tik. Geen ingebouwde kaart."
        } else {
            "Decrypts the position in RAM only after a tap. No embedded map."
        },
        tradeoff = if (dutch) "Verbergen wist de RAM-kopie." else "Hide wipes the RAM copy.",
        summary = if (dutch) {
            "Toont de laatst opgeslagen positie pas na een tik. Standaard verborgen."
        } else {
            "Shows the last saved position only after a tap. Hidden by default."
        },
    )

    fun crosshair(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = if (dutch) "Dradenkruis" else "Crosshair",
        does = if (dutch) "Tekent een richtkruis over de live preview." else "Draws an aiming cross on the live preview.",
        tradeoff = if (dutch) "Alleen weergave, geen camera- of FC-commando." else "Display only; no camera or FC command.",
        summary = if (dutch) {
            "Tekent een richtkruis op de live video. Zet aan als je de camera wilt uitlijnen."
        } else {
            "Draws an aiming cross on the live video. Turn on when you want to line up the camera."
        },
    )

    fun stats(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = if (dutch) "Streamstats" else "Stream stats",
        does = if (dutch) "Toont resolutie, fps, bitrate, drops en transport op de HUD." else "Shows resolution, fps, bitrate, drops, and transport on the HUD.",
        tradeoff = if (dutch) "Alleen weergave." else "Display only.",
        summary = if (dutch) {
            "Toont fps, bitrate en drops op de HUD. Zet aan om de live stream te controleren."
        } else {
            "Shows fps, bitrate, and drops on the HUD. Turn on to check the live stream."
        },
    )

    fun battery(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = if (dutch) "Accu-alarm" else "Battery alert",
        does = if (dutch) {
            "Waarschuwt bij 30% en opnieuw bij 20%. Alleen de HUD-badge knippert bij ≤20%."
        } else {
            "Warns at 30% and again at 20%. Only the HUD badge blinks at ≤20%."
        },
        tradeoff = if (dutch) "Onbekende accu blijft stil." else "Unknown battery stays silent.",
        summary = if (dutch) {
            "Waarschuwt bij 30% en 20% accu. Laat aan tijdens het vliegen."
        } else {
            "Warns at 30% and 20% battery. Leave on while flying."
        },
    )

    fun gpsMask(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = if (dutch) "GPS-masker" else "GPS mask",
        does = if (dutch) {
            "Verbergt GPS-coördinaten op het scherm, zodat omstanders de positie niet zien."
        } else {
            "Hides GPS coordinates on screen so bystanders cannot read the position."
        },
        tradeoff = if (dutch) "Tik op GPS om tijdelijk te tonen. Standaard aan." else "Tap GPS to reveal temporarily. Default on.",
        summary = if (dutch) {
            "Verbergt de GPS-positie op het scherm. Tik op GPS om hem even te tonen."
        } else {
            "Hides the GPS position on screen. Tap GPS to reveal it briefly."
        },
    )

    fun gpsRedact(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = if (dutch) "GPS wissen bij export" else "GPS-redact export",
        does = if (dutch) "Haalt coördinaten uit geëxporteerde logs en de diagnosebundel." else "Strips coordinates from exported logs and the diagnostic bundle.",
        tradeoff = if (dutch) "Standaard aan." else "Default on.",
        summary = if (dutch) {
            "Haalt coördinaten uit logs en de diagnosebundel voordat je ze deelt."
        } else {
            "Removes coordinates from logs and the diagnostic bundle before you share them."
        },
    )

    fun language(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = if (dutch) "Taal" else "Language",
        does = if (dutch) "NL, EN of de systeemtaal." else "NL, EN, or the system language.",
        tradeoff = if (dutch) "Wijzigt alleen de app-teksten." else "Changes app copy only.",
        summary = if (dutch) {
            "Kiest Nederlands, Engels of de telefoontaal voor alle app-teksten."
        } else {
            "Chooses Dutch, English, or the phone language for all app text."
        },
    )

    fun timeSync(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = if (dutch) "Auto tijd-sync" else "Auto time sync",
        does = if (dutch) "Zet cameradatum/-tijd via cmd=3005/3006 bij verbinden." else "Sets camera date/time via cmd=3005/3006 on connect.",
        tradeoff = if (dutch) "Voorkomt 1969/1970-stempels op bestanden." else "Avoids 1969/1970 stamps on files.",
        summary = if (dutch) {
            "Zet de cameraklok gelijk bij verbinden, zodat foto’s de juiste datum krijgen."
        } else {
            "Sets the camera clock on connect so photos get the right date."
        },
    )

    fun keepAlive(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = "Keep-alive",
        does = if (dutch) {
            "Heartbeat cmd=3016 elke 15 s en RTSP keep-alive alleen tijdens Live. RTSP-time-out 4 s."
        } else {
            "Heartbeat cmd=3016 every 15 s and RTSP keep-alive only while Live. RTSP timeout 4 s."
        },
        tradeoff = if (dutch) {
            "Voorkomt idle drops. Pauzeert bij disconnect, achtergrond of andere tabs."
        } else {
            "Prevents idle drops. Pauses on disconnect, background, or other tabs."
        },
        summary = if (dutch) {
            "Houdt de camera-verbinding wakker tijdens Live, zodat de stream niet stilvalt."
        } else {
            "Keeps the camera link awake during Live so the stream does not drop."
        },
    )

    fun calibration(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = if (dutch) "Kalibratie" else "Calibration",
        does = if (dutch) {
            "Kompas- en gimbalstappen gaan alleen via de zender. De app stuurt geen kalibratiecommando."
        } else {
            "Compass and gimbal steps go only through the transmitter. The app sends no calibration command."
        },
        tradeoff = if (dutch) {
            "Een app-write naar FC/gimbal is niet bevestigd en blijft uit."
        } else {
            "An app write to the FC/gimbal is unconfirmed and stays off."
        },
        summary = if (dutch) {
            "Kompas en gimbal kalibreer je met de zender. De app stuurt geen kalibratie."
        } else {
            "Calibrate compass and gimbal with the transmitter. The app sends no calibration."
        },
    )

    fun sdThumb(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = if (dutch) "SD-miniaturen" else "SD thumbnails",
        does = if (dutch) "cmd=4001 haalt een kleine JPEG per bestand." else "cmd=4001 fetches a small JPEG per file.",
        tradeoff = if (dutch) "Tik voor een grotere screennail (4002). Download bewaart het origineel." else "Tap for a larger screennail (4002). Download saves the original.",
    )

    fun formatSd(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = if (dutch) "Formatteer SD" else "Format SD",
        does = if (dutch) {
            "Formatteert alleen de microSD-kaart via cmd=3010&par=1. Stop eerst de opname."
        } else {
            "Formats only the microSD card via cmd=3010&par=1. Stop recording first."
        },
        tradeoff = if (dutch) {
            "par=0 zou intern NAND/SPI-flash wissen en wordt nooit verstuurd. Alle foto’s en video’s op de kaart verdwijnen."
        } else {
            "par=0 would erase internal NAND/SPI flash and is never sent. All photos and videos on the card are deleted."
        },
    )

    fun sdDownload(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = if (dutch) "Downloaden" else "Download",
        does = if (dutch) {
            "Video’s gaan naar Galerij Movies/XIRO V, foto’s naar Pictures/XIRO V. Download hervat vanaf een .part-bestand met HTTP Range. Topsnelheid is hardware-beperkt door de Xplorer V Wi-Fi-extender en de SD-kaart."
        } else {
            "Videos go to Gallery Movies/XIRO V, photos to Pictures/XIRO V. Downloads resume from a .part file with HTTP Range. Top speed is hardware-limited by the Xplorer V Wi-Fi extender and SD card."
        },
        tradeoff = if (dutch) {
            "Eén sequentiële stream, geen parallelle Range-requests. Annuleren of Wissen verwijdert het .part-bestand; een netwerkonderbreking bewaart het voor Hervat."
        } else {
            "One sequential stream, no parallel Range requests. Cancel or Delete removes the .part file; a network drop keeps it for Resume."
        },
    )

    fun sync(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = "Sync",
        does = if (dutch) {
            "Leest cmd=3014 en markeert ✓, != of ? per instelling."
        } else {
            "Reads cmd=3014 and marks ✓, !=, or ? per setting."
        },
        tradeoff = if (dutch) {
            "Bitrate 2013/2014 staat vaak niet in 3014; dan blijft ? tot een aparte readback."
        } else {
            "Bitrate 2013/2014 is often absent from 3014; then ? stays until a separate readback."
        },
        summary = if (dutch) {
            "Leest de camera-instellingen terug en toont of ze overeenkomen."
        } else {
            "Reads camera settings back and shows whether they match."
        },
    )

    fun hitBoxColor(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = if (dutch) "Kleur" else "Color",
        does = if (dutch) "Kleurt kaders, hoekjes, middelpunt en de HitBox-chip." else "Colors boxes, corners, the center dot, and the HitBox chip.",
        tradeoff = if (dutch) "Alleen weergave op de telefoon." else "Display only on the phone.",
        summary = if (dutch) {
            "Kleur van de objectkaders. Kies een kleur die op jouw beeld goed opvalt."
        } else {
            "Color of the object boxes. Pick a color that stands out on your video."
        },
    )

    fun hitBoxStyle(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = if (dutch) "Kaderstijl" else "Box style",
        does = if (dutch) "Hoekjes tekent HUD-haken. Volledig tekent een rechthoek." else "Corners draws HUD brackets. Full draws a rectangle.",
        tradeoff = if (dutch) "Volledig blijft de vertrouwde kaderstijl." else "Full keeps the familiar box look.",
        summary = if (dutch) {
            "Hoekjes of een volle rechthoek. Hoekjes houden het beeld rustiger."
        } else {
            "Corners or a full rectangle. Corners keep the picture calmer."
        },
    )

    fun hitBoxStroke(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = if (dutch) "Lijndikte" else "Line width",
        does = if (dutch) "Extra dun 1 dp, Dun 1.5 dp, Normaal 2.5 dp, Dik 4 dp." else "Extra thin 1 dp, Thin 1.5 dp, Normal 2.5 dp, Thick 4 dp.",
        tradeoff = if (dutch) "Dikkere lijnen zijn beter zichtbaar in fel licht." else "Thicker lines stay visible in bright light.",
        summary = if (dutch) {
            "Dikte van de kaderlijnen. Dikker is beter zichtbaar in fel licht."
        } else {
            "Thickness of the box lines. Thicker stays visible in bright light."
        },
    )

    fun hitBoxLabels(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = "Labels",
        does = if (dutch) "Alleen kader, alleen naam, of naam plus percentage." else "Box only, name only, or name plus percent.",
        tradeoff = if (dutch) "Labels blijven binnen het vrije videovlak." else "Labels stay inside the free video area.",
        summary = if (dutch) {
            "Toont alleen het kader, de naam, of naam plus zekerheid."
        } else {
            "Shows the box only, the name, or the name plus confidence."
        },
    )

    fun hitBoxCenterDot(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = if (dutch) "Middelpuntje" else "Center dot",
        does = if (dutch) "Tekent een klein punt in elk kader." else "Draws a tiny dot in each box center.",
        tradeoff = if (dutch) "Puur visueel. Er gaan geen commando’s naar de drone." else "Visual only. No commands go to the drone.",
        summary = if (dutch) {
            "Tekent een punt in het midden van elk kader. Alleen weergave."
        } else {
            "Draws a dot in the center of each box. Display only."
        },
    )

    fun hitBoxConfidence(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = if (dutch) "Drempelwaarde" else "Confidence",
        does = if (dutch) "MediaPipe-scoregrens 35/50/65/80% plus dezelfde nafilter." else "MediaPipe score threshold 35/50/65/80% plus the same post-filter.",
        tradeoff = if (dutch) "Hoger geeft minder, zekerder kaders." else "Higher keeps fewer, surer boxes.",
        summary = if (dutch) {
            "Hoe zeker een detectie moet zijn. Hoger geeft minder, betrouwbaardere kaders."
        } else {
            "How sure a detection must be. Higher keeps fewer, more reliable boxes."
        },
    )

    fun hitBoxCategory(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = if (dutch) "Categorieën" else "Categories",
        does = if (dutch) {
            "Meerdere groepen tegelijk: Personen, Voertuigen, Lucht en water, Dieren, Straat, Sport, Spullen, Overig. Standaard alles aan. Lege keuze valt terug op alles."
        } else {
            "Several groups at once: People, Vehicles, Air & water, Animals, Street, Sport, Belongings, Other. Default is all on. An empty choice falls back to all."
        },
        tradeoff = if (dutch) "Het COCO-model kan kleine of verre objecten missen." else "The COCO model can miss small or distant objects.",
        summary = if (dutch) {
            "Welke objectgroepen HitBox toont. Tik om een groep aan of uit te zetten."
        } else {
            "Which object groups HitBox shows. Tap to turn a group on or off."
        },
    )

    fun hitBoxSteerArrow(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = if (dutch) "Richtingspijl" else "Direction arrow",
        does = if (dutch) {
            "Als een kader gemarkeerd is en het midden buiten de centrale zone van 15% breedte en hoogte ligt, verschijnt een kleine halfdoorzichtige pijl aan de schermrand naar links, rechts, omhoog of omlaag."
        } else {
            "When a box is highlighted and its center is outside the central 15% of width and height, a small semi-transparent arrow appears at the screen edge pointing left, right, up, or down."
        },
        tradeoff = if (dutch) {
            "Puur visueel. Stuurt nooit een commando naar de drone. Verborgen als niets gemarkeerd is of HitBox uit staat."
        } else {
            "Visual only. Never sends a drone command. Hidden when nothing is highlighted or HitBox is off."
        },
        summary = if (dutch) {
            "Toont een randpijl naar het gemarkeerde kader. Alleen weergave, standaard aan."
        } else {
            "Shows an edge arrow toward the highlighted box. Display only, default on."
        },
    )

    fun streamAlertBeep(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = if (dutch) "Waarschuwingstoon" else "Warning tone",
        does = if (dutch) {
            "Korte piep bij rood: geen nieuw beeld langer dan 2 s, of verbinding kwijt. Volume volgt het spraakvolume. Geel na 1 s hapert alleen spraak. Groen herstel 2 s."
        } else {
            "Short beep on red: no new frame for more than 2 s, or the link is lost. Volume follows speech volume. Yellow after 1 s of stutter speaks only. Green restore lasts 2 s."
        },
        tradeoff = if (dutch) {
            "Onafhankelijk van spraak. Afkoelperiode 20 s per niveau. Uit dempt de toon; de banner blijft."
        } else {
            "Independent of speech. 20 s cooldown per level. Off mutes the tone; the banner stays."
        },
        summary = if (dutch) {
            "Piept bij beeldverlies. Standaard aan. Banner blijft zichtbaar als de toon uit staat."
        } else {
            "Beeps when video is lost. Default on. The banner stays if the tone is off."
        },
    )

    fun streamAlertVibrate(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = if (dutch) "Trillen" else "Vibrate",
        does = if (dutch) {
            "Korte trilling bij rood beeldverlies, samen met of zonder toon. Duurt ongeveer 80 ms."
        } else {
            "Short vibration on red video loss, with or without the tone. Lasts about 80 ms."
        },
        tradeoff = if (dutch) {
            "Onafhankelijk van spraak. Uit zet trillen uit; de banner blijft."
        } else {
            "Independent of speech. Off disables vibration; the banner stays."
        },
        summary = if (dutch) {
            "Trilt bij beeldverlies. Standaard aan."
        } else {
            "Vibrates when video is lost. Default on."
        },
    )

    fun hitBoxMaxBoxes(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = if (dutch) "Max kaders" else "Max boxes",
        does = if (dutch) "Toont de 3, 5 of 10 zekerste kaders." else "Shows the 3, 5, or 10 highest-confidence boxes.",
        tradeoff = if (dutch) "Minder kaders houdt het beeld rustiger." else "Fewer boxes keep the picture calmer.",
        summary = if (dutch) {
            "Hoeveel kaders tegelijk zichtbaar zijn. Minder houdt het beeld rustiger."
        } else {
            "How many boxes stay visible at once. Fewer keep the picture calmer."
        },
    )

    fun hitBoxModel(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = if (dutch) "Model" else "Model",
        does = if (dutch) {
            "Snel (Lite0): 4.4 MB · 320×320 · ~37 ms · lager accu-/CPU-verbruik. Scherp (Lite2): 7.5 MB · 448×448 · ~71 ms · veel scherper voor kleine/verre objecten (34% vs 25.7% AP). Beide blijven op CPU/XNNPACK."
        } else {
            "Fast (Lite0): 4.4 MB · 320×320 · ~37 ms · lower battery/CPU use. Sharp (Lite2): 7.5 MB · 448×448 · ~71 ms · sharper on small/distant objects (34% vs 25.7% AP). Both stay on CPU/XNNPACK."
        },
        tradeoff = if (dutch) {
            "Lite2 is nauwkeuriger en zwaarder. Wisselen sluit het oude model, reset de tracker en laadt het nieuwe bestand."
        } else {
            "Lite2 is more accurate and heavier. Switching closes the old model, resets the tracker, and loads the new file."
        },
        summary = if (dutch) {
            "Lite0 is sneller en zuiniger. Lite2 ziet kleine of verre objecten beter, maar gebruikt meer CPU."
        } else {
            "Lite0 is faster and lighter. Lite2 sees small or distant objects better, but uses more CPU."
        },
    )

    fun hitBoxFps(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = if (dutch) "Snelheid" else "Speed",
        does = if (dutch) "Zuinig 500 ms, Normaal 200 ms, Vloeiend 100 ms tussen frames." else "Eco 500 ms, Normal 200 ms, Smooth 100 ms between frames.",
        tradeoff = if (dutch) "Hogere snelheid gebruikt meer batterij en wordt warmer." else "Higher speed uses more battery and runs warmer.",
        summary = if (dutch) {
            "Hoe vaak HitBox het beeld scant. Sneller gebruikt meer batterij."
        } else {
            "How often HitBox scans the picture. Faster uses more battery."
        },
    )

    fun hitBoxPersonAlert(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = if (dutch) "Melding bij persoon" else "Person alert",
        does = if (dutch) "Spreekt “Persoon in beeld” als een persoon de drempel haalt, met minstens 20 s pauze." else "Speaks “Person detected” when a person passes the threshold, with at least 20 s cooldown.",
        tradeoff = if (dutch) "Standaard uit. Gebruikt dezelfde telefoonstem als spraakmeldingen." else "Off by default. Uses the same on-device voice as voice alerts.",
        summary = if (dutch) {
            "Spreekt een melding als een persoon in beeld komt. Standaard uit."
        } else {
            "Speaks an alert when a person appears. Off by default."
        },
    )

    fun appMode(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = nl.xiro.xplorerv.ui.AppModeCopy.compareTitle(dutch),
        does = if (dutch) {
            "Simpel: ${nl.xiro.xplorerv.ui.AppModeCopy.simpleSubtitle(dutch)} ${nl.xiro.xplorerv.ui.AppModeCopy.simpleBlurb(dutch)} Geavanceerd: ${nl.xiro.xplorerv.ui.AppModeCopy.advancedSubtitle(dutch)} ${nl.xiro.xplorerv.ui.AppModeCopy.advancedBlurb(dutch)}"
        } else {
            "Simple: ${nl.xiro.xplorerv.ui.AppModeCopy.simpleSubtitle(dutch)} ${nl.xiro.xplorerv.ui.AppModeCopy.simpleBlurb(dutch)} Advanced: ${nl.xiro.xplorerv.ui.AppModeCopy.advancedSubtitle(dutch)} ${nl.xiro.xplorerv.ui.AppModeCopy.advancedBlurb(dutch)}"
        },
        tradeoff = nl.xiro.xplorerv.ui.AppModeCopy.compareSafety(dutch) + " " + nl.xiro.xplorerv.ui.AppModeCopy.footnote(dutch),
        summary = if (dutch) {
            "Simpel houdt Opties kort. Geavanceerd toont alle camera-, stream- en diagnoseschakelaars."
        } else {
            "Simple keeps Options short. Advanced shows every camera, stream, and diagnostic switch."
        },
    )

    fun photoAutoModeSwitch(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = if (dutch) "Experimentele fotomoduswissel (3001)" else "Experimental photo-mode switch (3001)",
        does = if (dutch) {
            "Standaard uit. Foto gebruikt alleen cmd=1001, of cmd=2017 tijdens een bevestigde opname. Als je dit aanzet en 1001 Status=-5 of -13 geeft, stuurt de app cmd=3001."
        } else {
            "Off by default. Photo uses only cmd=1001, or cmd=2017 during a confirmed recording. If you turn this on and 1001 returns Status=-5 or -13, the app sends cmd=3001."
        },
        tradeoff = if (dutch) {
            "Waarschuwing: op UG3300_C_FW_4.9.1_150827_H kan cmd=3001 de camera-wifi/HTTP-link laten wegvallen en live video stoppen. Laat uit, tenzij je dit bewust test."
        } else {
            "Warning: on UG3300_C_FW_4.9.1_150827_H, cmd=3001 can drop the camera Wi-Fi/HTTP link and stop live video. Leave this off unless you are deliberately testing it."
        },
        summary = if (dutch) {
            "Standaard uit. cmd=3001 kan op deze firmware de cameralink laten wegvallen."
        } else {
            "Off by default. cmd=3001 can drop the camera link on this firmware."
        },
    )

    fun photoModePolarity(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = if (dutch) "3001-polariteit (0/1)" else "3001 polarity (0/1)",
        does = if (dutch) {
            "Kiest welke cmd=3001-waarde fotomodus is. Firmware verschilt: soms is 0=foto en 1=film, soms omgekeerd."
        } else {
            "Chooses which cmd=3001 value means photo mode. Firmware differs: sometimes 0=photo and 1=movie, sometimes the reverse."
        },
        tradeoff = if (dutch) {
            "Als foto’s na de wissel nog -5 geven, draai deze polariteit om. Standaard 0."
        } else {
            "If photos still return -5 after the switch, flip this polarity. Default 0."
        },
        summary = if (dutch) {
            "Welke 3001-waarde fotomodus is. Draai om als foto’s na de wissel nog falen."
        } else {
            "Which 3001 value means photo mode. Flip it if photos still fail after the switch."
        },
    )

    fun lowLatencyDecoder(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = if (dutch) "Low-latency decoder" else "Low-latency decoder",
        does = if (dutch) {
            "Vraagt de telefoondecoder om frames sneller te tonen (Android KEY_LOW_LATENCY, API 30+). Bedoeld om vliegvertraging te verkleinen."
        } else {
            "Asks the phone decoder to show frames sooner (Android KEY_LOW_LATENCY, API 30+). Intended to cut flight delay."
        },
        tradeoff = if (dutch) {
            "Standaard uit. Als de decoder de vlag weigert, valt de app automatisch terug zonder crash."
        } else {
            "Default off. If the decoder rejects the flag, the app falls back automatically without crashing."
        },
        summary = if (dutch) {
            "Laat de decoder frames eerder tonen. Zet aan als het beeld te laat voelt; standaard uit."
        } else {
            "Lets the decoder show frames sooner. Turn on if video feels late; default off."
        },
    )

    fun adaptiveStream(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = if (dutch) "Adaptieve stream" else "Adaptive stream",
        does = if (dutch) {
            "Alleen in Auto: bij stalls of drops zakt eerst cmd=2014-bitrate, daarna cmd=2010 van 720p naar 360p. Herstel gaat dezelfde ladder omhoog, met pauze tegen heen-en-weer schakelen."
        } else {
            "Auto only: on stalls or drops, cmd=2014 bitrate drops first, then cmd=2010 from 720p to 360p. Recovery climbs the same ladder, with a pause to avoid flapping."
        },
        tradeoff = if (dutch) {
            "Wijzigt de SD-opname niet. Kies Auto op de Camera-tab of in de Fly-streampreset."
        } else {
            "Does not change SD recording. Choose Auto on the Camera tab or in the Fly stream preset."
        },
        summary = if (dutch) {
            "In Auto zakt eerst de live-bitrate, daarna 720p naar 360p, als de link hapert."
        } else {
            "In Auto, live bitrate drops first, then 720p to 360p, when the link stutters."
        },
    )

    fun hitBoxTapHighlight(dutch: Boolean = UiLanguage.dutch) = SettingInfo(
        title = if (dutch) "Tik om te markeren" else "Tap to highlight",
        does = if (dutch) {
            "Tik in een HitBox-kader om het 1–2 s dikker te tekenen met een klein vizier. Tik op leeg beeld wist de markering."
        } else {
            "Tap inside a HitBox to draw it thicker for 1–2 s with a small reticle. Tap empty video to clear."
        },
        tradeoff = if (dutch) {
            "Puur visueel op de telefoon. Stuurt nooit commando’s naar de drone en blokkeert sluiter of HUD niet."
        } else {
            "Visual only on the phone. Never sends drone commands and does not block shutter or HUD controls."
        },
        summary = if (dutch) {
            "Tik op een kader om het even te markeren. Stuurt niets naar de drone."
        } else {
            "Tap a box to mark it briefly. Sends nothing to the drone."
        },
    )
}
