package com.pcm.bibleapp.ui

import android.Manifest
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.pcm.bibleapp.alarm.AlarmActivity
import com.pcm.bibleapp.alarm.AlarmKind
import com.pcm.bibleapp.alarm.AlarmScheduler
import com.pcm.bibleapp.alarm.AlarmService
import com.pcm.bibleapp.alarm.AlarmSetting
import com.pcm.bibleapp.alarm.AlarmStore
import java.time.LocalDate
import java.util.Calendar

/** A phone setting that can stop an alarm from ringing properly, with the way to fix it. */
private class Problem(val title: String, val detail: String, val button: String, val fix: () -> Unit)

private fun Context.openSettings(action: String, withPackage: Boolean = true) {
    val intent = Intent(action)
    if (withPackage) intent.data = Uri.parse("package:$packageName")
    try {
        startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
    }
}

private fun formatTime(context: Context, setting: AlarmSetting): String {
    val calendar = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, setting.hour)
        set(Calendar.MINUTE, setting.minute)
    }
    return DateFormat.getTimeFormat(context).format(calendar.time)
}

@Composable
fun AlarmsScreen() {
    val context = LocalContext.current
    val store = remember { AlarmStore(context) }
    var settings by remember { mutableStateOf(AlarmKind.entries.associateWith { store.get(it) }) }
    var editing by remember { mutableStateOf<AlarmKind?>(null) }
    // Bumped whenever the phone's permissions may have changed, to re-check them.
    var checked by remember { mutableStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { checked++ }

    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        checked++
        // Android stops showing the question after two refusals; go to the settings page instead.
        if (!granted) context.startActivity(notificationSettings(context))
    }
    val fixNotifications = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            context.startActivity(notificationSettings(context))
        }
    }

    fun save(kind: AlarmKind, setting: AlarmSetting) {
        store.set(kind, setting)
        settings = settings + (kind to setting)
        AlarmScheduler.apply(context, kind)
        if (!setting.enabled && AlarmService.ringing.value == kind) {
            AlarmService.send(context, AlarmService.ACTION_DISMISS)
        }
        if (setting.enabled && !NotificationManagerCompat.from(context).areNotificationsEnabled()) fixNotifications()
    }

    val problems = remember(checked) {
        buildList {
            if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
                add(Problem(
                    "Notifications are switched off",
                    "Without them the alarm cannot show on screen.",
                    "Allow notifications",
                ) { fixNotifications() })
            }
            if (!AlarmScheduler.canScheduleExact(context) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Problem(
                    "Exact alarms are not allowed",
                    "The alarm may ring late.",
                    "Allow exact alarms",
                ) { context.openSettings(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM) })
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                !context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
            ) {
                add(Problem(
                    "Full-screen alarms are not allowed",
                    "The alarm will still ring, but will not take over a locked screen.",
                    "Allow full screen",
                ) { context.openSettings(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT) })
            }
            if (!context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)) {
                add(Problem(
                    "Battery saving may silence alarms",
                    "Some phones stop apps in the background to save battery. Let this app run unrestricted.",
                    "Remove restriction",
                ) { context.openSettings(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS) })
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 32.dp),
    ) {
        Text("Daily alarms", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 16.dp))
        Text(
            text = "Each alarm rings every day at the time you choose, on your phone's alarm volume, " +
                "until you answer it.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
        )

        for (kind in AlarmKind.entries) {
            val setting = settings.getValue(kind)
            AlarmCard(
                kind = kind,
                setting = setting,
                timeText = formatTime(context, setting),
                onToggle = { save(kind, setting.copy(enabled = it)) },
                onEditTime = { editing = kind },
                onTest = {
                    ContextCompat.startForegroundService(context, AlarmService.ringIntent(context, kind, 0))
                    context.startActivity(Intent(context, AlarmActivity::class.java))
                },
            )
        }

        if (problems.isNotEmpty() && settings.values.any { it.enabled }) {
            Text(
                text = "Make the alarms reliable",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 24.dp, bottom = 8.dp),
            )
            for (problem in problems) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(problem.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(problem.detail, style = MaterialTheme.typography.bodyMedium)
                        FilledTonalButton(onClick = problem.fix, modifier = Modifier.padding(top = 8.dp)) {
                            Text(problem.button)
                        }
                    }
                }
            }
        }

        Text(
            text = "If an alarm is not answered it rings for 5 minutes, then tries again " +
                "${AlarmScheduler.SNOOZE_MINUTES} minutes later, up to 3 times. Alarms are restored " +
                "automatically after the phone restarts.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 20.dp),
        )
    }

    val kind = editing
    if (kind != null) {
        val current = settings.getValue(kind)
        TimeDialog(
            title = "${kind.title} time",
            setting = current,
            onDismiss = { editing = null },
            onSet = { hour, minute ->
                editing = null
                // Choosing a time is a clear sign the alarm is wanted, so switch it on too.
                save(kind, AlarmSetting(enabled = true, hour = hour, minute = minute))
            },
        )
    }
}

@Composable
private fun AlarmCard(
    kind: AlarmKind,
    setting: AlarmSetting,
    timeText: String,
    onToggle: (Boolean) -> Unit,
    onEditTime: () -> Unit,
    onTest: () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = shape,
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(kind.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = timeText,
                        style = MaterialTheme.typography.displaySmall,
                        color = if (setting.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onEditTime)
                            .padding(vertical = 4.dp),
                    )
                }
                Switch(checked = setting.enabled, onCheckedChange = onToggle)
            }
            Text(
                text = if (setting.enabled) {
                    val next = AlarmScheduler.nextOccurrence(setting)
                    "Rings daily. Next: " + if (next.toLocalDate() == LocalDate.now()) "today" else "tomorrow"
                } else {
                    "Off"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row {
                TextButton(onClick = onEditTime) { Text("Change time") }
                TextButton(onClick = onTest) { Text("Test alarm") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(title: String, setting: AlarmSetting, onDismiss: () -> Unit, onSet: (Int, Int) -> Unit) {
    val context = LocalContext.current
    val state = rememberTimePickerState(
        initialHour = setting.hour,
        initialMinute = setting.minute,
        is24Hour = DateFormat.is24HourFormat(context),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Spacer(Modifier.height(8.dp))
                TimePicker(state)
            }
        },
        confirmButton = { TextButton(onClick = { onSet(state.hour, state.minute) }) { Text("Set alarm") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** The app's notification settings; on Android 7, which has no such page, the app's info page. */
private fun notificationSettings(context: Context): Intent =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    } else {
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + context.packageName))
    }
