package com.stridecircuit.paceplot.data.remote

import com.stridecircuit.paceplot.domain.GeocodedPlace
import com.stridecircuit.paceplot.domain.LatLngPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Free OpenStreetMap geocoding client using Komoot Photon & Nominatim (no API keys).
 */
class GeocoderClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()
) {
    suspend fun searchPlaces(query: String): List<GeocodedPlace> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext emptyList()
        val encoded = URLEncoder.encode(trimmed, "UTF-8")

        // Try Komoot Photon first (fast autocomplete)
        val photonResults = try {
            val url = "https://photon.komoot.io/api/?q=$encoded&limit=5"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "PacePlotAndroid/1.0 (com.stridecircuit.paceplot)")
                .build()
            httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) emptyList() else parsePhoton(res.body?.string().orEmpty())
            }
        } catch (_: Exception) {
            emptyList()
        }
        if (photonResults.isNotEmpty()) return@withContext photonResults

        // Fallback to Nominatim
        try {
            val url = "https://nominatim.openstreetmap.org/search?format=jsonv2&addressdetails=1&limit=5&q=$encoded"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "PacePlotAndroid/1.0 (com.stridecircuit.paceplot)")
                .header("Accept-Language", "en-US,en")
                .build()
            httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) emptyList() else parseNominatim(res.body?.string().orEmpty())
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun reverseGeocode(point: LatLngPoint): String = withContext(Dispatchers.IO) {
        val lat = String.format(java.util.Locale.US, "%.5f", point.lat)
        val lng = String.format(java.util.Locale.US, "%.5f", point.lng)
        try {
            val url = "https://nominatim.openstreetmap.org/reverse?format=jsonv2&addressdetails=1&lat=$lat&lon=$lng"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "PacePlotAndroid/1.0 (com.stridecircuit.paceplot)")
                .header("Accept-Language", "en-US,en")
                .build()
            httpClient.newCall(req).execute().use { res ->
                if (res.isSuccessful) {
                    val obj = JSONObject(res.body?.string().orEmpty())
                    val addr = obj.optJSONObject("address")
                    if (addr != null) {
                        val road = addr.optString("road").ifBlank { addr.optString("neighbourhood") }
                        val city = addr.optString("city")
                            .ifBlank { addr.optString("town") }
                            .ifBlank { addr.optString("suburb") }
                        val formatted = listOf(road, city).filter { it.isNotBlank() }.joinToString(", ")
                        if (formatted.isNotBlank()) return@withContext formatted
                    }
                    val display = obj.optString("display_name")
                    if (display.isNotBlank()) {
                        return@withContext display.split(",").take(2).joinToString(", ") { it.trim() }
                    }
                }
            }
        } catch (_: Exception) {
        }
        "My Current Location"
    }

    private fun parsePhoton(body: String): List<GeocodedPlace> {
        if (body.isBlank()) return emptyList()
        val features = JSONObject(body).optJSONArray("features") ?: return emptyList()
        val results = mutableListOf<GeocodedPlace>()
        for (i in 0 until features.length()) {
            val f = features.getJSONObject(i)
            val coords = f.optJSONObject("geometry")?.optJSONArray("coordinates") ?: continue
            val props = f.optJSONObject("properties") ?: continue
            val name = props.optString("name").ifBlank { props.optString("street") }
            val city = props.optString("city").ifBlank { props.optString("county") }
            val state = props.optString("state")
            val primary = listOf(name, city).filter { it.isNotBlank() }.distinct().joinToString(", ")
                .ifBlank { props.optString("country", "Location") }
            val secondary = listOf(city, state, props.optString("postcode"))
                .filter { it.isNotBlank() }
                .distinct()
                .joinToString(", ")
            results.add(
                GeocodedPlace(
                    displayName = primary,
                    secondaryText = secondary.ifBlank { "OpenStreetMap" },
                    point = LatLngPoint(lat = coords.getDouble(1), lng = coords.getDouble(0))
                )
            )
        }
        return results
    }

    private fun parseNominatim(body: String): List<GeocodedPlace> {
        if (body.isBlank()) return emptyList()
        val arr = JSONArray(body)
        val results = mutableListOf<GeocodedPlace>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val lat = obj.optString("lat").toDoubleOrNull() ?: continue
            val lon = obj.optString("lon").toDoubleOrNull() ?: continue
            val display = obj.optString("display_name", "Pinned Location")
            val parts = display.split(",").map { it.trim() }
            results.add(
                GeocodedPlace(
                    displayName = parts.take(2).joinToString(", "),
                    secondaryText = parts.drop(2).take(2).joinToString(", "),
                    point = LatLngPoint(lat = lat, lng = lon)
                )
            )
        }
        return results
    }
}
