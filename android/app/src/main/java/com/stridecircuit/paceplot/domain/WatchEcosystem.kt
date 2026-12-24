package com.stridecircuit.paceplot.domain

import com.stridecircuit.paceplot.data.local.RunActivityEntity
import java.time.Instant
import kotlin.math.abs

enum class WatchBrand(val displayLabel: String) {
    GALAXY_WATCH("Galaxy Watch"),
    PIXEL_WATCH("Pixel Watch"),
    GARMIN("Garmin Watch"),
    WEAR_OS("Wear OS Watch"),
    HR_SENSOR("HR Sensor"),
    CONNECTED_WATCH("Connected Watch")
}

data class ImportedWatchRun(
    val externalId: String,
    val sourcePackage: String,
    val sourceLabel: String,
    val title: String,
    val distanceMiles: Double,
    val durationSeconds: Long,
    val avgPace: String,
    val avgHeartRate: Int,
    val calories: Int,
    val completedAtIso: String
)

data class DiscoveredBleWatch(
    val address: String,
    val name: String,
    val brand: WatchBrand,
    val rssi: Int,
    val advertisesHrService: Boolean = false
)

data class ConnectedWearNode(
    val id: String,
    val displayName: String,
    val brand: WatchBrand
)

/**
 * Pure-Kotlin helpers for multi-watch classification (Samsung Galaxy Watch,
 * Google Pixel Watch, Garmin Watch, and BLE HR straps) and idempotent
 * Health Connect workout deduplication.
 */
object WatchEcosystem {
    const val PKG_HEALTH_CONNECT = "com.google.android.apps.healthdata"
    const val PKG_SAMSUNG_HEALTH = "com.sec.android.app.shealth"
    const val PKG_FITBIT = "com.fitbit.FitbitMobile"
    const val PKG_GOOGLE_FIT = "com.google.android.apps.fitness"
    const val PKG_GARMIN_CONNECT = "com.garmin.android.apps.connectmobile"
    const val PKG_WEAR_OS = "com.google.android.wearable.app"
    const val PKG_GALAXY_WEARABLE = "com.samsung.android.app.watchmanager"

    const val DEDUP_WINDOW_SECONDS = 120L

    private val RECOGNIZED_BLE_KEYWORDS = listOf(
        "garmin",
        "forerunner",
        "fenix",
        "epix",
        "venu",
        "vivoactive",
        "instinct",
        "galaxy",
        "watch",
        "pixel",
        "polar",
        "coros",
        "wahoo",
        "hrm",
        "heart",
        "tickr",
        "suunto"
    )

    fun labelForHealthConnectPackage(packageName: String): String {
        return when (packageName) {
            PKG_SAMSUNG_HEALTH, PKG_GALAXY_WEARABLE -> "Galaxy Watch"
            PKG_FITBIT, PKG_GOOGLE_FIT, PKG_WEAR_OS -> "Pixel Watch"
            PKG_GARMIN_CONNECT -> "Garmin Watch"
            else -> "Connected Watch"
        }
    }

    fun brandForHealthConnectPackage(packageName: String): WatchBrand {
        return when (packageName) {
            PKG_SAMSUNG_HEALTH, PKG_GALAXY_WEARABLE -> WatchBrand.GALAXY_WATCH
            PKG_FITBIT, PKG_GOOGLE_FIT, PKG_WEAR_OS -> WatchBrand.PIXEL_WATCH
            PKG_GARMIN_CONNECT -> WatchBrand.GARMIN
            else -> WatchBrand.CONNECTED_WATCH
        }
    }

    fun isRecognizedHrOrWatchDevice(deviceName: String?): Boolean {
        if (deviceName.isNullOrBlank()) return false
        val normalized = deviceName.lowercase()
        return RECOGNIZED_BLE_KEYWORDS.any { normalized.contains(it) }
    }

    fun classifyBleDeviceBrand(deviceName: String?): WatchBrand {
        val normalized = deviceName?.lowercase().orEmpty()
        return when {
            listOf("garmin", "forerunner", "fenix", "epix", "venu", "vivoactive", "instinct")
                .any { normalized.contains(it) } -> WatchBrand.GARMIN
            normalized.contains("galaxy") || normalized.contains("samsung") -> WatchBrand.GALAXY_WATCH
            normalized.contains("pixel") -> WatchBrand.PIXEL_WATCH
            normalized.contains("watch") || normalized.contains("wear") -> WatchBrand.WEAR_OS
            else -> WatchBrand.HR_SENSOR
        }
    }

    fun inferWearNodeBrand(displayName: String?): WatchBrand {
        val normalized = displayName?.lowercase().orEmpty()
        return when {
            normalized.contains("galaxy") || normalized.contains("samsung") || normalized.contains("sm-r") ->
                WatchBrand.GALAXY_WATCH
            normalized.contains("pixel") -> WatchBrand.PIXEL_WATCH
            normalized.contains("garmin") -> WatchBrand.GARMIN
            else -> WatchBrand.WEAR_OS
        }
    }

    fun healthConnectEntityId(externalId: String): String {
        val sanitized = externalId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(96)
        return "hc_${sanitized.ifBlank { "unknown" }}"
    }

    /**
     * Filters incoming Health Connect workouts so imports are 100% idempotent:
     * skips any workout matching an existing deterministic `hc_<externalId>` ID
     * or completed within ±[windowSeconds] seconds of an existing activity (or earlier
     * item in the same batch).
     */
    fun filterNewWatchRuns(
        incomingRuns: List<ImportedWatchRun>,
        existingActivities: List<RunActivityEntity>,
        windowSeconds: Long = DEDUP_WINDOW_SECONDS
    ): List<ImportedWatchRun> {
        val seenIds = existingActivities.map { it.id }.toMutableSet()
        val seenEpochSeconds = existingActivities.mapNotNull { parseEpochSecondsOrNull(it.completedAtIso) }.toMutableList()
        val accepted = mutableListOf<ImportedWatchRun>()

        for (run in incomingRuns) {
            val entityId = healthConnectEntityId(run.externalId)
            if (entityId in seenIds) continue

            val runEpoch = parseEpochSecondsOrNull(run.completedAtIso)
            val isTimeDuplicate = runEpoch != null && seenEpochSeconds.any { existingEpoch ->
                abs(existingEpoch - runEpoch) <= windowSeconds
            }
            if (isTimeDuplicate) continue

            seenIds.add(entityId)
            if (runEpoch != null) seenEpochSeconds.add(runEpoch)
            accepted.add(run)
        }
        return accepted
    }

    fun parseEpochSecondsOrNull(iso: String): Long? {
        return try {
            Instant.parse(iso).epochSecond
        } catch (_: Exception) {
            null
        }
    }

    fun formatRssiQuality(rssi: Int): String {
        return when {
            rssi >= -60 -> "Strong"
            rssi >= -75 -> "Good"
            rssi >= -88 -> "Fair"
            else -> "Weak"
        }
    }
}
