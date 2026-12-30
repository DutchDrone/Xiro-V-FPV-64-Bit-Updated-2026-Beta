package nl.xiro.xplorerv.vision

import nl.xiro.xplorerv.data.AppSettings

object HitBoxSettings {
    const val HIGHLIGHT_GRACE_MS = 600L
    const val COLOR_GREEN = "green"
    const val COLOR_YELLOW = "yellow"
    const val COLOR_CYAN = "cyan"
    const val COLOR_RED = "red"
    const val COLOR_ORANGE = "orange"
    const val COLOR_WHITE = "white"

    const val STYLE_CORNERS = "corners"
    const val STYLE_FULL = "full"

    const val STROKE_EXTRA_THIN = "extra_thin"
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
    val STROKES = listOf(STROKE_EXTRA_THIN, STROKE_THIN, STROKE_NORMAL, STROKE_THICK)
    val LABELS = listOf(LABEL_BOX, LABEL_NAME, LABEL_NAME_PCT)
    val CONFIDENCES = listOf(35, 50, 65, 80)
    val CATEGORIES = listOf(CATEGORY_ALL, CATEGORY_PEOPLE, CATEGORY_VEHICLES, CATEGORY_ANIMALS)
    val MAX_BOXES = listOf(3, 5, 10)
    val FPS = listOf(FPS_ECO, FPS_NORMAL, FPS_SMOOTH)

    fun sanitize(settings: AppSettings): AppSettings = settings.copy(
        hitBoxColor = settings.hitBoxColor.takeIf { it in COLORS } ?: COLOR_GREEN,
        hitBoxBoxStyle = settings.hitBoxBoxStyle.takeIf { it in STYLES } ?: STYLE_FULL,
        hitBoxStroke = settings.hitBoxStroke.takeIf { it in STROKES } ?: STROKE_NORMAL,
        hitBoxLabelMode = settings.hitBoxLabelMode.takeIf { it in LABELS } ?: LABEL_NAME_PCT,
        hitBoxConfidencePct = settings.hitBoxConfidencePct.takeIf { it in CONFIDENCES } ?: 50,
        hitBoxCategory = HitBoxCategories.sanitize(settings.hitBoxCategory),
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
        STROKE_EXTRA_THIN -> 1f
        STROKE_THIN -> 1.5f
        STROKE_THICK -> 4f
        else -> 2.5f
    }

    fun strokeName(id: String, dutch: Boolean): String = when (id) {
        STROKE_EXTRA_THIN -> if (dutch) "Extra dun (1 dp)" else "Extra thin (1 dp)"
        STROKE_THIN -> if (dutch) "Dun (1.5 dp)" else "Thin (1.5 dp)"
        STROKE_THICK -> if (dutch) "Dik (4 dp)" else "Thick (4 dp)"
        else -> if (dutch) "Normaal (2.5 dp)" else "Normal (2.5 dp)"
    }

    fun labelName(id: String, dutch: Boolean): String = when (id) {
        LABEL_BOX -> if (dutch) "Alleen kader" else "Box only"
        LABEL_NAME -> if (dutch) "Naam" else "Name"
        else -> if (dutch) "Naam + %" else "Name + %"
    }

    fun categoryName(id: String, dutch: Boolean): String = HitBoxCategories.summary(id, dutch)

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
        return "$on · ${colorName(settings.hitBoxColor, dutch)} · ${settings.hitBoxConfidencePct}% · ${HitBoxCategories.summary(settings.hitBoxCategory, dutch)}"
    }

    fun canonicalEnglishLabel(raw: String?): String = DutchCocoLabels.canonical(raw)

    fun matchesCategory(englishLabel: String?, category: String): Boolean {
        val key = canonicalEnglishLabel(englishLabel)
        return HitBoxCategories.matches(key, category)
    }

    fun hysteresisFloor(confidencePct: Int): Float {
        val threshold = scoreThreshold(confidencePct)
        return (threshold - HitBoxTracker.HYSTERESIS).coerceAtLeast(HitBoxTracker.MIN_HYSTERESIS)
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

    fun prepareForTracker(boxes: List<DetectionBox>, settings: AppSettings): List<DetectionBox> {
        val floor = hysteresisFloor(settings.hitBoxConfidencePct)
        val filtered = boxes
            .asSequence()
            .filter { it.score + 1e-4f >= floor }
            .filter {
                matchesCategory(
                    it.englishLabel.ifBlank { it.labelNl },
                    settings.hitBoxCategory,
                )
            }
            .sortedByDescending { it.score }
            .toList()
        return HitBoxNms.suppress(filtered)
    }

    fun limitBoxes(boxes: List<DetectionBox>, settings: AppSettings): List<DetectionBox> {
        return boxes.sortedByDescending { it.score }.take(settings.hitBoxMaxBoxes.coerceIn(1, 10))
    }

    fun overlayLabel(box: DetectionBox, mode: String, dutch: Boolean = nl.xiro.xplorerv.data.UiLanguage.dutch): String? {
        val name = DutchCocoLabels.label(box.englishLabel.ifBlank { box.labelNl }, dutch)
        return when (mode) {
            LABEL_BOX -> null
            LABEL_NAME -> name
            else -> "$name ${(box.score.coerceIn(0f, 1f) * 100f).toInt()}%"
        }
    }

    fun isHighlighted(box: DetectionBox, highlighted: DetectionBox?): Boolean {
        if (highlighted == null) return false
        if (box.trackId != 0 && highlighted.trackId != 0) return box.trackId == highlighted.trackId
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
        if (previous.trackId == 0) return null
        return boxes.firstOrNull { it.trackId == previous.trackId }
    }

    fun followLockedHighlight(
        previous: DetectionBox,
        boxes: List<DetectionBox>,
        lastSeenMs: Long,
        nowMs: Long,
        graceMs: Long = HIGHLIGHT_GRACE_MS,
    ): Pair<DetectionBox?, Long> {
        val followed = trackHighlight(previous, boxes)
        if (followed != null) return followed to nowMs
        if (nowMs - lastSeenMs <= graceMs) return previous to lastSeenMs
        return null to 0L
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
