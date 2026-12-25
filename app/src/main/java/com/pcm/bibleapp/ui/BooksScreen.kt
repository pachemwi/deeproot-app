package com.pcm.bibleapp.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.Intent
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.pcm.bibleapp.data.MyBook
import com.pcm.bibleapp.AppViewModel
import com.pcm.bibleapp.Overlay

/**
 * The library of Christian classics, in three steps on one page: the list of books, a book's
 * contents, and a section to read. Back moves up one step at a time.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BooksScreen(vm: AppViewModel) {
    val book = vm.openBook
    val reading = vm.openSection
    val back = {
        when {
            reading != null -> vm.closeBookSection()
            book != null -> vm.closeBook()
            else -> { vm.overlays.remove(Overlay.Books); Unit }
        }
    }
    BackHandler(enabled = book != null) { back() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(book?.title ?: "Christian books", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
            )
        },
    ) { padding ->
        val modifier = Modifier.fillMaxSize().padding(padding)
        when {
            book == null -> Library(vm, modifier)
            reading == null -> Contents(vm, modifier)
            else -> Reading(vm, modifier)
        }
    }
}

@Composable
private fun Library(vm: AppViewModel, modifier: Modifier) {
    val context = LocalContext.current
    var removing by remember { mutableStateOf<MyBook?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            // Keep permission to read the file after the phone restarts.
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
            vm.addMyBook(uri.toString(), name?.removeSuffix(".pdf")?.removeSuffix(".PDF")?.replace('_', ' ')?.trim().orEmpty().ifEmpty { "My book" })
        }
    }
    removing?.let { book ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Remove \"${book.title}\" from the list?") },
            text = { Text("The PDF itself stays on your phone.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.removeMyBook(book)
                    removing = null
                }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancel") } },
        )
    }

    LazyColumn(modifier, contentPadding = PaddingValues(bottom = 32.dp)) {
        item {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text("My own books", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    text = "Read PDF books you already have on this phone. They stay on your phone and are not part of the app.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(vm.myBooks, key = { "mine:" + it.uri }) { mine ->
            Row(
                modifier = Modifier.fillMaxWidth().clickable { vm.openMyBook(mine) }.padding(start = 16.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(mine.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    Text(
                        text = if (mine.page > 0) "PDF  \u00B7  you are at page ${mine.page + 1}" else "PDF",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { removing = mine }) { Icon(Icons.Default.Clear, contentDescription = "Remove ${mine.title}") }
            }
            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
        }
        item {
            OutlinedButton(
                onClick = { pick.launch(arrayOf("application/pdf")) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            ) { Text("Add a PDF from this phone") }
            Text(
                text = "Classics in the app",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
            )
        }
        item {
            Text(
                text = "Classics that are free to share, stored in the app for reading offline. They are written in the English of their day.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        items(vm.library, key = { it.id }) { item ->
            val place = vm.bookProgress[item.id]
            Row(
                modifier = Modifier.fillMaxWidth().clickable { vm.openLibraryBook(item) }.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(item.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    Text(item.author, style = MaterialTheme.typography.labelLarge)
                    Text(item.about, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (place != null) {
                        Text(
                            text = "You are at part $place of ${item.sections}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
        }
    }
}

@Composable
private fun Contents(vm: AppViewModel, modifier: Modifier) {
    val book = vm.openBook ?: return
    val place = vm.bookProgress[book.id]
    val listState = rememberLazyListState()
    // Open the contents near where the reader left off.
    LaunchedEffect(book.id, vm.bookSections.size) {
        if (place != null && vm.bookSections.isNotEmpty()) listState.scrollToItem((place - 1).coerceAtLeast(0))
    }
    LazyColumn(modifier, state = listState, contentPadding = PaddingValues(bottom = 32.dp)) {
        item {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(book.author, style = MaterialTheme.typography.titleMedium)
                Text(book.about, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(
                    onClick = { vm.openBookSection(place ?: 1) },
                    enabled = vm.bookSections.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                ) {
                    Text(if (place == null) "Start reading" else "Continue reading")
                }
            }
        }
        itemsIndexed(vm.bookSections, key = { _, s -> s.seq }) { index, section ->
            // Name the part of the book once, above its first section.
            if (section.group.isNotEmpty() && section.group != vm.bookSections.getOrNull(index - 1)?.group) {
                Text(
                    text = section.group,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().clickable { vm.openBookSection(section.seq) }.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = section.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (section.seq == place) FontWeight.Bold else FontWeight.Normal,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
        }
    }
}

@Composable
private fun Reading(vm: AppViewModel, modifier: Modifier) {
    val book = vm.openBook ?: return
    val section = vm.openSection ?: return
    val size = vm.settings.fontSize
    val listState = rememberLazyListState()
    LaunchedEffect(section.seq) { listState.scrollToItem(0) }
    // Many sections open by repeating their own title; it is already shown as the heading.
    val paragraphs = vm.bookParagraphs.let { all ->
        if (all.firstOrNull()?.equals(section.title, ignoreCase = true) == true) all.drop(1) else all
    }

    LazyColumn(modifier, state = listState, contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp)) {
        item {
            if (section.group.isNotEmpty()) {
                Text(section.group, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                text = section.title,
                style = MaterialTheme.typography.headlineSmall,
                fontFamily = LocalReadingFont.current,
                modifier = Modifier.padding(bottom = 12.dp),
            )
        }
        // One paragraph to an item, so that even a very long chapter opens at once.
        items(paragraphs.size) { index ->
            Text(
                text = paragraphs[index],
                fontFamily = LocalReadingFont.current,
                fontSize = size.sp,
                lineHeight = (size * 1.55f).sp,
                modifier = Modifier.padding(bottom = 12.dp),
            )
        }
        item {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                OutlinedButton(onClick = { vm.openBookSection(section.seq - 1) }, enabled = section.seq > 1) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = null)
                    Text("Previous")
                }
                OutlinedButton(onClick = { vm.openBookSection(section.seq + 1) }, enabled = section.seq < book.sections) {
                    Text("Next")
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                }
            }
        }
    }
}
