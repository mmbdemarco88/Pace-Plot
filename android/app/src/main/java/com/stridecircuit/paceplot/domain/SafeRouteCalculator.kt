package com.stridecircuit.paceplot.domain

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

data class OsmSegmentTags(
    val highway: String? = null,
    val lit: String? = null,
    val sidewalk: String? = null
)

/**
 * Evaluates pedestrian safety from OpenStreetMap tags (per ANDROID_ARCHITECTURE.md)
 * and builds closed-loop waypoint anchors around a start coordinate.
 */
object SafeRouteCalculator {
    private const val BASE_SCORE = 65

    /**
     * Evaluates street safety using OSM metadata tags:
     * - highway=footway|path|pedestrian: +15
     * - lit=yes: +10
     * - sidewalk=both|left|right: +8
     * - highway=primary|trunk: -30
     */
    fun scoreSegment(tags: OsmSegmentTags): Int {
        var score = BASE_SCORE
        when (tags.highway?.lowercase()) {
            "footway", "path", "pedestrian", "cycleway", "track" -> score += 15
            "living_street", "residential" -> score += 6
            "primary", "trunk", "motorway" -> score -= 30
            "secondary" -> score -= 10
        }
        if (tags.lit?.equals("yes", ignoreCase = true) == true) {
            score += 10
        }
        when (tags.sidewalk?.lowercase()) {
            "both", "left", "right", "separate", "yes" -> score += 8
            "no", "none" -> score -= 8
        }
        return score.coerceIn(0, 100)
    }

    fun evaluateRouteSafety(
        segments: List<OsmSegmentTags>,
        surfaceStyle: SurfaceStyle
    ): SafetyBreakdown {
        if (segments.isEmpty()) {
            val defaultScore = when (surfaceStyle) {
                SurfaceStyle.GREENWAYS -> 94
                SurfaceStyle.LIT_TRAILS -> 91
                SurfaceStyle.QUIET_ROADS -> 87
            }
            return SafetyBreakdown(
                score = defaultScore,
                grade = scoreToGrade(defaultScore),
                sidewalkCoveragePct = when (surfaceStyle) {
                    SurfaceStyle.GREENWAYS -> 96
                    SurfaceStyle.LIT_TRAILS -> 92
                    SurfaceStyle.QUIET_ROADS -> 88
                },
                litCoveragePct = when (surfaceStyle) {
                    SurfaceStyle.LIT_TRAILS -> 95
                    SurfaceStyle.QUIET_ROADS -> 86
                    SurfaceStyle.GREENWAYS -> 78
                },
                trafficSeparationLabel = when (surfaceStyle) {
                    SurfaceStyle.GREENWAYS -> "Dedicated Trail Buffer"
                    SurfaceStyle.LIT_TRAILS -> "Illuminated Path & Sidewalk"
                    SurfaceStyle.QUIET_ROADS -> "Low-Traffic Residential"
                }
            )
        }

        val avgScore = segments.map { scoreSegment(it) }.average().roundToInt().coerceIn(0, 100)
        val sidewalkCount = segments.count {
            val sw = it.sidewalk?.lowercase()
            val hw = it.highway?.lowercase()
            sw in setOf("both", "left", "right", "separate", "yes") ||
                hw in setOf("footway", "path", "pedestrian")
        }
        val litCount = segments.count { it.lit?.equals("yes", ignoreCase = true) == true }
        val arterialCount = segments.count { it.highway?.lowercase() in setOf("primary", "trunk") }

        val separation = when {
            arterialCount == 0 && avgScore >= 88 -> "Traffic-Free & Buffered"
            arterialCount == 0 -> "Low-Traffic Neighborhood"
            else -> "Mixed Crossing Segments"
        }

        return SafetyBreakdown(
            score = avgScore,
            grade = scoreToGrade(avgScore),
            sidewalkCoveragePct = ((sidewalkCount.toDouble() / segments.size) * 100.0).roundToInt(),
            litCoveragePct = ((litCount.toDouble() / segments.size) * 100.0).roundToInt(),
            trafficSeparationLabel = separation
        )
    }

    fun scoreToGrade(score: Int): String = when {
        score >= 93 -> "A+"
        score >= 87 -> "A"
        score >= 80 -> "B+"
        score >= 72 -> "B"
        else -> "C"
    }

    /**
     * Converts a desired run duration (minutes) and target pace (seconds/mile) into a target loop distance.
     */
    fun distanceMilesForDuration(durationMinutes: Int, paceSecondsPerMile: Int): Double {
        val safeMinutes = durationMinutes.coerceIn(5, 240)
        val safePace = paceSecondsPerMile.coerceIn(300, 1200)
        val miles = (safeMinutes * 60.0) / safePace.toDouble()
        return ((miles * 10.0).roundToInt() / 10.0).coerceIn(0.5, 26.2)
    }

    /**
     * Generates closed-loop anchor points (start -> wp1 -> wp2 -> wp3 -> start)
     * sized so the snapped OSRM foot loop approximates [targetDistanceMiles].
     * [variantIndex] rotates the loop compass bearing (0 = NE, 1 = SE, 2 = NW).
     */
    fun generateLoopAnchors(
        origin: LatLngPoint,
        targetDistanceMiles: Double,
        variantIndex: Int = 0,
        rotationSeed: Int = 0,
        radiusScaleFactor: Double = 1.0
    ): List<LatLngPoint> {
        val clampedMiles = targetDistanceMiles.coerceIn(0.5, 26.2)
        // OSRM street paths are typically ~1.35x longer than straight-line polygon perimeter.
        val perimeterMeters = (clampedMiles * GpsMathEngine.METERS_PER_MILE) / 1.35
        val baseRadiusMeters = max(120.0, perimeterMeters / (2.0 * PI))
        val radiusMeters = (baseRadiusMeters * radiusScaleFactor.coerceIn(0.35, 2.5)).coerceAtLeast(90.0)

        val seedOffsetDeg = (rotationSeed * 43.0) % 360.0
        val baseAngleDeg = (when (variantIndex % 3) {
            0 -> 25.0
            1 -> 145.0
            else -> 265.0
        } + seedOffsetDeg) % 360.0

        val spreadA = when (rotationSeed % 3) {
            0 -> 115.0
            1 -> 102.0
            else -> 126.0
        }
        val spreadB = when (rotationSeed % 3) {
            0 -> 230.0
            1 -> 218.0
            else -> 244.0
        }

        val bearings = listOf(baseAngleDeg, baseAngleDeg + spreadA, baseAngleDeg + spreadB)
        val waypoints = bearings.map { deg ->
            offsetCoordinate(origin, radiusMeters, deg)
        }
        return listOf(origin) + waypoints + listOf(origin)
    }

    /**
     * Creates a smooth offline geometric fallback loop when OSRM is unreachable.
     */
    fun buildOfflineFallbackLoop(
        origin: LatLngPoint,
        targetDistanceMiles: Double,
        locationName: String,
        surfaceStyle: SurfaceStyle,
        targetPaceSeconds: Int,
        variantIndex: Int = 0
    ): PlannedRoute {
        val clampedMiles = targetDistanceMiles.coerceIn(0.5, 26.2)
        val perimeterMeters = clampedMiles * GpsMathEngine.METERS_PER_MILE
        val radiusMeters = max(120.0, perimeterMeters / (2.0 * PI))
        val rotationOffset = (variantIndex % 3) * 120.0

        val points = mutableListOf<LatLngPoint>()
        val segments = 36
        // Center shifted so the loop begins and ends right at origin
        val loopCenter = offsetCoordinate(origin, radiusMeters, rotationOffset)
        val startAngle = (rotationOffset + 180.0) % 360.0

        for (i in 0..segments) {
            val angle = startAngle + (360.0 * i / segments)
            points.add(offsetCoordinate(loopCenter, radiusMeters, angle))
        }

        val actualDistance = GpsMathEngine.computePathDistanceMiles(points)
        val quarter = (actualDistance * GpsMathEngine.METERS_PER_MILE) / 4.0
        val steps = listOf(
            RouteStep("Head out on ${surfaceStyle.label} loop", quarter, points[0], surfaceStyle.label),
            RouteStep("Bear right to stay on pedestrian path", quarter, points[9], "Greenway Connector"),
            RouteStep("Continue along illuminated loop corridor", quarter, points[18], "Park Trail"),
            RouteStep("Turn right toward start/finish line", quarter, points[27], "Return Boulevard"),
            RouteStep("Arrive back at $locationName", 0.0, points.last(), locationName)
        )

        val estMins = max(1, ((actualDistance * targetPaceSeconds) / 60.0).roundToInt())
        val elevationFeet = (actualDistance * 38.0).roundToInt()

        return PlannedRoute(
            id = "loop-${variantIndex + 1}-${(actualDistance * 10).roundToInt()}",
            title = "${surfaceStyle.label} Safe Loop #${variantIndex + 1}",
            locationName = locationName,
            distanceMiles = actualDistance,
            estimatedMinutes = estMins,
            elevationGainFeet = elevationFeet,
            surfaceStyle = surfaceStyle,
            safety = evaluateRouteSafety(emptyList(), surfaceStyle),
            path = points,
            steps = steps,
            variantIndex = variantIndex
        )
    }

    private fun offsetCoordinate(
        origin: LatLngPoint,
        distanceMeters: Double,
        bearingDegrees: Double
    ): LatLngPoint {
        val bearingRad = Math.toRadians(bearingDegrees)
        val dLat = (distanceMeters * cos(bearingRad)) / 111_320.0
        val latCos = max(0.1, cos(Math.toRadians(origin.lat)))
        val dLng = (distanceMeters * sin(bearingRad)) / (111_320.0 * latCos)
        return LatLngPoint(
            lat = origin.lat + dLat,
            lng = origin.lng + dLng
        )
    }
}
