package com.holidayalarm.holidays

import android.content.Context
import com.holidayalarm.Notifications
import com.holidayalarm.core.HolidayMode
import com.holidayalarm.core.Schedule
import com.holidayalarm.data.AlarmStore
import com.holidayalarm.data.Settings
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * The heart of the app. Runs every evening at the warning time (default 19:00):
 * if tomorrow is a public holiday and an alarm would ring, it asks whether to skip it —
 * or skips it straight away for alarms set to "Skip automatically".
 */
object HolidayChecker {

    /**
     * @param onlyIfPastWarningTime used when the app opens or the phone reboots: catch up on a
     * missed evening check, but don't warn early in the day.
     */
    suspend fun run(context: Context, onlyIfPastWarningTime: Boolean = false) {
        val settings = Settings.current
        val now = LocalDateTime.now()
        if (onlyIfPastWarningTime && now.toLocalTime() < LocalTime.of(settings.warnHour, settings.warnMinute)) return

        val tomorrow = now.toLocalDate().plusDays(1)
        val holidays = HolidayRepository.holidays(context, settings.countryCode, tomorrow.year)
        val holiday = Schedule.holidayOn(tomorrow, holidays, settings.includeRegional) ?: return

        for (alarm in Schedule.alarmsHitByHoliday(AlarmStore.alarms.value, tomorrow, now)) {
            val key = warnKey(tomorrow, alarm.id)
            if (Settings.alreadyWarned(key)) continue
            Settings.markWarned(key)
            if (alarm.holidayMode == HolidayMode.AUTO_SKIP) {
                AlarmStore.skipOn(alarm.id, tomorrow)
                Notifications.showAutoSkipped(context, AlarmStore.get(alarm.id) ?: alarm, holiday, tomorrow)
            } else {
                Notifications.showHolidayWarning(context, alarm, holiday, tomorrow)
            }
        }
    }

    /** Date first so that keys sort chronologically when trimming. */
    private fun warnKey(date: LocalDate, id: Long) = "$date|$id"
}
