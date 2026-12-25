package nl.xiro.xplorerv.data

/**
 * Process-wide language flag for formatters and interpreters that cannot
 * take Android resources (plain JUnit). LocaleController keeps this in sync.
 * Default Dutch keeps existing unit tests stable until a controller updates it.
 */
object UiLanguage {
    @Volatile
    var dutch: Boolean = true
}
