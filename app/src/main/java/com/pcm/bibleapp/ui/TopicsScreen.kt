package com.pcm.bibleapp.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pcm.bibleapp.AppViewModel
import com.pcm.bibleapp.Overlay
import com.pcm.bibleapp.data.OutlineLine
import com.pcm.bibleapp.data.TopicDetail

/** How many reference buttons a heading shows before "Show all". Some headings have hundreds. */
private const val REFS_SHOWN = 12

/** "What does the Bible say about…": a searchable list of topics, and the verses for the one chosen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopicsScreen(vm: AppViewModel) {
    val detail = vm.topicDetail
    BackHandler(enabled = detail != null) { vm.closeTopic() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(detail?.name ?: "Topics", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = { if (detail != null) vm.closeTopic() else vm.overlays.remove(Overlay.Topics) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        if (detail != null) {
            TopicPage(vm, detail, Modifier.fillMaxSize().padding(padding))
            return@Scaffold
        }

        Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
            OutlinedTextField(
                value = vm.topicQuery,
                onValueChange = { vm.updateTopicQuery(it) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                singleLine = true,
                placeholder = { Text("What does the Bible say about…") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (vm.topicQuery.isNotEmpty()) {
                        IconButton(onClick = { vm.updateTopicQuery("") }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear")
                        }
                    }
                },
            )
            if (vm.topicList.isEmpty()) {
                Text(
                    text = "No topic matches these letters. Try a shorter or different word.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
            LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
                items(vm.topicList, key = { it.id }) { topic ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { vm.openTopic(topic) }
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(topic.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Text(
                            text = if (topic.verses == 1) "1 passage" else "${topic.verses} passages",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                }
            }
        }
    }
}

@Composable
private fun TopicPage(vm: AppViewModel, detail: TopicDetail, modifier: Modifier) {
    val hasBoth = detail.keyVerses.isNotEmpty() && detail.outline.isNotEmpty()
    // Start on the ranked verses when there are any; the outline is the fuller, more formal listing.
    var tab by remember(detail.name) { mutableIntStateOf(if (detail.keyVerses.isNotEmpty()) 0 else 1) }

    LazyColumn(modifier = modifier, contentPadding = PaddingValues(bottom = 32.dp)) {
        if (hasBoth) {
            item {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(selected = tab == 0, onClick = { tab = 0 }, label = { Text("Key verses") })
                    FilterChip(selected = tab == 1, onClick = { tab = 1 }, label = { Text("Full outline") })
                }
            }
        }
        if (tab == 0) {
            items(detail.keyVerses) { (label, ref) ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clickable { vm.showInReader(ref.bookId, ref.chapter, ref.verse) }
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = ref.text,
                        style = MaterialTheme.typography.bodyLarge,
                        fontFamily = LocalReadingFont.current,
                    )
                }
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
            }
        } else {
            item {
                Text(
                    text = "From Nave's Topical Bible. Tap a reference to read it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            items(detail.outline) { line -> OutlineRow(vm, line) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OutlineRow(vm: AppViewModel, line: OutlineLine) {
    var showAll by remember(line) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        val see = line.see
        if (see != null) {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { vm.openTopic(see) }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "See also: ${see.name}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
            }
            return@Column
        }
        line.heading?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodyLarge,
                // A heading with nothing under it introduces the lines that follow.
                fontWeight = if (line.refs.isEmpty()) FontWeight.Bold else FontWeight.Normal,
            )
        }
        if (line.refs.isNotEmpty()) {
            val shown = if (showAll) line.refs else line.refs.take(REFS_SHOWN)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((label, ref) in shown) {
                    AssistChip(
                        onClick = { vm.showInReader(ref.bookId, ref.chapter, ref.verse) },
                        label = { Text(label) },
                    )
                }
            }
            if (line.refs.size > REFS_SHOWN && !showAll) {
                TextButton(onClick = { showAll = true }) { Text("Show all ${line.refs.size} references") }
            }
        }
    }
}
