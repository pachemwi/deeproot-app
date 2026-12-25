package com.pcm.bibleapp.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pcm.bibleapp.AppViewModel
import com.pcm.bibleapp.Overlay
import com.pcm.bibleapp.data.Memory
import com.pcm.bibleapp.data.MemoryVerse
import com.pcm.bibleapp.data.VerseRef
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val PRACTICE_MODES = listOf("Hide verse", "First letters", "Missing words")

/** The verses the user is learning by heart, and practice for them. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemoryScreen(vm: AppViewModel) {
    // The verses being practised now, in order; empty shows the list.
    var queue by remember { mutableStateOf<List<Pair<MemoryVerse, VerseRef>>>(emptyList()) }
    var position by remember { mutableIntStateOf(0) }
    var known by remember { mutableIntStateOf(0) }
    var finished by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf<Pair<MemoryVerse, VerseRef>?>(null) }
    val today = LocalDate.now().toEpochDay()
    val practising = queue.isNotEmpty()

    fun start(items: List<Pair<MemoryVerse, VerseRef>>) {
        queue = items
        position = 0
        known = 0
        finished = null
    }
    fun leave() {
        if (practising) queue = emptyList() else vm.overlays.remove(Overlay.Memory)
    }
    BackHandler(enabled = practising) { leave() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (practising) "Practice ${position + 1} of ${queue.size}" else "Memory verses") },
                navigationIcon = {
                    IconButton(onClick = { leave() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        if (practising) {
            val (item, ref) = queue[position]
            Practice(
                ref = ref,
                levelLabel = Memory.levelLabel(item.level),
                modifier = Modifier.fillMaxSize().padding(padding),
                onResult = { knew ->
                    vm.reviewMemoryVerse(item, knew)
                    if (knew) known++
                    if (position + 1 < queue.size) {
                        position++
                    } else {
                        finished = "You knew $known of ${queue.size}."
                        queue = emptyList()
                    }
                },
            )
            return@Scaffold
        }

        val all = vm.memoryVerses
        val due = all.filter { it.first.due <= today }
        LazyColumn(modifier = Modifier.fillMaxSize().padding(padding)) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        finished?.let {
                            Text("Practice finished. $it", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            text = when {
                                all.isEmpty() -> "No memory verses yet. Tap a verse in the Bible and choose Add to memory verses."
                                due.isEmpty() -> "Nothing to review today. Well done."
                                due.size == 1 -> "1 verse to review today"
                                else -> "${due.size} verses to review today"
                            },
                            style = MaterialTheme.typography.titleMedium,
                        )
                        if (all.isNotEmpty()) {
                            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { start(due) }, enabled = due.isNotEmpty()) { Text("Practise now") }
                                OutlinedButton(onClick = { start(all) }) { Text("Practise all") }
                            }
                        }
                    }
                }
            }
            items(all, key = { "${it.first.bookId}.${it.first.chapter}.${it.first.verse}" }) { entry ->
                val (item, ref) = entry
                Row(Modifier.fillMaxWidth().clickable { start(listOf(entry)) }.padding(start = 16.dp, top = 10.dp, bottom = 10.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(ref.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Text(
                            text = ref.text,
                            fontFamily = LocalReadingFont.current,
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = Memory.levelLabel(item.level) + "  ·  " + if (item.due <= today) {
                                "review today"
                            } else {
                                "next review " + LocalDate.ofEpochDay(item.due).format(DateTimeFormatter.ofPattern("d MMM"))
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { removing = entry }) {
                        Icon(Icons.Default.Clear, contentDescription = "Remove ${ref.label}")
                    }
                }
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
            }
        }
    }

    removing?.let { (item, ref) ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Remove ${ref.label}?") },
            text = { Text("It will leave your memory verses and its progress will be forgotten.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.removeMemoryVerse(item)
                    removing = null
                }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancel") } },
        )
    }
}

/** One verse to recall: a prompt in the chosen style, then the verse, then how it went. */
@Composable
private fun Practice(ref: VerseRef, levelLabel: String, modifier: Modifier, onResult: (Boolean) -> Unit) {
    var mode by remember { mutableIntStateOf(0) }
    // Starts hidden again for each new verse.
    var revealed by remember(ref.label) { mutableStateOf(false) }

    Column(modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PRACTICE_MODES.forEachIndexed { index, label ->
                FilterChip(selected = mode == index, onClick = { mode = index; revealed = false }, label = { Text(label) })
            }
        }
        Text(
            text = ref.label,
            style = MaterialTheme.typography.headlineSmall,
            fontFamily = LocalReadingFont.current,
            modifier = Modifier.padding(top = 20.dp),
        )
        Text(levelLabel, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)

        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
        ) {
            Text(
                text = when {
                    revealed -> ref.text
                    mode == 1 -> Memory.firstLetters(ref.text)
                    mode == 2 -> Memory.missingWords(ref.text)
                    else -> "Say the verse from memory, then tap Show verse to check."
                },
                fontFamily = LocalReadingFont.current,
                fontSize = 20.sp,
                lineHeight = 32.sp,
                color = if (revealed || mode != 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }

        if (!revealed) {
            Button(onClick = { revealed = true }, modifier = Modifier.fillMaxWidth()) { Text("Show verse") }
        } else {
            Text("How did you do?", style = MaterialTheme.typography.titleMedium)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { onResult(false) }, modifier = Modifier.weight(1f)) { Text("Not yet") }
                Button(onClick = { onResult(true) }, modifier = Modifier.weight(1f)) { Text("I knew it") }
            }
        }
    }
}
