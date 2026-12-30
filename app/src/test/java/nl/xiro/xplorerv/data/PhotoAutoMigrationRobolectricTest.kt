package nl.xiro.xplorerv.data

import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import nl.xiro.xplorerv.XiroApp
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = XiroApp::class)
class PhotoAutoMigrationRobolectricTest {
    @Test
    fun defaultStaysOffAndMigrateIsIdempotentAfterExplicitChoice() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<XiroApp>()
        val repo = app.settingsRepository
        assertFalse(AppSettings.defaults().photoAutoModeSwitch)
        repo.save(AppSettings.defaults())
        repo.migratePhotoAutoSwitchV1521()
        assertFalse(repo.settings.first().photoAutoModeSwitch)

        repo.update { it.copy(photoAutoModeSwitch = true) }
        repo.migratePhotoAutoSwitchV1521()
        assertTrue(
            "a later explicit enable must survive a second migrate call",
            repo.settings.first().photoAutoModeSwitch,
        )

        val reset = ImageDefaultsReset.apply(repo.settings.first())
        assertFalse(reset.photoAutoModeSwitch)
        repo.save(reset)
        assertFalse(repo.settings.first().photoAutoModeSwitch)
    }
}
