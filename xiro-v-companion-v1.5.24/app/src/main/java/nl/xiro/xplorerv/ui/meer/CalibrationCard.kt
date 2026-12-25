package nl.xiro.xplorerv.ui.meer

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.xiro.xplorerv.R
import nl.xiro.xplorerv.data.UiLanguage
import nl.xiro.xplorerv.ui.components.InfoIconButton
import nl.xiro.xplorerv.ui.components.SettingInfos
import nl.xiro.xplorerv.ui.theme.Cyan
import nl.xiro.xplorerv.ui.theme.TextMuted
import nl.xiro.xplorerv.ui.theme.TextPrimary

const val COMPASS_VIDEO_URL = "https://www.youtube.com/watch?v=PWkHb3QAMxQ"
const val GIMBAL_VIDEO_URL = "https://www.youtube.com/watch?v=bai7wJIoGM0"

@Composable
fun CalibrationCard() {
    var open by remember { mutableStateOf(false) }
    val context = LocalContext.current
    if (open) {
        BackHandler { open = false }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("advanced-calibration"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.calibration_title) + if (open) " ▾" else " ▸",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                modifier = Modifier
                    .weight(1f)
                    .clickable { open = !open }
                    .padding(vertical = 10.dp)
                    .testTag("advanced-calibration-toggle"),
            )
            InfoIconButton(SettingInfos.calibration(UiLanguage.dutch), "advanced-calibration")
        }
        if (!open) return
        Text(
            stringResource(R.string.calibration_subtitle),
            color = TextMuted,
            fontSize = 13.sp,
            modifier = Modifier.testTag("advanced-calibration-subtitle"),
        )
        Text(
            stringResource(R.string.calibration_compass),
            color = TextPrimary,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 4.dp),
        )
        listOf(
            R.string.calibration_compass_1,
            R.string.calibration_compass_2,
            R.string.calibration_compass_3,
            R.string.calibration_compass_4,
            R.string.calibration_compass_5,
        ).forEachIndexed { index, res ->
            Text(
                "${index + 1}. ${stringResource(res)}",
                color = TextMuted,
                fontSize = 13.sp,
            )
        }
        CalibrationLink(
            label = stringResource(R.string.calibration_compass_video),
            tag = "advanced-calibration-compass-video",
            onOpen = { openExternal(context, COMPASS_VIDEO_URL) },
        )
        Text(
            stringResource(R.string.calibration_gimbal),
            color = TextPrimary,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 4.dp),
        )
        Text(
            stringResource(R.string.calibration_gimbal_note),
            color = TextMuted,
            fontSize = 13.sp,
        )
        CalibrationLink(
            label = stringResource(R.string.calibration_gimbal_video),
            tag = "advanced-calibration-gimbal-video",
            onOpen = { openExternal(context, GIMBAL_VIDEO_URL) },
        )
    }
}

@Composable
private fun CalibrationLink(label: String, tag: String, onOpen: () -> Unit) {
    Text(
        label,
        color = Cyan,
        fontSize = 14.sp,
        textDecoration = TextDecoration.Underline,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(vertical = 4.dp)
            .testTag(tag),
    )
}

internal fun openExternal(context: Context, url: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}
