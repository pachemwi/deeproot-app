package com.pcm.bibleapp.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

/** Runs at the alarm time: starts the ringing and books tomorrow's alarm. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AlarmScheduler.ACTION_FIRE) return
        val kind = AlarmKind.byId(intent.getStringExtra(AlarmScheduler.EXTRA_KIND)) ?: return
        val snoozed = intent.getBooleanExtra(AlarmScheduler.EXTRA_SNOOZED, false)
        val attempt = intent.getIntExtra(AlarmScheduler.EXTRA_ATTEMPT, 0)

        if (!AlarmStore(context).get(kind).enabled) return
        if (!snoozed) AlarmScheduler.apply(context, kind)

        ContextCompat.startForegroundService(context, AlarmService.ringIntent(context, kind, attempt))
    }
}

/** Puts the alarms back after a restart, an app update, or a clock or time-zone change. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> AlarmScheduler.applyAll(context)
        }
    }
}
