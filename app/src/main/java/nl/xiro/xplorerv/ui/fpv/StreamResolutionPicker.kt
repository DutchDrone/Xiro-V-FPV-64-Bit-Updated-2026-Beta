package nl.xiro.xplorerv.ui.fpv

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.xiro.xplorerv.data.UiCopy
import nl.xiro.xplorerv.data.UiLanguage
import nl.xiro.xplorerv.net.AdaptiveRung
import nl.xiro.xplorerv.net.SettingValueFormat
import nl.xiro.xplorerv.net.StreamQuickPresets
import nl.xiro.xplorerv.ui.theme.OkGreen
import nl.xiro.xplorerv.ui.theme.TextMuted
import nl.xiro.xplorerv.ui.theme.TextPrimary

fun streamChipLabel(
    presetId: String,
    dutch: Boolean = UiLanguage.dutch,
    spsWidth: Int? = null,
    spsHeight: Int? = null,
    liveSizePar: String? = null,
    liveBitrateKbps: String? = null,
    measuredBitrateBps: Int? = null,
    adaptiveSteppedDown: Boolean = false,
): String {
    val name = when (presetId) {
        "auto" -> if (dutch) "Auto" else "Auto"
        "range" -> if (dutch) "Bereik" else "Range"
        "sharp" -> if (dutch) "Scherp" else "Sharp"
        else -> if (dutch) "Gebalanceerd" else "Balanced"
    }
    val sps = if (spsWidth != null && spsHeight != null && spsWidth > 0 && spsHeight > 0) {
        "${spsWidth}×${spsHeight}"
    } else {
        null
    }
    val lowered = adaptiveSteppedDown && presetId == "auto"
    val head = if (lowered && sps != null) {
        if (dutch) "Auto: $sps (verlaagd)" else "Auto: $sps (lowered)"
    } else {
        name
    }
    val spsPart = if (!lowered && sps != null) " · $sps" else ""
    val par = liveSizePar?.let { " · 2010=$it" }.orEmpty()
    val declared = liveBitrateKbps?.let { " · 2014=$it" }.orEmpty()
    val measured = measuredBitrateBps?.takeIf { it > 0 }?.let { bps ->
        val mbps = bps / 1_000_000.0
        " · ${"%.1f".format(java.util.Locale.US, mbps)} Mbps"
    }.orEmpty()
    return "Stream · $head$spsPart$par$declared$measured"
}

@Composable
fun StreamResolutionChip(
    presetId: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    spsWidth: Int? = null,
    spsHeight: Int? = null,
    liveSizePar: String? = null,
    liveBitrateKbps: String? = null,
    measuredBitrateBps: Int? = null,
    adaptiveSteppedDown: Boolean = false,
) {
    Text(
        streamChipLabel(
            presetId,
            spsWidth = spsWidth,
            spsHeight = spsHeight,
            liveSizePar = liveSizePar,
            liveBitrateKbps = liveBitrateKbps,
            measuredBitrateBps = measuredBitrateBps,
            adaptiveSteppedDown = adaptiveSteppedDown,
        ),
        color = if (enabled) OkGreen else TextMuted,
        fontSize = 11.sp,
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.50f), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag("fpv-stream-chip"),
    )
}

@Composable
fun StreamResolutionSheet(
    selectedId: String,
    autoRung: AdaptiveRung = AdaptiveRung.BALANCED,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val dutch = UiLanguage.dutch
    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("fpv-stream-sheet"),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.45f))
                .clickable(onClick = onDismiss),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color(0xFF151A22), RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                .clickable(onClick = {})
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                UiCopy.t("Streamresolutie", "Stream resolution"),
                color = TextPrimary,
                fontSize = 18.sp,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                UiCopy.t("Lager = stabieler op afstand", "Lower = more stable at range"),
                color = TextMuted,
                fontSize = 13.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("fpv-stream-hint"),
            )
            val options = listOf("auto") + StreamQuickPresets.ALL.map { it.id }
            options.forEach { id ->
                val selected = id == selectedId
                Text(
                    (if (selected) "✓ " else "") + SettingValueFormat.streamPreset(id, autoRung, dutch),
                    color = if (selected) OkGreen else TextPrimary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelect(id) }
                        .padding(vertical = 6.dp)
                        .testTag("fpv-stream-option-$id"),
                )
            }
            Text(
                UiCopy.t(
                    "Bereik 188 KB/s, Gebalanceerd 375 KB/s, Scherp 563 KB/s. 2010=0 is 1280×720 en 2010=3 is 640×360. 2010=2 is onbevestigd en valt terug naar 2010=0. Wisselen gebruikt cmd=2015 stop/start en heropent RTSP.",
                    "Range 188 KB/s, Balanced 375 KB/s, Sharp 563 KB/s. 2010=0 is 1280×720 and 2010=3 is 640×360. 2010=2 is unconfirmed and falls back to 2010=0. Switching uses cmd=2015 stop/start and reopens RTSP.",
                ),
                color = TextMuted,
                fontSize = 12.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp)
                    .testTag("fpv-stream-footer"),
            )
        }
    }
}
