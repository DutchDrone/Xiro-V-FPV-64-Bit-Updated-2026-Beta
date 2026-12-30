package nl.xiro.xplorerv.vision

import android.content.Context
import android.graphics.Bitmap
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.objectdetector.ObjectDetector
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 100% offline EfficientDet-Lite0/Lite2 int8. Frames blijven in RAM.
 * Init and inference stay on one background thread. Failures never escape as Throwables.
 */
class ObjectDetectorEngine private constructor(
    private val detector: ObjectDetector,
) : AutoCloseable {
    fun detect(bitmap: Bitmap): List<DetectionBox> {
        val safe = HitBoxFramePrep.ensureArgb8888(bitmap)
        val image = BitmapImageBuilder(safe).build()
        try {
            val result = detector.detect(image)
            val width = safe.width
            val height = safe.height
            return result.detections().mapNotNull { detection ->
                val box = detection.boundingBox()
                val category = detection.categories().firstOrNull()
                DetectionOverlayMath.normalize(
                    leftPx = box.left,
                    topPx = box.top,
                    rightPx = box.right,
                    bottomPx = box.bottom,
                    imageWidth = width,
                    imageHeight = height,
                    englishLabel = category?.categoryName(),
                    score = category?.score() ?: 0f,
                )
            }
        } finally {
            runCatching { image.close() }
            if (safe !== bitmap && !safe.isRecycled) safe.recycle()
        }
    }

    override fun close() {
        runCatching { detector.close() }
    }

    companion object {
        const val MODEL_ASSET = "efficientdet_lite0_int8.tflite"
        const val MODEL_LICENSE = "Apache-2.0"
        val executor = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "xiro-object-detector").apply {
                isDaemon = true
                uncaughtExceptionHandler = Thread.UncaughtExceptionHandler { _, error ->
                    HitBoxRuntime.logError("uncaught", error)
                    HitBoxRuntimeStore.publish(
                        kind = HitBoxRuntimeKind.ERROR,
                        reason = HitBoxRuntime.userMessage(error, nl.xiro.xplorerv.data.UiLanguage.dutch),
                        dutch = nl.xiro.xplorerv.data.UiLanguage.dutch,
                    )
                }
            }
        }

        fun tryCreate(
            context: Context,
            scoreThreshold: Float = 0.50f,
            maxResults: Int = 10,
            modelAsset: String = MODEL_ASSET,
        ): Result<ObjectDetectorEngine> {
            return try {
                val options = ObjectDetector.ObjectDetectorOptions.builder()
                    .setBaseOptions(
                        BaseOptions.builder()
                            .setModelAssetPath(modelAsset)
                            .build(),
                    )
                    .setScoreThreshold(scoreThreshold.coerceIn(0.25f, 0.80f))
                    .setMaxResults(maxResults.coerceIn(3, 10))
                    .setRunningMode(RunningMode.IMAGE)
                    .build()
                // int8 EfficientDet-Lite0/Lite2 stay on the default CPU/XNNPACK path.
                // GPU delegate is intentionally unused: quantized models crash on many phones.
                Result.success(ObjectDetectorEngine(ObjectDetector.createFromOptions(context.applicationContext, options)))
            } catch (t: Throwable) {
                Result.failure(t)
            }
        }
    }
}

class DetectionSession {
    private val busy = AtomicBoolean(false)

    fun tryAcquire(): Boolean = busy.compareAndSet(false, true)

    fun release() {
        busy.set(false)
    }
}
