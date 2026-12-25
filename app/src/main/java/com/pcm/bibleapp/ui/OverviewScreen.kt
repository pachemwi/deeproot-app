package com.pcm.bibleapp.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pcm.bibleapp.AppViewModel
import com.pcm.bibleapp.Overlay
import com.pcm.bibleapp.ShownPassage
import com.pcm.bibleapp.data.OverviewBlock
import kotlinx.coroutines.launch

/** A beginner's overview of the whole Bible, in sections that open and close. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun OverviewScreen(vm: AppViewModel) {
    val overview = vm.overview
    val scope = rememberCoroutineScope()
    var passage by remember { mutableStateOf<ShownPassage?>(null) }
    val bodySize = (vm.settings.fontSize - 1f).coerceAtLeast(14f)

    fun openReference(reference: String) {
        scope.launch {
            val found = vm.passageFor(reference)
            // A whole chapter is better read in the Bible itself than in a pop-up.
            if (found != null && found.text.isEmpty()) vm.showInReader(found.bookId, found.chapter, null) else passage = found
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Bible overview") },
                navigationIcon = {
                    IconButton(onClick = { vm.overlays.remove(Overlay.Overview) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        if (overview == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp)) {
            item {
                Text(overview.title, style = MaterialTheme.typography.headlineSmall, fontFamily = LocalReadingFont.current, modifier = Modifier.padding(bottom = 8.dp))
            }
            items(overview.sections.size) { index ->
                val section = overview.sections[index]
                val open = index in vm.overviewOpen
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { if (open) vm.overviewOpen.remove(index) else vm.overviewOpen.add(index) }
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(section.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            Icon(if (open) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, contentDescription = if (open) "Close" else "Open")
                        }
                        if (open) {
                            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                                for (block in section.blocks) {
                                    Block(block, bodySize, { vm.parseRef(it) != null }, ::openReference) { code -> vm.openBook(code) }
                                }
                            }
                        }
                    }
                }
            }
            if (overview.quiz != null) {
                item {
                    Button(onClick = { vm.openOverviewQuiz() }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                        Text("Test yourself: ${overview.quiz.questions.size} questions")
                    }
                }
            }
            items(overview.notes) { note ->
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodySmall,
                    fontStyle = FontStyle.Italic,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp),
                )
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Block(
    block: OverviewBlock,
    bodySize: Float,
    isPassage: (String) -> Boolean,
    onReference: (String) -> Unit,
    onBook: (String) -> Unit,
) {
    when (block) {
        is OverviewBlock.Paragraph -> Text(
            text = block.text,
            fontFamily = LocalReadingFont.current,
            fontSize = bodySize.sp,
            lineHeight = (bodySize * 1.5f).sp,
            modifier = Modifier.padding(bottom = 10.dp),
        )

        is OverviewBlock.Subheading -> Text(
            text = block.text,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
        )

        is OverviewBlock.Item -> Column(Modifier.padding(bottom = 10.dp)) {
            if (block.title != null) Text(block.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
            Text(
                text = if (block.title == null) "•  ${block.text}" else block.text,
                fontFamily = LocalReadingFont.current,
                fontSize = bodySize.sp,
                lineHeight = (bodySize * 1.5f).sp,
            )
            if (block.references.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (reference in block.references) {
                        // "The Gospels" names no single passage, so it is shown but cannot be opened.
                        AssistChip(onClick = { onReference(reference) }, enabled = isPassage(reference), label = { Text(reference) })
                    }
                }
            }
        }

        is OverviewBlock.Fact -> Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            Row {
                Text(block.label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.4f).padding(end = 12.dp))
                Text(block.value, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(0.6f))
            }
            if (block.detail != null) {
                Text(block.detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
            }
            HorizontalDivider(Modifier.padding(top = 6.dp))
        }

        is OverviewBlock.BookLink -> Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable { onBook(block.code) }
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(block.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
                Text(block.detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Open")
        }
    }
}
