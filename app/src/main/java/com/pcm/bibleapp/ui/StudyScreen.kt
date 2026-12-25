package com.pcm.bibleapp.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import com.pcm.bibleapp.data.EasyEnglishLinks
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pcm.bibleapp.AppViewModel
import com.pcm.bibleapp.Overlay
import androidx.compose.foundation.layout.FlowRow
import com.pcm.bibleapp.data.BibleDb
import com.pcm.bibleapp.data.OnlineBible
import androidx.compose.material3.AssistChip
import com.pcm.bibleapp.data.StrongsEntry

private val STUDY_TABS = listOf("Words", "Cross-references", "Commentary", "Versions")

/** Position of the side-by-side translations in [STUDY_TABS]. */
const val STUDY_TAB_VERSIONS = 3

/** Deeper study of one verse: the original words, related passages, and commentary. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudyScreen(vm: AppViewModel) {
    val study = vm.study
    val tab = vm.studyTab
    val listState = rememberLazyListState()
    var word by remember { mutableStateOf<StrongsEntry?>(null) }
    val bodySize = (vm.settings.fontSize - 1f).coerceAtLeast(14f)
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(study?.reference ?: "Study") },
                navigationIcon = {
                    IconButton(onClick = { vm.overlays.remove(Overlay.Study) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        bottomBar = {
            val previous = vm.studyStepKind(-1)
            val next = vm.studyStepKind(1)
            Surface(tonalElevation = 3.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    OutlinedButton(onClick = { vm.stepStudy(-1) }, enabled = previous != null) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = null)
                        Text(if (previous == "chapter") "Previous chapter" else "Previous verse")
                    }
                    OutlinedButton(onClick = { vm.stepStudy(1) }, enabled = next != null) {
                        Text(if (next == "chapter") "Next chapter" else "Next verse")
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                    }
                }
            }
        },
    ) { padding ->
        // Start each verse at the top of its page.
        LaunchedEffect(study?.reference) { listState.scrollToItem(0) }
        if (study == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(bottom = 32.dp),
        ) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                ) {
                    Text(
                        text = study.text,
                        fontFamily = LocalReadingFont.current,
                        fontSize = bodySize.sp,
                        lineHeight = (bodySize * 1.5f).sp,
                        modifier = Modifier.padding(16.dp),
                    )
                }
                // Wraps onto a second line on narrow phones, so no tab is hidden off the edge.
                FlowRow(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    STUDY_TABS.forEachIndexed { index, label ->
                        FilterChip(selected = tab == index, onClick = { vm.studyTab = index }, label = { Text(label) })
                    }
                }
            }

            when (tab) {
                0 -> {
                    item {
                        Note(
                            if (study.words.isEmpty()) {
                                "No original-language words are recorded for this verse."
                            } else {
                                "The Hebrew or Greek word behind each part of the King James wording. Tap one for its meaning."
                            }
                        )
                    }
                    itemsIndexed(study.words) { _, (english, entry) ->
                        Column(
                            Modifier.fillMaxWidth().clickable { word = entry }.padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = english,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(entry.id, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            }
                            Text(
                                text = "${entry.lemma}  ${entry.translit}",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = entry.definition,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    }
                }

                STUDY_TAB_VERSIONS -> {
                    item { Note("This verse in each translation in the app.") }
                    items(study.versions) { (code, name, text) ->
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                            Text(
                                text = "$code  \u00B7  $name",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(bottom = 4.dp),
                            )
                            Text(
                                text = text,
                                fontFamily = LocalReadingFont.current,
                                fontSize = bodySize.sp,
                                lineHeight = (bodySize * 1.5f).sp,
                            )
                        }
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    }
                    vm.books.firstOrNull { it.id == study.bookId }?.let { book ->
                        item {
                            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                Text("Other translations online", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "Opens the verse on BibleGateway or YouVersion. Needs internet.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(bottom = 4.dp),
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    for (online in OnlineBible.ALL) {
                                        AssistChip(
                                            onClick = { openWeb(context, online.urlFor(book, study.chapter, study.verse)) },
                                            label = { Text(online.code) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    if (study.crossRefs.isNotEmpty()) item {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Show in", style = MaterialTheme.typography.labelLarge)
                            for ((code, _) in BibleDb.TRANSLATIONS) {
                                FilterChip(
                                    selected = vm.crossRefTranslation == code,
                                    onClick = { vm.chooseCrossRefTranslation(code) },
                                    label = { Text(code) },
                                )
                            }
                        }
                    }
                    if (study.crossRefs.isEmpty()) item { Note("No cross-references are recorded for this verse.") }
                    items(study.crossRefs) { (label, ref) ->
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clickable { vm.followReference(study.verse, ref.bookId, ref.chapter, ref.verse) }
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(ref.text, style = MaterialTheme.typography.bodyLarge, fontFamily = LocalReadingFont.current)
                        }
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    }
                }

                else -> {
                    EasyEnglishLinks.urlFor(study.bookId, study.chapter)?.let { url ->
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        try {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                        } catch (e: ActivityNotFoundException) {
                                            Toast.makeText(context, "No web browser is installed", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                            ) {
                                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("EasyEnglish commentary", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "Simple English. Opens easyenglish.bible in your browser; needs internet.",
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                    }
                                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                                }
                            }
                        }
                    }
                    if (study.commentaries.isEmpty()) item { Note("No commentary is stored in the app for this verse.") }
                    items(study.commentaries) { (name, entry) ->
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                            Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = if (entry.fromVerse == entry.toVerse) {
                                    "On verse ${entry.fromVerse}"
                                } else {
                                    "On verses ${entry.fromVerse}–${entry.toVerse}"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(bottom = 8.dp),
                            )
                            Text(
                                text = entry.text,
                                fontFamily = LocalReadingFont.current,
                                fontSize = bodySize.sp,
                                lineHeight = (bodySize * 1.5f).sp,
                            )
                        }
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    }
                }
            }
        }
    }

    word?.let { entry ->
        ModalBottomSheet(onDismissRequest = { word = null }) {
            WordDetail(entry) {
                word = null
                vm.searchStrongs(entry.id)
            }
        }
    }
}

@Composable
private fun Note(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@Composable
private fun WordDetail(entry: StrongsEntry, onFindVerses: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 16.dp)
    ) {
        Text(entry.lemma, style = MaterialTheme.typography.displaySmall)
        Text(
            text = listOf(entry.translit, entry.pronunciation).filter { it.isNotBlank() }.joinToString("  ·  "),
            style = MaterialTheme.typography.titleMedium,
            fontStyle = FontStyle.Italic,
        )
        Text(
            text = "${entry.language}  ·  Strong's ${entry.id}",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 4.dp),
        )
        Fact("Meaning", entry.definition)
        Fact("Origin", entry.derivation)
        Fact("Translated in the King James Version as", entry.kjvUsage)
        Button(onClick = onFindVerses, modifier = Modifier.fillMaxWidth().padding(top = 20.dp)) {
            Text("Find every verse with this word")
        }
    }
}

@Composable
private fun Fact(label: String, text: String) {
    if (text.isBlank()) return
    Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 16.dp, bottom = 2.dp),
    )
    Text(text, style = MaterialTheme.typography.bodyLarge, fontFamily = LocalReadingFont.current)
}

/** Easton's Bible Dictionary: a list of headwords to search, and the article for the one chosen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DictionaryScreen(vm: AppViewModel) {
    val article = vm.dictionaryArticle
    val bodySize = (vm.settings.fontSize - 1f).coerceAtLeast(14f)
    BackHandler(enabled = article != null) { vm.readDictionaryArticle(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(article?.first ?: "Bible dictionary") },
                navigationIcon = {
                    IconButton(onClick = {
                        if (article != null) vm.readDictionaryArticle(null) else vm.overlays.remove(Overlay.Dictionary)
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        if (article != null) {
            Text(
                text = article.second,
                fontFamily = LocalReadingFont.current,
                fontSize = bodySize.sp,
                lineHeight = (bodySize * 1.5f).sp,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 32.dp),
            )
            return@Scaffold
        }

        Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
            OutlinedTextField(
                value = vm.dictionaryQuery,
                onValueChange = { vm.updateDictionaryQuery(it) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                singleLine = true,
                placeholder = { Text("Type a name, place or word") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (vm.dictionaryQuery.isNotEmpty()) {
                        IconButton(onClick = { vm.updateDictionaryQuery("") }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear")
                        }
                    }
                },
            )
            if (vm.dictionaryTerms.isEmpty()) {
                Note("Nothing in the dictionary starts with these letters.")
            }
            LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
                items(vm.dictionaryTerms, key = { it }) { term ->
                    Text(
                        text = term,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { vm.readDictionaryArticle(term) }
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                    )
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                }
            }
        }
    }
}
