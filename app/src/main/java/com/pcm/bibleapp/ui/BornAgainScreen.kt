package com.pcm.bibleapp.ui

import android.widget.Toast
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pcm.bibleapp.AppViewModel
import com.pcm.bibleapp.Overlay
import com.pcm.bibleapp.ShownPassage
import com.pcm.bibleapp.data.BornAgain
import com.pcm.bibleapp.data.BornAgainAction
import com.pcm.bibleapp.data.BornAgainPoint
import com.pcm.bibleapp.data.BornAgainStep
import com.pcm.bibleapp.data.shareToWhatsApp
import kotlinx.coroutines.launch

/** "Now that you are born again": first steps for a new believer, one card per step. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BornAgainScreen(vm: AppViewModel) {
    val context = LocalContext.current
    val guide = remember { BornAgain.load(context) }
    val scope = rememberCoroutineScope()
    // -1 means every step is closed; the first one starts open.
    var open by rememberSaveable { mutableIntStateOf(0) }
    var passage by remember { mutableStateOf<ShownPassage?>(null) }

    val showPassage: (String) -> Unit = { reference -> scope.launch { passage = vm.passageFor(reference) } }
    val runAction: (BornAgainAction) -> Unit = { action ->
        when (action.type) {
            "memory" -> {
                val added = action.ref != null && vm.addMemoryVerseRef(action.ref)
                Toast.makeText(context, if (added) "${action.ref} is in your memory verses" else "That verse could not be added", Toast.LENGTH_SHORT).show()
            }
            "plan" -> action.id?.let { vm.openOrStartPlan(it) }
            "alarm" -> vm.showAlarms()
            "journal" -> vm.newJournalEntryTitled(action.title ?: "")
            "read" -> action.ref?.let(showPassage)
            "share" -> shareToWhatsApp(context, guide.share)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Born again") },
                navigationIcon = {
                    IconButton(onClick = { vm.overlays.remove(Overlay.BornAgain) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp)) {
            item {
                Text(guide.title, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
                Text(guide.subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                for (para in guide.intro) Paragraph(para)
                Text(
                    text = "Tap a step to read it. Tap a Bible reference to read the verses.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp, bottom = 8.dp),
                )
            }
            items(guide.steps.size) { index ->
                StepCard(
                    number = index + 1,
                    step = guide.steps[index],
                    isOpen = open == index,
                    onToggle = { open = if (open == index) -1 else index },
                    onReference = showPassage,
                    onAction = runAction,
                )
            }
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(guide.routineTitle, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        Paragraph(guide.routineIntro)
                        Points(guide.routine, numbered = true)
                    }
                }
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                ) {
                    Text(
                        text = "\uD83C\uDF31  " + guide.closing,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(16.dp),
                    )
                }
                OutlinedButton(onClick = { shareToWhatsApp(context, guide.share) }, modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
                    Text("Share these steps on WhatsApp")
                }
            }
        }
    }

    passage?.let { found ->
        AlertDialog(
            onDismissRequest = { passage = null },
            title = { Text(found.label.replace('-', '\u2013')) },
            text = {
                if (found.text.isEmpty()) {
                    Text("This passage is long. Open it in the Bible to read it.")
                } else {
                    Text(found.text, fontFamily = LocalReadingFont.current, fontSize = 18.sp, lineHeight = 28.sp, modifier = Modifier.verticalScroll(rememberScrollState()))
                }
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
private fun StepCard(
    number: Int,
    step: BornAgainStep,
    isOpen: Boolean,
    onToggle: () -> Unit,
    onReference: (String) -> Unit,
    onAction: (BornAgainAction) -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.size(32.dp).background(MaterialTheme.colorScheme.primary, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("$number", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
                }
                Text(
                    text = step.title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                )
                Icon(
                    if (isOpen) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = if (isOpen) "Close" else "Open",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            if (isOpen) {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                    for (para in step.paras) Paragraph(para)
                    if (step.points.isNotEmpty()) Points(step.points, numbered = false)
                    for (method in step.methods) {
                        Text(method.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 14.dp))
                        Points(method.points, numbered = false)
                    }
                    for (para in step.after) Paragraph(para)
                    if (step.refs.isNotEmpty()) {
                        Text(
                            text = "Read in the Bible",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 14.dp),
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (reference in step.refs) {
                                AssistChip(onClick = { onReference(reference) }, label = { Text(reference.replace('-', '\u2013')) })
                            }
                        }
                    }
                    step.action?.let { action ->
                        Button(onClick = { onAction(action) }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                            Text(action.label)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Paragraph(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 10.dp))
}

@Composable
private fun Points(points: List<BornAgainPoint>, numbered: Boolean) {
    points.forEachIndexed { index, point ->
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    append(if (numbered) "${index + 1}. ${point.label}: " else "${point.label}: ")
                }
                append(point.text)
            },
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}
