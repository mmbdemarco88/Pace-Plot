package com.stridecircuit.paceplot.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PacePlotDomainEnginesTest {

    @Test
    fun haversineDistanceMatchesKnownOneDegreeLatitude() {
        val a = LatLngPoint(41.0, -81.7)
        val b = LatLngPoint(41.01, -81.7)
        val meters = GpsMathEngine.haversineDistanceMeters(a, b)
        assertTrue("Expected ~1111m, got $meters", meters in 1105.0..1120.0)
    }

    @Test
    fun gpsMovementFiltersDriftInaccuracyAndTeleports() {
        val origin = LatLngPoint(41.3857, -81.7058)
        // Stationary drift (< 2.5m) rejected
        val tinyDrift = LatLngPoint(41.385705, -81.7058)
        assertFalse(GpsMathEngine.evaluateGpsFixMovement(origin, tinyDrift, 10f).accepted)

        // Poor accuracy (> 80m) rejected
        val normalStep = LatLngPoint(41.38585, -81.7058)
        assertFalse(GpsMathEngine.evaluateGpsFixMovement(origin, normalStep, 95f).accepted)

        // Valid ~16m stride accepted
        val valid = GpsMathEngine.evaluateGpsFixMovement(origin, normalStep, 8f)
        assertTrue(valid.accepted)
        assertTrue(valid.deltaMeters in 14.0..20.0)

        // Teleport (> 250m) rejected
        val teleport = LatLngPoint(41.395, -81.7058)
        assertFalse(GpsMathEngine.evaluateGpsFixMovement(origin, teleport, 5f).accepted)
    }

    @Test
    fun livePaceComputesFromSpeedAndDistance() {
        // 3.15 m/s -> ~510 s/mi -> 8'31"
        val fromSpeed = GpsMathEngine.computeLiveGpsPace(0.0, 0L, 3.15f)
        assertEquals("8'31\"", fromSpeed.formatted)

        // 1.0 mi in 480s -> 8'00"
        val fromDist = GpsMathEngine.computeLiveGpsPace(1.0, 480L, null)
        assertEquals("8'00\"", fromDist.formatted)
        assertEquals(480, fromDist.secondsPerMile)
    }

    @Test
    fun gpxExportProducesValidXmlTrack() {
        val route = SafeRouteCalculator.buildOfflineFallbackLoop(
            origin = LatLngPoint(41.3857, -81.7058),
            targetDistanceMiles = 3.1,
            locationName = "Parma Park",
            surfaceStyle = SurfaceStyle.GREENWAYS,
            targetPaceSeconds = 510
        )
        val gpx = GpsMathEngine.exportRouteToGpx(route, "2026-12-22T00:00:00Z")
        assertTrue(gpx.contains("<gpx version=\"1.1\""))
        assertTrue(gpx.contains("<trkpt lat=\""))
        assertTrue(gpx.contains("Greenways Safe Loop #1"))
    }

    @Test
    fun safeRouteScoringAppliesArchitectureTagWeights() {
        val idealPath = OsmSegmentTags(highway = "footway", lit = "yes", sidewalk = "both")
        // 65 + 15 + 10 + 8 = 98
        assertEquals(98, SafeRouteCalculator.scoreSegment(idealPath))

        val arterialNoSidewalk = OsmSegmentTags(highway = "primary", lit = null, sidewalk = "no")
        // 65 - 30 - 8 = 27
        assertEquals(27, SafeRouteCalculator.scoreSegment(arterialNoSidewalk))

        val breakdown = SafeRouteCalculator.evaluateRouteSafety(listOf(idealPath), SurfaceStyle.GREENWAYS)
        assertEquals("A+", breakdown.grade)
        assertEquals(100, breakdown.litCoveragePct)
    }

    @Test
    fun bleHeartRateParserSupports8BitAnd16BitGattFrames() {
        // 8-bit format (bit 0 = 0), BPM = 152
        val frame8 = byteArrayOf(0x00, 152.toByte())
        assertEquals(152, HeartRateZoneCalculator.parseBleHeartRateMeasurement(frame8))

        // 16-bit little-endian format (bit 0 = 1), BPM = 185 (0x00B9)
        val frame16 = byteArrayOf(0x01, 0xB9.toByte(), 0x00)
        assertEquals(185, HeartRateZoneCalculator.parseBleHeartRateMeasurement(frame16))

        // Out-of-range BPM rejected
        val invalid = byteArrayOf(0x00, 10)
        assertNull(HeartRateZoneCalculator.parseBleHeartRateMeasurement(invalid))
    }

    @Test
    fun trainingPlanGeneratorCreatesFourWeeksWithExpectedGoalDistance() {
        val plan = TrainingPlanGenerator.generate4WeekPlan(TrainingGoal.HALF, 510)
        assertEquals(4, plan.weeks.size)
        assertEquals(TrainingGoal.HALF, plan.goal)
        assertEquals(13.1, plan.weeks.last().days.last().distanceMiles, 0.01)
    }

    @Test
    fun distanceForDurationComputesExpectedMiles() {
        // 30 min at 10'00"/mi (600 s/mi) = 3.0 miles
        assertEquals(3.0, SafeRouteCalculator.distanceMilesForDuration(30, 600), 0.01)
        // 30 min at 8'30"/mi (510 s/mi) = 3.5 miles
        assertEquals(3.5, SafeRouteCalculator.distanceMilesForDuration(30, 510), 0.01)
    }

    @Test
    fun rotationSeedProducesDistinctLoopAnchors() {
        val origin = LatLngPoint(41.3857, -81.7058)
        val seed0 = SafeRouteCalculator.generateLoopAnchors(origin, 3.1, variantIndex = 0, rotationSeed = 0)
        val seed1 = SafeRouteCalculator.generateLoopAnchors(origin, 3.1, variantIndex = 0, rotationSeed = 1)
        val diffMeters = GpsMathEngine.haversineDistanceMeters(seed0[1], seed1[1])
        assertTrue("Expected rotated anchors to differ by > 100m, got $diffMeters", diffMeters > 100.0)
    }
}
