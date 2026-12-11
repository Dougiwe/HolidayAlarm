package com.holidayalarm.core

import java.time.DayOfWeek
import java.time.LocalDate

/** What to do when an alarm would ring on a public holiday. */
enum class HolidayMode(val label: String) {
    ASK("Warn me the evening before"),
    AUTO_SKIP("Skip automatically on holidays"),
    IGNORE("Ring on holidays too");
}

data class Alarm(
    val id: Long,
    val hour: Int,
    val minute: Int,
    val label: String = "",
    val enabled: Boolean = true,
    /** Empty = once-off alarm (rings at the next matching time, then switches itself off). */
    val days: Set<DayOfWeek> = emptySet(),
    /** A single date on which a repeating alarm stays silent (e.g. a public holiday). */
    val skipDate: LocalDate? = null,
    val holidayMode: HolidayMode = HolidayMode.ASK,
    val vibrate: Boolean = true,
    val snoozeMinutes: Int = 10,
    /** Sound to play: a content:// URI (system tone or a file the user picked). Null = phone's default alarm. */
    val ringtoneUri: String? = null,
    val ringtoneName: String = "Default alarm sound",
    /** Start quietly and get louder over about 40 seconds. */
    val gradualVolume: Boolean = false,
) {
    val isRepeating: Boolean get() = days.isNotEmpty()
    val timeText: String get() = "%02d:%02d".format(hour, minute)
}

data class Holiday(
    val date: LocalDate,
    val name: String,
    val localName: String = name,
    /** True for nationwide holidays; false for holidays that only apply in some states/provinces. */
    val nationwide: Boolean = true,
    /** True for days the user added themselves (e.g. a company day off). */
    val custom: Boolean = false,
)

data class Country(val code: String, val name: String)
