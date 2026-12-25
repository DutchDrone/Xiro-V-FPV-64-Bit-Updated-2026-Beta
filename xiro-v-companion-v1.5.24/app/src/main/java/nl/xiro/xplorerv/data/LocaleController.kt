package nl.xiro.xplorerv.data

import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import java.util.Locale

class LocaleController(private val appContext: Context) {
    @Volatile
    var language: AppLanguage = AppLanguage.SYSTEM
        private set

    fun update(language: AppLanguage) {
        this.language = language
        UiLanguage.dutch = isDutch()
    }

    fun resolvedLocale(): Locale = LocaleResolver.resolve(language, deviceLocale())

    fun isDutch(): Boolean = LocaleResolver.isDutch(language, deviceLocale())

    fun localizedContext(): Context {
        val locale = resolvedLocale()
        val config = Configuration(appContext.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return appContext.createConfigurationContext(config)
    }

    fun wrap(base: Context): Context = LocaleAwareContext(base, localizedContext())

    fun getString(id: Int): String = localizedContext().getString(id)

    fun getString(id: Int, vararg args: Any): String = localizedContext().getString(id, *args)

    private fun deviceLocale(): Locale {
        val locales = appContext.resources.configuration.locales
        return if (locales.isEmpty) Locale.getDefault() else locales[0]
    }
}

class LocaleAwareContext(
    base: Context,
    private val localized: Context,
) : ContextWrapper(base) {
    override fun getResources() = localized.resources
    override fun getAssets() = localized.assets
}
