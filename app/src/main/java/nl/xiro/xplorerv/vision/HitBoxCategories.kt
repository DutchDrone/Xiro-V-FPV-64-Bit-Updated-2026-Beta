package nl.xiro.xplorerv.vision

/**
 * Category groups over the 80 real labels in the EfficientDet-Lite0/Lite2
 * labels.txt maps. Placeholder "???" entries are not model outputs.
 */
object HitBoxCategories {
    const val ALL = "all"
    const val PEOPLE = "people"
    const val VEHICLES = "vehicles"
    const val AIR = "air"
    const val ANIMALS = "animals"
    const val STREET = "street"
    const val SPORT = "sport"
    const val BELONGINGS = "belongings"
    const val OTHER = "other"

    val GROUPS = listOf(PEOPLE, VEHICLES, AIR, ANIMALS, STREET, SPORT, BELONGINGS, OTHER)

    val MODEL_LABELS = listOf(
        "person", "bicycle", "car", "motorcycle", "airplane", "bus", "train", "truck", "boat",
        "traffic light", "fire hydrant", "stop sign", "parking meter", "bench",
        "bird", "cat", "dog", "horse", "sheep", "cow", "elephant", "bear", "zebra", "giraffe",
        "backpack", "umbrella", "handbag", "tie", "suitcase",
        "frisbee", "skis", "snowboard", "sports ball", "kite", "baseball bat", "baseball glove",
        "skateboard", "surfboard", "tennis racket",
        "bottle", "wine glass", "cup", "fork", "knife", "spoon", "bowl",
        "banana", "apple", "sandwich", "orange", "broccoli", "carrot", "hot dog", "pizza", "donut", "cake",
        "chair", "couch", "potted plant", "bed", "dining table", "toilet",
        "tv", "laptop", "mouse", "remote", "keyboard", "cell phone",
        "microwave", "oven", "toaster", "sink", "refrigerator",
        "book", "clock", "vase", "scissors", "teddy bear", "hair drier", "toothbrush",
    )

    private val PEOPLE_LABELS = setOf("person")
    private val VEHICLE_LABELS = setOf("car", "bicycle", "motorcycle", "bus", "truck", "train")
    private val AIR_LABELS = setOf("airplane", "boat")
    private val ANIMAL_LABELS = setOf(
        "bird", "cat", "dog", "horse", "sheep", "cow", "elephant", "bear", "zebra", "giraffe",
    )
    private val STREET_LABELS = setOf("traffic light", "fire hydrant", "stop sign", "parking meter", "bench")
    private val SPORT_LABELS = setOf(
        "frisbee", "skis", "snowboard", "sports ball", "kite", "baseball bat", "baseball glove",
        "skateboard", "surfboard", "tennis racket",
    )
    private val BELONGING_LABELS = setOf("backpack", "umbrella", "handbag", "tie", "suitcase")

    private val GROUP_LABELS: Map<String, Set<String>> = mapOf(
        PEOPLE to PEOPLE_LABELS,
        VEHICLES to VEHICLE_LABELS,
        AIR to AIR_LABELS,
        ANIMALS to ANIMAL_LABELS,
        STREET to STREET_LABELS,
        SPORT to SPORT_LABELS,
        BELONGINGS to BELONGING_LABELS,
        OTHER to MODEL_LABELS.filter { label ->
            label !in PEOPLE_LABELS &&
                label !in VEHICLE_LABELS &&
                label !in AIR_LABELS &&
                label !in ANIMAL_LABELS &&
                label !in STREET_LABELS &&
                label !in SPORT_LABELS &&
                label !in BELONGING_LABELS
        }.toSet(),
    )

    fun labelsFor(group: String): Set<String> = GROUP_LABELS[group].orEmpty()

    fun groupFor(englishLabel: String?): String? {
        val key = englishLabel?.trim()?.lowercase().orEmpty()
        if (key.isEmpty()) return null
        return GROUPS.firstOrNull { key in labelsFor(it) }
    }

    fun parse(stored: String?): Set<String> {
        val raw = stored?.trim()?.lowercase().orEmpty()
        if (raw.isEmpty() || raw == ALL) return GROUPS.toSet()
        when (raw) {
            PEOPLE -> return setOf(PEOPLE)
            ANIMALS -> return setOf(ANIMALS)
            VEHICLES -> return setOf(VEHICLES, AIR)
        }
        val parsed = raw.split(',', ';', '|')
            .map { it.trim() }
            .filter { it in GROUPS }
            .toSet()
        return parsed.ifEmpty { GROUPS.toSet() }
    }

    fun encode(groups: Set<String>): String {
        val clean = groups.filter { it in GROUPS }.toSet()
        if (clean.isEmpty() || clean.containsAll(GROUPS)) return ALL
        return GROUPS.filter { it in clean }.joinToString(",")
    }

    fun sanitize(stored: String?): String = encode(parse(stored))

    fun toggle(stored: String?, group: String): String {
        if (group !in GROUPS) return sanitize(stored)
        val current = parse(stored).toMutableSet()
        if (group in current) current.remove(group) else current.add(group)
        return encode(current)
    }

    fun matches(englishLabel: String?, stored: String?): Boolean {
        val group = groupFor(englishLabel) ?: return OTHER in parse(stored)
        return group in parse(stored)
    }

    fun groupName(group: String, dutch: Boolean): String = when (group) {
        PEOPLE -> if (dutch) "Personen" else "People"
        VEHICLES -> if (dutch) "Voertuigen" else "Vehicles"
        AIR -> if (dutch) "Lucht en water" else "Air & water"
        ANIMALS -> if (dutch) "Dieren" else "Animals"
        STREET -> if (dutch) "Straat" else "Street"
        SPORT -> "Sport"
        BELONGINGS -> if (dutch) "Spullen" else "Belongings"
        OTHER -> if (dutch) "Overig" else "Other"
        else -> if (dutch) "Alles" else "All"
    }

    fun summary(stored: String?, dutch: Boolean): String {
        val selected = parse(stored)
        if (selected.containsAll(GROUPS)) return if (dutch) "Alles" else "All"
        if (selected.size == 1) return groupName(selected.first(), dutch)
        return if (dutch) "${selected.size} categorieën" else "${selected.size} categories"
    }
}
