package nl.xiro.xplorerv.ui

import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import nl.xiro.xplorerv.XiroApp
import nl.xiro.xplorerv.data.AppLanguage
import nl.xiro.xplorerv.data.AppSettings
import org.junit.rules.ExternalResource

/** Force Dutch before MainActivity composes, independent of leftover DataStore language. */
class DutchUiTestRule : ExternalResource() {
    override fun before() {
        runBlocking {
            val app = ApplicationProvider.getApplicationContext<XiroApp>()
            app.settingsRepository.save(
                AppSettings.defaults().copy(
                    language = AppLanguage.DUTCH,
                    appMode = nl.xiro.xplorerv.data.AppMode.ADVANCED,
                    hasChosenAppMode = true,
                ),
            )
            app.localeController.update(AppLanguage.DUTCH)
            app.sdDownloadActive.set(false)
            app.recordingActive.set(false)
            app.rtspSession.stopRelease()
            app.flightWifiLock.releaseAll()
            nl.xiro.xplorerv.diag.CrashLogStore.clear(app)
            nl.xiro.xplorerv.diag.CrashLogStore.markDialogSeen(app)
        }
    }
}
