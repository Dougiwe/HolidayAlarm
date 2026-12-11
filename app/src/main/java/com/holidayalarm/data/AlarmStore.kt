package com.holidayalarm.data

import android.content.Context
import com.holidayalarm.alarm.AlarmScheduler
import com.holidayalarm.core.Alarm
import com.holidayalarm.core.HolidayMode
import com.holidayalarm.core.Schedule
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

/** Stores alarms as a small JSON file and keeps the system AlarmManager in sync with every change. */
object AlarmStore {
    private const val FILE = "alarms.json"
    private val _alarms = MutableStateFlow<List<Alarm>>(emptyList())
    val alarms: StateFlow<List<Alarm>> = _alarms
    private lateinit var appContext: Context

    fun init(context: Context) {
        appContext = context.applicationContext
        _alarms.value = load()
    }

    fun get(id: Long): Alarm? = _alarms.value.firstOrNull { it.id == id }

    @Synchronized
    fun upsert(alarm: Alarm) {
        val list = _alarms.value.filterNot { it.id == alarm.id } + alarm
        save(list.sortedWith(compareBy({ it.hour }, { it.minute })))
        AlarmScheduler.schedule(appContext, alarm)
    }

    @Synchronized
    fun delete(id: Long) {
        get(id)?.let { AlarmScheduler.cancel(appContext, it) }
        save(_alarms.value.filterNot { it.id == id })
    }

    fun setEnabled(id: Long, enabled: Boolean) {
        // Switching an alarm back on clears any pending one-day skip.
        get(id)?.let { upsert(it.copy(enabled = enabled, skipDate = if (enabled) it.skipDate else null)) }
    }

    fun skipOn(id: Long, date: LocalDate) {
        get(id)?.let { upsert(Schedule.skip(it, date)) }
    }

    fun undoSkip(id: Long) {
        get(id)?.let { upsert(it.copy(skipDate = null)) }
    }

    fun newId(): Long = (_alarms.value.maxOfOrNull { it.id } ?: 0L) + 1

    private fun file() = File(appContext.filesDir, FILE)

    private fun load(): List<Alarm> = try {
        val f = file()
        if (!f.exists()) emptyList() else {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).map { fromJson(arr.getJSONObject(it)) }
        }
    } catch (e: Exception) {
        emptyList()
    }

    private fun save(list: List<Alarm>) {
        _alarms.value = list
        val arr = JSONArray()
        list.forEach { arr.put(toJson(it)) }
        val tmp = File(appContext.filesDir, "$FILE.tmp")
        tmp.writeText(arr.toString())
        tmp.renameTo(file())
    }

    private fun toJson(a: Alarm) = JSONObject().apply {
        put("id", a.id)
        put("hour", a.hour)
        put("minute", a.minute)
        put("label", a.label)
        put("enabled", a.enabled)
        put("days", Schedule.dayMask(a.days))
        put("skipDate", a.skipDate?.toString() ?: "")
        put("holidayMode", a.holidayMode.name)
        put("vibrate", a.vibrate)
        put("snooze", a.snoozeMinutes)
        put("ringtoneUri", a.ringtoneUri ?: "")
        put("ringtoneName", a.ringtoneName)
        put("gradual", a.gradualVolume)
    }

    private fun fromJson(o: JSONObject) = Alarm(
        id = o.getLong("id"),
        hour = o.getInt("hour"),
        minute = o.getInt("minute"),
        label = o.optString("label", ""),
        enabled = o.optBoolean("enabled", true),
        days = Schedule.daysFromMask(o.optInt("days", 0)),
        skipDate = o.optString("skipDate", "").takeIf { it.isNotBlank() }?.let { LocalDate.parse(it) },
        holidayMode = runCatching { HolidayMode.valueOf(o.optString("holidayMode")) }.getOrDefault(HolidayMode.ASK),
        vibrate = o.optBoolean("vibrate", true),
        snoozeMinutes = o.optInt("snooze", 10),
        ringtoneUri = o.optString("ringtoneUri", "").takeIf { it.isNotBlank() },
        ringtoneName = o.optString("ringtoneName", "Default alarm sound"),
        gradualVolume = o.optBoolean("gradual", false),
    )
}
