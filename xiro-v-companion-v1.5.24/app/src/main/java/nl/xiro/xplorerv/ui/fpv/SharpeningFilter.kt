package nl.xiro.xplorerv.ui.fpv

import android.graphics.ColorMatrix as AndroidColorMatrix
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix

enum class SharpeningLevel(val storageValue: String) {
    OFF("off"),
    LOW("low"),
    MEDIUM("medium");

    companion object {
        fun fromStorage(value: String?): SharpeningLevel =
            entries.firstOrNull { it.storageValue.equals(value, ignoreCase = true) } ?: OFF
    }
}

/**
 * GPU contrast/edge-ish preview filter. This is sharpening, not extra resolution.
 */
object SharpeningFilter {
    fun contrast(level: SharpeningLevel): Float? = when (level) {
        SharpeningLevel.OFF -> null
        SharpeningLevel.LOW -> 1.08f
        SharpeningLevel.MEDIUM -> 1.18f
    }

    fun colorFilter(level: SharpeningLevel): ColorFilter? {
        val contrast = contrast(level) ?: return null
        val translate = (1f - contrast) * 128f
        val matrix = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        return ColorFilter.colorMatrix(matrix)
    }

    fun androidColorMatrix(level: SharpeningLevel): AndroidColorMatrix? {
        val contrast = contrast(level) ?: return null
        val translate = (1f - contrast) * 128f
        return AndroidColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
    }
}
