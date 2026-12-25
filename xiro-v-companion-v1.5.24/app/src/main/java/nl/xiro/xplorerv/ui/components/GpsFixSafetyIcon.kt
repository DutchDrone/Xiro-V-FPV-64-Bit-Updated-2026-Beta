package nl.xiro.xplorerv.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import nl.xiro.xplorerv.R

val GpsSafeGreen = Color(0xFF4CAF50)
val GpsUnsafeRed = Color(0xFFEF5350)

@Composable
fun GpsFixSafetyIcon(
    safe: Boolean,
    tag: String,
    size: Dp = 12.dp,
) {
    Icon(
        painter = painterResource(if (safe) R.drawable.ic_thumb_up else R.drawable.ic_close),
        contentDescription = stringResource(if (safe) R.string.gps_safe else R.string.gps_unsafe),
        tint = if (safe) GpsSafeGreen else GpsUnsafeRed,
        modifier = Modifier
            .size(size)
            .testTag(tag),
    )
}
