package com.stridecircuit.paceplot.data.remote

import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.stridecircuit.paceplot.BuildConfig
import com.stridecircuit.paceplot.data.PacePlotRepository
import com.stridecircuit.paceplot.data.local.EmergencyContactEntity
import com.stridecircuit.paceplot.data.local.RunActivityEntity
import com.stridecircuit.paceplot.data.local.SavedRouteEntity
import com.stridecircuit.paceplot.domain.BeaconState
import com.stridecircuit.paceplot.domain.LatLngPoint
import com.stridecircuit.paceplot.domain.SurfaceStyle
import kotlinx.coroutines.tasks.await
import java.time.Instant

data class CloudPullBundle(
    val savedRoutes: List<SavedRouteEntity>,
    val emergencyContacts: List<EmergencyContactEntity>,
    val runActivities: List<RunActivityEntity>
)

/**
 * Two-way Firebase Auth + Firestore cloud sync repository matching Pace Plot's exact
 * `firestore.rules` schema and named Firestore database (`ai-studio-paceplot-...`).
 */
class FirebaseSyncRepository {

    private fun firestoreOrNull(): FirebaseFirestore? {
        return try {
            val app = FirebaseApp.getInstance()
            FirebaseFirestore.getInstance(app, BuildConfig.FIRESTORE_DATABASE_ID)
        } catch (_: Exception) {
            null
        }
    }

    private fun currentUserIdOrNull(): String? {
        return try {
            FirebaseAuth.getInstance().currentUser?.uid
        } catch (_: Exception) {
            null
        }
    }

    fun isCloudConnected(): Boolean = firestoreOrNull() != null && currentUserIdOrNull() != null

    fun currentUserEmail(): String? = try {
        FirebaseAuth.getInstance().currentUser?.email
    } catch (_: Exception) {
        null
    }

    /**
     * Pulls the signed-in runner's Saved Routes, Emergency Contacts, and Run Activities
     * from Firestore so web (`stridecircuit.com`) and Android stay in two-way sync.
     */
    suspend fun pullUserCloudData(): CloudPullBundle? {
        val db = firestoreOrNull() ?: return null
        val uid = currentUserIdOrNull() ?: return null

        val routes = try {
            val snap = db.collection("savedRoutes").whereEqualTo("userId", uid).get().await()
            snap.documents.mapNotNull { doc ->
                val title = doc.getString("title") ?: return@mapNotNull null
                val distance = doc.getDouble("distance") ?: return@mapNotNull null
                val rawCoords = doc.get("pathCoordinates") as? List<*>
                val path = rawCoords?.mapNotNull { item ->
                    val m = item as? Map<*, *> ?: return@mapNotNull null
                    val lat = (m["lat"] as? Number)?.toDouble() ?: return@mapNotNull null
                    val lng = (m["lng"] as? Number)?.toDouble() ?: return@mapNotNull null
                    LatLngPoint(lat, lng)
                }.orEmpty()
                val elevStr = doc.getString("elevation").orEmpty()
                val elevFeet = elevStr.filter { it.isDigit() }.toIntOrNull() ?: (distance * 38).toInt()
                SavedRouteEntity(
                    id = doc.id,
                    title = title,
                    locationName = doc.getString("locationName") ?: "Saved Loop",
                    distanceMiles = distance,
                    safetyScore = doc.getString("safetyScore") ?: "A (91)",
                    elevationGainFeet = elevFeet,
                    surfaceStyleName = SurfaceStyle.GREENWAYS.name,
                    pathJson = PacePlotRepository.serializePath(path),
                    createdAtIso = doc.getString("createdAt") ?: Instant.now().toString(),
                    syncedToCloud = true
                )
            }
        } catch (_: Exception) {
            emptyList()
        }

        val contacts = try {
            val snap = db.collection("emergencyContacts").whereEqualTo("userId", uid).get().await()
            snap.documents.mapNotNull { doc ->
                val name = doc.getString("name") ?: return@mapNotNull null
                val phone = doc.getString("phone") ?: return@mapNotNull null
                EmergencyContactEntity(
                    id = doc.id,
                    name = name,
                    phone = phone,
                    role = doc.getString("role") ?: "Family",
                    createdAtIso = doc.getString("createdAt") ?: Instant.now().toString(),
                    syncedToCloud = true
                )
            }
        } catch (_: Exception) {
            emptyList()
        }

        val runs = try {
            val snap = db.collection("runActivities").whereEqualTo("userId", uid).get().await()
            snap.documents.mapNotNull { doc ->
                val distance = doc.getDouble("distance") ?: return@mapNotNull null
                val duration = doc.getLong("durationSeconds") ?: return@mapNotNull null
                RunActivityEntity(
                    id = doc.id,
                    routeTitle = doc.getString("routeTitle") ?: "Pace Plot Run",
                    distanceMiles = distance,
                    durationSeconds = duration,
                    avgPace = doc.getString("avgPace") ?: "--'--\"",
                    avgHeartRate = (doc.getLong("avgHeartRate") ?: 146L).toInt(),
                    calories = (doc.getLong("calories") ?: (distance * 105).toLong()).toInt(),
                    completedAtIso = doc.getString("completedAt") ?: Instant.now().toString(),
                    syncedToCloud = true
                )
            }
        } catch (_: Exception) {
            emptyList()
        }

        return CloudPullBundle(
            savedRoutes = routes,
            emergencyContacts = contacts,
            runActivities = runs
        )
    }

    suspend fun syncSavedRoute(entity: SavedRouteEntity, path: List<LatLngPoint>): Boolean {
        val db = firestoreOrNull() ?: return false
        val uid = currentUserIdOrNull() ?: return false
        return try {
            // Respect firestore.rules limit: pathCoordinates.size() <= 200
            val sampled = downsamplePath(path, 180).map { mapOf("lat" to it.lat, "lng" to it.lng) }
            val docData = mapOf(
                "userId" to uid,
                "title" to entity.title.take(150),
                "distance" to entity.distanceMiles.coerceIn(0.0, 500.0),
                "safetyScore" to entity.safetyScore.take(10),
                "locationName" to entity.locationName.take(150),
                "elevation" to "${entity.elevationGainFeet} ft".take(50),
                "pathCoordinates" to sampled,
                "createdAt" to entity.createdAtIso.take(64)
            )
            db.collection("savedRoutes").document(entity.id).set(docData, SetOptions.merge()).await()
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun deleteSavedRoute(routeId: String): Boolean {
        val db = firestoreOrNull() ?: return false
        currentUserIdOrNull() ?: return false
        return try {
            db.collection("savedRoutes").document(routeId).delete().await()
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun syncEmergencyContact(entity: EmergencyContactEntity): Boolean {
        val db = firestoreOrNull() ?: return false
        val uid = currentUserIdOrNull() ?: return false
        return try {
            val docData = mapOf(
                "userId" to uid,
                "name" to entity.name.take(100),
                "phone" to entity.phone.take(30),
                "role" to entity.role.take(20),
                "createdAt" to entity.createdAtIso.take(64)
            )
            db.collection("emergencyContacts").document(entity.id).set(docData, SetOptions.merge()).await()
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun deleteEmergencyContact(contactId: String): Boolean {
        val db = firestoreOrNull() ?: return false
        currentUserIdOrNull() ?: return false
        return try {
            db.collection("emergencyContacts").document(contactId).delete().await()
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun syncRunActivity(entity: RunActivityEntity): Boolean {
        val db = firestoreOrNull() ?: return false
        val uid = currentUserIdOrNull() ?: return false
        return try {
            val docData = mapOf(
                "userId" to uid,
                "routeTitle" to entity.routeTitle.take(150),
                "distance" to entity.distanceMiles.coerceIn(0.0, 500.0),
                "durationSeconds" to entity.durationSeconds.coerceIn(0L, 864000L),
                "avgPace" to entity.avgPace.take(20),
                "avgHeartRate" to entity.avgHeartRate.coerceIn(0, 300),
                "calories" to entity.calories.coerceIn(0, 50000),
                "completedAt" to entity.completedAtIso.take(64)
            )
            db.collection("runActivities").document(entity.id).set(docData, SetOptions.merge()).await()
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun upsertBeaconSession(
        beacon: BeaconState,
        point: LatLngPoint,
        pace: String,
        distanceMiles: Double,
        routeTitle: String
    ): Boolean {
        val db = firestoreOrNull() ?: return false
        val uid = currentUserIdOrNull() ?: return false
        return try {
            val docData = mapOf(
                "userId" to uid,
                "lat" to point.lat,
                "lng" to point.lng,
                "batteryPct" to beacon.batteryPct.coerceIn(0, 100),
                "etaText" to beacon.etaText.take(64),
                "pace" to pace.take(32),
                "distanceMiles" to distanceMiles,
                "routeTitle" to routeTitle.take(200),
                "active" to beacon.isBeaconActive,
                "sosActive" to (beacon.isSosCountdownActive || beacon.sosDispatched),
                "runnerName" to (FirebaseAuth.getInstance().currentUser?.displayName ?: "Pace Plot Runner").take(100),
                "updatedAt" to Instant.now().toString()
            )
            db.collection("beaconSessions").document(beacon.sessionId).set(docData, SetOptions.merge()).await()
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun downsamplePath(path: List<LatLngPoint>, maxPoints: Int): List<LatLngPoint> {
        if (path.size <= maxPoints) return path
        val step = (path.size.toDouble() / maxPoints).coerceAtLeast(1.0)
        val out = ArrayList<LatLngPoint>(maxPoints)
        var idx = 0.0
        while (idx < path.size && out.size < maxPoints - 1) {
            out.add(path[idx.toInt()])
            idx += step
        }
        out.add(path.last())
        return out
    }
}
