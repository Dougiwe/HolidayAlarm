package com.holidayalarm

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.holidayalarm.core.Alarm
import com.holidayalarm.core.Holiday
import com.holidayalarm.holidays.HolidayActionReceiver
import com.holidayalarm.ui.MainActivity
import java.time.LocalDate
import java.time.format.DateTimeFormatter

object Notifications {
    const val CHANNEL_RINGING = "ringing"
    const val CHANNEL_HOLIDAY = "holiday"
    private val DAY_FMT = DateTimeFormatter.ofPattern("EEEE d MMMM")

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_RINGING, "Ringing alarms", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null) // the service plays the alarm sound itself
                enableVibration(false)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_HOLIDAY, "Public holiday warnings", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Asks the evening before a public holiday whether to skip your alarm"
            }
        )
    }

    fun showHolidayWarning(context: Context, alarm: Alarm, holiday: Holiday, date: LocalDate) {
        val label = if (alarm.label.isBlank()) "" else " (\"${alarm.label}\")"
        val skipText = if (alarm.isRepeating) "Skip tomorrow only" else "Turn alarm off"
        val text = "Tomorrow, ${date.format(DAY_FMT)}, is ${holiday.name}. " +
            "You have an alarm set for ${alarm.timeText}$label. Do you want to cancel it for tomorrow?" +
            if (alarm.isRepeating) " It will carry on as normal on your usual days." else ""

        val n = NotificationCompat.Builder(context, CHANNEL_HOLIDAY)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Hey, tomorrow is a public holiday 🎉")
            .setContentText("Alarm at ${alarm.timeText} — cancel it for ${holiday.name}?")
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(openAppIntent(context))
            .setAutoCancel(true)
            .addAction(0, skipText, actionIntent(context, HolidayActionReceiver.ACTION_SKIP, alarm.id, date))
            .addAction(0, "Keep alarm", actionIntent(context, HolidayActionReceiver.ACTION_KEEP, alarm.id, date))
            .build()
        notify(context, holidayNotificationId(alarm.id), n)
    }

    fun showAutoSkipped(context: Context, alarm: Alarm, holiday: Holiday, date: LocalDate) {
        val n = NotificationCompat.Builder(context, CHANNEL_HOLIDAY)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Tomorrow is ${holiday.name} — enjoy the lie-in 😴")
            .setContentText("Your ${alarm.timeText} alarm won't ring on ${date.format(DAY_FMT)}.")
            .setContentIntent(openAppIntent(context))
            .setAutoCancel(true)
            .addAction(0, "Ring anyway", undoIntent(context, alarm.id, date))
            .build()
        notify(context, holidayNotificationId(alarm.id), n)
    }

    fun cancelHolidayWarning(context: Context, alarmId: Long) =
        NotificationManagerCompat.from(context).cancel(holidayNotificationId(alarmId))

    private fun holidayNotificationId(alarmId: Long) = 50_000 + alarmId.toInt()

    @SuppressLint("MissingPermission") // checked just below
    private fun notify(context: Context, id: Int, n: android.app.Notification) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        NotificationManagerCompat.from(context).notify(id, n)
    }

    fun openAppIntent(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun actionIntent(context: Context, action: String, id: Long, date: LocalDate): PendingIntent {
        val i = Intent(context, HolidayActionReceiver::class.java).setAction(action)
            .putExtra(HolidayActionReceiver.EXTRA_ALARM_ID, id)
            .putExtra(HolidayActionReceiver.EXTRA_DATE, date.toString())
        val code = (id * 10 + if (action == HolidayActionReceiver.ACTION_SKIP) 1 else 2).toInt()
        return PendingIntent.getBroadcast(context, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun undoIntent(context: Context, id: Long, date: LocalDate): PendingIntent {
        val i = Intent(context, HolidayActionReceiver::class.java).setAction(HolidayActionReceiver.ACTION_UNDO)
            .putExtra(HolidayActionReceiver.EXTRA_ALARM_ID, id)
            .putExtra(HolidayActionReceiver.EXTRA_DATE, date.toString())
        return PendingIntent.getBroadcast(context, (id * 10 + 3).toInt(), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
}
