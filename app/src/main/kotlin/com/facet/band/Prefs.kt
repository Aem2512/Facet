package com.facet.band

import android.content.Context
import org.json.JSONObject

/** Saved settings. */
object Prefs {
    private fun p(c: Context) = c.getSharedPreferences("facet", Context.MODE_PRIVATE)
    fun str(c: Context, k: String, d: String): String = p(c).getString(k, d) ?: d
    fun set(c: Context, k: String, v: String) = p(c).edit().putString(k, v).apply()
    fun on(c: Context, k: String, d: Boolean): Boolean = p(c).getBoolean(k, d)
    fun set(c: Context, k: String, v: Boolean) = p(c).edit().putBoolean(k, v).apply()
    fun int(c: Context, k: String, d: Int): Int = p(c).getInt(k, d)
    fun set(c: Context, k: String, v: Int) = p(c).edit().putInt(k, v).apply()

    /** The band's simulated data, as the page's own keys. */
    fun values(c: Context): Map<String, Int> = try {
        val o = JSONObject(str(c, "values", "{}"))
        DEFAULTS + o.keys().asSequence().associateWith { o.getInt(it) }
    } catch (_: Exception) {
        DEFAULTS
    }

    val DEFAULTS = mapOf(
        "battery" to 82, "charging" to 0, "steps" to 6240, "stepGoal" to 8000, "heart" to 72, "calories" to 312,
        "calGoal" to 500, "spo2" to 98, "stress" to 28, "sleep" to 84, "stand" to 8, "distance" to 4200, "weather" to 0,
        "temp" to 19, "tempMax" to 23, "tempMin" to 12, "humidity" to 54, "uv" to 4, "aqi" to 38, "bt" to 1, "dnd" to 0, "lock" to 0,
    )
}
