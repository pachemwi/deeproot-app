package com.pcm.bibleapp.ui

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pcm.bibleapp.R
import com.pcm.bibleapp.data.DailyReading
import com.pcm.bibleapp.data.DailyVerse
import com.pcm.bibleapp.data.shareToWhatsApp
import com.pcm.bibleapp.data.Palette
import com.pcm.bibleapp.data.ReadingFont
import com.pcm.bibleapp.data.Settings
import com.pcm.bibleapp.data.ThemeMode
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/** Opens a web address in the phone's browser, or in an app that handles it such as YouVersion. */
fun openWeb(context: android.content.Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)))
    } catch (e: android.content.ActivityNotFoundException) {
        android.widget.Toast.makeText(context, "No web browser is installed", android.widget.Toast.LENGTH_SHORT).show()
    }
}

/** The font for Scripture and study text, chosen in the preferences. */
val LocalReadingFont = staticCompositionLocalOf<FontFamily> { FontFamily.Serif }

/** A font file that holds every weight: one entry for normal text and one for bold. */
private fun variable(resource: Int) = FontFamily(
    Font(resource, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(resource, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
)

private val families: Map<ReadingFont, FontFamily> by lazy {
    mapOf(
        ReadingFont.Serif to FontFamily.Serif,
        ReadingFont.Sans to FontFamily.SansSerif,
        ReadingFont.Lora to variable(R.font.lora),
        ReadingFont.Nunito to variable(R.font.nunito),
        ReadingFont.ComicNeue to FontFamily(
            Font(R.font.comic_neue, FontWeight.Normal),
            Font(R.font.comic_neue_bold, FontWeight.Bold),
        ),
        ReadingFont.PatrickHand to FontFamily(Font(R.font.patrick_hand, FontWeight.Normal)),
        ReadingFont.Fredoka to variable(R.font.fredoka),
        ReadingFont.DancingScript to variable(R.font.dancing_script),
    )
}

val ReadingFont.family: FontFamily get() = families.getValue(this)

/** One chip per font, each written in its own lettering. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FontChoices(settings: Settings) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (font in ReadingFont.entries) {
            FilterChip(
                selected = settings.readingFont == font,
                onClick = { settings.updateReadingFont(font) },
                label = { Text(font.label, fontFamily = font.family, fontSize = 16.sp) },
            )
        }
    }
}

/** The drop-down behind the "Aa" button: text size, font and colour scheme. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PreferencesMenu(expanded: Boolean, onDismiss: () -> Unit, settings: Settings) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss, modifier = Modifier.width(330.dp)) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            Label("Text size")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("A", fontFamily = LocalReadingFont.current, fontSize = 14.sp)
                Slider(
                    value = settings.fontSize,
                    onValueChange = { settings.updateFontSize(it.roundToInt().toFloat()) },
                    valueRange = 14f..30f,
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                )
                Text("A", fontFamily = LocalReadingFont.current, fontSize = 26.sp)
            }

            Label("Font")
            FontChoices(settings)

            Label("Colour scheme")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (palette in Palette.entries) {
                    FilterChip(
                        selected = settings.palette == palette,
                        onClick = { settings.updatePalette(palette) },
                        label = { Text(palette.label) },
                    )
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (mode in ThemeMode.entries) {
                    FilterChip(
                        selected = settings.themeMode == mode,
                        onClick = { settings.updateThemeMode(mode) },
                        label = { Text(mode.label) },
                    )
                }
            }
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
    )
}

/** The verse of the day, shown when the app opens. */
@Composable
fun VerseOfDayDialog(
    verse: DailyVerse,
    translation: String,
    reading: DailyReading?,
    onRead: () -> Unit,
    onReadDevotional: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onClose,
        title = {
            Column {
                Text("Today")
                Text(
                    text = LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE d MMMM")),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = verse.text,
                    fontFamily = LocalReadingFont.current,
                    fontSize = 20.sp,
                    lineHeight = 30.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "${verse.label}  ($translation)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 16.dp),
                )
                // Today’s Deeproot Daily reading, with ways to open or share it.
                if (reading != null) {
                    HorizontalDivider(Modifier.padding(vertical = 16.dp))
                    Text(
                        text = "Today’s devotional · day ${reading.day}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = reading.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    Text(
                        text = reading.bigIdea,
                        fontFamily = LocalReadingFont.current,
                        fontSize = 17.sp,
                        lineHeight = 25.sp,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    Button(onClick = onReadDevotional, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                        Text("Read devotional")
                    }
                    OutlinedButton(onClick = { shareToWhatsApp(context, reading.shareText()) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Share to WhatsApp")
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onRead) { Text("Read the chapter") } },
        dismissButton = {
            Row {
                TextButton(onClick = {
                    val send = Intent(Intent.ACTION_SEND)
                        .setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, "${verse.text}\n${verse.label} ($translation)")
                    context.startActivity(Intent.createChooser(send, "Share verse"))
                }) { Text("Share") }
                TextButton(onClick = onClose) { Text("Close") }
            }
        },
    )
}
