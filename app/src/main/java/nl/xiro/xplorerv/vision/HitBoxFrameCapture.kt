package nl.xiro.xplorerv.vision

import android.graphics.Bitmap
import android.view.TextureView

data class HitBoxCapturedFrame(
    val bitmap: Bitmap,
    val ownedCopy: Boolean,
)

sealed class HitBoxCaptureResult {
    data class Ok(val frame: HitBoxCapturedFrame) : HitBoxCaptureResult()
    data class NoFrame(val reason: String) : HitBoxCaptureResult()
    data class Failed(val error: Throwable) : HitBoxCaptureResult()
}

object HitBoxFramePrep {
    fun ensureArgb8888(bitmap: Bitmap): Bitmap {
        if (bitmap.isRecycled) error("Bitmap is recycled")
        if (bitmap.config == Bitmap.Config.ARGB_8888) return bitmap
        return bitmap.copy(Bitmap.Config.ARGB_8888, false)
            ?: error("ARGB_8888 copy failed from ${bitmap.config}")
    }

    fun isBlank(bitmap: Bitmap): Boolean {
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return true
        val stepX = (bitmap.width / 8).coerceAtLeast(1)
        val stepY = (bitmap.height / 8).coerceAtLeast(1)
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                if ((bitmap.getPixel(x, y) and 0x00FFFFFF) != 0) return false
                x += stepX
            }
            y += stepY
        }
        return true
    }
}

/**
 * Reuses one ARGB_8888 bitmap sized from the live VideoSize.
 * Reallocates only when the computed target size changes.
 */
class HitBoxFrameCapture {
    private var reusable: Bitmap? = null
    var width: Int = 0
        private set
    var height: Int = 0
        private set
    var allocations: Int = 0
        private set

    fun ensure(targetW: Int, targetH: Int): Bitmap {
        val current = reusable
        if (current != null &&
            !current.isRecycled &&
            width == targetW &&
            height == targetH &&
            current.config == Bitmap.Config.ARGB_8888
        ) {
            return current
        }
        current?.recycle()
        val created = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        reusable = created
        width = targetW
        height = targetH
        allocations += 1
        return created
    }

    fun capture(
        view: TextureView?,
        videoWidth: Int?,
        videoHeight: Int?,
    ): HitBoxCaptureResult {
        if (view == null || !view.isAvailable || view.width <= 0 || view.height <= 0) {
            return HitBoxCaptureResult.NoFrame("TextureView niet beschikbaar")
        }
        val (targetW, targetH) = HitBoxCaptureSize.target(videoWidth, videoHeight)
        return try {
            val dest = ensure(targetW, targetH)
            val copied = view.getBitmap(dest)
                ?: return HitBoxCaptureResult.NoFrame("getBitmap gaf null")
            if (copied.width <= 0 || copied.height <= 0) {
                return HitBoxCaptureResult.NoFrame("leeg frame ${copied.width}×${copied.height}")
            }
            val argb = HitBoxFramePrep.ensureArgb8888(copied)
            if (HitBoxFramePrep.isBlank(argb)) {
                if (argb !== copied && argb !== dest && !argb.isRecycled) argb.recycle()
                return HitBoxCaptureResult.NoFrame("blank/black frame")
            }
            HitBoxCaptureResult.Ok(
                HitBoxCapturedFrame(
                    bitmap = argb,
                    ownedCopy = argb !== dest && argb !== copied,
                ),
            )
        } catch (t: Throwable) {
            HitBoxCaptureResult.Failed(t)
        }
    }

    fun releaseOwned(frame: HitBoxCapturedFrame) {
        if (frame.ownedCopy && !frame.bitmap.isRecycled) {
            frame.bitmap.recycle()
        }
    }

    fun release() {
        reusable?.recycle()
        reusable = null
        width = 0
        height = 0
    }
}
