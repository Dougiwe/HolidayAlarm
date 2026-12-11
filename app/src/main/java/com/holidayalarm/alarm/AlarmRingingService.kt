package com.holidayalarm.alarm

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.holidayalarm.Notifications
import com.holidayalarm.core.Alarm
import com.holidayalarm.core.Schedule
import com.holidayalarm.data.AlarmStore
import com.holidayalarm.ui.RingingActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDate

/** Plays the alarm sound, vibrates and shows the full-screen ringing screen. */
class AlarmRingingService : Service() {
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private val handler = Handler(Looper.getMainLooper())
    private val autoStop = Runnable { stopRinging() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val id = intent.getLongExtra(AlarmReceiver.EXTRA_ALARM_ID, -1)
                val alarm = AlarmStore.get(id)
                if (alarm == null) {
                    // Alarm was deleted after a snooze was set. Android still requires startForeground().
                    goForeground(buildNotification(Alarm(id = -1, hour = 0, minute = 0)))
                    stopRinging()
                    return START_NOT_STICKY
                }
                startRinging(alarm)
            }
            ACTION_SNOOZE -> {
                _ringing.value?.let { AlarmScheduler.snooze(this, it) }
                stopRinging()
            }
            ACTION_DISMISS -> stopRinging()
            else -> stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun startRinging(alarm: Alarm) {
        stopSound()
        _ringing.value = alarm

        goForeground(buildNotification(alarm))

        // Once-off alarms switch off; repeating ones get scheduled for their next day.
        AlarmStore.upsert(Schedule.afterRinging(alarm, LocalDate.now()))

        player = startPlayer(alarm)
        if (alarm.gradualVolume) rampVolume(0.05f) else player?.setVolume(1f, 1f)

        if (alarm.vibrate) {
            vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                getSystemService(VibratorManager::class.java).defaultVibrator
            } else {
                @Suppress("DEPRECATION") getSystemService(Vibrator::class.java)
            }
            vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 800, 600), 0))
        }

        handler.removeCallbacks(autoStop)
        handler.postDelayed(autoStop, 10 * 60_000L) // give up after 10 minutes
    }

    /** Tries the alarm's chosen sound, then the phone's default alarm, then the default ringtone. */
    private fun startPlayer(alarm: Alarm): MediaPlayer? {
        val candidates = listOfNotNull(
            alarm.ringtoneUri?.let { Uri.parse(it) },
            RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
        )
        for (uri in candidates) {
            val p = runCatching {
                MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    setDataSource(this@AlarmRingingService, uri)
                    isLooping = true
                    prepare()
                    start()
                }
            }.getOrNull()
            if (p != null) return p
        }
        return null
    }

    /** Gentle wake-up: raise the volume a little every 2 seconds until full (~40 s). */
    private fun rampVolume(level: Float) {
        val p = player ?: return
        val v = level.coerceAtMost(1f)
        runCatching { p.setVolume(v, v) }
        if (v < 1f) handler.postDelayed(ramp.also { nextLevel = v + 0.05f }, 2_000)
    }
    private var nextLevel = 0f
    private val ramp = Runnable { rampVolume(nextLevel) }

    private fun goForeground(notification: Notification) {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
    }

    private fun buildNotification(alarm: Alarm): Notification {
        val fullScreen = PendingIntent.getActivity(
            this, 1,
            Intent(this, RingingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, Notifications.CHANNEL_RINGING)
            .setSmallIcon(com.holidayalarm.R.drawable.ic_notification)
            .setContentTitle("Alarm ${alarm.timeText}")
            .setContentText(alarm.label.ifBlank { "Time to wake up" })
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setFullScreenIntent(fullScreen, true)
            .setContentIntent(fullScreen)
            .addAction(0, "Snooze ${alarm.snoozeMinutes} min", serviceIntent(this, ACTION_SNOOZE))
            .addAction(0, "Dismiss", serviceIntent(this, ACTION_DISMISS))
            .build()
    }

    private fun stopSound() {
        handler.removeCallbacks(ramp)
        player?.runCatching { stop(); release() }
        player = null
        vibrator?.cancel()
        vibrator = null
    }

    private fun stopRinging() {
        handler.removeCallbacks(autoStop)
        stopSound()
        _ringing.value = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacks(autoStop)
        stopSound()
        _ringing.value = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.holidayalarm.RING"
        const val ACTION_SNOOZE = "com.holidayalarm.SNOOZE"
        const val ACTION_DISMISS = "com.holidayalarm.DISMISS"
        private const val NOTIFICATION_ID = 1

        private val _ringing = MutableStateFlow<Alarm?>(null)
        /** The alarm currently ringing, observed by the full-screen RingingActivity. */
        val ringing: StateFlow<Alarm?> = _ringing

        fun serviceIntent(context: Context, action: String): PendingIntent = PendingIntent.getService(
            context, action.hashCode(),
            Intent(context, AlarmRingingService::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
