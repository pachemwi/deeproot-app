package com.pcm.bibleapp.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pcm.bibleapp.AppViewModel
import com.pcm.bibleapp.Overlay
import com.pcm.bibleapp.audio.HumanVoice

private fun megabytes(bytes: Long): String = "%.0f MB".format(bytes / 1_048_576.0).let { if (it == "0 MB") "1 MB" else it }

/** Choose which New Testament books of the human-voice recording to keep on the phone. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioDownloadsScreen(vm: AppViewModel) {
    val context = LocalContext.current
    @Suppress("UNUSED_VARIABLE") val refresh = HumanVoice.changes
    val info = HumanVoice.books(context)
    val books = vm.books.filter { it.id in HumanVoice.BOOKS }
    val saved = HumanVoice.downloadedBytes(context)
    val total = info.values.sumOf { it.bytes }

    LaunchedEffect(HumanVoice.error) {
        HumanVoice.error?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            HumanVoice.error = null
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Audio Bible") },
                navigationIcon = {
                    IconButton(onClick = { vm.overlays.remove(Overlay.AudioDownloads) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Human voice", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        "When you listen to the New Testament in the WEB translation, a real person reads it: " +
                            "${HumanVoice.NARRATOR}. Other books and translations use the phone's voice.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        "While online, chapters play straight from the internet (about 1 MB each). Download books " +
                            "below to listen without internet. Use WiFi if you can.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Card {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Use the human voice", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            Switch(
                                checked = HumanVoice.enabled(context),
                                onCheckedChange = { HumanVoice.setEnabled(context, it) },
                            )
                        }
                    }
                    Text(
                        "Saved on this phone: ${if (saved == 0L) "nothing yet" else megabytes(saved)}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Button(
                        onClick = { books.forEach { if (!HumanVoice.isDownloaded(context, it.id)) HumanVoice.download(context, it.id) } },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Download the whole New Testament (${megabytes(total)})") }
                }
            }
            item {
                Card {
                    Column {
                        books.forEachIndexed { index, book ->
                            if (index > 0) HorizontalDivider()
                            BookRow(
                                name = book.name,
                                size = megabytes(info[book.id]?.bytes ?: 0),
                                downloaded = HumanVoice.isDownloaded(context, book.id),
                                progress = HumanVoice.progress[book.id],
                                onDownload = { HumanVoice.download(context, book.id) },
                                onCancel = { HumanVoice.cancel(book.id) },
                                onRemove = { HumanVoice.remove(context, book.id) },
                            )
                        }
                    }
                }
            }
            item {
                Text(
                    "Recording of the World English Bible by ${HumanVoice.NARRATOR}, from eBible.org, free to copy and share.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun BookRow(
    name: String,
    size: String,
    downloaded: Boolean,
    progress: Float?,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onRemove: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
                Text(
                    when {
                        progress != null -> "Downloading… ${(progress * 100).toInt()}%"
                        downloaded -> "Saved for offline listening · $size"
                        else -> size
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            when {
                progress != null -> TextButton(onClick = onCancel) { Text("Cancel") }
                downloaded -> TextButton(onClick = onRemove) { Text("Remove") }
                else -> OutlinedButton(onClick = onDownload) { Text("Download") }
            }
        }
        if (progress != null) LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
    }
}
