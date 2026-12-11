package com.holidayalarm.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek.*
import java.time.LocalDate
import java.time.LocalDateTime

class ScheduleTest {
    private val weekdays = setOf(MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY)
    private val work = Alarm(id = 1, hour = 5, minute = 0, days = weekdays)
    // Wed 23 Sep 2026, 19:00 — tomorrow (Thu 24 Sep) is Heritage Day in South Africa.
    private val wedEvening = LocalDateTime.of(2026, 9, 23, 19, 0)
    private val heritageDay = LocalDate.of(2026, 9, 24)
    private val holidays = listOf(Holiday(heritageDay, "Heritage Day"))

    @Test fun nextOccurrenceIsTomorrowMorning() =
        assertEquals(heritageDay.atTime(5, 0), Schedule.nextOccurrence(work, wedEvening))

    @Test fun warnsForHolidayOnWorkday() {
        val h = Schedule.holidayOn(heritageDay, holidays, includeRegional = false)
        assertEquals("Heritage Day", h?.name)
        assertEquals(listOf(work), Schedule.alarmsHitByHoliday(listOf(work), heritageDay, wedEvening))
    }

    @Test fun skipOnlyAffectsThatDay() {
        val skipped = Schedule.skip(work, heritageDay)
        assertTrue(skipped.enabled)
        assertFalse(Schedule.ringsOn(skipped, heritageDay, wedEvening))
        // Rings again Friday as normal.
        assertEquals(LocalDate.of(2026, 9, 25).atTime(5, 0), Schedule.nextOccurrence(skipped, wedEvening))
    }

    @Test fun noWarningWhenHolidayOnWeekendAndAlarmIsWeekdaysOnly() {
        val saturdayHoliday = LocalDate.of(2026, 9, 26)
        assertTrue(Schedule.alarmsHitByHoliday(listOf(work), saturdayHoliday, wedEvening).isEmpty())
    }

    @Test fun ignoreModeNeverWarns() =
        assertTrue(Schedule.alarmsHitByHoliday(listOf(work.copy(holidayMode = HolidayMode.IGNORE)), heritageDay, wedEvening).isEmpty())

    @Test fun disabledAlarmNeverWarns() =
        assertTrue(Schedule.alarmsHitByHoliday(listOf(work.copy(enabled = false)), heritageDay, wedEvening).isEmpty())

    @Test fun onceOffAlarm() {
        val once = Alarm(id = 2, hour = 6, minute = 30)
        assertEquals(heritageDay.atTime(6, 30), Schedule.nextOccurrence(once, wedEvening))
        assertTrue(Schedule.ringsOn(once, heritageDay, wedEvening))
        assertFalse(Schedule.skip(once, heritageDay).enabled)
        assertFalse(Schedule.afterRinging(once, heritageDay).enabled)
    }

    @Test fun onceOffLaterTodayDoesNotRingTomorrow() {
        val tonight = Alarm(id = 3, hour = 22, minute = 0)
        assertFalse(Schedule.ringsOn(tonight, heritageDay, wedEvening))
    }

    @Test fun regionalHolidaysOptional() {
        val regional = listOf(Holiday(heritageDay, "State Day", nationwide = false))
        assertNull(Schedule.holidayOn(heritageDay, regional, includeRegional = false))
        assertEquals("State Day", Schedule.holidayOn(heritageDay, regional, includeRegional = true)?.name)
    }

    @Test fun afterRingingClearsOldSkip() {
        val a = work.copy(skipDate = heritageDay)
        assertNull(Schedule.afterRinging(a, LocalDate.of(2026, 9, 25)).skipDate)
        assertEquals(heritageDay, Schedule.afterRinging(a, LocalDate.of(2026, 9, 23)).skipDate)
    }

    @Test fun maskRoundTrip() {
        assertEquals(weekdays, Schedule.daysFromMask(Schedule.dayMask(weekdays)))
        assertEquals("Weekdays", Schedule.daysSummary(weekdays))
        assertEquals("Once", Schedule.daysSummary(emptySet()))
    }

    @Test fun newYearsEveCrossesYear() {
        val nye = LocalDateTime.of(2026, 12, 31, 19, 0)
        val daily = work.copy(days = values().toSet())
        val nyd = LocalDate.of(2027, 1, 1)
        assertTrue(Schedule.ringsOn(daily, nyd, nye))
    }
}
