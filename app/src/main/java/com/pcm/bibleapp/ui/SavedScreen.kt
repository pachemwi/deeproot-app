package com.pcm.bibleapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pcm.bibleapp.AppViewModel
import com.pcm.bibleapp.Overlay

@Composable
fun SavedScreen(vm: AppViewModel, dark: Boolean) {
    var showBookmarks by rememberSaveable { mutableStateOf(true) }
    val items = if (showBookmarks) vm.savedBookmarks else vm.savedHighlights

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.padding(start = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.overlays.remove(Overlay.Saved) }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text("Saved verses", style = MaterialTheme.typography.headlineSmall)
        }
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = showBookmarks,
                onClick = { showBookmarks = true },
                label = { Text("Bookmarks (${vm.savedBookmarks.size})") },
            )
            FilterChip(
                selected = !showBookmarks,
                onClick = { showBookmarks = false },
                label = { Text("Highlights (${vm.savedHighlights.size})") },
            )
        }

        if (items.isEmpty()) {
            Text(
                text = if (showBookmarks) {
                    "No bookmarks yet. Tap any verse while reading and choose Bookmark."
                } else {
                    "No highlights yet. Tap any verse while reading and choose a colour."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
            )
            return@Column
        }

        LazyColumn(contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp)) {
            items(items, key = { (saved, _) -> "${saved.bookId}.${saved.chapter}.${saved.verse}" }) { (saved, ref) ->
                Row(Modifier.height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
                    if (saved.color >= 0) {
                        Box(
                            Modifier
                                .padding(start = 8.dp)
                                .width(6.dp)
                                .fillMaxHeight()
                                .padding(vertical = 10.dp)
                                .background(highlighterColor(saved.color, dark))
                        )
                    }
                    VerseListItem(ref, Modifier.weight(1f)) {
                        vm.showInReader(saved.bookId, saved.chapter, saved.verse)
                    }
                    IconButton(onClick = { vm.removeSaved(saved, isBookmark = showBookmarks) }) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = "Remove ${ref.label}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
            }
        }
    }
}
