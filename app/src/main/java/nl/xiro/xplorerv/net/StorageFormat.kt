package nl.xiro.xplorerv.net

import nl.xiro.xplorerv.data.UiLanguage
import java.util.Locale

object StorageFormat {
    fun decimalAndBinary(bytes: Long, dutch: Boolean = UiLanguage.dutch): String {
        val locale = if (dutch) Locale.forLanguageTag("nl-NL") else Locale.US
        val gb = bytes / 1_000_000_000.0
        val gib = bytes / (1024.0 * 1024.0 * 1024.0)
        return String.format(locale, "%.2f GB (%.2f GiB)", gb, gib)
    }
}
