package nl.xiro.xplorerv.data

import java.util.Locale

enum class AppLanguage(val storageValue: String) {
    SYSTEM("system"),
    DUTCH("nl"),
    ENGLISH("en");

    companion object {
        fun fromStorage(value: String?): AppLanguage =
            entries.firstOrNull { it.storageValue.equals(value, ignoreCase = true) } ?: SYSTEM
    }
}

object LocaleResolver {
    fun resolve(language: AppLanguage, device: Locale = Locale.getDefault()): Locale {
        return when (language) {
            AppLanguage.DUTCH -> Locale.forLanguageTag("nl")
            AppLanguage.ENGLISH -> Locale.ENGLISH
            AppLanguage.SYSTEM -> if (device.language.equals("nl", ignoreCase = true)) {
                Locale.forLanguageTag("nl")
            } else {
                Locale.ENGLISH
            }
        }
    }

    fun isDutch(language: AppLanguage, device: Locale = Locale.getDefault()): Boolean =
        resolve(language, device).language.equals("nl", ignoreCase = true)
}
