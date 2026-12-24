package com.stridecircuit.paceplot.data

import com.stridecircuit.paceplot.data.local.EmergencyContactEntity
import com.stridecircuit.paceplot.data.local.PacePlotDatabase
import com.stridecircuit.paceplot.data.local.RunActivityEntity
import com.stridecircuit.paceplot.data.local.SavedRouteEntity
import com.stridecircuit.paceplot.data.local.TrainingCompletionEntity
import com.stridecircuit.paceplot.data.remote.FirebaseSyncRepository
import com.stridecircuit.paceplot.data.remote.GeocoderClient
import com.stridecircuit.paceplot.data.remote.OpenMeteoWeatherClient
import com.stridecircuit.paceplot.data.remote.OsrmRoutingClient
import com.stridecircuit.paceplot.domain.BeaconState
import com.stridecircuit.paceplot.domain.GeocodedPlace
import com.stridecircuit.paceplot.domain.LatLngPoint
import com.stridecircuit.paceplot.domain.PlannedRoute
import com.stridecircuit.paceplot.domain.RaceEvent
import com.stridecircuit.paceplot.domain.RouteStep
import com.stridecircuit.paceplot.domain.SafeRouteCalculator
import com.stridecircuit.paceplot.domain.SurfaceStyle
import com.stridecircuit.paceplot.domain.WeatherSnapshot
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.util.UUID

/**
 * Single source of truth combining offline-first Room SQLite, free OSM/OSRM/Open-Meteo APIs,
 * and optional Firebase Firestore sync.
 */
class PacePlotRepository(
    private val db: PacePlotDatabase,
    private val routingClient: OsrmRoutingClient = OsrmRoutingClient(),
    private val geocoderClient: GeocoderClient = GeocoderClient(),
    private val weatherClient: OpenMeteoWeatherClient = OpenMeteoWeatherClient(),
    val firebaseSync: FirebaseSyncRepository = FirebaseSyncRepository()
) {
    val savedRoutes: Flow<List<SavedRouteEntity>> = db.savedRouteDao().observeAll()
    val emergencyContacts: Flow<List<EmergencyContactEntity>> = db.emergencyContactDao().observeAll()
    val runActivities: Flow<List<RunActivityEntity>> = db.runActivityDao().observeAll()
    val trainingCompletions: Flow<List<TrainingCompletionEntity>> = db.trainingCompletionDao().observeAll()

    suspend fun generateAiRouteOptions(
        origin: LatLngPoint,
        targetDistanceMiles: Double,
        locationName: String,
        surfaceStyle: SurfaceStyle,
        targetPaceSeconds: Int,
        rotationSeed: Int = 0
    ): List<PlannedRoute> {
        return routingClient.generateAiRouteOptions(
            origin = origin,
            targetDistanceMiles = targetDistanceMiles,
            locationName = locationName,
            surfaceStyle = surfaceStyle,
            targetPaceSeconds = targetPaceSeconds,
            rotationSeed = rotationSeed
        )
    }

    suspend fun generateLoop(
        origin: LatLngPoint,
        targetDistanceMiles: Double,
        locationName: String,
        surfaceStyle: SurfaceStyle,
        targetPaceSeconds: Int,
        variantIndex: Int = 0,
        viaPoints: List<LatLngPoint> = emptyList()
    ): PlannedRoute {
        return if (viaPoints.isEmpty()) {
            routingClient.generateSafeLoop(
                origin = origin,
                targetDistanceMiles = targetDistanceMiles,
                locationName = locationName,
                surfaceStyle = surfaceStyle,
                targetPaceSeconds = targetPaceSeconds,
                variantIndex = variantIndex
            )
        } else {
            routingClient.generateCustomWaypointLoop(
                origin = origin,
                viaPoints = viaPoints,
                targetDistanceMiles = targetDistanceMiles,
                locationName = locationName,
                surfaceStyle = surfaceStyle,
                targetPaceSeconds = targetPaceSeconds,
                variantIndex = variantIndex
            )
        }
    }

    suspend fun searchPlaces(query: String): List<GeocodedPlace> = geocoderClient.searchPlaces(query)

    suspend fun reverseGeocode(point: LatLngPoint): String = geocoderClient.reverseGeocode(point)

    suspend fun fetchWeather(point: LatLngPoint): WeatherSnapshot = weatherClient.fetchWeather(point)

    suspend fun saveRoute(route: PlannedRoute) {
        val id = "route_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val pathJson = serializePath(route.path)
        val entity = SavedRouteEntity(
            id = id,
            title = route.title,
            locationName = route.locationName,
            distanceMiles = route.distanceMiles,
            safetyScore = "${route.safety.grade} (${route.safety.score})",
            elevationGainFeet = route.elevationGainFeet,
            surfaceStyleName = route.surfaceStyle.name,
            pathJson = pathJson,
            createdAtIso = Instant.now().toString()
        )
        db.savedRouteDao().upsert(entity)
        val synced = firebaseSync.syncSavedRoute(entity, route.path)
        if (synced) {
            db.savedRouteDao().upsert(entity.copy(syncedToCloud = true))
        }
    }

    suspend fun deleteSavedRoute(id: String) {
        db.savedRouteDao().deleteById(id)
        firebaseSync.deleteSavedRoute(id)
    }

    fun toPlannedRoute(entity: SavedRouteEntity, targetPaceSeconds: Int): PlannedRoute {
        val path = deserializePath(entity.pathJson)
        val style = SurfaceStyle.entries.firstOrNull { it.name == entity.surfaceStyleName } ?: SurfaceStyle.GREENWAYS
        val steps = if (path.isNotEmpty()) {
            listOf(
                RouteStep("Follow ${entity.title}", entity.distanceMiles * 1609.344, path.first(), entity.locationName),
                RouteStep("Arrive back at ${entity.locationName}", 0.0, path.last(), entity.locationName)
            )
        } else {
            emptyList()
        }
        return PlannedRoute(
            id = entity.id,
            title = entity.title,
            locationName = entity.locationName,
            distanceMiles = entity.distanceMiles,
            estimatedMinutes = ((entity.distanceMiles * targetPaceSeconds) / 60.0).toInt().coerceAtLeast(1),
            elevationGainFeet = entity.elevationGainFeet,
            surfaceStyle = style,
            safety = SafeRouteCalculator.evaluateRouteSafety(emptyList(), style),
            path = path,
            steps = steps
        )
    }

    suspend fun addEmergencyContact(name: String, phone: String, role: String = "Family") {
        val cleanName = name.trim()
        val cleanPhone = phone.trim()
        if (cleanName.isBlank() || cleanPhone.isBlank()) return
        val entity = EmergencyContactEntity(
            id = "contact_${UUID.randomUUID().toString().replace("-", "").take(12)}",
            name = cleanName,
            phone = cleanPhone,
            role = role.ifBlank { "Family" },
            createdAtIso = Instant.now().toString()
        )
        db.emergencyContactDao().upsert(entity)
        val synced = firebaseSync.syncEmergencyContact(entity)
        if (synced) {
            db.emergencyContactDao().upsert(entity.copy(syncedToCloud = true))
        }
    }

    suspend fun deleteEmergencyContact(id: String) {
        db.emergencyContactDao().deleteById(id)
        firebaseSync.deleteEmergencyContact(id)
    }

    suspend fun getEmergencyContactsSnapshot(): List<EmergencyContactEntity> =
        db.emergencyContactDao().getAllSnapshot()

    suspend fun generateOffRouteRejoin(
        runnerPoint: LatLngPoint,
        activeRoute: PlannedRoute,
        targetPaceSeconds: Int
    ): PlannedRoute? {
        return routingClient.generateOffRouteRejoin(runnerPoint, activeRoute, targetPaceSeconds)
    }

    suspend fun getRunActivitiesSnapshot(): List<RunActivityEntity> =
        db.runActivityDao().getAllSnapshot()

    /**
     * Flushes any local Room rows created while signed-out/offline (`syncedToCloud == false`),
     * then pulls remote Firestore routes, emergency contacts, and run history into Room.
     */
    suspend fun performFullCloudSync(): Boolean {
        if (!firebaseSync.isCloudConnected()) return false

        // 1. Push unsynced local rows
        for (route in db.savedRouteDao().getUnsynced()) {
            val path = deserializePath(route.pathJson)
            if (firebaseSync.syncSavedRoute(route, path)) {
                db.savedRouteDao().upsert(route.copy(syncedToCloud = true))
            }
        }
        for (contact in db.emergencyContactDao().getUnsynced()) {
            if (firebaseSync.syncEmergencyContact(contact)) {
                db.emergencyContactDao().upsert(contact.copy(syncedToCloud = true))
            }
        }
        for (run in db.runActivityDao().getUnsynced()) {
            if (firebaseSync.syncRunActivity(run)) {
                db.runActivityDao().upsert(run.copy(syncedToCloud = true))
            }
        }

        // 2. Pull remote cloud documents into local Room cache
        val pulled = firebaseSync.pullUserCloudData() ?: return false
        if (pulled.savedRoutes.isNotEmpty()) {
            db.savedRouteDao().upsertAll(pulled.savedRoutes)
        }
        if (pulled.emergencyContacts.isNotEmpty()) {
            db.emergencyContactDao().upsertAll(pulled.emergencyContacts)
        }
        if (pulled.runActivities.isNotEmpty()) {
            db.runActivityDao().upsertAll(pulled.runActivities)
        }
        return true
    }

    suspend fun recordRunActivity(
        routeTitle: String,
        distanceMiles: Double,
        durationSeconds: Long,
        avgPace: String,
        avgHeartRate: Int,
        calories: Int
    ): RunActivityEntity {
        val entity = RunActivityEntity(
            id = "run_${UUID.randomUUID().toString().replace("-", "").take(12)}",
            routeTitle = routeTitle,
            distanceMiles = distanceMiles,
            durationSeconds = durationSeconds,
            avgPace = avgPace,
            avgHeartRate = avgHeartRate,
            calories = calories,
            completedAtIso = Instant.now().toString()
        )
        db.runActivityDao().upsert(entity)
        val synced = firebaseSync.syncRunActivity(entity)
        val finalEntity = if (synced) entity.copy(syncedToCloud = true) else entity
        if (synced) {
            db.runActivityDao().upsert(finalEntity)
        }
        return finalEntity
    }

    /**
     * Imports running workouts read from Health Connect (Samsung Health, Fitbit/Google Fit,
     * Garmin Connect) into Room and Firestore. Deduplicates both by deterministic ID
     * (`hc_<externalId>`) and by a ±120-second window around `completedAtIso`.
     * Returns the count of newly imported runs.
     */
    suspend fun importWatchRuns(runs: List<com.stridecircuit.paceplot.domain.ImportedWatchRun>): Int {
        if (runs.isEmpty()) return 0
        val existing = db.runActivityDao().getAllSnapshot()
        val toImport = com.stridecircuit.paceplot.domain.WatchEcosystem.filterNewWatchRuns(runs, existing)
        if (toImport.isEmpty()) return 0

        val newEntities = toImport.map { run ->
            RunActivityEntity(
                id = com.stridecircuit.paceplot.domain.WatchEcosystem.healthConnectEntityId(run.externalId),
                routeTitle = run.title.take(150),
                distanceMiles = run.distanceMiles,
                durationSeconds = run.durationSeconds,
                avgPace = run.avgPace.take(20),
                avgHeartRate = run.avgHeartRate,
                calories = run.calories,
                completedAtIso = run.completedAtIso,
                syncedToCloud = false
            )
        }
        db.runActivityDao().upsertAll(newEntities)

        if (firebaseSync.isCloudConnected()) {
            for (entity in newEntities) {
                if (firebaseSync.syncRunActivity(entity)) {
                    db.runActivityDao().upsert(entity.copy(syncedToCloud = true))
                }
            }
        }
        return newEntities.size
    }

    suspend fun toggleTrainingWorkout(workoutKey: String, completed: Boolean) {
        db.trainingCompletionDao().upsert(TrainingCompletionEntity(workoutKey, completed))
    }

    suspend fun syncBeacon(
        beacon: BeaconState,
        point: LatLngPoint,
        pace: String,
        distanceMiles: Double,
        routeTitle: String
    ): Boolean {
        return firebaseSync.upsertBeaconSession(beacon, point, pace, distanceMiles, routeTitle)
    }

    fun getRunRaceUsaEvents(): List<RaceEvent> = listOf(
        RaceEvent(
            id = "cle-marathon",
            name = "Cleveland Lakefront 10K",
            cityState = "Cleveland, OH",
            dateLabel = "May 17 • Start Line Ready",
            distanceMiles = 6.2,
            distanceLabel = "10K",
            startLine = LatLngPoint(41.5055, -81.6954),
            surfaceStyle = SurfaceStyle.GREENWAYS
        ),
        RaceEvent(
            id = "nyc-central-5k",
            name = "Central Park Dawn 5K",
            cityState = "New York, NY",
            dateLabel = "Jun 08 • Lit Park Loop",
            distanceMiles = 3.1,
            distanceLabel = "5K",
            startLine = LatLngPoint(40.7725, -73.9735),
            surfaceStyle = SurfaceStyle.LIT_TRAILS
        ),
        RaceEvent(
            id = "chi-lakefront-half",
            name = "Chicago Lakefront Half",
            cityState = "Chicago, IL",
            dateLabel = "Sep 14 • Trail Corridor",
            distanceMiles = 13.1,
            distanceLabel = "Half",
            startLine = LatLngPoint(41.8827, -87.6192),
            surfaceStyle = SurfaceStyle.GREENWAYS
        ),
        RaceEvent(
            id = "boston-charles-5k",
            name = "Charles River Esplanade 5K",
            cityState = "Boston, MA",
            dateLabel = "Oct 05 • Traffic-Free",
            distanceMiles = 3.1,
            distanceLabel = "5K",
            startLine = LatLngPoint(42.3555, -71.0736),
            surfaceStyle = SurfaceStyle.GREENWAYS
        ),
        RaceEvent(
            id = "austin-ladybird-10k",
            name = "Lady Bird Lake Trail 10K",
            cityState = "Austin, TX",
            dateLabel = "Nov 02 • Shaded Greenway",
            distanceMiles = 6.2,
            distanceLabel = "10K",
            startLine = LatLngPoint(30.2649, -97.7475),
            surfaceStyle = SurfaceStyle.LIT_TRAILS
        ),
        RaceEvent(
            id = "sf-embarcadero-half",
            name = "Embarcadero Waterfront Half",
            cityState = "San Francisco, CA",
            dateLabel = "Nov 23 • Flat Coastal",
            distanceMiles = 13.1,
            distanceLabel = "Half",
            startLine = LatLngPoint(37.7955, -122.3937),
            surfaceStyle = SurfaceStyle.QUIET_ROADS
        )
    )

    companion object {
        fun serializePath(path: List<LatLngPoint>): String {
            val arr = JSONArray()
            for (pt in path) {
                arr.put(JSONObject().put("lat", pt.lat).put("lng", pt.lng))
            }
            return arr.toString()
        }

        fun deserializePath(json: String): List<LatLngPoint> {
            if (json.isBlank()) return emptyList()
            return try {
                val arr = JSONArray(json)
                List(arr.length()) { idx ->
                    val obj = arr.getJSONObject(idx)
                    LatLngPoint(obj.getDouble("lat"), obj.getDouble("lng"))
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}
