package nl.xiro.xplorerv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.xiro.xplorerv.data.AppLanguage
import nl.xiro.xplorerv.data.AppMode
import nl.xiro.xplorerv.data.UiLanguage
import nl.xiro.xplorerv.ui.components.BigButton
import nl.xiro.xplorerv.ui.theme.Cyan
import nl.xiro.xplorerv.ui.theme.Night
import nl.xiro.xplorerv.ui.theme.OkGreen
import nl.xiro.xplorerv.ui.theme.Panel
import nl.xiro.xplorerv.ui.theme.PanelAlt
import nl.xiro.xplorerv.ui.theme.TextMuted
import nl.xiro.xplorerv.ui.theme.TextPrimary

@Composable
fun AppModePickerScreen(
    language: AppLanguage,
    onLanguage: (AppLanguage) -> Unit,
    onChoose: (AppMode) -> Unit,
) {
    val dutch = UiLanguage.dutch
    var selected by remember { mutableStateOf(AppMode.SIMPLE) }
    var compareOpen by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Night)
            .padding(20.dp)
            .verticalScroll(rememberScrollState())
            .testTag("app-mode-picker"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(AppModeCopy.pickerTitle(dutch), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
            LanguagePill(language = language, onLanguage = onLanguage)
        }
        ModeCard(
            title = AppModeCopy.simpleTitle(dutch),
            subtitle = AppModeCopy.simpleSubtitle(dutch),
            badge = AppModeCopy.simpleBadge(dutch),
            blurb = AppModeCopy.simpleBlurb(dutch),
            bullets = AppModeCopy.simpleBullets(dutch),
            selected = selected == AppMode.SIMPLE,
            tag = "app-mode-simple",
            onClick = { selected = AppMode.SIMPLE },
        )
        ModeCard(
            title = AppModeCopy.advancedTitle(dutch),
            subtitle = AppModeCopy.advancedSubtitle(dutch),
            badge = AppModeCopy.advancedBadge(dutch),
            blurb = AppModeCopy.advancedBlurb(dutch),
            bullets = AppModeCopy.advancedBullets(dutch),
            selected = selected == AppMode.ADVANCED,
            tag = "app-mode-advanced",
            onClick = { selected = AppMode.ADVANCED },
        )
        Text(
            AppModeCopy.compare(dutch),
            color = Cyan,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .clickable { compareOpen = true }
                .padding(vertical = 4.dp)
                .testTag("app-mode-compare"),
        )
        BigButton(
            text = if (selected == AppMode.SIMPLE) AppModeCopy.startSimple(dutch) else AppModeCopy.startAdvanced(dutch),
            onClick = { onChoose(selected) },
            modifier = Modifier.testTag("app-mode-start"),
        )
        Text(AppModeCopy.laterNote(dutch), color = TextMuted, fontSize = 13.sp)
        Text(AppModeCopy.footnote(dutch), color = TextMuted, fontSize = 13.sp, modifier = Modifier.testTag("app-mode-footnote"))
        Spacer(Modifier.height(12.dp))
    }
    if (compareOpen) {
        AppModeCompareDialog(dutch = dutch, onDismiss = { compareOpen = false })
    }
}

@Composable
fun AppModeCompareDialog(dutch: Boolean, onDismiss: () -> Unit) {
    BackHandler(onBack = onDismiss)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("app-mode-compare-close")) {
                Text(if (dutch) "Sluiten" else "Close")
            }
        },
        title = { Text(AppModeCopy.compareTitle(dutch)) },
        text = {
            Column(
                modifier = Modifier.testTag("app-mode-compare-sheet"),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(AppModeCopy.simpleTitle(dutch) + " · " + AppModeCopy.simpleSubtitle(dutch), color = Cyan, fontWeight = FontWeight.SemiBold)
                AppModeCopy.simpleBullets(dutch).forEach { Text("• $it", color = TextPrimary, fontSize = 13.sp) }
                Text(AppModeCopy.advancedTitle(dutch) + " · " + AppModeCopy.advancedSubtitle(dutch), color = Cyan, fontWeight = FontWeight.SemiBold)
                AppModeCopy.advancedBullets(dutch).forEach { Text("• $it", color = TextPrimary, fontSize = 13.sp) }
                Text(AppModeCopy.compareSafety(dutch), color = TextMuted, fontSize = 13.sp, modifier = Modifier.testTag("app-mode-compare-safety"))
                Text(AppModeCopy.footnote(dutch), color = TextMuted, fontSize = 13.sp)
            }
        },
        modifier = Modifier.testTag("app-mode-compare-dialog"),
    )
}

@Composable
private fun LanguagePill(language: AppLanguage, onLanguage: (AppLanguage) -> Unit) {
    val selected = when (language) {
        AppLanguage.ENGLISH -> "en"
        AppLanguage.DUTCH -> "nl"
        AppLanguage.SYSTEM -> if (UiLanguage.dutch) "nl" else "en"
    }
    Row(
        modifier = Modifier
            .background(PanelAlt, RoundedCornerShape(16.dp))
            .padding(4.dp)
            .testTag("app-mode-lang"),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        LangChip("NL", selected == "nl", "app-mode-lang-nl") { onLanguage(AppLanguage.DUTCH) }
        LangChip("EN", selected == "en", "app-mode-lang-en") { onLanguage(AppLanguage.ENGLISH) }
    }
}

@Composable
private fun LangChip(label: String, selected: Boolean, tag: String, onClick: () -> Unit) {
    Text(
        text = label,
        color = if (selected) Night else TextPrimary,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        modifier = Modifier
            .background(if (selected) Cyan else PanelAlt, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag(tag),
    )
}

@Composable
private fun ModeCard(
    title: String,
    subtitle: String,
    badge: String,
    blurb: String,
    bullets: List<String>,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Panel, RoundedCornerShape(18.dp))
            .border(2.dp, if (selected) Cyan else PanelAlt, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(16.dp)
            .testTag(tag),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
            Text(
                badge,
                color = if (selected) Night else OkGreen,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .background(if (selected) OkGreen else PanelAlt, RoundedCornerShape(10.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .testTag("$tag-badge"),
            )
        }
        Text(subtitle, color = Cyan, fontWeight = FontWeight.Medium)
        Text(blurb, color = TextMuted, fontSize = 14.sp)
        bullets.forEach { Text("• $it", color = TextPrimary, fontSize = 13.sp) }
    }
}
