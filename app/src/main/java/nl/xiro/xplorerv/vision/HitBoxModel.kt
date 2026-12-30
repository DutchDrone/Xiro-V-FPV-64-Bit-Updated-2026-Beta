package nl.xiro.xplorerv.vision

enum class HitBoxModel(
    val storageValue: String,
    val assetName: String,
    val inputSize: Int,
    val sizeLabel: String,
    val typicalMs: Int,
    val cocoAp: String,
) {
    LITE0(
        storageValue = "lite0",
        assetName = "efficientdet_lite0_int8.tflite",
        inputSize = 320,
        sizeLabel = "4.4 MB",
        typicalMs = 37,
        cocoAp = "25.7%",
    ),
    LITE2(
        storageValue = "lite2",
        assetName = "efficientdet_lite2_int8.tflite",
        inputSize = 448,
        sizeLabel = "7.5 MB",
        typicalMs = 71,
        cocoAp = "34%",
    );

    fun chipName(dutch: Boolean): String = when (this) {
        LITE0 -> if (dutch) "Snel (Lite0)" else "Fast (Lite0)"
        LITE2 -> if (dutch) "Scherp (Lite2)" else "Sharp (Lite2)"
    }

    fun detail(dutch: Boolean): String = when (this) {
        LITE0 -> if (dutch) {
            "$sizeLabel · ${inputSize}×${inputSize} · ~${typicalMs} ms · lager accu-/CPU-verbruik"
        } else {
            "$sizeLabel · ${inputSize}×${inputSize} · ~${typicalMs} ms · lower battery/CPU use"
        }
        LITE2 -> if (dutch) {
            "$sizeLabel · ${inputSize}×${inputSize} · ~${typicalMs} ms · veel scherper voor kleine/verre objecten ($cocoAp vs ${LITE0.cocoAp} AP)"
        } else {
            "$sizeLabel · ${inputSize}×${inputSize} · ~${typicalMs} ms · sharper on small/distant objects ($cocoAp vs ${LITE0.cocoAp} AP)"
        }
    }

    companion object {
        const val DEFAULT = "lite0"
        val ALL = entries.toList()

        fun fromStorage(value: String?): HitBoxModel =
            entries.firstOrNull { it.storageValue.equals(value, ignoreCase = true) } ?: LITE0
    }
}

data class HitBoxHotSwapPlan(
    val closeOld: Boolean,
    val resetTracker: Boolean,
    val assetName: String,
)

object HitBoxHotSwap {
    fun plan(loadedAsset: String?, next: HitBoxModel): HitBoxHotSwapPlan {
        val changed = loadedAsset != next.assetName
        return HitBoxHotSwapPlan(
            closeOld = changed && loadedAsset != null,
            resetTracker = changed,
            assetName = next.assetName,
        )
    }
}
