package com.holidayalarm.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.TextStyle
import java.util.Locale

/** Pure scheduling logic: no Android dependencies, so it is unit-testable on the JVM. */
object Schedule {

    /** The next moment strictly after [now] at which [alarm] should ring, or null if it is off. */
    fun nextOccurrence(alarm: Alarm, now: LocalDateTime): LocalDateTime? {
        if (!alarm.enabled) return null
        for (i in 0..14) {
            val date = now.toLocalDate().plusDays(i.toLong())
            val at = date.atTime(alarm.hour, alarm.minute)
            if (!at.isAfter(now)) continue
            if (alarm.isRepeating && date.dayOfWeek !in alarm.days) continue
            if (date == alarm.skipDate) continue
            return at
        }
        return null
    }

    /** Would [alarm] ring at some time during calendar day [date], as things stand at [now]? */
    fun ringsOn(alarm: Alarm, date: LocalDate, now: LocalDateTime): Boolean {
        if (!alarm.enabled) return false
        val at = date.atTime(alarm.hour, alarm.minute)
        if (!at.isAfter(now)) return false
        return if (alarm.isRepeating) {
            date.dayOfWeek in alarm.days && date != alarm.skipDate
        } else {
            nextOccurrence(alarm, now)?.toLocalDate() == date
        }
    }

    /** Holiday on [date], if any. Regional holidays only count when [includeRegional] is set. */
    fun holidayOn(date: LocalDate, holidays: List<Holiday>, includeRegional: Boolean): Holiday? =
        holidays.firstOrNull { it.date == date && (it.nationwide || it.custom || includeRegional) }

    /** Alarms that need a holiday warning for [date] (i.e. they would ring and aren't set to ignore). */
    fun alarmsHitByHoliday(alarms: List<Alarm>, date: LocalDate, now: LocalDateTime): List<Alarm> =
        alarms.filter { it.holidayMode != HolidayMode.IGNORE && ringsOn(it, date, now) }

    /**
     * Applies "skip just this one": repeating alarms remember the date to skip and keep running
     * on normal days afterwards; a once-off alarm is simply switched off.
     */
    fun skip(alarm: Alarm, date: LocalDate): Alarm =
        if (alarm.isRepeating) alarm.copy(skipDate = date) else alarm.copy(enabled = false)

    /** Called after an alarm rings: once-off alarms switch off, stale skip dates are cleared. */
    fun afterRinging(alarm: Alarm, today: LocalDate): Alarm {
        var a = alarm
        if (!a.isRepeating) a = a.copy(enabled = false)
        if (a.skipDate != null && a.skipDate!! < today) a = a.copy(skipDate = null)
        return a
    }

    fun daysSummary(days: Set<DayOfWeek>): String {
        val weekdays = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)
        val weekend = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
        return when {
            days.isEmpty() -> "Once"
            days.size == 7 -> "Every day"
            days == weekdays -> "Weekdays"
            days == weekend -> "Weekends"
            else -> days.sorted().joinToString(", ") { it.getDisplayName(TextStyle.SHORT, Locale.getDefault()) }
        }
    }

    fun dayMask(days: Set<DayOfWeek>): Int = days.fold(0) { m, d -> m or (1 shl (d.value - 1)) }
    fun daysFromMask(mask: Int): Set<DayOfWeek> =
        DayOfWeek.values().filter { mask and (1 shl (it.value - 1)) != 0 }.toSet()
}
