package nl.xiro.xplorerv.ui.fpv

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import nl.xiro.xplorerv.vision.DetectionBox
import nl.xiro.xplorerv.vision.DetectionOverlayMath
import nl.xiro.xplorerv.vision.HitBoxSettings

@Composable
fun DetectionOverlay(
    boxes: List<DetectionBox>,
    topInsetPx: Float = 0f,
    bottomInsetPx: Float = 0f,
    colorArgb: Long = HitBoxSettings.colorArgb(HitBoxSettings.COLOR_GREEN),
    boxStyle: String = HitBoxSettings.STYLE_FULL,
    strokeDp: Float = HitBoxSettings.strokeDp(HitBoxSettings.STROKE_NORMAL),
    labelMode: String = HitBoxSettings.LABEL_NAME_PCT,
    centerDot: Boolean = false,
    highlighted: DetectionBox? = null,
    videoLeft: Float = 0f,
    videoTop: Float = 0f,
    videoWidth: Float = 0f,
    videoHeight: Float = 0f,
) {
    if (boxes.isEmpty()) return
    val accent = Color(colorArgb)
    val labelPaint = remember {
        android.graphics.Paint().apply {
            color = android.graphics.Color.WHITE
            isAntiAlias = true
        }
    }
    Canvas(
        Modifier
            .fillMaxSize()
            .testTag("fpv-detect-overlay"),
    ) {
        val stroke = strokeDp.dp.toPx()
        labelPaint.textSize = 11.dp.toPx()
        val paint = labelPaint
        val labelHeight = paint.textSize + 4.dp.toPx()
        val fitW = if (videoWidth > 0f) videoWidth else size.width
        val fitH = if (videoHeight > 0f) videoHeight else size.height
        boxes.forEach { box ->
            val mapped = DetectionOverlayMath.mapToFittedRect(box, videoLeft, videoTop, fitW, fitH)
            val selected = HitBoxSettings.isHighlighted(box, highlighted)
            val drawStroke = if (selected) stroke * 1.7f else stroke
            val boxColor = accent.copy(alpha = box.alpha.coerceIn(0.25f, 1f))
            if (boxStyle == HitBoxSettings.STYLE_CORNERS) {
                drawCornerBrackets(mapped.left, mapped.top, mapped.right, mapped.bottom, boxColor, drawStroke)
            } else {
                drawRect(
                    color = boxColor,
                    topLeft = Offset(mapped.left, mapped.top),
                    size = Size(mapped.right - mapped.left, mapped.bottom - mapped.top),
                    style = Stroke(width = drawStroke),
                )
            }
            val cx = (mapped.left + mapped.right) / 2f
            val cy = (mapped.top + mapped.bottom) / 2f
            if (centerDot || selected) {
                drawCircle(color = boxColor, radius = 3.dp.toPx(), center = Offset(cx, cy))
            }
            if (selected) {
                val arm = 8.dp.toPx()
                drawLine(boxColor, Offset(cx - arm, cy), Offset(cx + arm, cy), 1.5.dp.toPx())
                drawLine(boxColor, Offset(cx, cy - arm), Offset(cx, cy + arm), 1.5.dp.toPx())
            }
            val label = HitBoxSettings.overlayLabel(box, labelMode) ?: return@forEach
            val labelWidth = paint.measureText(label)
            val placed = DetectionOverlayMath.placeLabel(
                boxLeft = mapped.left,
                boxTop = mapped.top,
                boxRight = mapped.right,
                boxBottom = mapped.bottom,
                labelWidth = labelWidth,
                labelHeight = labelHeight,
                viewWidth = size.width,
                viewHeight = size.height,
                topSafe = topInsetPx,
                bottomSafe = bottomInsetPx,
            )
            drawContext.canvas.nativeCanvas.drawText(
                label,
                placed.x,
                placed.y + paint.textSize,
                paint,
            )
        }
    }
}

private fun DrawScope.drawCornerBrackets(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    color: Color,
    stroke: Float,
) {
    val arm = ((right - left).coerceAtMost(bottom - top) * 0.22f).coerceIn(10.dp.toPx(), 28.dp.toPx())
    drawLine(color, Offset(left, top), Offset(left + arm, top), stroke)
    drawLine(color, Offset(left, top), Offset(left, top + arm), stroke)
    drawLine(color, Offset(right, top), Offset(right - arm, top), stroke)
    drawLine(color, Offset(right, top), Offset(right, top + arm), stroke)
    drawLine(color, Offset(left, bottom), Offset(left + arm, bottom), stroke)
    drawLine(color, Offset(left, bottom), Offset(left, bottom - arm), stroke)
    drawLine(color, Offset(right, bottom), Offset(right - arm, bottom), stroke)
    drawLine(color, Offset(right, bottom), Offset(right, bottom - arm), stroke)
}
