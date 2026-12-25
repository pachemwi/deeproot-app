package com.pcm.bibleapp.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pcm.bibleapp.AppViewModel
import com.pcm.bibleapp.Overlay
import com.pcm.bibleapp.data.DevotionalSource
import com.pcm.bibleapp.data.BibleDb
import com.pcm.bibleapp.data.Palette
import com.pcm.bibleapp.data.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import kotlin.math.roundToInt

private const val DEVELOPER_NAME = "Paschal Mwila"
private const val DEVELOPER_EMAIL = "pcmwila@gmail.com"

/** Settings and the About section. */
@Composable
fun MoreScreen(vm: AppViewModel) {
    val context = LocalContext.current
    val settings = vm.settings
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: ""
    }

    val scope = rememberCoroutineScope()
    var pendingRestore by remember { mutableStateOf<String?>(null) }
    var backupDialog by remember { mutableStateOf(false) }
    if (backupDialog) BackupDialog(vm.backupSettings) { backupDialog = false }
    fun toast(message: String) = Toast.makeText(context, message, Toast.LENGTH_LONG).show()

    /** Writes text to a file the user has just chosen a place for. */
    fun write(uri: Uri?, done: String, text: suspend () -> String) {
        if (uri == null) return
        scope.launch {
            try {
                val content = text()
                withContext(Dispatchers.IO) {
                    val stream = context.contentResolver.openOutputStream(uri) ?: error("The file could not be opened")
                    stream.use { it.write(content.toByteArray(Charsets.UTF_8)) }
                }
                toast(done)
            } catch (e: Exception) {
                toast("Could not save the file: ${e.message}")
            }
        }
    }

    val saveBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        write(uri, "Backup saved") { vm.backupText() }
    }
    val saveJournal = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        write(uri, "Journal exported") { vm.journalAsText() }
    }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    // Read now, but change nothing until the user confirms.
                    pendingRestore = withContext(Dispatchers.IO) {
                        val stream = context.contentResolver.openInputStream(uri) ?: error("The file could not be opened")
                        stream.use { it.readBytes().toString(Charsets.UTF_8) }
                    }
                } catch (e: Exception) {
                    toast("Could not read the file: ${e.message}")
                }
            }
        }
    }

    pendingRestore?.let { text ->
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            title = { Text("Restore this backup?") },
            text = {
                Text(
                    "Your journal, bookmarks, highlights, reading-plan progress, preferences and alarm " +
                        "times in the app will be replaced by what is in the file."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingRestore = null
                    scope.launch {
                        try {
                            vm.restoreBackup(text)
                            toast("Backup restored")
                        } catch (e: Exception) {
                            toast("Nothing was changed. ${e.message ?: "This file is not a Deeproot Bible App backup."}")
                        }
                    }
                }) {
                    Text("Restore")
                }
            },
            dismissButton = { TextButton(onClick = { pendingRestore = null }) { Text("Cancel") } },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 32.dp),
    ) {
        Text("More", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 16.dp))

        Heading("Your data")
        Card {
            DataRow("Journal", "Your notes, prayers and reflections") { vm.openJournal() }
            DataRow("Saved verses", "Your bookmarks and highlights") {
                vm.refreshSaved()
                vm.overlays.add(Overlay.Saved)
            }
            DataRow("Automatic backup to this phone", vm.backupSettings.statusLine()) {
                vm.backupSettings.reload()
                backupDialog = true
            }
            DataRow("Send a backup to the cloud", "To Google Drive, email or WhatsApp") {
                scope.launch {
                    try {
                        context.startActivity(vm.shareBackupIntent())
                    } catch (e: Exception) {
                        toast("Could not prepare the backup: ${e.message}")
                    }
                }
            }
            DataRow("Back up to a file", "Choose where to save one backup now") {
                saveBackup.launch("bible-app-backup-${LocalDate.now()}.json")
            }
            DataRow("Restore from a backup file", "Replaces what is in the app now") {
                openBackup.launch(arrayOf("application/json", "application/octet-stream", "text/plain"))
            }
            DataRow("Export journal as text", "A file you can read, print or email") {
                saveJournal.launch("journal-${LocalDate.now()}.txt")
            }
        }

        Text(
            text = "A backup holds your journal, bookmarks, highlights, memory verses, quiz scores, devotionals read, your place in each book, reading-plan progress, preferences and " +
                "alarm times. If Google backup is switched on in the phone's settings, Android also saves " +
                "the same data to your Google account by itself and brings it back when you reinstall the app.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )

        Heading("Settings and help")
        Card {
            DataRow("Settings", "Translation, text size, font, colours and reading options") { vm.overlays.add(Overlay.Settings) }
            DataRow("How to use the app", "A short guide to every part of the app") { vm.overlays.add(Overlay.Help) }
        }

        Heading("About")
        Card {
            Column(Modifier.padding(vertical = 8.dp)) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text("Deeproot Bible App", style = MaterialTheme.typography.titleLarge, fontFamily = LocalReadingFont.current)
                    if (version.isNotEmpty()) {
                        Text(
                            "Version $version",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                ContactRow(Icons.Default.Person, "Developed by", DEVELOPER_NAME, onClick = null)
                ContactRow(Icons.Default.Email, "Email", DEVELOPER_EMAIL) {
                    context.launch(
                        Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$DEVELOPER_EMAIL"))
                            .putExtra(Intent.EXTRA_SUBJECT, "Deeproot Bible App"),
                        fallback = "No email app is installed",
                    )
                }
            }
        }

        Heading("Sources")
        Text(
            text = "King James Version, Berean Standard Bible, World English Bible and Bible in Basic English: " +
                "all in the public domain, from eBible.org. " +
                "Words of Jesus in red as marked in the King James and World English Bible files; " +
                "in the other translations they are worked out from the King James and a few mixed verses stay black. " +
                "Section titles: Berean Standard Bible (public domain).\n\n" +
                "Strong's numbers and lexicon: Open Scriptures (CC BY-SA). Cross-references: " +
                "OpenBible.info (CC BY), from the Treasury of Scripture Knowledge. Topics: " +
                "OpenBible.info (CC BY) and Nave's Topical Bible (public domain). Barnes' Notes on " +
                "the New Testament, Jamieson-Fausset-Brown and Easton's Bible Dictionary: public " +
                "domain, from the CrossWire Bible Society.\n\n" +
                "NIV, NLT, MSG, TPT, ILL15, NRSVUE, AMPC and NKJV are not held in the app: their links open " +
                "BibleGateway or YouVersion, where their publishers make them available.\n\n" +
                "Audio Bible: the World English Bible New Testament is read by Winfred W. Henson (recording from eBible.org, free to copy and share); everything else is read by this phone's own text-to-speech voice.\n\n" +
                "Devotionals: Deeproot Daily, written for this app; Scripture quoted in it is from the Berean Standard Bible (public domain). Morning and Evening by C. H. Spurgeon and Daily Light on the Daily Path, both public " +
                "domain, from the CrossWire Bible Society.\n\n" +
                "Christian books: public-domain editions from the CrossWire Bible Society.\n\n" +
                "Fonts: Lora, Nunito, Comic Neue, Patrick Hand, Fredoka and Dancing Script, from Google Fonts " +
                "under the SIL Open Font License.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The Study tab: everything for going deeper than reading, one tap from the bottom bar. */
@Composable
fun StudyHomeScreen(vm: AppViewModel) {
    val settings = vm.settings
    val memoryDue = vm.memoryVerses.count { it.first.due <= LocalDate.now().toEpochDay() }
    val memoryLine = when {
        vm.memoryVerses.isEmpty() -> "Learn verses by heart with daily practice"
        memoryDue == 0 -> "${vm.memoryVerses.size} verses, none to review today"
        else -> "${vm.memoryVerses.size} verses, $memoryDue to review today"
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 32.dp),
    ) {
        Text("Study", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 16.dp, bottom = 16.dp))
        BornAgainCard(onClick = { vm.openBornAgain() })
        TipCard(vm, Modifier.padding(bottom = 16.dp))
        Card {
            DataRow("Daily devotional", if (settings.devotional == DevotionalSource.Deeproot) "Today's reading from ${settings.devotional.title}" else "A morning and an evening reading: ${settings.devotional.title}") { vm.openDevotional() }
            DataRow("Bible overview", "A beginner's guide to the whole Bible: its story, authors and books") { vm.openOverview() }
            DataRow("What does the Bible say about\u2026", "Verses gathered by topic, from anxiety to worship") { vm.openTopics() }
            DataRow("Verse of the day", "Today's verse, to read or share") { vm.openVerseOfDay() }
            DataRow("Memory verses", memoryLine) { vm.openMemoryVerses() }
            DataRow("Bible dictionary", "People, places and terms, from Easton's Bible Dictionary") { vm.openDictionary() }
            DataRow("Christian books", "Classics to read offline, and your own PDF books") { vm.openLibrary() }
        }
        Text(
            text = "To study a single verse, tap it while reading and choose Study this verse.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 12.dp),
        )
    }
}

/** Reading preferences, on a page of their own so that study and the reader's data come first under More. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: AppViewModel) {
    val settings = vm.settings
    androidx.compose.material3.Scaffold(
        topBar = {
            androidx.compose.material3.TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    androidx.compose.material3.IconButton(onClick = { vm.overlays.remove(Overlay.Settings) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 32.dp),
        ) {
            Heading("Translation")
            Card {
                for ((code, name) in BibleDb.TRANSLATIONS) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { vm.changeTranslation(code) }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = settings.translation == code, onClick = { vm.changeTranslation(code) })
                        Text("$name ($code)", style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }

            Heading("Text size")
            Card {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        text = "For God so loved the world, that he gave his only begotten Son.",
                        fontFamily = LocalReadingFont.current,
                        fontSize = settings.fontSize.sp,
                        lineHeight = (settings.fontSize * 1.5f).sp,
                    )
                    Slider(
                        value = settings.fontSize,
                        onValueChange = { settings.updateFontSize(it.roundToInt().toFloat()) },
                        valueRange = 14f..30f,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }

            Heading("Font")
            FontChoices(settings)

            Heading("Appearance")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (mode in ThemeMode.entries) {
                    FilterChip(
                        selected = settings.themeMode == mode,
                        onClick = { settings.updateThemeMode(mode) },
                        label = { Text(mode.label) },
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (palette in Palette.entries) {
                    FilterChip(
                        selected = settings.palette == palette,
                        onClick = { settings.updatePalette(palette) },
                        label = { Text(palette.label) },
                    )
                }
            }

            Heading("Reading pane")
            Card {
                SwitchRow("Words of Jesus in red", settings.redLetters) { settings.updateRedLetters(it) }
                SwitchRow("Section titles", settings.sectionTitles) { settings.updateSectionTitles(it) }
                SwitchRow("Verse of the day when the app opens", settings.verseOfDay) { settings.updateVerseOfDay(it) }
            }

            Heading("Screen")
            Card {
                SwitchRow("Keep the screen on while the app is open", settings.keepScreenOn) { settings.updateKeepScreenOn(it) }
            }

            Heading("Audio Bible")
            Card {
                val context = androidx.compose.ui.platform.LocalContext.current
                @Suppress("UNUSED_VARIABLE") val refresh = com.pcm.bibleapp.audio.HumanVoice.changes
                SwitchRow("Human voice for the WEB New Testament", com.pcm.bibleapp.audio.HumanVoice.enabled(context)) {
                    com.pcm.bibleapp.audio.HumanVoice.setEnabled(context, it)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { vm.openAudioDownloads() }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Download for offline listening", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                }
            }
        }
    }
}

private fun Context.launch(intent: Intent, fallback: String) {
    try {
        startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(this, fallback, Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun Heading(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 24.dp, bottom = 8.dp),
    )
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)),
    ) {
        Column { content() }
    }
}

@Composable
private fun DataRow(title: String, detail: String, onClick: () -> Unit) {
    // The coloured title, the arrow and the line between rows all say "this opens something".
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
    }
    androidx.compose.material3.HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}

@Composable
private fun ContactRow(icon: ImageVector, label: String, value: String, onClick: (() -> Unit)?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(16.dp))
        Column {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = value,
                style = MaterialTheme.typography.bodyLarge,
                color = if (onClick != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

/** The way into "Now that you are born again", at the top of the Study tab. */
@Composable
private fun BornAgainCard(onClick: () -> Unit) {
    androidx.compose.material3.Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Just given your life to Christ?",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    "Start here: now that you are born again",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            androidx.compose.material3.Icon(
                androidx.compose.material.icons.Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}
