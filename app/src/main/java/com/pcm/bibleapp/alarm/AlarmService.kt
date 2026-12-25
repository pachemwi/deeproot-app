package com.pcm.bibleapp.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.pcm.bibleapp.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Rings the alarm: sound on the phone's alarm volume, vibration, and a notification that opens
 * [AlarmActivity] over the lock screen. It keeps ringing until the user snoozes or dismisses.
 * If nobody answers it snoozes itself, and after [MAX_ATTEMPTS] rings leaves a "missed" note.
 */
class AlarmService : Service() {

    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var kind: AlarmKind? = null
    private var attempt = 0
    private val handler = Handler(Looper.getMainLooper())
    private val unanswered = Runnable { onUnanswered() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_RING -> {
                val wanted = AlarmKind.byId(intent.getStringExtra(AlarmScheduler.EXTRA_KIND))
                if (wanted != null) ring(wanted, intent.getIntExtra(AlarmScheduler.EXTRA_ATTEMPT, 0)) else finish()
            }
            ACTION_SNOOZE -> {
                kind?.let { AlarmScheduler.snooze(this, it, attempt) }
                finish()
            }
            else -> finish()
        }
        return START_NOT_STICKY
    }

    private fun ring(wanted: AlarmKind, wantedAttempt: Int) {
        kind = wanted
        attempt = wantedAttempt
        ensureChannels(this)
        ServiceCompat.startForeground(
            this, RINGING_NOTIFICATION, ringingNotification(wanted),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0,
        )
        _ringing.value = wanted
        startSound()
        startVibration()
        handler.removeCallbacks(unanswered)
        handler.postDelayed(unanswered, RING_MILLIS)
    }

    private fun startSound() {
        if (player != null) return
        val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: return
        try {
            player = MediaPlayer().apply {
                // "Alarm" usage plays on the alarm volume and still sounds in silent mode.
                setAudioAttributes(alarmAudio())
                setDataSource(this@AlarmService, sound)
                isLooping = true
                setWakeMode(this@AlarmService, PowerManager.PARTIAL_WAKE_LOCK)
                prepare()
                start()
            }
        } catch (e: Exception) {
            // No usable alarm sound on this phone; the vibration and notification still go off.
            player?.release()
            player = null
        }
    }

    private fun startVibration() {
        if (vibrator != null) return
        @Suppress("DEPRECATION")
        val device = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
        if (!device.hasVibrator()) return
        vibrator = device
        val pattern = longArrayOf(0, 800, 800)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            @Suppress("DEPRECATION")
            device.vibrate(VibrationEffect.createWaveform(pattern, 0), alarmAudio())
        } else {
            @Suppress("DEPRECATION")
            device.vibrate(pattern, 0, alarmAudio())
        }
    }

    private fun alarmAudio(): AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private fun onUnanswered() {
        val current = kind
        if (current != null) {
            if (attempt + 1 < MAX_ATTEMPTS) {
                AlarmScheduler.snooze(this, current, attempt + 1)
            } else {
                getSystemService(NotificationManager::class.java).notify(
                    MISSED_NOTIFICATION + current.ordinal,
                    NotificationCompat.Builder(this, CHANNEL_MISSED)
                        .setSmallIcon(R.drawable.ic_notification)
                        .setContentTitle("Missed: ${current.message.lowercase()}")
                        .setContentText("The alarm rang $MAX_ATTEMPTS times without an answer.")
                        .setContentIntent(openApp(current))
                        .setAutoCancel(true)
                        .build(),
                )
            }
        }
        finish()
    }

    private fun finish() {
        handler.removeCallbacks(unanswered)
        player?.let {
            runCatching { it.stop() }
            it.release()
        }
        player = null
        vibrator?.cancel()
        vibrator = null
        kind = null
        _ringing.value = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        finish()
        super.onDestroy()
    }

    private fun ringingNotification(current: AlarmKind): Notification {
        val screen = PendingIntent.getActivity(
            this, 0,
            Intent(this, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_RINGING)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(current.message)
            .setContentText("${current.verse} (${current.verseRef})")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setContentIntent(screen)
            .setFullScreenIntent(screen, true)
            .addAction(0, "Snooze $SNOOZE min", servicePendingIntent(this, ACTION_SNOOZE, 1))
            .addAction(0, "Dismiss", servicePendingIntent(this, ACTION_DISMISS, 2))
            .build()
    }

    private fun openApp(current: AlarmKind): PendingIntent = PendingIntent.getActivity(
        this, 10 + current.ordinal,
        com.pcm.bibleapp.MainActivity.openIntent(this, current),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val ACTION_RING = "com.pcm.bibleapp.alarm.RING"
        const val ACTION_SNOOZE = "com.pcm.bibleapp.alarm.SNOOZE"
        const val ACTION_DISMISS = "com.pcm.bibleapp.alarm.DISMISS"

        /** How long one ring lasts before the alarm snoozes itself. */
        private const val RING_MILLIS = 5 * 60_000L
        private const val MAX_ATTEMPTS = 3
        private const val SNOOZE = AlarmScheduler.SNOOZE_MINUTES

        private const val CHANNEL_RINGING = "alarm_ringing"
        private const val CHANNEL_MISSED = "alarm_missed"
        private const val RINGING_NOTIFICATION = 1
        private const val MISSED_NOTIFICATION = 10

        private val _ringing = MutableStateFlow<AlarmKind?>(null)
        /** The alarm that is ringing right now, if any. */
        val ringing: StateFlow<AlarmKind?> = _ringing

        fun ringIntent(context: Context, kind: AlarmKind, attempt: Int): Intent =
            Intent(context, AlarmService::class.java)
                .setAction(ACTION_RING)
                .putExtra(AlarmScheduler.EXTRA_KIND, kind.id)
                .putExtra(AlarmScheduler.EXTRA_ATTEMPT, attempt)

        private fun servicePendingIntent(context: Context, action: String, requestCode: Int): PendingIntent =
            PendingIntent.getService(
                context, requestCode,
                Intent(context, AlarmService::class.java).setAction(action),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        /** Snoozes or dismisses the ringing alarm. Does nothing if no alarm is ringing. */
        fun send(context: Context, action: String) {
            if (_ringing.value == null) return
            context.startService(Intent(context, AlarmService::class.java).setAction(action))
        }

        fun ensureChannels(context: Context) {
            // Android 7 has no channels: the notifications' own settings are used instead.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val manager = context.getSystemService(NotificationManager::class.java)
            // Silent channel: the service plays the sound itself so that it can loop.
            val ringing = NotificationChannel(CHANNEL_RINGING, "Alarms", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Prayer and Bible study alarms"
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            val missed = NotificationChannel(CHANNEL_MISSED, "Missed alarms", NotificationManager.IMPORTANCE_DEFAULT)
            manager.createNotificationChannels(listOf(ringing, missed))
        }
    }
}
