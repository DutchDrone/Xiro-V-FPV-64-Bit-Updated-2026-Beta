package nl.xiro.xplorerv.ui.meer

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.xiro.xplorerv.R
import nl.xiro.xplorerv.data.AppSettings
import nl.xiro.xplorerv.data.UiLanguage
import nl.xiro.xplorerv.net.SettingValueFormat
import nl.xiro.xplorerv.ui.AppViewModel
import nl.xiro.xplorerv.ui.components.BigOutlinedButton
import nl.xiro.xplorerv.ui.components.InfoIconButton
import nl.xiro.xplorerv.ui.components.OptionChipRow
import nl.xiro.xplorerv.ui.components.SettingInfo
import nl.xiro.xplorerv.ui.components.SettingInfos
import nl.xiro.xplorerv.ui.theme.Cyan
import nl.xiro.xplorerv.ui.theme.PanelAlt
import nl.xiro.xplorerv.ui.theme.TextMuted
import nl.xiro.xplorerv.ui.theme.TextPrimary
import nl.xiro.xplorerv.vision.HitBoxModel
import nl.xiro.xplorerv.vision.HitBoxSettings

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HitBoxSettingsScreen(
    settings: AppSettings,
    onBack: () -> Unit,
    appViewModel: AppViewModel,
) {
    BackHandler(onBack = onBack)
    val dutch = UiLanguage.dutch
    val on = stringResource(R.string.value_on)
    val off = stringResource(R.string.value_off)
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .padding(16.dp)
            .testTag("hitbox-settings"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "back") {
            BigOutlinedButton(stringResource(R.string.system_info_back), onBack, modifier = Modifier.testTag("hitbox-settings-back"))
        }
        item(key = "title") {
            Text(stringResource(R.string.hitbox_settings), style = MaterialTheme.typography.headlineMedium)
        }
        item(key = "preview") {
            Text(stringResource(R.string.hitbox_preview), color = TextMuted, fontSize = 13.sp)
            HitBoxPreviewCard(settings)
        }
        item(key = "color") {
            ColorChipRow(
                label = stringResource(R.string.hitbox_color),
                value = HitBoxSettings.colorName(settings.hitBoxColor, dutch),
                selectedId = settings.hitBoxColor,
                tag = "hitbox-color",
                info = SettingInfos.hitBoxColor(dutch),
                dutch = dutch,
                onSelect = { id -> appViewModel.updateSettings { it.copy(hitBoxColor = id) } },
            )
        }
        item(key = "style") {
            OptionChipRow(
                label = stringResource(R.string.hitbox_style),
                value = HitBoxSettings.styleName(settings.hitBoxBoxStyle, dutch),
                options = HitBoxSettings.STYLES.map { it to HitBoxSettings.styleName(it, dutch) },
                selectedId = settings.hitBoxBoxStyle,
                tag = "hitbox-style",
                info = SettingInfos.hitBoxStyle(dutch),
                onSelect = { id -> appViewModel.updateSettings { it.copy(hitBoxBoxStyle = id) } },
            )
        }
        item(key = "stroke") {
            OptionChipRow(
                label = stringResource(R.string.hitbox_stroke),
                value = HitBoxSettings.strokeName(settings.hitBoxStroke, dutch),
                options = HitBoxSettings.STROKES.map { it to HitBoxSettings.strokeName(it, dutch) },
                selectedId = settings.hitBoxStroke,
                tag = "hitbox-stroke",
                info = SettingInfos.hitBoxStroke(dutch),
                onSelect = { id -> appViewModel.updateSettings { it.copy(hitBoxStroke = id) } },
            )
        }
        item(key = "labels") {
            OptionChipRow(
                label = stringResource(R.string.hitbox_labels),
                value = HitBoxSettings.labelName(settings.hitBoxLabelMode, dutch),
                options = HitBoxSettings.LABELS.map { it to HitBoxSettings.labelName(it, dutch) },
                selectedId = settings.hitBoxLabelMode,
                tag = "hitbox-labels",
                info = SettingInfos.hitBoxLabels(dutch),
                onSelect = { id -> appViewModel.updateSettings { it.copy(hitBoxLabelMode = id) } },
            )
        }
        item(key = "dot") {
            OptionChipRow(
                label = stringResource(R.string.hitbox_center_dot),
                value = SettingValueFormat.onOff(settings.hitBoxCenterDot, dutch),
                options = listOf("on" to on, "off" to off),
                selectedId = if (settings.hitBoxCenterDot) "on" else "off",
                tag = "hitbox-center-dot",
                info = SettingInfos.hitBoxCenterDot(dutch),
                onSelect = { id -> appViewModel.updateSettings { it.copy(hitBoxCenterDot = id == "on") } },
            )
        }
        item(key = "model") {
            OptionChipRow(
                label = stringResource(R.string.hitbox_model),
                value = HitBoxModel.fromStorage(settings.hitBoxModel).chipName(dutch) +
                    " · " + HitBoxModel.fromStorage(settings.hitBoxModel).detail(dutch),
                options = HitBoxModel.ALL.map { it.storageValue to it.chipName(dutch) },
                selectedId = HitBoxModel.fromStorage(settings.hitBoxModel).storageValue,
                tag = "hitbox-model",
                info = SettingInfos.hitBoxModel(dutch),
                onSelect = { id -> appViewModel.updateSettings { it.copy(hitBoxModel = id) } },
            )
        }
        item(key = "confidence") {
            OptionChipRow(
                label = stringResource(R.string.hitbox_confidence),
                value = "${settings.hitBoxConfidencePct}%",
                options = HitBoxSettings.CONFIDENCES.map { it.toString() to "$it%" },
                selectedId = settings.hitBoxConfidencePct.toString(),
                tag = "hitbox-confidence",
                info = SettingInfos.hitBoxConfidence(dutch),
                onSelect = { id -> appViewModel.updateSettings { it.copy(hitBoxConfidencePct = id.toInt()) } },
            )
        }
        item(key = "category") {
            CategoryChipRow(
                settings = settings,
                dutch = dutch,
                onToggle = { group ->
                    appViewModel.updateSettings {
                        it.copy(hitBoxCategory = nl.xiro.xplorerv.vision.HitBoxCategories.toggle(it.hitBoxCategory, group))
                    }
                },
            )
        }
        item(key = "steer") {
            OptionChipRow(
                label = stringResource(R.string.hitbox_steer_arrow),
                value = SettingValueFormat.onOff(settings.hitBoxSteerArrow, dutch),
                options = listOf("on" to on, "off" to off),
                selectedId = if (settings.hitBoxSteerArrow) "on" else "off",
                tag = "hitbox-steer-arrow",
                info = SettingInfos.hitBoxSteerArrow(dutch),
                onSelect = { id -> appViewModel.updateSettings { it.copy(hitBoxSteerArrow = id == "on") } },
            )
        }
        item(key = "max") {
            OptionChipRow(
                label = stringResource(R.string.hitbox_max_boxes),
                value = settings.hitBoxMaxBoxes.toString(),
                options = HitBoxSettings.MAX_BOXES.map { it.toString() to it.toString() },
                selectedId = settings.hitBoxMaxBoxes.toString(),
                tag = "hitbox-max-boxes",
                info = SettingInfos.hitBoxMaxBoxes(dutch),
                onSelect = { id -> appViewModel.updateSettings { it.copy(hitBoxMaxBoxes = id.toInt()) } },
            )
        }
        item(key = "fps") {
            OptionChipRow(
                label = stringResource(R.string.hitbox_fps),
                value = HitBoxSettings.fpsName(settings.hitBoxFps, dutch),
                options = HitBoxSettings.FPS.map { it to HitBoxSettings.fpsName(it, dutch) },
                selectedId = settings.hitBoxFps,
                tag = "hitbox-fps",
                info = SettingInfos.hitBoxFps(dutch),
                onSelect = { id -> appViewModel.updateSettings { it.copy(hitBoxFps = id) } },
            )
        }
        item(key = "person") {
            OptionChipRow(
                label = stringResource(R.string.hitbox_person_alert),
                value = SettingValueFormat.onOff(settings.hitBoxPersonAlert, dutch),
                options = listOf("on" to on, "off" to off),
                selectedId = if (settings.hitBoxPersonAlert) "on" else "off",
                tag = "hitbox-person-alert",
                info = SettingInfos.hitBoxPersonAlert(dutch),
                onSelect = { id -> appViewModel.updateSettings { it.copy(hitBoxPersonAlert = id == "on") } },
            )
        }
        item(key = "tap") {
            OptionChipRow(
                label = stringResource(R.string.hitbox_tap_highlight),
                value = SettingValueFormat.onOff(settings.hitBoxTapHighlight, dutch),
                options = listOf("on" to on, "off" to off),
                selectedId = if (settings.hitBoxTapHighlight) "on" else "off",
                tag = "hitbox-tap-highlight",
                info = SettingInfos.hitBoxTapHighlight(dutch),
                onSelect = { id -> appViewModel.updateSettings { it.copy(hitBoxTapHighlight = id == "on") } },
            )
        }
    }
}

@Composable
fun HitBoxPreviewCard(settings: AppSettings) {
    val accent = Color(HitBoxSettings.colorArgb(settings.hitBoxColor))
    val strokeDp = HitBoxSettings.strokeDp(settings.hitBoxStroke)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(120.dp)
            .background(Color(0xFF10141C), RoundedCornerShape(12.dp))
            .testTag("hitbox-preview"),
    ) {
        Canvas(Modifier.fillMaxSize().padding(16.dp)) {
            val left = size.width * 0.18f
            val top = size.height * 0.18f
            val right = size.width * 0.82f
            val bottom = size.height * 0.82f
            val stroke = strokeDp.dp.toPx()
            if (settings.hitBoxBoxStyle == HitBoxSettings.STYLE_CORNERS) {
                val arm = 16.dp.toPx()
                drawLine(accent, Offset(left, top), Offset(left + arm, top), stroke)
                drawLine(accent, Offset(left, top), Offset(left, top + arm), stroke)
                drawLine(accent, Offset(right, top), Offset(right - arm, top), stroke)
                drawLine(accent, Offset(right, top), Offset(right, top + arm), stroke)
                drawLine(accent, Offset(left, bottom), Offset(left + arm, bottom), stroke)
                drawLine(accent, Offset(left, bottom), Offset(left, bottom - arm), stroke)
                drawLine(accent, Offset(right, bottom), Offset(right - arm, bottom), stroke)
                drawLine(accent, Offset(right, bottom), Offset(right, bottom - arm), stroke)
            } else {
                drawRect(
                    color = accent,
                    topLeft = Offset(left, top),
                    size = Size(right - left, bottom - top),
                    style = Stroke(width = stroke),
                )
            }
            if (settings.hitBoxCenterDot) {
                drawCircle(accent, radius = 3.dp.toPx(), center = Offset((left + right) / 2f, (top + bottom) / 2f))
            }
        }
        val previewLabel = when (settings.hitBoxLabelMode) {
            HitBoxSettings.LABEL_BOX -> null
            HitBoxSettings.LABEL_NAME -> if (UiLanguage.dutch) "persoon" else "person"
            else -> if (UiLanguage.dutch) "persoon 87%" else "person 87%"
        }
        previewLabel?.let {
            Text(
                it,
                color = Color.White,
                fontSize = 12.sp,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 28.dp, top = 10.dp)
                    .testTag("hitbox-preview-label"),
            )
        }
        val runtime by nl.xiro.xplorerv.vision.HitBoxRuntimeStore.snapshot.collectAsStateWithLifecycle()
        Text(
            HitBoxModel.fromStorage(settings.hitBoxModel).chipName(UiLanguage.dutch) + " · " + runtime.previewLine,
            color = Color.White.copy(alpha = 0.86f),
            fontSize = 11.sp,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 12.dp, bottom = 8.dp)
                .testTag("hitbox-preview-runtime"),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryChipRow(
    settings: AppSettings,
    dutch: Boolean,
    onToggle: (String) -> Unit,
) {
    val selected = nl.xiro.xplorerv.vision.HitBoxCategories.parse(settings.hitBoxCategory)
    val info = SettingInfos.hitBoxCategory(dutch)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .testTag("hitbox-category"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.hitbox_category), color = TextPrimary, fontSize = 16.sp, modifier = Modifier.weight(1f))
            InfoIconButton(info, "hitbox-category")
            nl.xiro.xplorerv.ui.components.OptionValuePill(
                nl.xiro.xplorerv.vision.HitBoxCategories.summary(settings.hitBoxCategory, dutch),
                "hitbox-category-value",
            )
        }
        Text(info.line(), color = TextMuted, fontSize = 12.sp, modifier = Modifier.testTag("hitbox-category-subtitle"))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            nl.xiro.xplorerv.vision.HitBoxCategories.GROUPS.forEach { group ->
                val on = group in selected
                Text(
                    nl.xiro.xplorerv.vision.HitBoxCategories.groupName(group, dutch),
                    color = if (on) Color(0xFF041018) else TextPrimary,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .background(if (on) Cyan else PanelAlt, RoundedCornerShape(16.dp))
                        .border(1.dp, if (on) Cyan else TextMuted.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                        .clickable { onToggle(group) }
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                        .testTag("hitbox-category-$group"),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorChipRow(
    label: String,
    value: String,
    selectedId: String,
    tag: String,
    info: SettingInfo,
    dutch: Boolean,
    onSelect: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .testTag(tag),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, color = TextPrimary, fontSize = 16.sp, modifier = Modifier.weight(1f))
            InfoIconButton(info, tag)
            nl.xiro.xplorerv.ui.components.OptionValuePill(value, "$tag-value")
        }
        Text(info.line(), color = TextMuted, fontSize = 12.sp, modifier = Modifier.testTag("$tag-subtitle"))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            HitBoxSettings.COLORS.forEach { id ->
                val selected = id == selectedId
                val swatch = Color(HitBoxSettings.colorArgb(id))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .background(if (selected) Cyan else PanelAlt, RoundedCornerShape(16.dp))
                        .border(1.dp, if (selected) Cyan else TextMuted.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                        .clickable { onSelect(id) }
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                        .testTag("$tag-$id"),
                ) {
                    Box(Modifier.size(12.dp).background(swatch, CircleShape).border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape))
                    Text(
                        HitBoxSettings.colorName(id, dutch),
                        color = if (selected) Color(0xFF041018) else TextPrimary,
                        fontSize = 13.sp,
                    )
                }
            }
        }
    }
}
