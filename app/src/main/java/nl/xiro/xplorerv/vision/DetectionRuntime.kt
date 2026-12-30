package nl.xiro.xplorerv.vision

import android.content.Context
import android.graphics.Bitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * Detection stays idle until the user turns it on AND a video frame exists.
 * Init and inference run on one background thread. Any Throwable disables detection
 * without writing the process crashlog or taking down FPV.
 */
object DetectionRuntime {
    private val dispatcher = ObjectDetectorEngine.executor.asCoroutineDispatcher()

    suspend fun create(
        context: Context,
        scoreThreshold: Float = 0.50f,
        maxResults: Int = 10,
        modelAsset: String = ObjectDetectorEngine.MODEL_ASSET,
    ): Result<ObjectDetectorEngine> = withContext(dispatcher) {
        try {
            ObjectDetectorEngine.tryCreate(context, scoreThreshold, maxResults, modelAsset).onFailure { error ->
                recordNonFatal("init", error)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (t: Throwable) {
            recordNonFatal("init", t)
            Result.failure(t)
        }
    }

    suspend fun hotSwap(
        context: Context,
        current: ObjectDetectorEngine?,
        scoreThreshold: Float,
        modelAsset: String,
        tracker: HitBoxTracker,
    ): Result<ObjectDetectorEngine> {
        current?.let { close(it) }
        tracker.reset()
        return create(context, scoreThreshold, maxResults = 10, modelAsset = modelAsset)
    }

    suspend fun detect(
        context: Context,
        engine: ObjectDetectorEngine,
        bitmap: Bitmap,
    ): Result<List<DetectionBox>> =
        withContext(dispatcher) {
            try {
                Result.success(engine.detect(bitmap))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (t: Throwable) {
                recordNonFatal("detect", t)
                Result.failure(t)
            }
        }

    suspend fun close(engine: ObjectDetectorEngine) = withContext(dispatcher) {
        runCatching { engine.close() }
    }

    private fun recordNonFatal(step: String, error: Throwable) {
        HitBoxRuntime.logError(step, error)
        HitBoxRuntimeStore.publish(
            kind = HitBoxRuntimeKind.ERROR,
            reason = HitBoxRuntime.userMessage(error, nl.xiro.xplorerv.data.UiLanguage.dutch),
            dutch = nl.xiro.xplorerv.data.UiLanguage.dutch,
        )
    }
}
