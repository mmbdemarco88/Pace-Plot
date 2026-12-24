package com.stridecircuit.paceplot.domain

import com.stridecircuit.paceplot.data.local.RunActivityEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class PacePlotDomainEnginesTest {

    @Test
    fun haversineDistanceMatchesKnownOneDegreeLatitude() {
        val a = LatLngPoint(41.0, -81.7)
        val b = LatLngPoint(41.01, -81.7)
        val meters = GpsMathEngine.haversineDistanceMeters(a, b)
        assertTrue("Expected ~1111m, got $meters", meters in 1105.0..1120.0)
    }

    @Test
    fun minDistanceToRouteMetersUsesSegmentProjectionNotVerticesOnly() {
        // 222m straight north-south trail segment with no intermediate vertices
        val path = listOf(
            LatLngPoint(41.000, -81.700),
            LatLngPoint(41.002, -81.700)
        )
        // Runner standing dead-center at the midpoint (111m from both vertices, 0m off trail)
        val midpointRunner = LatLngPoint(41.001, -81.700)
        val crossTrackMeters = GpsMathEngine.minDistanceToRouteMeters(midpointRunner, path)
        assertTrue("Expected ~0m off-route on segment midpoint, got $crossTrackMeters", crossTrackMeters < 1.0)

        // Runner truly 60m east of the trail segment -> off-route (> 45m)
        val trulyOffRoute = LatLngPoint(41.001, -81.69925)
        val offDist = GpsMathEngine.minDistanceToRouteMeters(trulyOffRoute, path)
        assertTrue("Expected > 45m off-route, got $offDist", offDist > 45.0)
    }

    @Test
    fun stepProgressionRecoversFromWideCornerCut() {
        val steps = listOf(
            RouteStep("Turn right onto Oak Trail", 200.0, LatLngPoint(41.0000, -81.7000)),
            RouteStep("Turn left onto Lake Greenway", 350.0, LatLngPoint(41.0008, -81.7000)),
            RouteStep("Arrive at start", 0.0, LatLngPoint(41.0020, -81.7000))
        )
        // Runner cut corner past step 0 (~80m away) and is now 12m from step 1
        val runnerPos = LatLngPoint(41.0007, -81.7000)
        val progress = GpsMathEngine.evaluateStepProgression(
            point = runnerPos,
            steps = steps,
            currentStepIndex = 0,
            lastSpokenStepIndex = -1,
            lastHapticStepIndex = -1
        )
        assertTrue("Expected progression past step 0, got ${progress.nextStepIndex}", progress.nextStepIndex >= 1)
    }

    @Test
    fun gpsMovementFiltersDriftInaccuracyAndTeleports() {
        val origin = LatLngPoint(41.3857, -81.7058)
        val tinyDrift = LatLngPoint(41.385705, -81.7058)
        assertFalse(GpsMathEngine.evaluateGpsFixMovement(origin, tinyDrift, 10f).accepted)

        val normalStep = LatLngPoint(41.38585, -81.7058)
        assertFalse(GpsMathEngine.evaluateGpsFixMovement(origin, normalStep, 95f).accepted)

        val valid = GpsMathEngine.evaluateGpsFixMovement(origin, normalStep, 8f)
        assertTrue(valid.accepted)
        assertTrue(valid.deltaMeters in 14.0..20.0)

        val teleport = LatLngPoint(41.395, -81.7058)
        assertFalse(GpsMathEngine.evaluateGpsFixMovement(origin, teleport, 5f).accepted)
    }

    @Test
    fun livePaceComputesFromSpeedAndDistance() {
        val fromSpeed = GpsMathEngine.computeLiveGpsPace(0.0, 0L, 3.15f)
        assertEquals("8'31\"", fromSpeed.formatted)

        val fromDist = GpsMathEngine.computeLiveGpsPace(1.0, 480L, null)
        assertEquals("8'00\"", fromDist.formatted)
        assertEquals(480, fromDist.secondsPerMile)
    }

    @Test
    fun unitSystemFormatsImperialAndMetricAccurately() {
        assertEquals("3.10 mi", UnitSystem.IMPERIAL.formatDistance(3.1))
        assertEquals("5.00 km", UnitSystem.METRIC.formatDistance(3.10686))
        assertEquals("5'00\"", UnitSystem.METRIC.formatPaceFromSecondsPerMile(483))
        assertEquals("20°C", UnitSystem.METRIC.formatTemperature(68))
    }

    @Test
    fun runnerBadgesEngineDetectsNewlyUnlockedMilestones() {
        val before = emptyList<RunActivityEntity>()
        val morning5k = RunActivityEntity(
            id = "run_1",
            routeTitle = "Dawn Loop",
            distanceMiles = 3.15,
            durationSeconds = 1580L,
            avgPace = "8'21\"",
            avgHeartRate = 150,
            calories = 330,
            completedAtIso = "2026-12-22T06:15:00Z"
        )
        val unlocked = RunnerBadgesEngine.newlyUnlockedBadges(
            previousActivities = before,
            updatedActivities = listOf(morning5k),
            emergencyContactCount = 1,
            zoneId = ZoneOffset.UTC
        ).map { it.id }.toSet()

        assertTrue(unlocked.contains("early_bird"))
        assertTrue(unlocked.contains("pace_5k"))
        assertFalse(unlocked.contains("pace_10k"))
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
        assertEquals(98, SafeRouteCalculator.scoreSegment(idealPath))

        val arterialNoSidewalk = OsmSegmentTags(highway = "primary", lit = null, sidewalk = "no")
        assertEquals(27, SafeRouteCalculator.scoreSegment(arterialNoSidewalk))

        val breakdown = SafeRouteCalculator.evaluateRouteSafety(listOf(idealPath), SurfaceStyle.GREENWAYS)
        assertEquals("A+", breakdown.grade)
        assertEquals(100, breakdown.litCoveragePct)
    }

    @Test
    fun bleHeartRateParserSupports8BitAnd16BitGattFrames() {
        val frame8 = byteArrayOf(0x00, 152.toByte())
        assertEquals(152, HeartRateZoneCalculator.parseBleHeartRateMeasurement(frame8))

        val frame16 = byteArrayOf(0x01, 0xB9.toByte(), 0x00)
        assertEquals(185, HeartRateZoneCalculator.parseBleHeartRateMeasurement(frame16))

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
        assertEquals(3.0, SafeRouteCalculator.distanceMilesForDuration(30, 600), 0.01)
        assertEquals(3.5, SafeRouteCalculator.distanceMilesForDuration(30, 510), 0.01)
    }

    @Test
    fun rotationSeedAndScaleFactorAdjustLoopAnchors() {
        val origin = LatLngPoint(41.3857, -81.7058)
        val seed0 = SafeRouteCalculator.generateLoopAnchors(origin, 3.1, variantIndex = 0, rotationSeed = 0)
        val seed1 = SafeRouteCalculator.generateLoopAnchors(origin, 3.1, variantIndex = 0, rotationSeed = 1)
        val diffMeters = GpsMathEngine.haversineDistanceMeters(seed0[1], seed1[1])
        assertTrue("Expected rotated anchors to differ by > 100m, got $diffMeters", diffMeters > 100.0)

        val scaledDown = SafeRouteCalculator.generateLoopAnchors(origin, 3.1, variantIndex = 0, rotationSeed = 0, radiusScaleFactor = 0.6)
        val rBase = GpsMathEngine.haversineDistanceMeters(origin, seed0[1])
        val rScaled = GpsMathEngine.haversineDistanceMeters(origin, scaledDown[1])
        assertTrue("Expected scaled radius ($rScaled) < base radius ($rBase)", rScaled < rBase * 0.75)
    }

    @Test
    fun sevenDayVolumeSummaryCalculatesRollingMileageAndActiveStreak() {
        val refToday = java.time.LocalDate.of(2026, 12, 23)
        val runs = listOf(
            RunActivityEntity("r1", "Today Tempo", 4.0, 1900L, "7'55\"", 162, 410, "2026-12-23T13:00:00Z"),
            RunActivityEntity("r2", "Yesterday Easy", 3.1, 1600L, "8'36\"", 146, 320, "2026-12-22T12:00:00Z"),
            RunActivityEntity("r3", "Two Days Ago", 5.0, 2500L, "8'20\"", 152, 515, "2026-12-21T14:00:00Z"),
            RunActivityEntity("r4", "Old Run 10d Ago", 6.2, 3100L, "8'20\"", 155, 640, "2026-12-13T14:00:00Z")
        )

        val summary = RunnerBadgesEngine.computeSevenDaySummary(
            activities = runs,
            today = refToday,
            zoneId = ZoneOffset.UTC
        )

        assertEquals(7, summary.dailyPoints.size)
        assertEquals(12.1, summary.totalMiles, 0.01)
        assertEquals(3, summary.runCountLast7Days)
        assertEquals(3, summary.activeStreakDays)
        assertTrue(summary.dailyPoints.last().isToday)
        assertEquals(4.0, summary.dailyPoints.last().miles, 0.01)
    }

    @Test
    fun watchEcosystemClassifiesHealthConnectPackagesAndBrands() {
        assertEquals("Galaxy Watch", WatchEcosystem.labelForHealthConnectPackage(WatchEcosystem.PKG_SAMSUNG_HEALTH))
        assertEquals("Pixel Watch", WatchEcosystem.labelForHealthConnectPackage(WatchEcosystem.PKG_FITBIT))
        assertEquals("Pixel Watch", WatchEcosystem.labelForHealthConnectPackage(WatchEcosystem.PKG_GOOGLE_FIT))
        assertEquals("Pixel Watch", WatchEcosystem.labelForHealthConnectPackage(WatchEcosystem.PKG_WEAR_OS))
        assertEquals("Garmin Watch", WatchEcosystem.labelForHealthConnectPackage(WatchEcosystem.PKG_GARMIN_CONNECT))
        assertEquals("Connected Watch", WatchEcosystem.labelForHealthConnectPackage("com.other.tracker"))

        assertEquals(WatchBrand.GALAXY_WATCH, WatchEcosystem.inferWearNodeBrand("Galaxy Watch7 (SM-L310)"))
        assertEquals(WatchBrand.PIXEL_WATCH, WatchEcosystem.inferWearNodeBrand("Pixel Watch 3"))
        assertEquals(WatchBrand.WEAR_OS, WatchEcosystem.inferWearNodeBrand("Smartwatch"))
    }

    @Test
    fun watchEcosystemMatchesBleWatchAndHrSensorNames() {
        assertTrue(WatchEcosystem.isRecognizedHrOrWatchDevice("Forerunner 265"))
        assertTrue(WatchEcosystem.isRecognizedHrOrWatchDevice("Fenix 7X"))
        assertTrue(WatchEcosystem.isRecognizedHrOrWatchDevice("Polar H10 924AB1"))
        assertTrue(WatchEcosystem.isRecognizedHrOrWatchDevice("COROS PACE 3"))
        assertTrue(WatchEcosystem.isRecognizedHrOrWatchDevice("Wahoo TICKR X"))
        assertTrue(WatchEcosystem.isRecognizedHrOrWatchDevice("Galaxy Watch 6"))
        assertTrue(WatchEcosystem.isRecognizedHrOrWatchDevice("Pixel Watch 2"))
        assertFalse(WatchEcosystem.isRecognizedHrOrWatchDevice("JBL Flip 6"))
        assertFalse(WatchEcosystem.isRecognizedHrOrWatchDevice(null))

        assertEquals(WatchBrand.GARMIN, WatchEcosystem.classifyBleDeviceBrand("Forerunner 965"))
        assertEquals(WatchBrand.GALAXY_WATCH, WatchEcosystem.classifyBleDeviceBrand("Galaxy Watch Ultra"))
        assertEquals(WatchBrand.PIXEL_WATCH, WatchEcosystem.classifyBleDeviceBrand("Pixel Watch 3"))
        assertEquals(WatchBrand.HR_SENSOR, WatchEcosystem.classifyBleDeviceBrand("Polar H10"))
    }

    @Test
    fun healthConnectRunDeduplicationIsIdempotentByIdAndTimeWindow() {
        val existing = listOf(
            RunActivityEntity(
                id = "hc_session-abc",
                routeTitle = "Garmin Run",
                distanceMiles = 3.1,
                durationSeconds = 1560L,
                avgPace = "8'23\"",
                avgHeartRate = 154,
                calories = 325,
                completedAtIso = "2026-12-23T14:00:00Z"
            ),
            RunActivityEntity(
                id = "run_local_99",
                routeTitle = "Morning Loop",
                distanceMiles = 5.0,
                durationSeconds = 2500L,
                avgPace = "8'20\"",
                avgHeartRate = 149,
                calories = 520,
                completedAtIso = "2026-12-22T12:00:00Z"
            )
        )

        val sameId = ImportedWatchRun(
            externalId = "session-abc",
            sourcePackage = WatchEcosystem.PKG_GARMIN_CONNECT,
            sourceLabel = "Garmin Watch",
            title = "Garmin Run",
            distanceMiles = 3.1,
            durationSeconds = 1560L,
            avgPace = "8'23\"",
            avgHeartRate = 154,
            calories = 325,
            completedAtIso = "2026-12-20T10:00:00Z"
        )
        val withinWindow = ImportedWatchRun(
            externalId = "fitbit-dup",
            sourcePackage = WatchEcosystem.PKG_FITBIT,
            sourceLabel = "Pixel Watch",
            title = "Pixel Watch Run",
            distanceMiles = 5.0,
            durationSeconds = 2500L,
            avgPace = "8'20\"",
            avgHeartRate = 150,
            calories = 520,
            completedAtIso = "2026-12-22T12:01:45Z" // +105s (inside ±120s window)
        )
        val freshRun = ImportedWatchRun(
            externalId = "samsung/run:001",
            sourcePackage = WatchEcosystem.PKG_SAMSUNG_HEALTH,
            sourceLabel = "Galaxy Watch",
            title = "Galaxy Watch Run",
            distanceMiles = 4.2,
            durationSeconds = 2100L,
            avgPace = "8'20\"",
            avgHeartRate = 152,
            calories = 440,
            completedAtIso = "2026-12-21T08:00:00Z"
        )
        val duplicateInSameBatch = freshRun.copy(
            externalId = "other-origin-002",
            completedAtIso = "2026-12-21T08:01:00Z" // +60s of freshRun
        )
        val beyondWindow = freshRun.copy(
            externalId = "evening-shakeout",
            completedAtIso = "2026-12-21T08:05:00Z" // +300s (outside ±120s window)
        )

        val filtered = WatchEcosystem.filterNewWatchRuns(
            incomingRuns = listOf(sameId, withinWindow, freshRun, duplicateInSameBatch, beyondWindow),
            existingActivities = existing
        )

        assertEquals(2, filtered.size)
        assertEquals("hc_samsung_run_001", WatchEcosystem.healthConnectEntityId(filtered[0].externalId))
        assertEquals("hc_evening-shakeout", WatchEcosystem.healthConnectEntityId(filtered[1].externalId))
    }

    @Test
    fun gpxExportIncludesMetadataWaypointsRouteAndTrackForGarminCourses() {
        val route = SafeRouteCalculator.buildOfflineFallbackLoop(
            origin = LatLngPoint(41.3857, -81.7058),
            targetDistanceMiles = 3.1,
            locationName = "Parma & Park",
            surfaceStyle = SurfaceStyle.GREENWAYS,
            targetPaceSeconds = 510
        )
        val gpx = GpsMathEngine.exportRouteToGpx(route, "2026-12-24T00:00:00Z")
        assertTrue(gpx.contains("<metadata>"))
        assertTrue(gpx.contains("<desc>Parma &amp; Park"))
        assertTrue(gpx.contains("<wpt lat=\""))
        assertTrue(gpx.contains("<rte>"))
        assertTrue(gpx.contains("<rtept lat=\""))
        assertTrue(gpx.contains("<trk>"))
        assertTrue(gpx.contains("<trkpt lat=\""))
    }
}
