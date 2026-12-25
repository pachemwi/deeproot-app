package com.pcm.bibleapp.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.content.ContextCompat
import android.os.IBinder
import com.pcm.bibleapp.MainActivity
import com.pcm.bibleapp.R

/**
 * Keeps the audio Bible reading while the app is in the background or the screen is off, and
 * shows a notification with Pause, Next chapter and Stop that also appears on the lock screen.
 */
class AudioService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "Audio Bible", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Controls shown while the Bible is being read aloud"
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                }
            )
        }
        AudioPlayer.onChange = { if (AudioPlayer.active) manager.notify(NOTIFICATION_ID, build()) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Must be shown promptly after the service is started, whatever else happens.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIFICATION_ID, build())
        }
        when (intent?.action) {
            ACTION_TOGGLE -> AudioPlayer.toggle()
            ACTION_NEXT -> AudioPlayer.nextChapter()
            ACTION_STOP -> AudioPlayer.stop()
        }
        if (!AudioPlayer.active) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        AudioPlayer.onChange = null
        super.onDestroy()
    }

    private fun build(): Notification {
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        fun action(label: String, action: String, code: Int): Notification.Action {
            val intent = PendingIntent.getService(
                this, code, Intent(this, AudioService::class.java).setAction(action),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            return Notification.Action.Builder(null, label, intent).build()
        }
        val place = if (AudioPlayer.chapter == 0) "Audio Bible" else "${AudioPlayer.bookName} ${AudioPlayer.chapter}"
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this).setPriority(Notification.PRIORITY_LOW)
        }
        return builder
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(place)
            .setContentText(if (AudioPlayer.playing) "Reading aloud  ·  ${AudioPlayer.translation}" else "Paused")
            .setContentIntent(open)
            .setOngoing(AudioPlayer.playing)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .addAction(action(if (AudioPlayer.playing) "Pause" else "Play", ACTION_TOGGLE, 1))
            .addAction(action("Next chapter", ACTION_NEXT, 2))
            .addAction(action("Stop", ACTION_STOP, 3))
            .build()
    }

    companion object {
        private const val CHANNEL = "audio"
        private const val NOTIFICATION_ID = 41
        private const val ACTION_TOGGLE = "com.pcm.bibleapp.audio.TOGGLE"
        private const val ACTION_NEXT = "com.pcm.bibleapp.audio.NEXT"
        private const val ACTION_STOP = "com.pcm.bibleapp.audio.STOP"

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, AudioService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, AudioService::class.java))
        }
    }
}
