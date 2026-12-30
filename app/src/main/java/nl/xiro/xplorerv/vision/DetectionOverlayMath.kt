package nl.xiro.xplorerv.vision

data class DetectionBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val labelNl: String,
    val score: Float,
    val englishLabel: String = "",
    val alpha: Float = 1f,
    val held: Boolean = false,
    val trackId: Int = 0,
)

data class MappedBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val label: String,
)

data class LabelPlacement(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
) {
    val left: Float get() = x
    val top: Float get() = y
    val right: Float get() = x + width
    val bottom: Float get() = y + height
}

object DetectionOverlayMath {
    fun normalize(
        leftPx: Float,
        topPx: Float,
        rightPx: Float,
        bottomPx: Float,
        imageWidth: Int,
        imageHeight: Int,
        englishLabel: String?,
        score: Float,
        dutch: Boolean = nl.xiro.xplorerv.data.UiLanguage.dutch,
    ): DetectionBox? {
        if (imageWidth <= 0 || imageHeight <= 0) return null
        val left = (leftPx / imageWidth).coerceIn(0f, 1f)
        val top = (topPx / imageHeight).coerceIn(0f, 1f)
        val right = (rightPx / imageWidth).coerceIn(0f, 1f)
        val bottom = (bottomPx / imageHeight).coerceIn(0f, 1f)
        if (right <= left || bottom <= top) return null
        return DetectionBox(
            left,
            top,
            right,
            bottom,
            DutchCocoLabels.label(englishLabel, dutch),
            score,
            englishLabel?.trim()?.lowercase().orEmpty(),
        )
    }

    fun mapToView(box: DetectionBox, viewWidth: Float, viewHeight: Float): MappedBox {
        return mapToFittedRect(box, 0f, 0f, viewWidth, viewHeight)
    }

    fun mapToFittedRect(
        box: DetectionBox,
        videoLeft: Float,
        videoTop: Float,
        videoWidth: Float,
        videoHeight: Float,
    ): MappedBox {
        return MappedBox(
            left = videoLeft + box.left * videoWidth,
            top = videoTop + box.top * videoHeight,
            right = videoLeft + box.right * videoWidth,
            bottom = videoTop + box.bottom * videoHeight,
            label = DutchCocoLabels.overlayLabel(box.labelNl, box.score).let {
                // labelNl is already Dutch; overlayLabel would translate again if English.
                "${box.labelNl} ${(box.score.coerceIn(0f, 1f) * 100f).toInt()}%"
            },
        )
    }

    fun placeLabel(
        boxLeft: Float,
        boxTop: Float,
        boxRight: Float,
        boxBottom: Float,
        labelWidth: Float,
        labelHeight: Float,
        viewWidth: Float,
        viewHeight: Float,
        topSafe: Float,
        bottomSafe: Float,
        sidePad: Float = 4f,
    ): LabelPlacement {
        val width = labelWidth.coerceAtLeast(1f)
        val height = labelHeight.coerceAtLeast(1f)
        val maxX = (viewWidth - width - sidePad).coerceAtLeast(sidePad)
        val x = boxLeft.coerceIn(sidePad, maxX)
        val minY = topSafe.coerceAtLeast(0f)
        val maxY = (viewHeight - bottomSafe - height).coerceAtLeast(minY)
        val above = boxTop - height - 2f
        val insideBelowTop = boxTop + 2f
        val y = when {
            boxTop <= topSafe + height + 2f -> insideBelowTop
            above >= minY -> above
            else -> insideBelowTop
        }.coerceIn(minY, maxY)
        return LabelPlacement(x = x, y = y, width = width, height = height)
    }

    fun overlaps(
        aLeft: Float,
        aTop: Float,
        aRight: Float,
        aBottom: Float,
        bLeft: Float,
        bTop: Float,
        bRight: Float,
        bBottom: Float,
    ): Boolean {
        return aLeft < bRight && aRight > bLeft && aTop < bBottom && aBottom > bTop
    }
}
