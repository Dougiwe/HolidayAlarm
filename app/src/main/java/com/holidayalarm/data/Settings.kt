package com.holidayalarm.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

data class AppSettings(
    val countryCode: String,
    val warnHour: Int,
    val warnMinute: Int,
    val includeRegional: Boolean,
)

object Settings {
    private lateinit var prefs: SharedPreferences
    private val _state = MutableStateFlow(AppSettings("US", 19, 0, false))
    val state: StateFlow<AppSettings> = _state

    fun init(context: Context) {
        prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        val defaultCountry = Locale.getDefault().country.takeIf { it.length == 2 } ?: "US"
        _state.value = AppSettings(
            countryCode = prefs.getString("country", defaultCountry)!!,
            warnHour = prefs.getInt("warnHour", 19),
            warnMinute = prefs.getInt("warnMinute", 0),
            includeRegional = prefs.getBoolean("regional", false),
        )
    }

    val current: AppSettings get() = _state.value

    fun update(transform: (AppSettings) -> AppSettings) {
        val s = transform(_state.value)
        _state.value = s
        prefs.edit()
            .putString("country", s.countryCode)
            .putInt("warnHour", s.warnHour)
            .putInt("warnMinute", s.warnMinute)
            .putBoolean("regional", s.includeRegional)
            .apply()
    }

    /** Remembers which (alarm, date) pairs we already warned about so we never nag twice. */
    fun alreadyWarned(key: String): Boolean = prefs.getStringSet("warned", emptySet())!!.contains(key)

    fun markWarned(key: String) {
        val set = prefs.getStringSet("warned", emptySet())!!.toMutableSet()
        set.add(key)
        // Keep the set small: drop the oldest entries.
        val trimmed = if (set.size > 200) set.sorted().takeLast(100).toSet() else set
        prefs.edit().putStringSet("warned", trimmed).apply()
    }
}
