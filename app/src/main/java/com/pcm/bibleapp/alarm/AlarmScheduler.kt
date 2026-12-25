package com.pcm.bibleapp.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.pcm.bibleapp.MainActivity
import java.time.ZonedDateTime

/**
 * Registers the alarms with Android. They are set as real alarm-clock alarms, which ring at the
 * exact minute even when the phone is idle or in battery saver.
 *
 * Android forgets alarms on restart, so [applyAll] runs again from [BootReceiver].
 */
object AlarmScheduler {
    const val SNOOZE_MINUTES = 10

    const val ACTION_FIRE = "com.pcm.bibleapp.alarm.FIRE"
    const val EXTRA_KIND = "kind"
    const val EXTRA_ATTEMPT = "attempt"
    const val EXTRA_SNOOZED = "snoozed"

    private fun manager(context: Context) = context.getSystemService(AlarmManager::class.java)

    fun canScheduleExact(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager(context).canScheduleExactAlarms()

    fun nextOccurrence(setting: AlarmSetting, now: ZonedDateTime = ZonedDateTime.now()): ZonedDateTime {
        val today = now.withHour(setting.hour).withMinute(setting.minute).withSecond(0).withNano(0)
        return if (today.isAfter(now)) today else today.plusDays(1)
    }

    /** Sets or clears one alarm to match what the user has saved. */
    fun apply(context: Context, kind: AlarmKind) {
        cancel(context, kind)
        val setting = AlarmStore(context).get(kind)
        if (setting.enabled) {
            schedule(context, kind, nextOccurrence(setting).toInstant().toEpochMilli(), attempt = 0, snoozed = false)
        }
    }

    fun applyAll(context: Context) {
        for (kind in AlarmKind.entries) apply(context, kind)
    }

    /** Rings again in [SNOOZE_MINUTES]; the daily alarm is left as it is. */
    fun snooze(context: Context, kind: AlarmKind, attempt: Int) {
        val at = System.currentTimeMillis() + SNOOZE_MINUTES * 60_000L
        schedule(context, kind, at, attempt, snoozed = true)
    }

    fun cancel(context: Context, kind: AlarmKind) {
        val alarms = manager(context)
        alarms.cancel(firePendingIntent(context, kind, 0, snoozed = false))
        alarms.cancel(firePendingIntent(context, kind, 0, snoozed = true))
    }

    private fun schedule(context: Context, kind: AlarmKind, atMillis: Long, attempt: Int, snoozed: Boolean) {
        val alarms = manager(context)
        val fire = firePendingIntent(context, kind, attempt, snoozed)
        // Shown if the user taps the alarm icon in the phone's status area.
        val show = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN, MainActivity.OPEN_ALARMS),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        try {
            alarms.setAlarmClock(AlarmManager.AlarmClockInfo(atMillis, show), fire)
        } catch (e: SecurityException) {
            // Exact alarms were switched off in the phone's settings: fall back to the closest
            // Android allows. The Alarms screen tells the user how to switch them back on.
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, fire)
        }
    }

    private fun firePendingIntent(context: Context, kind: AlarmKind, attempt: Int, snoozed: Boolean): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java)
            .setAction(ACTION_FIRE)
            .putExtra(EXTRA_KIND, kind.id)
            .putExtra(EXTRA_ATTEMPT, attempt)
            .putExtra(EXTRA_SNOOZED, snoozed)
        // Separate request codes keep a snooze from replacing the daily alarm.
        val requestCode = kind.ordinal + if (snoozed) 100 else 0
        return PendingIntent.getBroadcast(
            context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
