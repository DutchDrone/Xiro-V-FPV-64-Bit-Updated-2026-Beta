package nl.xiro.xplorerv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.xiro.xplorerv.ui.theme.Cyan
import nl.xiro.xplorerv.ui.theme.PanelAlt
import nl.xiro.xplorerv.ui.theme.TextMuted
import nl.xiro.xplorerv.ui.theme.TextPrimary

@Composable
fun OptionSectionHeader(title: String, tag: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = Cyan,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 2.dp)
            .testTag(tag),
    )
}

@Composable
fun OptionValuePill(value: String, tag: String) {
    Text(
        value,
        color = Cyan,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        modifier = Modifier
            .background(Cyan.copy(alpha = 0.16f), RoundedCornerShape(12.dp))
            .border(1.dp, Cyan.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
            .testTag(tag),
    )
}

@Composable
fun OptionValueRow(
    label: String,
    value: String,
    tag: String,
    onClick: (() -> Unit)? = null,
    info: SettingInfo? = null,
    syncBadge: String? = null,
    subtitle: String? = info?.line(),
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 8.dp)
            .testTag(tag),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, color = TextPrimary, fontSize = 16.sp, modifier = Modifier.weight(1f))
            if (info != null) {
                InfoIconButton(info, tag)
            }
            OptionValuePill(listOfNotNull(syncBadge, value).joinToString(" "), "$tag-value")
        }
        if (!subtitle.isNullOrBlank()) {
            Text(
                subtitle,
                color = TextMuted,
                fontSize = 12.sp,
                maxLines = 2,
                modifier = Modifier.testTag("$tag-subtitle"),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OptionChipRow(
    label: String,
    value: String,
    options: List<Pair<String, String>>,
    selectedId: String?,
    tag: String,
    onSelect: (String) -> Unit,
    info: SettingInfo? = null,
    syncBadge: String? = null,
    subtitle: String? = info?.line(),
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .testTag(tag),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, color = TextPrimary, fontSize = 16.sp, modifier = Modifier.weight(1f))
            if (info != null) {
                InfoIconButton(info, tag)
            }
            OptionValuePill(listOfNotNull(syncBadge, value).joinToString(" "), "$tag-value")
        }
        if (!subtitle.isNullOrBlank()) {
            Text(
                subtitle,
                color = TextMuted,
                fontSize = 12.sp,
                maxLines = 2,
                modifier = Modifier.testTag("$tag-subtitle"),
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (id, text) ->
                val selected = id == selectedId
                Text(
                    text = if (selected) "✓ $text" else text,
                    color = if (selected) Color(0xFF041018) else TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    modifier = Modifier
                        .background(if (selected) Cyan else PanelAlt, RoundedCornerShape(16.dp))
                        .border(1.dp, if (selected) Cyan else TextMuted.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                        .clickable { onSelect(id) }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                        .testTag("$tag-$id"),
                )
            }
        }
    }
}

@Composable
fun OptionSliderRow(
    label: String,
    value: String,
    sliderValue: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    tag: String,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: (() -> Unit)? = null,
    subtitle: String? = null,
    info: SettingInfo? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .testTag(tag),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, color = TextPrimary, fontSize = 16.sp, modifier = Modifier.weight(1f))
            if (info != null) {
                InfoIconButton(info, tag)
            }
            OptionValuePill(value, "$tag-value")
        }
        if (!subtitle.isNullOrBlank()) {
            Text(
                subtitle,
                color = TextMuted,
                fontSize = 12.sp,
                maxLines = 2,
                modifier = Modifier.testTag("$tag-subtitle"),
            )
        }
        Slider(
            value = sliderValue,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = valueRange,
            steps = steps,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("$tag-slider"),
        )
    }
}

@Composable
fun OptionNavRow(
    label: String,
    tag: String,
    onClick: () -> Unit,
    subtitle: String? = null,
    value: String? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp)
            .testTag(tag),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.titleMedium, color = TextPrimary, modifier = Modifier.weight(1f))
            if (!value.isNullOrBlank()) {
                OptionValuePill(value, "$tag-value")
            }
            Text("›", color = TextMuted, fontSize = 22.sp)
        }
        if (!subtitle.isNullOrBlank()) {
            Text(
                subtitle,
                color = TextMuted,
                fontSize = 12.sp,
                maxLines = 2,
                modifier = Modifier.testTag("$tag-subtitle"),
            )
        }
    }
}
