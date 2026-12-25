package com.pcm.bibleapp.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.pcm.bibleapp.data.Backup
import com.pcm.bibleapp.data.BackupSchedule
import com.pcm.bibleapp.data.BackupSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** When the last automatic backup ran, in words. */
fun BackupSettings.statusLine(): String = when {
    schedule == BackupSchedule.Off -> "Off"
    folder == null -> "Choose a folder to start"
    lastError != null -> "Last attempt failed: $lastError"
    lastTime == 0L -> "${schedule.label}, to $folderName. No backup made yet"
    else -> "${schedule.label}, to $folderName. Last: " +
        Instant.ofEpochMilli(lastTime).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMM, HH:mm"))
}

/** Choosing how often to back up automatically and into which folder on the phone. */
@Composable
fun BackupDialog(settings: BackupSettings, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var working by remember { mutableStateOf(false) }

    val chooseFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            // Keep access to the folder after the phone restarts.
            context.contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
            settings.updateFolder(uri)
            Backup.applySchedule(context)
        }
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Automatic backup") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "Saves your journal, bookmarks, highlights, reading-plan progress, preferences and alarm " +
                        "times to a folder on this phone. The ten newest backups are kept."
                )
                for (option in BackupSchedule.entries) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                settings.updateSchedule(option)
                                Backup.applySchedule(context)
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = settings.schedule == option, onClick = null, modifier = Modifier.padding(12.dp))
                        Text(option.label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                Text(
                    text = "Folder: ${settings.folderName ?: "none chosen"}",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(top = 8.dp),
                )
                OutlinedButton(onClick = { chooseFolder.launch(null) }, modifier = Modifier.padding(top = 4.dp)) {
                    Text(if (settings.folder == null) "Choose folder" else "Change folder")
                }
                OutlinedButton(
                    onClick = {
                        working = true
                        scope.launch {
                            withContext(Dispatchers.IO) { Backup.runNow(context) }
                            settings.reload()
                            working = false
                        }
                    },
                    enabled = settings.folder != null && !working,
                    modifier = Modifier.padding(top = 4.dp),
                ) {
                    Text(if (working) "Backing up…" else "Back up now")
                }
                Text(
                    text = settings.statusLine(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (settings.lastError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Done") } },
    )
}
