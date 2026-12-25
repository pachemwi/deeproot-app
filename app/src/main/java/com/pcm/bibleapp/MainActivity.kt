package com.pcm.bibleapp

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import com.pcm.bibleapp.alarm.AlarmKind
import com.pcm.bibleapp.alarm.AlarmScheduler
import com.pcm.bibleapp.ui.AppRoot
import com.pcm.bibleapp.ui.BibleTheme
import com.pcm.bibleapp.ui.isDarkTheme

class MainActivity : ComponentActivity() {

    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Cheap, and it repairs the alarms if the phone ever dropped them.
        AlarmScheduler.applyAll(this)
        if (savedInstanceState == null) handleOpen(intent)

        setContent {
            val dark = isDarkTheme(vm.settings.themeMode)
            // Keep the status and navigation bar icons readable against the chosen theme.
            DisposableEffect(dark) {
                val transparent = android.graphics.Color.TRANSPARENT
                val style = if (dark) SystemBarStyle.dark(transparent) else SystemBarStyle.light(transparent, transparent)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose { }
            }
            // The reader's choice: hold the screen on for as long as the app is in front.
            val keepScreenOn = vm.settings.keepScreenOn
            DisposableEffect(keepScreenOn) {
                val flag = android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                if (keepScreenOn) window.addFlags(flag) else window.clearFlags(flag)
                onDispose { }
            }
            BibleTheme(dark, vm.settings.palette, vm.settings.readingFont) { AppRoot(vm, dark) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleOpen(intent)
    }

    private fun handleOpen(intent: Intent?) {
        // Answering an alarm goes straight to prayer or reading, without the verse of the day in the way.
        if (intent?.getStringExtra(EXTRA_OPEN) != null) vm.showVerseOfDay = false
        when (intent?.getStringExtra(EXTRA_OPEN)) {
            OPEN_ALARMS -> vm.goToTab(Tab.Alarms)
            OPEN_STUDY -> vm.goToTab(Tab.Plans)
            OPEN_BIBLE -> vm.goToTab(Tab.Bible)
            OPEN_DEVOTIONAL -> {
                vm.goToTab(Tab.Bible)
                vm.openDevotional()
            }
        }
    }

    companion object {
        const val EXTRA_OPEN = "open"
        const val OPEN_ALARMS = "alarms"
        const val OPEN_STUDY = "study"
        const val OPEN_BIBLE = "bible"
        const val OPEN_DEVOTIONAL = "devotional"

        /** Opens the app at the place that suits the alarm that was answered. */
        fun openIntent(context: Context, kind: AlarmKind): Intent =
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(
                    EXTRA_OPEN,
                    when (kind) {
                        AlarmKind.Study -> OPEN_STUDY
                        AlarmKind.Devotional -> OPEN_DEVOTIONAL
                        AlarmKind.Prayer -> OPEN_BIBLE
                    },
                )
    }
}
