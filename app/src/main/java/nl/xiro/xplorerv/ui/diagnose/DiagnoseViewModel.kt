package nl.xiro.xplorerv.ui.diagnose

import android.app.Application
import androidx.annotation.OptIn
import androidx.lifecycle.AndroidViewModel
import androidx.media3.common.util.UnstableApi
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nl.xiro.xplorerv.XiroApp
import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.data.UiCopy
import nl.xiro.xplorerv.diag.DiagnosticBundle
import nl.xiro.xplorerv.diag.DiagnosticEntry
import nl.xiro.xplorerv.diag.DiagnosticReport
import nl.xiro.xplorerv.diag.FullDroneTest

data class DiagnoseUiState(
    val running: Boolean = false,
    val entries: List<DiagnosticEntry> = emptyList(),
    val rtspResponded: Boolean = false,
    val lastError: String? = null,
    val bundleText: String? = null,
    val bundleBusy: Boolean = false,
)

@OptIn(UnstableApi::class)
class DiagnoseViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as XiroApp
    private val tester = FullDroneTest(app.httpClient, app.networkManager, app.udp6800Listener)

    private val _state = MutableStateFlow(DiagnoseUiState())
    val state: StateFlow<DiagnoseUiState> = _state.asStateFlow()

    fun runFullTest(settings: AppSettings) {
        if (_state.value.running) return
        viewModelScope.launch {
            _state.value = DiagnoseUiState(running = true)
            try {
                val responded = withContext(Dispatchers.IO) {
                    app.networkManager.refresh()
                    tester.run(
                        settings,
                        app.networkManager.snapshot.value,
                        fpvActive = app.rtspSession.ui.value.running,
                        recording = app.recordingActive.get(),
                        recordTransitioning = app.cameraHttpGate.isRecordTransitioning,
                        firstFrameRendered = app.rtspSession.ui.value.firstFrameRendered,
                    ) { entry ->
                        withContext(Dispatchers.Main) {
                            _state.value = _state.value.copy(entries = _state.value.entries + entry)
                        }
                    }
                }
                _state.value = _state.value.copy(running = false, rtspResponded = responded)
            } catch (e: Exception) {
                val entry = DiagnosticEntry(
                    System.currentTimeMillis(),
                    "FOUT",
                    UiCopy.t("Test afgebroken", "Test aborted"),
                    e.javaClass.simpleName + ": " + (e.message ?: UiCopy.t("onbekende fout", "unknown error")),
                )
                _state.value = _state.value.copy(
                    running = false,
                    lastError = entry.detail,
                    entries = _state.value.entries + entry,
                )
            }
        }
    }

    fun reportText(): String = DiagnosticReport.render(_state.value.entries)

    fun exportBundle(settings: AppSettings, gpsRedacted: Boolean = true) {
        if (_state.value.bundleBusy) return
        viewModelScope.launch {
            _state.value = _state.value.copy(bundleBusy = true)
            val text = withContext(Dispatchers.IO) {
                runCatching { DiagnosticBundle.collect(app, settings, gpsRedacted = gpsRedacted) }
                    .getOrElse { error ->
                        "=== Crashlog ===\n" +
                            (nl.xiro.xplorerv.diag.CrashLogStore.readSanitized(app) ?: UiCopy.t("Geen crashlog.", "No crash log.")) +
                            "\n\nbundleError=${error.javaClass.name}: ${error.message ?: "—"}"
                    }
            }
            _state.value = _state.value.copy(bundleBusy = false, bundleText = text)
        }
    }

    fun clear() {
        if (!_state.value.running) {
            _state.value = DiagnoseUiState()
        }
    }
}
