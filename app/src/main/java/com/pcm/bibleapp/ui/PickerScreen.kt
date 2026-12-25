package com.pcm.bibleapp.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pcm.bibleapp.AppViewModel
import com.pcm.bibleapp.Overlay
import com.pcm.bibleapp.data.Book

/** Choose a book, then a chapter, then a verse. Passages opened lately are listed at the top. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickerScreen(vm: AppViewModel) {
    var chosen by remember { mutableStateOf<Book?>(null) }
    var chosenChapter by remember { mutableStateOf<Int?>(null) }
    var showOld by remember { mutableStateOf(vm.book?.isOldTestament ?: false) }
    val close = { vm.overlays.remove(Overlay.Picker); Unit }
    val picked = chosen
    val pickedChapter = chosenChapter

    // One step back: from the verses to the chapters (or the books, for a one-chapter book), then to the books.
    val back = {
        when {
            pickedChapter != null && picked != null && picked.chapters > 1 -> chosenChapter = null
            picked != null -> { chosenChapter = null; chosen = null }
            else -> close()
        }
    }
    BackHandler(enabled = picked != null) { back() }

    /** Shows the verses of a chapter, or opens it straight away while the verse counts are still loading. */
    fun chooseChapter(book: Book, number: Int) {
        if (vm.verseCounts[book.id to number] == null) {
            vm.open(book, number)
            close()
        } else {
            chosen = book
            chosenChapter = number
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        when {
                            picked == null -> "Choose a book"
                            pickedChapter == null -> picked.name
                            picked.chapters == 1 -> "${picked.name}: choose a verse"
                            else -> "${picked.name} $pickedChapter: choose a verse"
                        },
                    )
                },
                navigationIcon = {
                    IconButton(onClick = back) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            when {
                picked == null -> {
                    RecentRow(vm, onOpened = close)
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(selected = showOld, onClick = { showOld = true }, label = { Text("Old Testament") })
                        FilterChip(selected = !showOld, onClick = { showOld = false }, label = { Text("New Testament") })
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 150.dp),
                        contentPadding = PaddingValues(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(vm.books.filter { it.isOldTestament == showOld }, key = { it.id }) { book ->
                            val isCurrent = book.id == vm.book?.id
                            Tile(
                                selected = isCurrent,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                                onClick = { if (book.chapters == 1) chooseChapter(book, 1) else chosen = book },
                            ) {
                                Text(
                                    text = book.name,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                                )
                            }
                        }
                    }
                }

                pickedChapter == null -> NumberGrid(
                    count = picked.chapters,
                    current = if (picked.id == vm.book?.id) vm.chapter else null,
                ) { number -> chooseChapter(picked, number) }

                else -> NumberGrid(
                    count = vm.verseCounts[picked.id to pickedChapter] ?: 0,
                    current = null,
                    header = {
                        OutlinedButton(
                            onClick = {
                                vm.open(picked, pickedChapter)
                                close()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(if (picked.chapters == 1) "Read the whole book" else "Read the whole chapter")
                        }
                    },
                ) { verse ->
                    vm.open(picked, pickedChapter, verse)
                    close()
                }
            }
        }
    }
}

/** The passages opened lately, newest first, as a row of chips that open them again. */
@Composable
private fun RecentRow(vm: AppViewModel, onOpened: () -> Unit) {
    val recent = vm.settings.recent
    if (recent.isEmpty() || vm.books.isEmpty()) return
    Column(Modifier.padding(bottom = 12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Default.Refresh,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(end = 8.dp),
            )
            Text("Recently opened", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            TextButton(onClick = { vm.settings.clearRecent() }) { Text("Clear") }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(recent, key = { "${it.bookId}.${it.chapter}" }) { place ->
                AssistChip(
                    onClick = {
                        vm.openRecent(place)
                        onOpened()
                    },
                    label = { Text(vm.placeLabel(place.bookId, place.chapter, place.verse)) },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                )
            }
        }
    }
}

/** A grid of numbered squares, for chapters or verses, with optional content above it. */
@Composable
private fun NumberGrid(
    count: Int,
    current: Int?,
    header: (@Composable () -> Unit)? = null,
    onPick: (Int) -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 60.dp),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (header != null) {
            item(span = { GridItemSpan(maxLineSpan) }) { header() }
        }
        items((1..count).toList()) { number ->
            val isCurrent = number == current
            Tile(selected = isCurrent, modifier = Modifier.aspectRatio(1f), onClick = { onPick(number) }) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = number.toString(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}

@Composable
private fun Tile(selected: Boolean, modifier: Modifier, onClick: () -> Unit, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Surface(
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        shape = shape,
        modifier = modifier.clip(shape).clickable(onClick = onClick),
        content = content,
    )
}
