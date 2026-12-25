package com.pcm.bibleapp.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.pcm.bibleapp.AppViewModel
import com.pcm.bibleapp.data.JournalEntry
import java.text.DateFormat
import java.util.Date

private fun dateText(millis: Long): String = DateFormat.getDateInstance(DateFormat.FULL).format(Date(millis))

/** The Journal tab: every entry, newest first, with search. */
@Composable
fun JournalScreen(vm: AppViewModel) {
    Box(Modifier.fillMaxSize().statusBarsPadding()) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.padding(start = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.overlays.remove(com.pcm.bibleapp.Overlay.Journal) }) {
                    Icon(androidx.compose.material.icons.Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Text(text = "Journal", style = MaterialTheme.typography.headlineSmall)
            }
            OutlinedTextField(
                value = vm.journalQuery,
                onValueChange = {
                    vm.journalQuery = it
                    vm.refreshJournal()
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                singleLine = true,
                placeholder = { Text("Search your journal") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (vm.journalQuery.isNotEmpty()) {
                        IconButton(onClick = {
                            vm.journalQuery = ""
                            vm.refreshJournal()
                        }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear search")
                        }
                    }
                },
            )

            if (vm.journalEntries.isEmpty()) {
                Text(
                    text = if (vm.journalQuery.isBlank()) {
                        "Nothing written yet. Tap New entry to record a prayer, a thought, or what you " +
                            "learned today. You can also tap any verse while reading and choose " +
                            "“Write a journal note”."
                    } else {
                        "No entries contain these words."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                )
            } else {
                // Bottom padding keeps the last entry clear of the New entry button.
                LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
                    items(vm.journalEntries, key = { it.id }) { entry ->
                        EntryRow(entry, vm.refLabel(entry.bookId, entry.chapter, entry.verse)) {
                            vm.editJournalEntry(entry)
                        }
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { vm.newJournalEntry() },
            icon = { Icon(Icons.Default.Add, contentDescription = null) },
            text = { Text("New entry") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }
}

@Composable
private fun EntryRow(entry: JournalEntry, reference: String?, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(
            text = dateText(entry.created) + if (reference != null) "  ·  $reference" else "",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        if (entry.title.isNotEmpty()) {
            Text(
                text = entry.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        if (entry.body.isNotBlank()) {
            Text(
                text = entry.body.trim(),
                style = MaterialTheme.typography.bodyLarge,
                fontFamily = LocalReadingFont.current,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

/** Writing or re-reading one entry. Whatever is typed is saved on leaving; there is no Save button to forget. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JournalEntryScreen(vm: AppViewModel) {
    val context = LocalContext.current
    val entry = vm.editingEntry
    if (entry == null) {
        // Nothing to edit (for example after the app was restored from the background).
        LaunchedEffect(Unit) { vm.closeJournalEntry() }
        return
    }
    var title by rememberSaveable(entry.created) { mutableStateOf(entry.title) }
    var body by rememberSaveable(entry.created) { mutableStateOf(entry.body) }
    var confirmDelete by remember { mutableStateOf(false) }
    val reference = vm.refLabel(entry.bookId, entry.chapter, entry.verse)

    val saveAndClose = {
        vm.saveJournalEntry(title, body)
        vm.closeJournalEntry()
    }
    BackHandler(onBack = saveAndClose)
    // Also save if the user switches to another app or the phone locks mid-sentence.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.saveJournalEntry(title, body) }

    val fieldColors = TextFieldDefaults.colors(
        focusedContainerColor = Color.Transparent,
        unfocusedContainerColor = Color.Transparent,
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(dateText(entry.created), style = MaterialTheme.typography.titleMedium) },
                navigationIcon = {
                    IconButton(onClick = saveAndClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Save and go back")
                    }
                },
                actions = {
                    IconButton(
                        enabled = title.isNotBlank() || body.isNotBlank(),
                        onClick = {
                            val text = listOfNotNull(
                                title.trim().ifEmpty { null },
                                reference,
                                body.trim().ifEmpty { null },
                            ).joinToString("\n\n")
                            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                            context.startActivity(Intent.createChooser(send, "Share entry"))
                        },
                    ) {
                        Icon(Icons.Default.Share, contentDescription = "Share entry")
                    }
                    IconButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete entry")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState()),
        ) {
            if (reference != null && entry.bookId != null && entry.chapter != null) {
                val shape = RoundedCornerShape(12.dp)
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = shape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(shape)
                        .clickable {
                            vm.saveJournalEntry(title, body)
                            vm.showInReader(entry.bookId, entry.chapter, entry.verse)
                        },
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            text = reference,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        vm.editingVerseText?.let {
                            Text(it, fontFamily = LocalReadingFont.current, fontStyle = FontStyle.Italic, modifier = Modifier.padding(top = 2.dp))
                        }
                    }
                }
            }
            TextField(
                value = title,
                onValueChange = { title = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Title (optional)", style = MaterialTheme.typography.titleLarge) },
                textStyle = MaterialTheme.typography.titleLarge,
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                colors = fieldColors,
            )
            TextField(
                value = body,
                onValueChange = { body = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Write here…") },
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = LocalReadingFont.current,
                    fontSize = vm.settings.fontSize.sp,
                    lineHeight = (vm.settings.fontSize * 1.5f).sp,
                ),
                minLines = 10,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                colors = fieldColors,
            )
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this entry?") },
            text = { Text("It cannot be brought back.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    vm.deleteEditingEntry()
                }) {
                    Text("Delete")
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}
