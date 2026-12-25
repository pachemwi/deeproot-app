package com.pcm.bibleapp.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Surface
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.FloatingActionButton
import com.pcm.bibleapp.audio.AudioPlayer
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pcm.bibleapp.AppViewModel
import com.pcm.bibleapp.Overlay
import com.pcm.bibleapp.data.BibleDb
import com.pcm.bibleapp.data.OnlineBible
import com.pcm.bibleapp.data.Verse
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(vm: AppViewModel, listState: LazyListState, dark: Boolean) {
    val context = LocalContext.current
    val book = vm.book
    val notes = vm.chapterCompanion
    var selected by remember { mutableStateOf<Verse?>(null) }
    var focusVerse by remember { mutableStateOf<Int?>(null) }
    var translationMenu by remember { mutableStateOf(false) }
    var preferencesMenu by remember { mutableStateOf(false) }

    // After a chapter loads, jump to the requested verse (or the top) and briefly outline it.
    LaunchedEffect(vm.scrollRequest) {
        val request = vm.scrollRequest ?: return@LaunchedEffect
        // Returning to this tab must not replay a jump that already happened.
        if (request === vm.handledScrollRequest) return@LaunchedEffect
        vm.handledScrollRequest = request
        val index = request.verse?.let { wanted -> vm.verses.indexOfFirst { it.number == wanted } } ?: -1
        listState.scrollToItem(if (index >= 0) index + 1 else 0) // +1 skips the heading item
        if (index >= 0) {
            focusVerse = request.verse
            delay(2500)
            focusVerse = null
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = book != null) { vm.overlays.add(Overlay.Picker) }
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (book == null) "Bible" else "${book.name} ${vm.chapter}",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Icon(Icons.Default.ArrowDropDown, contentDescription = "Choose book and chapter")
                    }
                },
                actions = {
                    IconButton(onClick = { vm.overlays.add(Overlay.Search) }) {
                        Icon(Icons.Default.Search, contentDescription = "Search the Bible")
                    }
                    if (notes != null) {
                        IconButton(onClick = { vm.overlays.add(Overlay.Insights) }) {
                            Icon(Icons.Default.Info, contentDescription = "Chapter insights")
                        }
                    }
                    Box {
                        TextButton(onClick = { preferencesMenu = true }) {
                            Text("Aa", style = MaterialTheme.typography.titleMedium)
                        }
                        PreferencesMenu(preferencesMenu, { preferencesMenu = false }, vm.settings)
                    }
                    Box {
                        TextButton(onClick = { translationMenu = true }) { Text(vm.settings.translation) }
                        DropdownMenu(expanded = translationMenu, onDismissRequest = { translationMenu = false }) {
                            for ((code, name) in BibleDb.TRANSLATIONS) {
                                DropdownMenuItem(
                                    text = { Text("$code  ·  $name") },
                                    onClick = {
                                        translationMenu = false
                                        vm.changeTranslation(code)
                                    },
                                )
                            }
                            // Copyrighted translations: not in the app, but one tap away on the web.
                            if (book != null) {
                                HorizontalDivider()
                                Text(
                                    text = "Read this chapter online",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                )
                                for (online in OnlineBible.ALL) {
                                    DropdownMenuItem(
                                        text = { Text("${online.code}  \u00B7  ${online.name}") },
                                        onClick = {
                                            translationMenu = false
                                            openWeb(context, online.urlFor(book, vm.chapter))
                                        },
                                    )
                                }
                            }
                        }
                    }
                },
            )
        },
        bottomBar = {
            Column {
            if (AudioPlayer.active) AudioBar()
            // Shown after following a cross-reference, until the reader goes back or dismisses it.
            val place = vm.returnPlace
            if (place != null) {
                Surface(color = MaterialTheme.colorScheme.primaryContainer, tonalElevation = 3.dp) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { vm.returnToPlace() }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = "Back to ${place.label}",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = { vm.forgetReturnPlace() }) {
                            Icon(Icons.Default.Clear, contentDescription = "Stay here")
                        }
                    }
                }
            }
            }
        },
        floatingActionButton = {
            // Starts the audio Bible at the first verse on screen. Its controls replace this button.
            if (!AudioPlayer.active && book != null && vm.error == null) {
                FloatingActionButton(onClick = {
                    val top = listState.firstVisibleItemIndex
                    val from = if (top <= 0) null else vm.verses.getOrNull(top - 1)?.number
                    AudioPlayer.play(context, book.id, vm.chapter, from, vm.settings.translation)
                }) {
                    Icon(Icons.Default.PlayArrow, contentDescription = "Listen to this chapter")
                }
            }
        },
    ) { padding ->
        // The phone's Back button also returns to the passage a cross-reference was followed from.
        BackHandler(enabled = vm.returnPlace != null) { vm.returnToPlace() }
        val error = vm.error
        if (error != null) {
            Box(Modifier.fillMaxSize().padding(padding).padding(24.dp), contentAlignment = Alignment.Center) {
                Text(error, color = MaterialTheme.colorScheme.error)
            }
            return@Scaffold
        }
        if (book == null) return@Scaffold

        val fontSize = vm.settings.fontSize

        // The verse being read aloud, when it belongs to the chapter on screen.
        val audioVerse = if (AudioPlayer.active && AudioPlayer.bookId == book.id && AudioPlayer.chapter == vm.chapter) {
            AudioPlayer.verse.takeIf { it > 0 }
        } else {
            null
        }
        // Keep the verse being read in view.
        LaunchedEffect(audioVerse) {
            if (audioVerse != null && AudioPlayer.playing) {
                val index = vm.verses.indexOfFirst { it.number == audioVerse }
                if (index >= 0) listState.animateScrollToItem(index + 1, scrollOffset = -160)
            }
        }
        // When the reading moves on to the next chapter, turn the page with it, unless the
        // reader has gone to look at something else.
        var followed by remember { mutableStateOf(AudioPlayer.bookId to AudioPlayer.chapter) }
        LaunchedEffect(AudioPlayer.bookId, AudioPlayer.chapter) {
            val now = AudioPlayer.bookId to AudioPlayer.chapter
            if (AudioPlayer.active && followed == (book.id to vm.chapter) && now != followed) {
                vm.openById(now.first, now.second, null, remember = false)
            }
            followed = now
        }
        LaunchedEffect(AudioPlayer.error) {
            AudioPlayer.error?.let {
                Toast.makeText(context, it, Toast.LENGTH_LONG).show()
                AudioPlayer.error = null
            }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        ) {
            item(key = "heading") {
                Column(Modifier.padding(horizontal = 8.dp, vertical = 12.dp)) {
                    Text(
                        text = if (book.chapters == 1) book.name else "${book.name} ${vm.chapter}",
                        style = MaterialTheme.typography.headlineSmall,
                        fontFamily = LocalReadingFont.current,
                    )
                    if (notes != null) {
                        Text(
                            text = notes.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = LocalReadingFont.current,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        // The same button also closes the chapter, for reading the notes afterwards.
                        InsightsButton(Modifier.padding(top = 12.dp)) { vm.overlays.add(Overlay.Insights) }
                    }
                }
            }
            items(vm.verses, key = { it.number }) { verse ->
                val title = if (vm.settings.sectionTitles) vm.sectionTitles[verse.number] else null
                // Skip a section title that only repeats the chapter title shown just above it.
                if (title != null && !title.equals(notes?.title, ignoreCase = true)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 18.dp, bottom = 4.dp),
                    )
                }
                VerseRow(
                    verse = verse,
                    red = if (vm.settings.redLetters) redLetterColor(dark) else null,
                    fontSize = fontSize,
                    highlight = vm.highlights[verse.number]?.let { highlighterColor(it, dark) },
                    bookmarked = verse.number in vm.bookmarks,
                    hasNote = verse.number in vm.journalVerses,
                    focused = verse.number == focusVerse || verse.number == audioVerse,
                    onClick = { selected = verse },
                )
            }
            item(key = "footer") {
                Column(Modifier.padding(horizontal = 8.dp)) {
                    if (vm.readingFromPlan != null) {
                        Button(
                            onClick = { vm.returnToPlan() },
                            modifier = Modifier.fillMaxWidth().padding(top = 20.dp),
                        ) {
                            Text("Back to reading plan")
                        }
                    }
                    // After the chapter: its quiz where there is one, otherwise the study notes again.
                    // (The notes button stays at the top of every chapter.)
                    val quiz = vm.chapterQuiz
                    if (quiz != null) {
                        val best = vm.quizBest
                        BigButton(
                            icon = Icons.Default.Edit,
                            title = "Chapter quiz",
                            detail = when {
                                best == null -> "Tap to test what you have read"
                                best >= quiz.passMarkPercent -> "Passed. Your best score is $best%"
                                else -> "Your best score is $best%. Tap to try again"
                            },
                            modifier = Modifier.padding(top = 20.dp),
                        ) { vm.openQuiz() }
                    } else if (notes != null) {
                        InsightsButton(Modifier.padding(top = 20.dp)) { vm.overlays.add(Overlay.Insights) }
                    }
                    Row(
                        // Extra room below, so the round Listen button never sits on top of Next.
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = if (AudioPlayer.active) 24.dp else 96.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        OutlinedButton(onClick = { vm.previousChapter() }, enabled = vm.hasPrevious) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = null)
                            Text("Previous")
                        }
                        OutlinedButton(onClick = { vm.nextChapter() }, enabled = vm.hasNext) {
                            Text("Next")
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                        }
                    }
                }
            }
        }
    }

    val verse = selected
    if (verse != null && book != null) {
        val reference = "${book.name} ${vm.chapter}:${verse.number}"
        ModalBottomSheet(onDismissRequest = { selected = null }) {
            VerseActions(
                reference = reference,
                translation = vm.settings.translation,
                verse = verse,
                dark = dark,
                currentHighlight = vm.highlights[verse.number],
                bookmarked = verse.number in vm.bookmarks,
                onHighlight = { vm.setHighlight(verse.number, it) },
                onBookmark = { vm.toggleBookmark(verse.number) },
                onStudy = { vm.openStudy(verse.number) },
                onCompare = { vm.openStudy(verse.number, STUDY_TAB_VERSIONS) },
                onListen = { AudioPlayer.play(context, book.id, vm.chapter, verse.number, vm.settings.translation) },
                memorising = vm.isMemoryVerse(verse.number),
                onMemory = {
                    val adding = !vm.isMemoryVerse(verse.number)
                    vm.toggleMemoryVerse(verse.number)
                    Toast.makeText(
                        context,
                        if (adding) "Added. Practise it under Study, Memory verses" else "Removed from memory verses",
                        Toast.LENGTH_SHORT,
                    ).show()
                },
                onJournal = { vm.newJournalEntry(book.id, vm.chapter, verse.number) },
                onDone = { selected = null },
            )
        }
    }
}

/**
 * The way into the chapter's study notes. A solid, coloured button with an arrow, so that it
 * plainly reads as something to tap and not as a caption.
 */
@Composable
private fun InsightsButton(modifier: Modifier = Modifier, onClick: () -> Unit) {
    BigButton(Icons.Default.Info, "Summary, themes and background", "Tap to read about this chapter", modifier, onClick)
}

/** A solid, full-width button with an icon, two lines of text and an arrow. */
@Composable
private fun BigButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    detail: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Icon(icon, contentDescription = null)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(detail, style = MaterialTheme.typography.bodySmall)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
    }
}

@Composable
private fun VerseRow(
    verse: Verse,
    red: Color?,
    fontSize: Float,
    highlight: Color?,
    bookmarked: Boolean,
    hasNote: Boolean,
    focused: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(6.dp)
    val numberColor = MaterialTheme.colorScheme.primary
    Text(
        text = buildAnnotatedString {
            withStyle(SpanStyle(color = numberColor, fontWeight = FontWeight.Bold, fontSize = (fontSize * 0.7f).sp)) {
                append("${verse.number}  ")
            }
            val start = length
            append(verse.text)
            if (red != null) {
                for (range in verse.red) addStyle(SpanStyle(color = red), start + range.first, start + range.last + 1)
            }
            if (bookmarked) {
                withStyle(SpanStyle(color = numberColor)) { append("  ★") }
            }
            if (hasNote) {
                withStyle(SpanStyle(color = numberColor)) { append("  ✎") }
            }
        },
        fontFamily = LocalReadingFont.current,
        fontSize = fontSize.sp,
        lineHeight = (fontSize * 1.55f).sp,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 1.dp)
            .clip(shape)
            .then(if (highlight != null) Modifier.background(highlight) else Modifier)
            .then(if (focused) Modifier.border(2.dp, numberColor, shape) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

@Composable
private fun VerseActions(
    reference: String,
    translation: String,
    verse: Verse,
    dark: Boolean,
    currentHighlight: Int?,
    bookmarked: Boolean,
    onHighlight: (Int?) -> Unit,
    onBookmark: () -> Unit,
    onStudy: () -> Unit,
    onCompare: () -> Unit,
    onListen: () -> Unit,
    memorising: Boolean,
    onMemory: () -> Unit,
    onJournal: () -> Unit,
    onDone: () -> Unit,
) {
    val context = LocalContext.current
    val shareText = "${verse.text}\n$reference ($translation)"

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 16.dp)
    ) {
        Text(reference, style = MaterialTheme.typography.titleLarge, fontFamily = LocalReadingFont.current)
        Text(
            text = verse.text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
        )

        Button(
            onClick = {
                onDone()
                onStudy()
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Study this verse")
        }
        OutlinedButton(
            onClick = {
                onDone()
                onCompare()
            },
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
        ) {
            Text("Compare translations")
        }

        Text("Highlight", style = MaterialTheme.typography.labelLarge)
        Row(Modifier.padding(top = 8.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            for (index in 0 until highlighterCount) {
                val isCurrent = currentHighlight == index
                Box(
                    modifier = Modifier
                        .padding(end = 12.dp)
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(highlighterColor(index, dark))
                        .border(
                            width = if (isCurrent) 3.dp else 1.dp,
                            color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            shape = CircleShape,
                        )
                        .clickable {
                            onHighlight(index)
                            onDone()
                        },
                )
            }
            if (currentHighlight != null) {
                IconButton(onClick = {
                    onHighlight(null)
                    onDone()
                }) {
                    Icon(Icons.Default.Clear, contentDescription = "Remove highlight")
                }
            }
        }

        HorizontalDivider()
        Spacer(Modifier.height(4.dp))
        ActionRow(Icons.Default.Star, if (bookmarked) "Remove bookmark" else "Bookmark this verse") {
            onBookmark()
            onDone()
        }
        ActionRow(Icons.Default.PlayArrow, "Listen from here") {
            onDone()
            onListen()
        }
        ActionRow(Icons.Default.Favorite, if (memorising) "Remove from memory verses" else "Add to memory verses") {
            onMemory()
            onDone()
        }
        ActionRow(Icons.Default.Edit, "Write a journal note") {
            onDone()
            onJournal()
        }
        ActionRow(Icons.Default.Info, "Copy") {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText(reference, shareText))
            Toast.makeText(context, "Copied $reference", Toast.LENGTH_SHORT).show()
            onDone()
        }
        ActionRow(Icons.Default.Share, "Share") {
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, shareText)
            context.startActivity(Intent.createChooser(send, "Share $reference"))
            onDone()
        }
    }
}

@Composable
private fun ActionRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(16.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}
