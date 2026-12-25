package com.pcm.bibleapp.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pcm.bibleapp.AppViewModel
import com.pcm.bibleapp.Overlay
import com.pcm.bibleapp.data.BookIntro

/** Summary, themes and historical background for the chapter being read. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun InsightsScreen(vm: AppViewModel) {
    val book = vm.book
    val bookNotes = vm.bookCompanion
    val notes = vm.chapterCompanion
    val bodySize = (vm.settings.fontSize - 1f).coerceAtLeast(14f)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (book == null) "Insights" else "${book.name} ${vm.chapter}") },
                navigationIcon = {
                    IconButton(onClick = { vm.overlays.remove(Overlay.Insights) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        if (book == null || notes == null) {
            Text(
                "There are no notes for this chapter yet.",
                modifier = Modifier.padding(padding).padding(24.dp),
            )
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
        ) {
            Text(
                text = notes.title,
                style = MaterialTheme.typography.headlineSmall,
                fontFamily = LocalReadingFont.current,
                modifier = Modifier.padding(top = 4.dp),
            )

            Section("Summary")
            Body(notes.summary, bodySize)

            if (notes.themes.isNotEmpty()) {
                Section("Main themes")
                for (theme in notes.themes) Bullet(theme, bodySize)
            }

            Section("Historical and cultural background")
            Body(notes.background, bodySize)

            if (notes.keyVerses.isNotEmpty()) {
                Section("Key verses")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (key in notes.keyVerses) {
                        // Written as "3:16" or "9:20-21"; open at the first verse.
                        val verse = key.substringAfter(':', "").takeWhile { it.isDigit() }.toIntOrNull()
                        AssistChip(
                            onClick = { vm.showInReader(book.id, vm.chapter, verse) },
                            label = { Text("${book.name} $key") },
                        )
                    }
                }
            }

            val linkSections = listOf(
                "Old Testament links" to notes.otLinks,
                "New Testament links" to notes.ntLinks,
                "Related Old Testament passages" to notes.otCrossRefs,
            )
            for ((heading, links) in linkSections) {
                if (links.isEmpty()) continue
                Section(heading)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (link in links) {
                        val ref = vm.parseRef(link)
                        AssistChip(
                            onClick = { if (ref != null) vm.followReference(null, ref.book.id, ref.chapter, ref.verse) },
                            enabled = ref != null,
                            label = { Text(link) },
                        )
                    }
                }
            }

            if (notes.peoplePlaces.isNotEmpty()) {
                Section("People and places")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (name in notes.peoplePlaces) {
                        // Look the name up without any bracketed explanation after it.
                        AssistChip(
                            onClick = { vm.openDictionary(name.substringBefore('(').trim()) },
                            label = { Text(name) },
                        )
                    }
                }
            }

            if (bookNotes != null) {
                BookIntroCard(book.name, bookNotes.intro, bodySize)
            }
        }
    }
}

@Composable
private fun BookIntroCard(bookName: String, intro: BookIntro, bodySize: Float) {
    var open by rememberSaveable { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = shape,
        modifier = Modifier.fillMaxWidth().padding(top = 28.dp),
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().clip(shape).clickable { open = !open }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "About the book of $bookName",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = if (open) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (open) "Hide" else "Show",
                )
            }
            if (open) {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                    Fact("Author", intro.author, bodySize)
                    Fact("Date", intro.date, bodySize)
                    Fact("First readers", intro.audience, bodySize)
                    Fact("Purpose", intro.purpose, bodySize)
                    Fact("Structure", intro.structure, bodySize)
                    if (intro.keyThemes.isNotEmpty()) {
                        Fact("Key themes", intro.keyThemes.joinToString("; "), bodySize)
                    }
                    intro.interpretationNote?.let { Fact("How it is read", it, bodySize) }
                }
            }
        }
    }
}

@Composable
private fun Section(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 24.dp, bottom = 8.dp),
    )
}

@Composable
private fun Body(text: String, size: Float) {
    Text(text, fontFamily = LocalReadingFont.current, fontSize = size.sp, lineHeight = (size * 1.5f).sp)
}

@Composable
private fun Bullet(text: String, size: Float) {
    Row(Modifier.padding(bottom = 6.dp)) {
        Text("•", fontSize = size.sp, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(end = 10.dp))
        Text(text, fontFamily = LocalReadingFont.current, fontSize = size.sp, lineHeight = (size * 1.4f).sp)
    }
}

@Composable
private fun Fact(label: String, text: String, size: Float) {
    if (text.isBlank()) return
    Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
    )
    Body(text, size)
}
