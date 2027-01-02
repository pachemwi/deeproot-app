package com.pcm.bibleapp.ui

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pcm.bibleapp.AppViewModel
import com.pcm.bibleapp.Overlay
import com.pcm.bibleapp.ShownPassage
import com.pcm.bibleapp.data.DailyReading
import com.pcm.bibleapp.data.DevotionalSource
import com.pcm.bibleapp.data.shareToWhatsApp
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** The devotional reading for a morning or evening, from the book the reader has chosen. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DevotionalScreen(vm: AppViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val source = vm.settings.devotional
    val date = vm.devotionalDate
    val entry = vm.devotionalEntry
    val isToday = date == LocalDate.now()
    val bodySize = vm.settings.fontSize
    var passage by remember { mutableStateOf<ShownPassage?>(null) }
    // The first reference is the day's own text; later ones (in Daily Light) are the other verses quoted.
    val references = entry?.refs?.split(';')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
    val mainRef = references.firstOrNull().orEmpty()
    val opensPassage = vm.parseRef(mainRef) != null

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Daily devotional") },
                navigationIcon = {
                    IconButton(onClick = { vm.overlays.remove(Overlay.Devotional) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (option in DevotionalSource.entries) {
                    FilterChip(selected = source == option, onClick = { vm.chooseDevotional(option) }, label = { Text(option.title) })
                }
            }
            Text(source.byline, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.showDevotional(date.minusDays(1), vm.devotionalEvening) }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous day")
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(date.format(DateTimeFormatter.ofPattern("EEEE d MMMM")), style = MaterialTheme.typography.titleMedium)
                    if (!isToday) {
                        TextButton(onClick = { vm.showDevotional(LocalDate.now(), vm.devotionalEvening) }) { Text("Go to today") }
                    }
                }
                IconButton(onClick = { vm.showDevotional(date.plusDays(1), vm.devotionalEvening) }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next day")
                }
            }
            if (source != DevotionalSource.Deeproot) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !vm.devotionalEvening, onClick = { vm.showDevotional(date, false) }, label = { Text("Morning") })
                    FilterChip(selected = vm.devotionalEvening, onClick = { vm.showDevotional(date, true) }, label = { Text("Evening") })
                }
            }

            val reading = vm.dailyReading
            if (source == DevotionalSource.Deeproot && reading != null) {
                DailyReadingView(reading, bodySize, onOpenScripture = { scope.launch { passage = vm.passageFor(reading.scripture) } })
                ReadButtons(vm)
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = { scope.launch { shareToWhatsApp(context, vm.devotionalShareText(reading)) } }, modifier = Modifier.weight(1f)) { Text("Share to WhatsApp") }
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { vm.journalFromDevotional(reading.scripture) }, modifier = Modifier.weight(1f)) { Text("Journal note") }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, vm.devotionalShareText(reading))
                                context.startActivity(Intent.createChooser(send, "Share devotional"))
                            }
                        },
                        modifier = Modifier.weight(1f),
                    ) { Text("Share elsewhere") }
                }
                return@Column
            }

            if (entry == null) {
                Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                    if (vm.devotionalMissing) Text("There is no reading for this day.") else CircularProgressIndicator()
                }
                return@Column
            }

            Text(
                text = entry.verse,
                fontFamily = LocalReadingFont.current,
                fontStyle = FontStyle.Italic,
                fontSize = (bodySize + 3f).sp,
                lineHeight = ((bodySize + 3f) * 1.45f).sp,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 20.dp),
            )
            if (opensPassage) {
                AssistChip(
                    onClick = { scope.launch { passage = vm.passageFor(mainRef) } },
                    label = { Text(mainRef) },
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Text(
                text = entry.body,
                fontFamily = LocalReadingFont.current,
                fontSize = bodySize.sp,
                lineHeight = (bodySize * 1.55f).sp,
                modifier = Modifier.padding(top = 16.dp),
            )
            // Daily Light is made of many verses; each one quoted in the reading can be opened.
            if (references.size > 1) {
                Text(
                    text = "Verses in this reading",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 16.dp),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (reference in references.drop(1)) {
                        AssistChip(
                            onClick = { scope.launch { passage = vm.passageFor(reference) } },
                            enabled = vm.parseRef(reference) != null,
                            label = { Text(reference) },
                        )
                    }
                }
            }

            ReadButtons(vm)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { vm.journalFromDevotional(mainRef) }, modifier = Modifier.weight(1f)) { Text("Journal note") }
                OutlinedButton(
                    onClick = {
                        val text = "${entry.verse}\n${entry.refs}\n\n${entry.body}\n\n${source.title}, ${source.byline}"
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                        context.startActivity(Intent.createChooser(send, "Share devotional"))
                    },
                    modifier = Modifier.weight(1f),
                ) { Text("Share") }
            }
        }
    }

    passage?.let { found ->
        AlertDialog(
            onDismissRequest = { passage = null },
            title = { Text(found.label) },
            text = {
                Text(found.text, fontFamily = LocalReadingFont.current, fontSize = 18.sp, lineHeight = 28.sp, modifier = Modifier.verticalScroll(rememberScrollState()))
            },
            confirmButton = {
                TextButton(onClick = {
                    passage = null
                    vm.showInReader(found.bookId, found.chapter, found.verse)
                }) { Text("Open in the Bible") }
            },
            dismissButton = { TextButton(onClick = { passage = null }) { Text("Close") } },
        )
    }
}

@Composable
private fun ReadButtons(vm: AppViewModel) {
    if (vm.devotionalRead) {
        OutlinedButton(onClick = { vm.markDevotionalRead(false) }, modifier = Modifier.fillMaxWidth().padding(top = 24.dp)) {
            Text("Read. Tap to undo")
        }
    } else {
        Button(onClick = { vm.markDevotionalRead(true) }, modifier = Modifier.fillMaxWidth().padding(top = 24.dp)) {
            Text("Mark as read")
        }
    }
}

/** A Deeproot Daily reading: title, Scripture, big idea, story, reflection, question, declarations and prayer. */
@Composable
private fun DailyReadingView(reading: DailyReading, bodySize: Float, onOpenScripture: () -> Unit) {
    val body = @Composable { text: String ->
        Text(
            text = text,
            fontFamily = LocalReadingFont.current,
            fontSize = bodySize.sp,
            lineHeight = (bodySize * 1.55f).sp,
            modifier = Modifier.padding(top = 10.dp),
        )
    }
    val heading = @Composable { text: String ->
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 20.dp),
        )
    }
    Text(
        text = "Day ${reading.day} · ${reading.unit}",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 16.dp),
    )
    Text(
        text = reading.title,
        fontFamily = LocalReadingFont.current,
        fontWeight = FontWeight.Bold,
        fontSize = (bodySize + 6f).sp,
        lineHeight = ((bodySize + 6f) * 1.3f).sp,
        modifier = Modifier.padding(top = 4.dp),
    )
    AssistChip(onClick = onOpenScripture, label = { Text("Read ${reading.scripture}") }, modifier = Modifier.padding(top = 8.dp))
    Text(
        text = reading.bigIdea,
        fontFamily = LocalReadingFont.current,
        fontStyle = FontStyle.Italic,
        fontSize = (bodySize + 2f).sp,
        lineHeight = ((bodySize + 2f) * 1.45f).sp,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 12.dp),
    )
    if (reading.story.isNotEmpty()) {
        heading("Story")
        reading.story.forEach { body(it) }
    }
    heading("Reflection")
    reading.reflection.forEach { body(it) }
    heading("Think about it")
    body(reading.think)
    heading("Declarations")
    reading.declarations.forEach { body("•  $it") }
    heading("Prayer")
    body(reading.prayer)
}
