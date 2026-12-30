package nl.xiro.xplorerv.vision

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import nl.xiro.xplorerv.telemetry.LinkEventLog

enum class HitBoxRuntimeKind {
    OFF,
    WAITING_VIDEO,
    LOADING_MODEL,
    ACTIVE_NO_FRAMES,
    ACTIVE,
    ERROR,
}

data class HitBoxRuntimeSnapshot(
    val kind: HitBoxRuntimeKind = HitBoxRuntimeKind.OFF,
    val count: Int = 0,
    val inferenceMs: Long = 0L,
    val fps: Float = 0f,
    val reason: String? = null,
    val chipLabel: String? = null,
    val previewLine: String = "Off",
)

object HitBoxRuntime {
    fun chipLabel(
        kind: HitBoxRuntimeKind,
        count: Int = 0,
        dutch: Boolean = nl.xiro.xplorerv.data.UiLanguage.dutch,
    ): String? = when (kind) {
        HitBoxRuntimeKind.OFF -> null
        HitBoxRuntimeKind.WAITING_VIDEO -> if (dutch) "HitBox · Wacht" else "HitBox · Wait"
        HitBoxRuntimeKind.LOADING_MODEL -> if (dutch) "Model laden…" else "Loading model…"
        HitBoxRuntimeKind.ACTIVE_NO_FRAMES -> if (dutch) "Geen beeldframe" else "No video frame"
        HitBoxRuntimeKind.ERROR -> if (dutch) "HitBox · Fout" else "HitBox · Error"
        HitBoxRuntimeKind.ACTIVE -> if (count > 0) "HitBox · $count" else "HitBox"
    }

    fun previewLine(
        snapshot: HitBoxRuntimeSnapshot,
        dutch: Boolean = nl.xiro.xplorerv.data.UiLanguage.dutch,
    ): String {
        val chip = snapshot.chipLabel ?: if (dutch) "Uit" else "Off"
        if (snapshot.kind != HitBoxRuntimeKind.ACTIVE && snapshot.kind != HitBoxRuntimeKind.ACTIVE_NO_FRAMES) {
            return if (snapshot.reason.isNullOrBlank()) chip else "$chip · ${snapshot.reason}"
        }
        val speed = if (snapshot.inferenceMs > 0L) {
            val fps = if (snapshot.fps > 0f) " · ${"%.0f".format(snapshot.fps)} fps" else ""
            "~${snapshot.inferenceMs} ms$fps"
        } else {
            null
        }
        return listOfNotNull(chip, speed).joinToString(" · ")
    }

    fun errorReason(error: Throwable): String {
        val message = error.message?.trim().orEmpty()
        return if (message.isEmpty()) error.javaClass.simpleName
        else "${error.javaClass.simpleName}: ${message.take(80)}"
    }

    fun userMessage(error: Throwable, dutch: Boolean = nl.xiro.xplorerv.data.UiLanguage.dutch): String {
        val kind = error.javaClass.simpleName.ifBlank { "Throwable" }
        return if (dutch) {
            "HitBox kon niet starten ($kind). Video blijft live."
        } else {
            "HitBox could not start ($kind). Video stays live."
        }
    }

    fun logError(step: String, error: Throwable) {
        LinkEventLog.record(
            "hitbox",
            "drop",
            "HitBox $step ${error.javaClass.name}: ${error.message ?: "—"}",
        )
    }

    fun logInfo(detail: String) {
        LinkEventLog.record("hitbox", "info", "HitBox $detail")
    }
}

object HitBoxRuntimeStore {
    private val _snapshot = MutableStateFlow(HitBoxRuntimeSnapshot())
    val snapshot: StateFlow<HitBoxRuntimeSnapshot> = _snapshot.asStateFlow()

    fun publish(
        snapshot: HitBoxRuntimeSnapshot,
        dutch: Boolean = nl.xiro.xplorerv.data.UiLanguage.dutch,
    ) {
        _snapshot.value = snapshot.copy(
            previewLine = HitBoxRuntime.previewLine(snapshot, dutch),
        )
    }

    fun publish(
        kind: HitBoxRuntimeKind,
        count: Int = 0,
        inferenceMs: Long = 0L,
        fps: Float = 0f,
        reason: String? = null,
        dutch: Boolean = nl.xiro.xplorerv.data.UiLanguage.dutch,
    ) {
        val chip = HitBoxRuntime.chipLabel(kind, count, dutch)
        publish(
            HitBoxRuntimeSnapshot(
                kind = kind,
                count = count,
                inferenceMs = inferenceMs,
                fps = fps,
                reason = reason,
                chipLabel = chip,
            ),
            dutch = dutch,
        )
    }

    fun reset() {
        val dutch = nl.xiro.xplorerv.data.UiLanguage.dutch
        _snapshot.value = HitBoxRuntimeSnapshot(previewLine = if (dutch) "Uit" else "Off")
    }
}
