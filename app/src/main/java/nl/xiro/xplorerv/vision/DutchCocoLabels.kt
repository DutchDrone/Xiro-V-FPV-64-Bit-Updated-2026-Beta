package nl.xiro.xplorerv.vision

object DutchCocoLabels {
    private val DUTCH = mapOf(
        "person" to "persoon",
        "bicycle" to "fiets",
        "car" to "auto",
        "motorcycle" to "motor",
        "airplane" to "vliegtuig",
        "bus" to "bus",
        "train" to "trein",
        "truck" to "vrachtwagen",
        "boat" to "boot",
        "traffic light" to "verkeerslicht",
        "fire hydrant" to "brandkraan",
        "stop sign" to "stopbord",
        "parking meter" to "parkeermeter",
        "bench" to "bankje",
        "bird" to "vogel",
        "cat" to "kat",
        "dog" to "hond",
        "horse" to "paard",
        "sheep" to "schaap",
        "cow" to "koe",
        "elephant" to "olifant",
        "bear" to "beer",
        "zebra" to "zebra",
        "giraffe" to "giraffe",
        "backpack" to "rugzak",
        "umbrella" to "paraplu",
        "handbag" to "handtas",
        "tie" to "stropdas",
        "suitcase" to "koffer",
        "frisbee" to "frisbee",
        "skis" to "ski's",
        "snowboard" to "snowboard",
        "sports ball" to "bal",
        "kite" to "vlieger",
        "baseball bat" to "honkbalknuppel",
        "baseball glove" to "honkbalhandschoen",
        "skateboard" to "skateboard",
        "surfboard" to "surfplank",
        "tennis racket" to "tennisracket",
        "bottle" to "fles",
        "wine glass" to "wijnglas",
        "cup" to "beker",
        "fork" to "vork",
        "knife" to "mes",
        "spoon" to "lepel",
        "bowl" to "kom",
        "banana" to "banaan",
        "apple" to "appel",
        "sandwich" to "sandwich",
        "orange" to "sinaasappel",
        "broccoli" to "broccoli",
        "carrot" to "wortel",
        "hot dog" to "hotdog",
        "pizza" to "pizza",
        "donut" to "donut",
        "cake" to "taart",
        "chair" to "stoel",
        "couch" to "bank",
        "potted plant" to "plant",
        "bed" to "bed",
        "dining table" to "tafel",
        "toilet" to "toilet",
        "tv" to "tv",
        "laptop" to "laptop",
        "mouse" to "muis",
        "remote" to "afstandsbediening",
        "keyboard" to "toetsenbord",
        "cell phone" to "telefoon",
        "microwave" to "magnetron",
        "oven" to "oven",
        "toaster" to "broodrooster",
        "sink" to "gootsteen",
        "refrigerator" to "koelkast",
        "book" to "boek",
        "clock" to "klok",
        "vase" to "vaas",
        "scissors" to "schaar",
        "teddy bear" to "teddybeer",
        "hair drier" to "föhn",
        "toothbrush" to "tandenborstel",
    )

    private val ENGLISH = HitBoxCategories.MODEL_LABELS.associateWith { it }

    fun dutch(english: String?): String = label(english, dutch = true)

    fun english(raw: String?): String {
        val key = canonical(raw)
        if (key.isEmpty()) return "object"
        return ENGLISH[key] ?: key
    }

    fun label(english: String?, dutch: Boolean = nl.xiro.xplorerv.data.UiLanguage.dutch): String {
        val key = canonical(english)
        if (key.isEmpty()) return "object"
        return if (dutch) DUTCH[key] ?: key else ENGLISH[key] ?: key
    }

    fun overlayLabel(english: String?, score: Float, dutch: Boolean = nl.xiro.xplorerv.data.UiLanguage.dutch): String {
        val pct = (score.coerceIn(0f, 1f) * 100f).toInt()
        return "${label(english, dutch)} $pct%"
    }

    fun canonical(raw: String?): String {
        val key = raw?.trim()?.lowercase().orEmpty()
        if (key.isEmpty()) return ""
        DUTCH.entries.firstOrNull { it.value == key }?.let { return it.key }
        return key
    }

    fun dutchNames(): Map<String, String> = DUTCH
}
