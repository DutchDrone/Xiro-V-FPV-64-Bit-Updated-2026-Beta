package nl.xiro.xplorerv.data

object UiCopy {
    fun t(dutch: String, english: String, isDutch: Boolean = UiLanguage.dutch): String =
        if (isDutch) dutch else english
}
