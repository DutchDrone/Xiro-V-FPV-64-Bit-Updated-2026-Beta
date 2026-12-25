package nl.xiro.xplorerv.vision

import nl.xiro.xplorerv.data.AppSettings

object HitBoxSettings {
    const val COLOR_GREEN = "green"
    const val COLOR_YELLOW = "yellow"
    const val COLOR_CYAN = "cyan"
    const val COLOR_RED = "red"
    const val COLOR_ORANGE = "orange"
    const val COLOR_WHITE = "white"

    const val STYLE_CORNERS = "corners"
    const val STYLE_FULL = "full"

    const val STROKE_THIN = "thin"
    const val STROKE_NORMAL = "normal"
    const val STROKE_THICK = "thick"

    const val LABEL_BOX = "box"
    const val LABEL_NAME = "name"
    const val LABEL_NAME_PCT = "name_pct"

    const val CATEGORY_ALL = "all"
    const val CATEGORY_PEOPLE = "people"
    const val CATEGORY_VEHICLES = "vehicles"
    const val CATEGORY_ANIMALS = "animals"

    const val FPS_ECO = "eco"
    const val FPS_NORMAL = "normal"
    const val FPS_SMOOTH = "smooth"

    val COLORS = listOf(COLOR_GREEN, COLOR_YELLOW, COLOR_CYAN, COLOR_RED, COLOR_ORANGE, COLOR_WHITE)
    val STYLES = listOf(STYLE_CORNERS, STYLE_FULL)
    val STROKES = listOf(STROKE_THIN, STROKE_NORMAL, STROKE_THICK)
    val LABELS = listOf(LABEL_BOX, LABEL_NAME, LABEL_NAME_PCT)
    val CONFIDENCES = listOf(35, 50, 65, 80)
    val CATEGORIES = listOf(CATEGORY_ALL, CATEGORY_PEOPLE, CATEGORY_VEHICLES, CATEGORY_ANIMALS)
    val MAX_BOXES = listOf(3, 5, 10)
    val FPS = listOf(FPS_ECO, FPS_NORMAL, FPS_SMOOTH)

    private val PEOPLE = setOf("person")
    private val VEHICLES = setOf(
        "bicycle", "car", "motorcycle", "airplane", "bus", "train", "truck", "boat",
    )
    private val ANIMALS = setOf(
        "bird", "cat", "dog", "horse", "sheep", "cow", "elephant", "bear", "zebra", "giraffe",
    )
    private val DUTCH_TO_ENGLISH = mapOf(
        "persoon" to "person",
        "fiets" to "bicycle",
        "auto" to "car",
        "motor" to "motorcycle",
        "vliegtuig" to "airplane",
        "bus" to "bus",
        "trein" to "train",
        "vrachtwagen" to "truck",
        "boot" to "boat",
        "vogel" to "bird",
        "kat" to "cat",
        "hond" to "dog",
        "paard" to "horse",
        "schaap" to "sheep",
        "koe" to "cow",
        "olifant" to "elephant",
        "beer" to "bear",
        "zebra" to "zebra",
        "giraffe" to "giraffe",
    )

    fun sanitize(settings: AppSettings): AppSettings = settings.copy(
        hitBoxColor = settings.hitBoxColor.takeIf { it in COLORS } ?: COLOR_GREEN,
        hitBoxBoxStyle = settings.hitBoxBoxStyle.takeIf { it in STYLES } ?: STYLE_FULL,
        hitBoxStroke = settings.hitBoxStroke.takeIf { it in STROKES } ?: STROKE_NORMAL,
        hitBoxLabelMode = settings.hitBoxLabelMode.takeIf { it in LABELS } ?: LABEL_NAME_PCT,
        hitBoxConfidencePct = settings.hitBoxConfidencePct.takeIf { it in CONFIDENCES } ?: 50,
        hitBoxCategory = settings.hitBoxCategory.takeIf { it in CATEGORIES } ?: CATEGORY_ALL,
        hitBoxMaxBoxes = settings.hitBoxMaxBoxes.takeIf { it in MAX_BOXES } ?: 5,
        hitBoxFps = settings.hitBoxFps.takeIf { it in FPS } ?: FPS_NORMAL,
        hitBoxModel = nl.xiro.xplorerv.vision.HitBoxModel.fromStorage(settings.hitBoxModel).storageValue,
    )

    fun colorArgb(id: String): Long = when (id) {
        COLOR_YELLOW -> 0xFFFACC15
        COLOR_CYAN -> 0xFF06B6D4
        COLOR_RED -> 0xFFEF4444
        COLOR_ORANGE -> 0xFFF97316
        COLOR_WHITE -> 0xFFFFFFFF
        else -> 0xFF22C55E
    }

    fun colorName(id: String, dutch: Boolean): String = when (id) {
        COLOR_YELLOW -> if (dutch) "Geel" else "Yellow"
        COLOR_CYAN -> if (dutch) "Cyaan" else "Cyan"
        COLOR_RED -> if (dutch) "Rood" else "Red"
        COLOR_ORANGE -> if (dutch) "Oranje" else "Orange"
        COLOR_WHITE -> if (dutch) "Wit" else "White"
        else -> if (dutch) "Groen" else "Green"
    }

    fun styleName(id: String, dutch: Boolean): String = when (id) {
        STYLE_CORNERS -> if (dutch) "Hoekjes" else "Corners"
        else -> if (dutch) "Volledig" else "Full"
    }

    fun strokeDp(id: String): Float = when (id) {
        STROKE_THIN -> 1.5f
        STROKE_THICK -> 4f
        else -> 2.5f
    }

    fun strokeName(id: String, dutch: Boolean): String = when (id) {
        STROKE_THIN -> if (dutch) "Dun (1.5 dp)" else "Thin (1.5 dp)"
        STROKE_THICK -> if (dutch) "Dik (4 dp)" else "Thick (4 dp)"
        else -> if (dutch) "Normaal (2.5 dp)" else "Normal (2.5 dp)"
    }

    fun labelName(id: String, dutch: Boolean): String = when (id) {
        LABEL_BOX -> if (dutch) "Alleen kader" else "Box only"
        LABEL_NAME -> if (dutch) "Naam" else "Name"
        else -> if (dutch) "Naam + %" else "Name + %"
    }

    fun categoryName(id: String, dutch: Boolean): String = when (id) {
        CATEGORY_PEOPLE -> if (dutch) "Personen" else "People"
        CATEGORY_VEHICLES -> if (dutch) "Voertuigen" else "Vehicles"
        CATEGORY_ANIMALS -> if (dutch) "Dieren" else "Animals"
        else -> if (dutch) "Alles" else "All"
    }

    fun fpsName(id: String, dutch: Boolean): String = when (id) {
        FPS_ECO -> if (dutch) "Zuinig (~2 fps)" else "Eco (~2 fps)"
        FPS_SMOOTH -> if (dutch) "Vloeiend (~10 fps)" else "Smooth (~10 fps)"
        else -> if (dutch) "Normaal (~5 fps)" else "Normal (~5 fps)"
    }

    fun intervalMs(fps: String): Long = when (fps) {
        FPS_ECO -> 500L
        FPS_SMOOTH -> 100L
        else -> 200L
    }

    fun scoreThreshold(confidencePct: Int): Float = confidencePct.coerceIn(35, 80) / 100f

    fun summary(settings: AppSettings, dutch: Boolean): String {
        if (!settings.detectionEnabled) return if (dutch) "Uit" else "Off"
        val on = if (dutch) "Aan" else "On"
        return "$on · ${colorName(settings.hitBoxColor, dutch)} · ${settings.hitBoxConfidencePct}% · ${categoryName(settings.hitBoxCategory, dutch)}"
    }

    fun canonicalEnglishLabel(raw: String?): String {
        val key = raw?.trim()?.lowercase().orEmpty()
        if (key.isEmpty()) return ""
        DUTCH_TO_ENGLISH[key]?.let { return it }
        return key
    }

    fun matchesCategory(englishLabel: String?, category: String): Boolean {
        val key = canonicalEnglishLabel(englishLabel)
        return when (category) {
            CATEGORY_PEOPLE -> key in PEOPLE
            CATEGORY_VEHICLES -> key in VEHICLES
            CATEGORY_ANIMALS -> key in ANIMALS
            else -> true
        }
    }

    fun apply(boxes: List<DetectionBox>, settings: AppSettings): List<DetectionBox> {
        val minScore = scoreThreshold(settings.hitBoxConfidencePct)
        val filtered = boxes
            .asSequence()
            .filter { it.score + 1e-4f >= minScore }
            .filter {
                matchesCategory(
                    it.englishLabel.ifBlank { it.labelNl },
                    settings.hitBoxCategory,
                )
            }
            .sortedByDescending { it.score }
            .toList()
        return HitBoxNms.suppress(filtered)
            .take(settings.hitBoxMaxBoxes.coerceIn(1, 10))
    }

    fun overlayLabel(box: DetectionBox, mode: String): String? = when (mode) {
        LABEL_BOX -> null
        LABEL_NAME -> box.labelNl
        else -> "${box.labelNl} ${(box.score.coerceIn(0f, 1f) * 100f).toInt()}%"
    }

    fun isHighlighted(box: DetectionBox, highlighted: DetectionBox?): Boolean {
        if (highlighted == null) return false
        return box.left == highlighted.left &&
            box.top == highlighted.top &&
            box.right == highlighted.right &&
            box.bottom == highlighted.bottom
    }

    fun hitBoxAt(boxes: List<DetectionBox>, nx: Float, ny: Float): DetectionBox? {
        return boxes
            .filter { nx in it.left..it.right && ny in it.top..it.bottom }
            .minByOrNull { box ->
                val cx = (box.left + box.right) / 2f
                val cy = (box.top + box.bottom) / 2f
                val dx = cx - nx
                val dy = cy - ny
                dx * dx + dy * dy
            }
    }

    fun trackHighlight(previous: DetectionBox, boxes: List<DetectionBox>): DetectionBox? {
        val same = boxes.filter {
            it.englishLabel == previous.englishLabel || it.labelNl == previous.labelNl
        }
        val pool = same.ifEmpty { boxes }
        if (pool.isEmpty()) return null
        val pcx = (previous.left + previous.right) / 2f
        val pcy = (previous.top + previous.bottom) / 2f
        return pool.minByOrNull { box ->
            val cx = (box.left + box.right) / 2f
            val cy = (box.top + box.bottom) / 2f
            val dx = cx - pcx
            val dy = cy - pcy
            dx * dx + dy * dy
        }
    }
}

class PersonAlertGate(
    private val cooldownMs: Long = 20_000L,
) {
    private var personVisible = false
    private var lastSpokenAtMs: Long? = null

    fun reset() {
        personVisible = false
    }

    fun onFrame(nowMs: Long, personPresent: Boolean, enabled: Boolean): Boolean {
        if (!enabled) {
            personVisible = personPresent
            return false
        }
        val rising = personPresent && !personVisible
        personVisible = personPresent
        if (!rising) return false
        val last = lastSpokenAtMs
        if (last != null && nowMs - last < cooldownMs) return false
        lastSpokenAtMs = nowMs
        return true
    }
}
