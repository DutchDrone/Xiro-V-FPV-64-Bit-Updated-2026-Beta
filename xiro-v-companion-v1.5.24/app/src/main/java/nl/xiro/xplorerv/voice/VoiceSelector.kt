package nl.xiro.xplorerv.voice

import java.util.Locale

data class VoiceCandidate(
    val name: String,
    val locale: Locale,
    val networkRequired: Boolean = false,
    val features: Set<String> = emptySet(),
    val quality: Int = 300,
)

object VoiceSelector {
    private val FEMALE_MARKERS = listOf(
        "female", "vrouw", "woman", "#female", "-female", "f00", "x-sfg", "x-tpf", "x-caf",
        "nl-nl-x-lfc", "en-us-x-sfg", "en-gb-x-gba", "en-us-x-tpf",
    )
    private val MALE_MARKERS = listOf(
        "male", "man", "#male", "-male", "m00", "x-dma", "x-tpd", "x-iol",
    )

    fun score(candidate: VoiceCandidate, wanted: Locale): Int {
        var score = 0
        if (candidate.locale.language.equals(wanted.language, ignoreCase = true)) score += 50
        if (candidate.locale.country.equals(wanted.country, ignoreCase = true) && wanted.country.isNotBlank()) {
            score += 20
        }
        if (!candidate.networkRequired) score += 15
        score += (candidate.quality / 50).coerceAtMost(10)
        val blob = (candidate.name + " " + candidate.features.joinToString(" ")).lowercase()
        if (FEMALE_MARKERS.any { blob.contains(it) }) score += 40
        if (MALE_MARKERS.any { blob.contains(it) } && FEMALE_MARKERS.none { blob.contains(it) }) score -= 25
        return score
    }

    fun pick(voices: List<VoiceCandidate>, wanted: Locale, preferredName: String? = null): VoiceCandidate? {
        if (voices.isEmpty()) return null
        if (!preferredName.isNullOrBlank()) {
            voices.firstOrNull { it.name == preferredName }?.let { return it }
        }
        val localeMatches = voices.filter { it.locale.language.equals(wanted.language, ignoreCase = true) }
        val pool = localeMatches.ifEmpty { voices }
        return pool.maxByOrNull { score(it, wanted) }
    }

    fun localeFor(dutch: Boolean): Locale =
        if (dutch) Locale.forLanguageTag("nl-NL") else Locale.US
}
