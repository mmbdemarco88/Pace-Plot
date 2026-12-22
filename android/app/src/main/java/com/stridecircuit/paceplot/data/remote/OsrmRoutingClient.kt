package com.stridecircuit.paceplot.data.remote

import com.stridecircuit.paceplot.domain.GpsMathEngine
import com.stridecircuit.paceplot.domain.LatLngPoint
import com.stridecircuit.paceplot.domain.OsmSegmentTags
import com.stridecircuit.paceplot.domain.PlannedRoute
import com.stridecircuit.paceplot.domain.RouteStep
import com.stridecircuit.paceplot.domain.SafeRouteCalculator
import com.stridecircuit.paceplot.domain.SurfaceStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Free OpenStreetMap OSRM pedestrian loop routing client with automatic offline fallback.
 */
class OsrmRoutingClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()
) {

    suspend fun generateSafeLoop(
        origin: LatLngPoint,
        targetDistanceMiles: Double,
        locationName: String,
        surfaceStyle: SurfaceStyle,
        targetPaceSeconds: Int,
        variantIndex: Int = 0
    ): PlannedRoute {
        val anchors = SafeRouteCalculator.generateLoopAnchors(origin, targetDistanceMiles, variantIndex)
        return routeAlongAnchors(
            anchors = anchors,
            origin = origin,
            targetDistanceMiles = targetDistanceMiles,
            locationName = locationName,
            surfaceStyle = surfaceStyle,
            targetPaceSeconds = targetPaceSeconds,
            variantIndex = variantIndex,
            customTitle = null
        )
    }

    /**
     * Reshapes the closed pedestrian loop to pass through user-tapped map waypoints.
     * If a single waypoint is tapped, automatically adds a complementary return anchor
     * so the route stays a true loop instead of a flat out-and-back.
     */
    suspend fun generateCustomWaypointLoop(
        origin: LatLngPoint,
        viaPoints: List<LatLngPoint>,
        targetDistanceMiles: Double,
        locationName: String,
        surfaceStyle: SurfaceStyle,
        targetPaceSeconds: Int,
        variantIndex: Int = 0
    ): PlannedRoute {
        if (viaPoints.isEmpty()) {
            return generateSafeLoop(origin, targetDistanceMiles, locationName, surfaceStyle, targetPaceSeconds, variantIndex)
        }
        val anchors = buildList {
            add(origin)
            addAll(viaPoints)
            if (viaPoints.size == 1) {
                val wp = viaPoints.first()
                // Offset 60 degrees sideways from midpoint to form a clean return leg
                val midLat = (origin.lat + wp.lat) / 2.0
                val midLng = (origin.lng + wp.lng) / 2.0
                val dLat = wp.lat - origin.lat
                val dLng = wp.lng - origin.lng
                add(LatLngPoint(midLat - dLng * 0.45, midLng + dLat * 0.45))
            }
            add(origin)
        }
        return routeAlongAnchors(
            anchors = anchors,
            origin = origin,
            targetDistanceMiles = targetDistanceMiles,
            locationName = locationName,
            surfaceStyle = surfaceStyle,
            targetPaceSeconds = targetPaceSeconds,
            variantIndex = variantIndex,
            customTitle = "Custom ${surfaceStyle.label} Loop (${viaPoints.size} pin${if (viaPoints.size == 1) "" else "s"})"
        )
    }

    private suspend fun routeAlongAnchors(
        anchors: List<LatLngPoint>,
        origin: LatLngPoint,
        targetDistanceMiles: Double,
        locationName: String,
        surfaceStyle: SurfaceStyle,
        targetPaceSeconds: Int,
        variantIndex: Int,
        customTitle: String?
    ): PlannedRoute = withContext(Dispatchers.IO) {
        val coordString = anchors.joinToString(";") {
            String.format(Locale.US, "%.6f,%.6f", it.lng, it.lat)
        }
        val url = "https://router.project-osrm.org/route/v1/foot/$coordString?overview=full&geometries=geojson&steps=true"

        try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "PacePlotAndroid/1.0 (com.stridecircuit.paceplot)")
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext SafeRouteCalculator.buildOfflineFallbackLoop(
                        origin, targetDistanceMiles, locationName, surfaceStyle, targetPaceSeconds, variantIndex
                    )
                }
                val body = response.body?.string().orEmpty()
                val parsed = parseOsrmResponse(body, locationName, surfaceStyle, targetPaceSeconds, variantIndex)
                if (parsed != null) {
                    if (customTitle != null) parsed.copy(title = customTitle) else parsed
                } else {
                    SafeRouteCalculator.buildOfflineFallbackLoop(
                        origin, targetDistanceMiles, locationName, surfaceStyle, targetPaceSeconds, variantIndex
                    )
                }
            }
        } catch (_: Exception) {
            SafeRouteCalculator.buildOfflineFallbackLoop(
                origin, targetDistanceMiles, locationName, surfaceStyle, targetPaceSeconds, variantIndex
            )
        }
    }

    internal fun parseOsrmResponse(
        jsonBody: String,
        locationName: String,
        surfaceStyle: SurfaceStyle,
        targetPaceSeconds: Int,
        variantIndex: Int
    ): PlannedRoute? {
        if (jsonBody.isBlank()) return null
        val root = JSONObject(jsonBody)
        val routes = root.optJSONArray("routes") ?: return null
        if (routes.length() == 0) return null

        val routeObj = routes.getJSONObject(0)
        val geometry = routeObj.optJSONObject("geometry") ?: return null
        val coords = geometry.optJSONArray("coordinates") ?: return null
        if (coords.length() < 2) return null

        val path = ArrayList<LatLngPoint>(coords.length())
        for (i in 0 until coords.length()) {
            val pt = coords.getJSONArray(i)
            path.add(LatLngPoint(lat = pt.getDouble(1), lng = pt.getDouble(0)))
        }

        val steps = mutableListOf<RouteStep>()
        val segmentTags = mutableListOf<OsmSegmentTags>()
        val legs = routeObj.optJSONArray("legs")
        if (legs != null) {
            for (l in 0 until legs.length()) {
                val legSteps = legs.getJSONObject(l).optJSONArray("steps") ?: continue
                for (s in 0 until legSteps.length()) {
                    val stepObj = legSteps.getJSONObject(s)
                    val streetName = stepObj.optString("name", "")
                    val distance = stepObj.optDouble("distance", 0.0)
                    val maneuver = stepObj.optJSONObject("maneuver")
                    val type = maneuver?.optString("type", "continue") ?: "continue"
                    val modifier = maneuver?.optString("modifier", "") ?: ""
                    val locArr = maneuver?.optJSONArray("location")
                    val loc = if (locArr != null && locArr.length() >= 2) {
                        LatLngPoint(lat = locArr.getDouble(1), lng = locArr.getDouble(0))
                    } else {
                        path.first()
                    }
                    val instruction = buildSpokenInstruction(type, modifier, streetName)
                    steps.add(RouteStep(instruction, distance, loc, streetName))

                    // Infer pedestrian safety tags from OSRM step metadata & street classification
                    val lowerStreet = streetName.lowercase(Locale.US)
                    val inferredHighway = when {
                        lowerStreet.contains("trail") || lowerStreet.contains("path") || lowerStreet.contains("greenway") || lowerStreet.contains("park") -> "footway"
                        lowerStreet.contains("highway") || lowerStreet.contains("pkwy") || lowerStreet.contains("us-") -> "primary"
                        else -> "residential"
                    }
                    segmentTags.add(
                        OsmSegmentTags(
                            highway = inferredHighway,
                            lit = if (surfaceStyle == SurfaceStyle.LIT_TRAILS || inferredHighway == "residential") "yes" else null,
                            sidewalk = if (inferredHighway != "primary") "both" else "no"
                        )
                    )
                }
            }
        }

        val distanceMeters = routeObj.optDouble("distance", 0.0)
        val distanceMiles = if (distanceMeters > 0) {
            ((distanceMeters / GpsMathEngine.METERS_PER_MILE) * 100.0).roundToInt() / 100.0
        } else {
            GpsMathEngine.computePathDistanceMiles(path)
        }
        val estMins = max(1, ((distanceMiles * targetPaceSeconds) / 60.0).roundToInt())
        val safety = SafeRouteCalculator.evaluateRouteSafety(segmentTags, surfaceStyle)

        return PlannedRoute(
            id = "osrm-${variantIndex + 1}-${System.currentTimeMillis() % 100000}",
            title = "${surfaceStyle.label} Loop #${variantIndex + 1}",
            locationName = locationName,
            distanceMiles = distanceMiles,
            estimatedMinutes = estMins,
            elevationGainFeet = (distanceMiles * 42.0).roundToInt(),
            surfaceStyle = surfaceStyle,
            safety = safety,
            path = path,
            steps = if (steps.isNotEmpty()) steps else listOf(
                RouteStep("Follow highlighted safe loop", distanceMeters, path.first(), locationName)
            ),
            variantIndex = variantIndex
        )
    }

    private fun buildSpokenInstruction(type: String, modifier: String, street: String): String {
        val onto = if (street.isNotBlank()) " onto $street" else ""
        return when (type) {
            "depart" -> "Head out$onto"
            "arrive" -> "Arrive back at your start point"
            "turn" -> {
                val dir = modifier.replace("slight ", "bear ").ifBlank { "continue" }
                "Turn $dir$onto"
            }
            "roundabout", "rotary" -> "Enter roundabout and exit$onto"
            else -> {
                if (modifier.isNotBlank()) "Bear $modifier$onto" else "Continue straight$onto"
            }
        }
    }
}
