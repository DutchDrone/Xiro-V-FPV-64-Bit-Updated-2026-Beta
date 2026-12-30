package nl.xiro.xplorerv.ui

object AppModeCopy {
    fun pickerTitle(dutch: Boolean) = if (dutch) "Hoe wil je vliegen?" else "How do you want to fly?"

    fun simpleTitle(dutch: Boolean) = if (dutch) "Simpel" else "Simple"
    fun simpleSubtitle(dutch: Boolean) = if (dutch) "Gewoon vliegen, nul drama." else "Just fly, zero drama."
    fun simpleBadge(dutch: Boolean) = if (dutch) "Aanbevolen" else "Recommended"
    fun simpleBlurb(dutch: Boolean) = if (dutch) {
        "Alles op je stream, geen 40 knopjes die je toch niet aanraakt. Ideaal als je liever vliegt dan in menu's woont."
    } else {
        "Everything you need on the stream, minus 40 knobs you'll never touch. Great if you'd rather fly than live in menus."
    }

    fun advancedTitle(dutch: Boolean) = if (dutch) "Geavanceerd" else "Advanced"
    fun advancedSubtitle(dutch: Boolean) = if (dutch) "Alle toeters en bellen." else "All the bells and whistles."
    fun advancedBadge(dutch: Boolean) = if (dutch) "Voor de knutselaar" else "For tinkerers"
    fun advancedBlurb(dutch: Boolean) = if (dutch) {
        "Bitrates, buffers, kalibratie, HitBox-kleurtjes en raw diagnose. Voor wie graag eerst tien minuten schuifjes verstelt voordat de props draaien."
    } else {
        "Bitrates, buffers, calibration, HitBox colors, and raw diagnostics. For folks who happily tweak sliders for ten minutes before spinning the props."
    }

    fun simpleBullets(dutch: Boolean): List<String> = if (dutch) {
        listOf(
            "Schone live FPV-stream met GPS, afstand, accu, hoogte, snelheid, foto/opname en timer.",
            "1-tik HitBox en snelle hervatbare SD-downloads.",
            "Minimale Opties: geen tuning-rommel, geen Geavanceerd & Diagnose, geen SD-formatteren.",
        )
    } else {
        listOf(
            "Clean live FPV stream with GPS, range, battery, altitude, speed, photo/record shutter and timer.",
            "1-tap HitBox and fast resumable SD downloads.",
            "Minimal Options: no tuning clutter, no Advanced & Diagnostics, no SD Format button.",
        )
    }

    fun advancedBullets(dutch: Boolean): List<String> = if (dutch) {
        listOf(
            "Volledige Camera- en NT96655-bediening: bitrate, buffer, EV, WB, verscherping, 50/60 Hz, HDR, Pro-beeld, zoom 2031 en Sync.",
            "Volledige HitBox-instellingen: kleur, stijl, dikte, labels, drempel, categorie, max, FPS, tik-markering en persoonsmelding.",
            "SD-formatteren (3010&par=1, 2 stappen), kalibratie, diagnose/logs, firmware, TTS-stemkeuze en mini-vluchtlog.",
        )
    } else {
        listOf(
            "Full Camera and NT96655 controls: bitrate, buffer, EV, WB, sharpening, 50/60 Hz, HDR, Pro image, zoom 2031, and Sync readback.",
            "Full HitBox settings: colors, style, stroke, labels, confidence, categories, max, FPS, tap-to-highlight, and person alert.",
            "SD Format (3010&par=1, 2-step), calibration guide, diagnostics/logs, firmware/system info, TTS voice picker, and mini flight log.",
        )
    }

    fun footnote(dutch: Boolean) = if (dutch) {
        "Geen stress: je zit nergens aan vast. Switchen kan altijd in Opties zonder dat je instellingen verdwijnen."
    } else {
        "No commitment: switch anytime in Options without losing a single setting."
    }

    fun laterNote(dutch: Boolean) = if (dutch) {
        "Je kunt dit later altijd wijzigen in Opties"
    } else {
        "You can always switch later in Options"
    }

    fun startSimple(dutch: Boolean) = if (dutch) "Start in Simpel" else "Start in Simple"
    fun startAdvanced(dutch: Boolean) = if (dutch) "Start in Geavanceerd" else "Start in Advanced"
    fun compare(dutch: Boolean) = if (dutch) "ⓘ Vergelijk opties" else "ⓘ Compare options"

    fun compareTitle(dutch: Boolean) = if (dutch) "Simpel vs Geavanceerd" else "Simple vs Advanced"
    fun compareSafety(dutch: Boolean) = if (dutch) {
        "Veiligheid (GPS-masker, versleuteling, accu-alerts, afsluitbeveiliging) staat in allebei aan — zelfs op eigenwijs."
    } else {
        "All safety features (GPS mask, encryption, battery alerts, exit guard) stay ON in both modes."
    }

    fun optionsLabel(dutch: Boolean) = if (dutch) "App-modus" else "App mode"
    fun optionsHint(dutch: Boolean) = if (dutch) {
        "Simpel houdt het rustig. Geavanceerd zet alle knopjes terug. Je instellingen blijven gewoon staan."
    } else {
        "Simple keeps things calm. Advanced brings every knob back. Your settings stay put."
    }

    fun switchToAdvanced(dutch: Boolean) = if (dutch) {
        "Meer instellingen? Schakel naar Geavanceerd"
    } else {
        "Need more settings? Switch to Advanced"
    }

    fun cameraSimpleHint(dutch: Boolean) = if (dutch) {
        "Basiscamera: resolutie, foto, auto-stream en tijd. De rest van de knopjes woont in Geavanceerd."
    } else {
        "Basic camera: resolution, photo, auto-stream, and time. The rest of the knobs live in Advanced."
    }

    fun cameraBasis(dutch: Boolean) = if (dutch) "Camera (basis)" else "Camera (basic)"
    fun hitBoxBasis(dutch: Boolean) = if (dutch) "HitBox (basis)" else "HitBox (basic)"
}
