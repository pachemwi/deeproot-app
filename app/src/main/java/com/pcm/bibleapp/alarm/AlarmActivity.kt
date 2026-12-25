package com.pcm.bibleapp.alarm

import android.os.Build
import android.os.Bundle
import android.text.format.DateFormat
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pcm.bibleapp.MainActivity
import com.pcm.bibleapp.data.Settings
import com.pcm.bibleapp.ui.BibleTheme
import kotlinx.coroutines.delay
import java.util.Date

/** The full-screen alarm, shown over the lock screen while [AlarmService] is ringing. */
class AlarmActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableEdgeToEdge()

        setContent {
            val ringing by AlarmService.ringing.collectAsState()
            // Remember which alarm this is so the text does not vanish in the instant it stops.
            var shown by remember { mutableStateOf(ringing) }
            LaunchedEffect(ringing) {
                if (ringing != null) shown = ringing else finish()
            }
            var now by remember { mutableStateOf(Date()) }
            LaunchedEffect(Unit) {
                while (true) {
                    now = Date()
                    delay(5_000)
                }
            }
            // The alarm has to be answered with one of the buttons.
            BackHandler { }

            val kind = shown ?: return@setContent
            val palette = remember { Settings(this@AlarmActivity).palette }
            BibleTheme(dark = isSystemInDarkTheme(), palette = palette) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(
                        modifier = Modifier.fillMaxSize().systemBarsPadding().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = DateFormat.getTimeFormat(this@AlarmActivity).format(now),
                            style = MaterialTheme.typography.displayLarge,
                        )
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = kind.message,
                            style = MaterialTheme.typography.headlineMedium,
                            fontFamily = FontFamily.Serif,
                            color = MaterialTheme.colorScheme.primary,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(32.dp))
                        Text(
                            text = "“${kind.verse}”",
                            fontFamily = FontFamily.Serif,
                            fontStyle = FontStyle.Italic,
                            fontSize = 20.sp,
                            lineHeight = 30.sp,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = kind.verseRef,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        Spacer(Modifier.height(56.dp))
                        Button(
                            onClick = {
                                AlarmService.send(this@AlarmActivity, AlarmService.ACTION_DISMISS)
                                if (kind != AlarmKind.Prayer) startActivity(MainActivity.openIntent(this@AlarmActivity, kind))
                                finish()
                            },
                            modifier = Modifier.fillMaxWidth().height(64.dp),
                        ) {
                            Text(
                                text = when (kind) {
                                    AlarmKind.Study -> "Open my Bible"
                                    AlarmKind.Devotional -> "Open my devotional"
                                    AlarmKind.Prayer -> "Begin prayer"
                                },
                                style = MaterialTheme.typography.titleLarge,
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                        OutlinedButton(
                            onClick = {
                                AlarmService.send(this@AlarmActivity, AlarmService.ACTION_SNOOZE)
                                finish()
                            },
                            modifier = Modifier.fillMaxWidth().height(56.dp),
                        ) {
                            Text("Snooze ${AlarmScheduler.SNOOZE_MINUTES} minutes", style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
        }
    }
}
