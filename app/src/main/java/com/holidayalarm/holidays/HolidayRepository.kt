package com.holidayalarm.holidays

import android.content.Context
import com.holidayalarm.core.Country
import com.holidayalarm.core.Holiday
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

/**
 * Public holidays come from the free, key-less Nager.Date API (https://date.nager.at),
 * which covers 100+ countries. Results are cached on the phone so the app keeps working offline,
 * and refreshed every few weeks in case a government declares an extra holiday.
 * Users can also add their own days off (company shutdown, school holidays, etc.).
 */
object HolidayRepository {
    private const val API = "https://date.nager.at/api/v3"
    private const val REFRESH_MS = 14L * 24 * 60 * 60 * 1000 // two weeks

    suspend fun holidays(context: Context, country: String, year: Int, forceRefresh: Boolean = false): List<Holiday> =
        withContext(Dispatchers.IO) {
            val cache = File(context.filesDir, "holidays_${country}_$year.json")
            val stale = !cache.exists() || System.currentTimeMillis() - cache.lastModified() > REFRESH_MS
            if (stale || forceRefresh) {
                runCatching { httpGet("$API/PublicHolidays/$year/$country") }
                    .onSuccess { body -> if (body.trim().startsWith("[")) cache.writeText(body) }
            }
            val official = if (cache.exists()) runCatching { parseHolidays(cache.readText()) }.getOrDefault(emptyList()) else emptyList()
            (official + customHolidays(context).filter { it.date.year == year }).sortedBy { it.date }
        }

    /** Holidays for this year and next (covers the New Year's Eve → New Year's Day case). */
    suspend fun upcoming(context: Context, country: String, forceRefresh: Boolean = false): List<Holiday> {
        val today = LocalDate.now()
        return (holidays(context, country, today.year, forceRefresh) +
            holidays(context, country, today.year + 1, forceRefresh))
            .filter { !it.date.isBefore(today) }
    }

    suspend fun countries(context: Context): List<Country> = withContext(Dispatchers.IO) {
        val cache = File(context.filesDir, "countries.json")
        if (!cache.exists()) {
            runCatching { httpGet("$API/AvailableCountries") }
                .onSuccess { body -> if (body.trim().startsWith("[")) cache.writeText(body) }
        }
        val fromApi = if (cache.exists()) runCatching {
            val arr = JSONArray(cache.readText())
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                Country(o.getString("countryCode"), o.getString("name"))
            }
        }.getOrDefault(emptyList()) else emptyList()
        fromApi.ifEmpty { FALLBACK_COUNTRIES }.sortedBy { it.name }
    }

    // ---- custom (user-added) days off ----

    fun customHolidays(context: Context): List<Holiday> {
        val f = File(context.filesDir, "custom_holidays.json")
        if (!f.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                Holiday(LocalDate.parse(o.getString("date")), o.getString("name"), custom = true)
            }
        }.getOrDefault(emptyList())
    }

    fun addCustom(context: Context, date: LocalDate, name: String) =
        saveCustom(context, customHolidays(context) + Holiday(date, name.ifBlank { "Day off" }, custom = true))

    fun removeCustom(context: Context, holiday: Holiday) =
        saveCustom(context, customHolidays(context).filterNot { it.date == holiday.date && it.name == holiday.name })

    private fun saveCustom(context: Context, list: List<Holiday>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("date", it.date.toString()).put("name", it.name)) }
        File(context.filesDir, "custom_holidays.json").writeText(arr.toString())
    }

    // ---- helpers ----

    /** Parses Nager.Date's JSON. Holidays of type "Public" count; bank/school/optional ones don't. */
    fun parseHolidays(json: String): List<Holiday> {
        val arr = JSONArray(json)
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.getJSONObject(i)
            val types = o.optJSONArray("types")
            val isPublic = types == null || (0 until types.length()).any { types.getString(it) == "Public" }
            if (!isPublic) return@mapNotNull null
            Holiday(
                date = LocalDate.parse(o.getString("date")),
                name = o.optString("name"),
                localName = o.optString("localName", o.optString("name")),
                nationwide = o.optBoolean("global", true),
            )
        }.distinctBy { it.date to it.name }
    }

    private fun httpGet(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 10_000
        conn.setRequestProperty("Accept", "application/json")
        try {
            if (conn.responseCode != 200) error("HTTP ${conn.responseCode}")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private val FALLBACK_COUNTRIES = listOf(
        Country("AU", "Australia"), Country("BR", "Brazil"), Country("CA", "Canada"),
        Country("DE", "Germany"), Country("ES", "Spain"), Country("FR", "France"),
        Country("GB", "United Kingdom"), Country("IE", "Ireland"),
        Country("IT", "Italy"), Country("JP", "Japan"), Country("KE", "Kenya"),
        Country("MX", "Mexico"), Country("NG", "Nigeria"), Country("NL", "Netherlands"),
        Country("NZ", "New Zealand"), Country("PT", "Portugal"), Country("US", "United States"),
        Country("ZA", "South Africa"), Country("ZW", "Zimbabwe"),
    )
}
