package com.stridecircuit.paceplot.domain

enum class SurfaceStyle(val label: String, val osmHint: String) {
    GREENWAYS("Greenways", "footway/path"),
    QUIET_ROADS("Quiet Roads", "residential"),
    LIT_TRAILS("Lit Trails", "lit=yes")
}

enum class LoopGoalMode(val label: String) {
    DISTANCE("By Distance"),
    TIME("By Time")
}

data class LatLngPoint(
    val lat: Double,
    val lng: Double
)

data class RouteStep(
    val instruction: String,
    val distanceMeters: Double,
    val maneuverLocation: LatLngPoint,
    val streetName: String = ""
)

data class SafetyBreakdown(
    val score: Int,
    val grade: String,
    val sidewalkCoveragePct: Int,
    val litCoveragePct: Int,
    val trafficSeparationLabel: String
)

data class PlannedRoute(
    val id: String,
    val title: String,
    val locationName: String,
    val distanceMiles: Double,
    val estimatedMinutes: Int,
    val elevationGainFeet: Int,
    val surfaceStyle: SurfaceStyle,
    val safety: SafetyBreakdown,
    val path: List<LatLngPoint>,
    val steps: List<RouteStep>,
    val variantIndex: Int = 0,
    val aiTag: String = "AI Safe Loop"
)

data class WeatherSnapshot(
    val tempF: Int,
    val rainProbPct: Int,
    val windMph: Int,
    val condition: String,
    val runnerSummary: String,
    val provider: String = "Open-Meteo"
)

data class GeocodedPlace(
    val displayName: String,
    val secondaryText: String,
    val point: LatLngPoint
)

data class RunTelemetry(
    val isNavigating: Boolean = false,
    val isPaused: Boolean = false,
    val isSimulationMode: Boolean = false,
    val elapsedSeconds: Long = 0L,
    val distanceMiles: Double = 0.0,
    val currentPaceFormatted: String = "--'--\"",
    val currentPaceSecondsPerMile: Int? = null,
    val currentPoint: LatLngPoint? = null,
    val breadcrumbs: List<LatLngPoint> = emptyList(),
    val currentStepIndex: Int = 0,
    val nextInstruction: String = "Ready to run",
    val distanceToNextTurnMeters: Double = 0.0,
    val isOffRoute: Boolean = false,
    val isVoiceMuted: Boolean = false,
    val caloriesBurned: Int = 0
)

data class HeartRateZone(
    val zoneNumber: Int,
    val name: String,
    val minBpm: Int,
    val maxBpm: Int,
    val description: String
)

enum class TrainingGoal(
    val id: String,
    val title: String,
    val targetDistanceMiles: Double,
    val summary: String
) {
    FIVE_K("5k", "5K Race", 3.1, "Speed, aerobic power & fast finish"),
    TEN_K("10k", "10K Classic", 6.2, "Threshold endurance & cruise intervals"),
    HALF("half", "Half Marathon", 13.1, "Progressive long runs & steady stamina"),
    MARATHON("marathon", "Marathon", 26.2, "Peak mileage volume & marathon tempo"),
    BASE("base", "Base Building", 4.0, "Zone 2 aerobic foundation & durability")
}

data class TrainingDay(
    val dayOfWeek: String,
    val title: String,
    val distanceMiles: Double,
    val workoutType: String,
    val targetPace: String,
    val hrZone: String,
    val description: String,
    val completed: Boolean = false
)

data class TrainingWeek(
    val weekNumber: Int,
    val title: String,
    val focus: String,
    val targetMiles: Double,
    val days: List<TrainingDay>
)

data class TrainingPlan(
    val goal: TrainingGoal,
    val basePaceSeconds: Int,
    val predictedFinishFormatted: String,
    val weeks: List<TrainingWeek>
)

data class RaceEvent(
    val id: String,
    val name: String,
    val cityState: String,
    val dateLabel: String,
    val distanceMiles: Double,
    val distanceLabel: String,
    val startLine: LatLngPoint,
    val surfaceStyle: SurfaceStyle = SurfaceStyle.LIT_TRAILS
)

data class BeaconState(
    val sessionId: String,
    val shareUrl: String,
    val isBeaconActive: Boolean = false,
    val isImmobilityMonitorEnabled: Boolean = true,
    val isSosCountdownActive: Boolean = false,
    val sosSecondsRemaining: Int = 45,
    val sosDispatched: Boolean = false,
    val batteryPct: Int = 100,
    val etaText: String = "Standby",
    val stationarySeconds: Int = 0,
    val lastSyncedIso: String? = null
)

enum class SubscriptionStatus(val displayLabel: String, val hasProAccess: Boolean) {
    FREE("Free Plan", false),
    TRIAL_ACTIVE("7-Day Trial Active", true),
    TRIAL_EXPIRED("Trial Expired", false),
    PRO_ACTIVE("Pace Plot PRO", true)
}
