package com.pcm.bibleapp.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pcm.bibleapp.audio.AudioPlayer
import com.pcm.bibleapp.audio.SleepTimer

/** How a speed is written on its button: "1x", "1.25x". */
private fun speedLabel(speed: Float): String = (if (speed % 1f == 0f) speed.toInt().toString() else speed.toString()) + "x"

/** The audio Bible's controls, shown along the bottom of the reader while it is in use. */
@Composable
fun AudioBar() {
    var timerMenu by remember { mutableStateOf(false) }
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, tonalElevation = 3.dp) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = buildString {
                        append("${AudioPlayer.bookName} ${AudioPlayer.chapter}")
                        if (AudioPlayer.verse > 0) append(":${AudioPlayer.verse}")
                        append("  ·  ${AudioPlayer.translation}")
                        if (AudioPlayer.human) append("  ·  human voice")
                        if (!AudioPlayer.playing) append("  ·  paused")
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { AudioPlayer.stop() }) { Icon(Icons.Default.Clear, contentDescription = "Stop listening") }
            }
            Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { AudioPlayer.previousChapter() }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous chapter")
                }
                Button(onClick = { AudioPlayer.toggle() }) { Text(if (AudioPlayer.playing) "Pause" else "Play") }
                IconButton(onClick = { AudioPlayer.nextChapter() }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next chapter")
                }
                TextButton(onClick = {
                    val speeds = AudioPlayer.SPEEDS
                    AudioPlayer.changeSpeed(speeds[(speeds.indexOf(AudioPlayer.speed) + 1).mod(speeds.size)])
                }) { Text("Speed ${speedLabel(AudioPlayer.speed)}") }
                Box {
                    TextButton(onClick = { timerMenu = true }) {
                        Text(if (AudioPlayer.sleep == SleepTimer.Off) "Timer" else "Timer on")
                    }
                    DropdownMenu(expanded = timerMenu, onDismissRequest = { timerMenu = false }) {
                        for (option in SleepTimer.entries) {
                            DropdownMenuItem(
                                text = { Text((if (AudioPlayer.sleep == option) "✓  " else "") + option.label) },
                                onClick = {
                                    timerMenu = false
                                    AudioPlayer.changeSleep(option)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
