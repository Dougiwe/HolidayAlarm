package com.holidayalarm.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.holidayalarm.Notifications
import com.holidayalarm.core.Alarm
import com.holidayalarm.core.Schedule
import com.holidayalarm.data.AlarmStore
import com.holidayalarm.data.Settings
import com.holidayalarm.holidays.HolidayCheckReceiver
import java.time.LocalDateTime
import java.time.ZoneId

object AlarmScheduler {
    private const val HOLIDAY_CHECK_CODE = 999_999
    private const val SNOOZE_OFFSET = 100_000

    private fun am(context: Context) = context.getSystemService(AlarmManager::class.java)

    fun canScheduleExact(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am(context).canScheduleExactAlarms()

    /** Schedules (or cancels) the next ring of [alarm] with the system. */
    fun schedule(context: Context, alarm: Alarm) {
        cancel(context, alarm)
        val next = Schedule.nextOccurrence(alarm, LocalDateTime.now()) ?: return
        setAlarmClock(context, toMillis(next), ringIntent(context, alarm.id, alarm.id.toInt()))
    }

    fun snooze(context: Context, alarm: Alarm) {
        val at = System.currentTimeMillis() + alarm.snoozeMinutes * 60_000L
        setAlarmClock(context, at, ringIntent(context, alarm.id, alarm.id.toInt() + SNOOZE_OFFSET))
    }

    fun cancel(context: Context, alarm: Alarm) {
        am(context).cancel(ringIntent(context, alarm.id, alarm.id.toInt()))
        am(context).cancel(ringIntent(context, alarm.id, alarm.id.toInt() + SNOOZE_OFFSET))
    }

    fun scheduleAll(context: Context) = AlarmStore.alarms.value.forEach { schedule(context, it) }

    /** Daily evening check for tomorrow's public holiday. Doesn't need to-the-second precision. */
    fun scheduleHolidayCheck(context: Context) {
        val s = Settings.current
        val now = LocalDateTime.now()
        var at = now.toLocalDate().atTime(s.warnHour, s.warnMinute)
        if (!at.isAfter(now)) at = at.plusDays(1)
        val pi = PendingIntent.getBroadcast(
            context, HOLIDAY_CHECK_CODE, Intent(context, HolidayCheckReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val manager = am(context)
        if (canScheduleExact(context)) {
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, toMillis(at), pi)
        } else {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, toMillis(at), pi)
        }
    }

    private fun setAlarmClock(context: Context, triggerAt: Long, operation: PendingIntent) {
        val manager = am(context)
        if (canScheduleExact(context)) {
            // setAlarmClock is the most reliable option: exempt from Doze and shows the alarm icon.
            manager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAt, Notifications.openAppIntent(context)), operation)
        } else {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, operation)
        }
    }

    private fun ringIntent(context: Context, alarmId: Long, requestCode: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context, requestCode,
            Intent(context, AlarmReceiver::class.java).putExtra(AlarmReceiver.EXTRA_ALARM_ID, alarmId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun toMillis(t: LocalDateTime) = t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
}
