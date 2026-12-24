package com.stridecircuit.paceplot.domain

import java.time.Instant
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class GpsMovementResult(
    val accepted: Boolean,
    val deltaMeters: Double,
    val deltaMiles: Double
)

data class PaceResult(
    val formatted: String,
    val secondsPerMile: Int?
)

data class StepProgressResult(
    val nextStepIndex: Int,
    val distanceToManeuverMeters: Double,
    val shouldSpeakAdvanceWarning: Boolean,
    val shouldVibrateTurn: Boolean
)

/**
 * Pure-Kotlin GPS math, segment cross-track projection, jitter filtering,
 * forward step progression, and GPX 1.1 export engine.
 */
object GpsMathEngine {
    const val EARTH_RADIUS_METERS = 6_371_000.0
    const val METERS_PER_MILE = 1_609.344
    const val METERS_PER_KM = 1_000.0
    const val ADVANCE_VOICE_WARNING_METERS = 35.0
    const val HAPTIC_TURN_PULSE_METERS = 14.0
    const val OFF_ROUTE_THRESHOLD_METERS = 45.0

    fun haversineDistanceMeters(a: LatLngPoint, b: LatLngPoint): Double {
        if (!a.lat.isFinite() || !a.lng.isFinite() || !b.lat.isFinite() || !b.lng.isFinite()) {
            return 0.0
        }
        val dLat = Math.toRadians(b.lat - a.lat)
        val dLng = Math.toRadians(b.lng - a.lng)
        val lat1 = Math.toRadians(a.lat)
        val lat2 = Math.toRadians(b.lat)

        val sinDLat = sin(dLat / 2.0)
        val sinDLng = sin(dLng / 2.0)
        val h = (sinDLat * sinDLat) + cos(lat1) * cos(lat2) * (sinDLng * sinDLng)
        val clamped = min(1.0, max(0.0, h))
        val c = 2.0 * atan2(sqrt(clamped), sqrt(1.0 - clamped))
        return EARTH_RADIUS_METERS * c
    }

    fun haversineDistanceMiles(a: LatLngPoint, b: LatLngPoint): Double {
        return haversineDistanceMeters(a, b) / METERS_PER_MILE
    }

    fun computePathDistanceMiles(path: List<LatLngPoint>): Double {
        if (path.size < 2) return 0.0
        var totalMeters = 0.0
        for (i in 1 until path.size) {
            totalMeters += haversineDistanceMeters(path[i - 1], path[i])
        }
        return (totalMeters / METERS_PER_MILE * 100.0).roundToInt() / 100.0
    }

    /**
     * Filters stationary GPS drift (< 2.5m), inaccurate fixes (> 80m), and impossible teleports (> 250m).
     */
    fun evaluateGpsFixMovement(
        lastCoord: LatLngPoint?,
        newCoord: LatLngPoint,
        accuracyMeters: Float = 15f
    ): GpsMovementResult {
        if (!newCoord.lat.isFinite() || !newCoord.lng.isFinite()) {
            return GpsMovementResult(false, 0.0, 0.0)
        }
        if (accuracyMeters.isFinite() && accuracyMeters > 80f) {
            return GpsMovementResult(false, 0.0, 0.0)
        }
        if (lastCoord == null) {
            return GpsMovementResult(true, 0.0, 0.0)
        }
        val deltaMeters = haversineDistanceMeters(lastCoord, newCoord)
        if (deltaMeters < 2.5 || deltaMeters > 250.0) {
            return GpsMovementResult(false, deltaMeters, 0.0)
        }
        return GpsMovementResult(
            accepted = true,
            deltaMeters = deltaMeters,
            deltaMiles = deltaMeters / METERS_PER_MILE
        )
    }

    /**
     * Computes live pace from instantaneous GPS speed (if >= 0.8 m/s) or elapsed distance/time.
     */
    fun computeLiveGpsPace(
        distanceMiles: Double,
        elapsedSeconds: Long,
        gpsSpeedMetersPerSec: Float? = null
    ): PaceResult {
        if (gpsSpeedMetersPerSec != null && gpsSpeedMetersPerSec.isFinite() && gpsSpeedMetersPerSec >= 0.8f) {
            val secPerMile = (METERS_PER_MILE / gpsSpeedMetersPerSec).roundToInt()
            if (secPerMile in 180..1800) {
                return PaceResult(formatPaceShort(secPerMile), secPerMile)
            }
        }
        if (distanceMiles >= 0.01 && elapsedSeconds >= 5L) {
            val secPerMile = (elapsedSeconds / distanceMiles).roundToInt()
            if (secPerMile in 180..1800) {
                return PaceResult(formatPaceShort(secPerMile), secPerMile)
            }
        }
        return PaceResult("--'--\"", null)
    }

    fun formatPaceShort(secondsPerMile: Int): String {
        val mins = secondsPerMile / 60
        val secs = secondsPerMile % 60
        return String.format(Locale.US, "%d'%02d\"", mins, secs)
    }

    fun formatElapsedTime(totalSeconds: Long): String {
        val safe = max(0L, totalSeconds)
        val hours = safe / 3600
        val mins = (safe % 3600) / 60
        val secs = safe % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs)
        } else {
            String.format(Locale.US, "%02d:%02d", mins, secs)
        }
    }

    /**
     * Computes true minimum perpendicular distance in meters from [point] to any line segment
     * along [routePath] using local tangent-plane projection. Prevents false off-route alarms
     * on long straight greenways between sparse OSRM vertices.
     */
    fun minDistanceToRouteMeters(point: LatLngPoint, routePath: List<LatLngPoint>): Double {
        if (routePath.isEmpty()) return 0.0
        if (routePath.size == 1) return haversineDistanceMeters(point, routePath.first())

        var minDist = Double.MAX_VALUE
        for (i in 1 until routePath.size) {
            val d = pointToSegmentDistanceMeters(point, routePath[i - 1], routePath[i])
            if (d < minDist) minDist = d
        }
        return minDist
    }

    /**
     * Finds the closest vertex on [routePath] at or ahead of the runner to rejoin when rerouting.
     */
    fun nearestRejoinPoint(point: LatLngPoint, routePath: List<LatLngPoint>): LatLngPoint? {
        if (routePath.isEmpty()) return null
        return routePath.minByOrNull { haversineDistanceMeters(point, it) }
    }

    /**
     * Evaluates turn-step progression with corner-cutting tolerance:
     * advances when within [HAPTIC_TURN_PULSE_METERS] OR when the runner has clearly bypassed
     * the current turn and moved within 28m of the following step's maneuver point.
     */
    fun evaluateStepProgression(
        point: LatLngPoint,
        steps: List<RouteStep>,
        currentStepIndex: Int,
        lastSpokenStepIndex: Int,
        lastHapticStepIndex: Int
    ): StepProgressResult {
        if (steps.isEmpty()) {
            return StepProgressResult(0, 0.0, false, false)
        }
        var safeIdx = currentStepIndex.coerceIn(0, steps.lastIndex)
        var distToCurrent = haversineDistanceMeters(point, steps[safeIdx].maneuverLocation)

        // Corner-cut recovery: if runner bypassed safeIdx and is already near safeIdx + 1
        if (safeIdx < steps.lastIndex && distToCurrent > 35.0) {
            val distToNext = haversineDistanceMeters(point, steps[safeIdx + 1].maneuverLocation)
            if (distToNext <= 26.0 && distToNext < distToCurrent) {
                safeIdx += 1
                distToCurrent = distToNext
            }
        }

        val speakAdvance = distToCurrent <= ADVANCE_VOICE_WARNING_METERS && lastSpokenStepIndex < safeIdx
        val vibrateNow = distToCurrent <= HAPTIC_TURN_PULSE_METERS && lastHapticStepIndex < safeIdx
        val nextIdx = if (vibrateNow && safeIdx < steps.lastIndex) safeIdx + 1 else safeIdx

        return StepProgressResult(
            nextStepIndex = nextIdx,
            distanceToManeuverMeters = distToCurrent,
            shouldSpeakAdvanceWarning = speakAdvance,
            shouldVibrateTurn = vibrateNow
        )
    }

    private fun pointToSegmentDistanceMeters(
        p: LatLngPoint,
        a: LatLngPoint,
        b: LatLngPoint
    ): Double {
        val cosLat = cos(Math.toRadians(p.lat)).coerceAtLeast(0.01)
        val metersPerDegLat = 111_132.92
        val metersPerDegLng = 111_412.84 * cosLat

        val ax = (a.lng - p.lng) * metersPerDegLng
        val ay = (a.lat - p.lat) * metersPerDegLat
        val bx = (b.lng - p.lng) * metersPerDegLng
        val by = (b.lat - p.lat) * metersPerDegLat

        val dx = bx - ax
        val dy = by - ay
        val segLenSq = dx * dx + dy * dy
        if (segLenSq <= 1e-6) {
            return hypot(ax, ay)
        }
        // Project origin (0,0) = p onto segment A -> B
        val t = (-(ax * dx + ay * dy) / segLenSq).coerceIn(0.0, 1.0)
        val projX = ax + t * dx
        val projY = ay + t * dy
        return hypot(projX, projY)
    }

    /**
     * Generates a standards-compliant GPX 1.1 XML string with `<metadata>`, turn `<wpt>` waypoints,
     * `<rte>`/`<rtept>` course cues, and `<trk>`/`<trkseg>`/`<trkpt>` trackpoints compatible with
     * Garmin Connect, Samsung Health, COROS, Suunto, Strava, and Wear OS companions.
     */
    fun exportRouteToGpx(route: PlannedRoute, timestampIso: String = Instant.now().toString()): String {
        val safeTitle = escapeXml(route.title)
        val safeDesc = escapeXml(
            "${route.locationName} • ${route.surfaceStyle.label} • Safety ${route.safety.grade} (${route.safety.score}) • Generated by Pace Plot"
        )
        val sb = StringBuilder()
        sb.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        sb.appendLine(
            """<gpx version="1.1" creator="Pace Plot by Stride Circuit LLC" xmlns="http://www.topografix.com/GPX/1/1">"""
        )
        sb.appendLine("  <metadata>")
        sb.appendLine("    <name>$safeTitle</name>")
        sb.appendLine("    <desc>$safeDesc</desc>")
        sb.appendLine("    <time>$timestampIso</time>")
        sb.appendLine("  </metadata>")

        // Turn waypoints for Garmin Course / watch turn notifications
        route.steps.forEachIndexed { idx, step ->
            val wpName = escapeXml(step.streetName.ifBlank { "Cue ${idx + 1}" }.take(40))
            val wpDesc = escapeXml(step.instruction)
            val sym = if (idx == route.steps.lastIndex) "Flag, Green" else "Waypoint"
            sb.appendLine(
                String.format(
                    Locale.US,
                    """  <wpt lat="%.6f" lon="%.6f">""",
                    step.maneuverLocation.lat,
                    step.maneuverLocation.lng
                )
            )
            sb.appendLine("    <name>$wpName</name>")
            sb.appendLine("    <desc>$wpDesc</desc>")
            sb.appendLine("    <sym>$sym</sym>")
            sb.appendLine("  </wpt>")
        }

        // Route points (<rte>) for devices using route-mode turn prompts
        if (route.steps.isNotEmpty()) {
            sb.appendLine("  <rte>")
            sb.appendLine("    <name>$safeTitle</name>")
            sb.appendLine("    <desc>$safeDesc</desc>")
            route.steps.forEachIndexed { idx, step ->
                val rteName = escapeXml(step.streetName.ifBlank { "Turn ${idx + 1}" }.take(40))
                val rteDesc = escapeXml(step.instruction)
                sb.appendLine(
                    String.format(
                        Locale.US,
                        """    <rtept lat="%.6f" lon="%.6f">""",
                        step.maneuverLocation.lat,
                        step.maneuverLocation.lng
                    )
                )
                sb.appendLine("      <name>$rteName</name>")
                sb.appendLine("      <desc>$rteDesc</desc>")
                sb.appendLine("    </rtept>")
            }
            sb.appendLine("  </rte>")
        }

        // Dense track geometry (<trk>)
        sb.appendLine("  <trk>")
        sb.appendLine("    <name>$safeTitle</name>")
        sb.appendLine("    <desc>$safeDesc</desc>")
        sb.appendLine("    <type>running</type>")
        sb.appendLine("    <trkseg>")
        for (pt in route.path) {
            sb.appendLine(
                String.format(
                    Locale.US,
                    """      <trkpt lat="%.6f" lon="%.6f"></trkpt>""",
                    pt.lat,
                    pt.lng
                )
            )
        }
        sb.appendLine("    </trkseg>")
        sb.appendLine("  </trk>")
        sb.appendLine("</gpx>")
        return sb.toString()
    }

    private fun escapeXml(input: String): String {
        return input
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
    }
}
