package com.pcm.bibleapp.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pcm.bibleapp.AppViewModel
import com.pcm.bibleapp.Overlay
import com.pcm.bibleapp.data.Help
import java.time.LocalDate

/** A short guide to the app: one card per subject, opened by tapping it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HelpScreen(vm: AppViewModel) {
    // -1 means every card is closed.
    var open by rememberSaveable { mutableIntStateOf(0) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("How to use the app") },
                navigationIcon = {
                    IconButton(onClick = { vm.overlays.remove(Overlay.Help) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp)) {
            item {
                Text(
                    text = "Tap a subject to see how it works.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            items(Help.TOPICS.size) { index ->
                val topic = Help.TOPICS[index]
                val isOpen = open == index
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { open = if (isOpen) -1 else index }.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = topic.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                if (isOpen) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                contentDescription = if (isOpen) "Close" else "Open",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        if (isOpen) {
                            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                                for (point in topic.points) {
                                    Text("•  $point", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(bottom = 8.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** A "Did you know?" card: one tip, a different one to start with each day, and a way to see more. */
@Composable
fun TipCard(vm: AppViewModel, modifier: Modifier = Modifier) {
    var index by rememberSaveable { mutableIntStateOf((LocalDate.now().toEpochDay() % Help.TIPS.size).toInt()) }
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
            Text("Did you know?", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(Help.TIPS[index], style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 4.dp, end = 8.dp))
            Row {
                TextButton(onClick = { index = (index + 1) % Help.TIPS.size }) { Text("Another tip") }
                TextButton(onClick = { vm.overlays.add(Overlay.Help) }) { Text("How to use the app") }
            }
        }
    }
}
