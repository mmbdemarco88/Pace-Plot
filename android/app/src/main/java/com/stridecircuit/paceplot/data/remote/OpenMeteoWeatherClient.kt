package com.stridecircuit.paceplot.data.remote

import com.stridecircuit.paceplot.domain.LatLngPoint
import com.stridecircuit.paceplot.domain.WeatherSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/**
 * Live meteorological client powered by Open-Meteo (zero API key required).
 */
class OpenMeteoWeatherClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()
) {
    private var cachedKey: String? = null
    private var cachedAtMs: Long = 0L
    private var cachedSnapshot: WeatherSnapshot? = null

    suspend fun fetchWeather(point: LatLngPoint): WeatherSnapshot = withContext(Dispatchers.IO) {
        val key = String.format(Locale.US, "%.2f,%.2f", point.lat, point.lng)
        val now = System.currentTimeMillis()
        if (cachedKey == key && cachedSnapshot != null && (now - cachedAtMs) < 10 * 60 * 1000L) {
            return@withContext cachedSnapshot!!
        }

        val url = String.format(
            Locale.US,
            "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f&current=temperature_2m,precipitation_probability,precipitation,weather_code,wind_speed_10m&temperature_unit=fahrenheit&wind_speed_unit=mph",
            point.lat,
            point.lng
        )

        try {
            val req = Request.Builder().url(url).build()
            httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@withContext defaultSnapshot()
                val root = JSONObject(res.body?.string().orEmpty())
                val current = root.optJSONObject("current") ?: return@withContext defaultSnapshot()
                val tempF = current.optDouble("temperature_2m", 64.0).roundToInt()
                val precip = current.optDouble("precipitation", 0.0)
                val rainProb = current.optDouble("precipitation_probability", if (precip > 0) 75.0 else 10.0).roundToInt()
                val windMph = current.optDouble("wind_speed_10m", 6.0).roundToInt()
                val code = current.optInt("weather_code", 0)
                val condition = wmoCodeToCondition(code)
                val snapshot = WeatherSnapshot(
                    tempF = tempF,
                    rainProbPct = rainProb.coerceIn(0, 100),
                    windMph = windMph,
                    condition = condition,
                    runnerSummary = runnerSummary(tempF, rainProb, windMph)
                )
                cachedKey = key
                cachedAtMs = now
                cachedSnapshot = snapshot
                snapshot
            }
        } catch (_: Exception) {
            defaultSnapshot()
        }
    }

    private fun wmoCodeToCondition(code: Int): String = when (code) {
        0 -> "Clear Sky"
        1, 2 -> "Partly Cloudy"
        3 -> "Overcast"
        45, 48 -> "Foggy"
        51, 53, 55, 61, 63, 65 -> "Rain"
        71, 73, 75 -> "Snow"
        95, 96, 99 -> "Thunderstorm"
        else -> "Mild Conditions"
    }

    private fun runnerSummary(tempF: Int, rainProb: Int, windMph: Int): String = when {
        rainProb >= 60 -> "Wet pavement likely — wear reflective gear"
        tempF >= 82 -> "Warm run — carry hydration & seek shade"
        tempF <= 36 -> "Chilly — layer up & watch for slick spots"
        windMph >= 18 -> "Breezy ${windMph} mph wind — sheltered trails ideal"
        else -> "Great running conditions"
    }

    private fun defaultSnapshot() = WeatherSnapshot(
        tempF = 64,
        rainProbPct = 10,
        windMph = 6,
        condition = "Clear Sky",
        runnerSummary = "Great running conditions"
    )
}
