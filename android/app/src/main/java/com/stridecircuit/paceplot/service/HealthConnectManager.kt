package com.stridecircuit.paceplot.service

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.records.metadata.DataOrigin
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Length
import com.stridecircuit.paceplot.domain.GpsMathEngine
import com.stridecircuit.paceplot.domain.ImportedWatchRun
import com.stridecircuit.paceplot.domain.WatchEcosystem
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlin.math.roundToInt

enum class HealthConnectAvailability {
    AVAILABLE,
    UPDATE_REQUIRED,
    UNAVAILABLE
}

/**
 * Android Jetpack Health Connect integration for 2-way, zero-cloud-fee sync with
 * Samsung Health (Galaxy Watch), Fitbit / Google Fit (Pixel Watch), and Garmin Connect.
 */
class HealthConnectManager(context: Context) {

    private val appContext = context.applicationContext

    val readExercisePermissions: Set<String> = setOf(
        HealthPermission.getReadPermission(ExerciseSessionRecord::class),
        HealthPermission.getReadPermission(DistanceRecord::class),
        HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class),
        HealthPermission.getReadPermission(HeartRateRecord::class)
    )

    val requiredPermissions: Set<String> = readExercisePermissions + setOf(
        HealthPermission.getWritePermission(ExerciseSessionRecord::class),
        HealthPermission.getWritePermission(DistanceRecord::class),
        HealthPermission.getWritePermission(TotalCaloriesBurnedRecord::class)
    )

    fun checkAvailability(): HealthConnectAvailability {
        return when (HealthConnectClient.getSdkStatus(appContext)) {
            HealthConnectClient.SDK_AVAILABLE -> HealthConnectAvailability.AVAILABLE
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthConnectAvailability.UPDATE_REQUIRED
            else -> HealthConnectAvailability.UNAVAILABLE
        }
    }

    suspend fun hasAllPermissions(): Boolean {
        if (checkAvailability() != HealthConnectAvailability.AVAILABLE) return false
        return try {
            val client = HealthConnectClient.getOrCreate(appContext)
            val granted = client.permissionController.getGrantedPermissions()
            granted.containsAll(requiredPermissions)
        } catch (_: Exception) {
            false
        }
    }

    suspend fun hasReadExercisePermissions(): Boolean {
        if (checkAvailability() != HealthConnectAvailability.AVAILABLE) return false
        return try {
            val client = HealthConnectClient.getOrCreate(appContext)
            val granted = client.permissionController.getGrantedPermissions()
            granted.containsAll(readExercisePermissions)
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Reads running and treadmill running workouts recorded over the past [daysBack] days
     * from Samsung Health, Fitbit / Google Fit, Garmin Connect, or other Health Connect
     * watch companions while skipping Pace Plot's own sessions.
     */
    suspend fun readRecentWatchRuns(daysBack: Long = 30): List<ImportedWatchRun> {
        if (checkAvailability() != HealthConnectAvailability.AVAILABLE) return emptyList()
        if (!hasReadExercisePermissions()) return emptyList()
        return try {
            val client = HealthConnectClient.getOrCreate(appContext)
            val end = Instant.now()
            val start = end.minus(Duration.ofDays(daysBack.coerceIn(1L, 365L)))

            val sessions = mutableListOf<ExerciseSessionRecord>()
            var pageToken: String? = null
            do {
                val response = client.readRecords(
                    ReadRecordsRequest(
                        recordType = ExerciseSessionRecord::class,
                        timeRangeFilter = TimeRangeFilter.between(start, end),
                        pageToken = pageToken
                    )
                )
                sessions.addAll(response.records)
                pageToken = response.pageToken
            } while (!pageToken.isNullOrBlank())

            val imported = mutableListOf<ImportedWatchRun>()
            for (session in sessions) {
                val isRunning = session.exerciseType == ExerciseSessionRecord.EXERCISE_TYPE_RUNNING ||
                    session.exerciseType == ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL
                if (!isRunning) continue

                val originPkg = session.metadata.dataOrigin.packageName
                if (originPkg == appContext.packageName) continue

                val durationSeconds = Duration.between(session.startTime, session.endTime).seconds
                if (durationSeconds < 30L) continue

                val sessionRange = TimeRangeFilter.between(session.startTime, session.endTime)
                val originFilter = setOf(DataOrigin(originPkg))

                val distanceMeters = readTotalDistanceMeters(client, sessionRange, originFilter)
                val distanceMiles = ((distanceMeters / GpsMathEngine.METERS_PER_MILE) * 100.0).roundToInt() / 100.0

                val kcalRaw = readTotalCaloriesKcal(client, sessionRange, originFilter)
                val calories = if (kcalRaw > 0.0) {
                    kcalRaw.roundToInt()
                } else {
                    (distanceMiles * 105.0).roundToInt().coerceAtLeast(0)
                }

                val avgHr = readAverageHeartRate(client, sessionRange, originFilter)
                val paceFormatted = GpsMathEngine.computeLiveGpsPace(distanceMiles, durationSeconds).formatted

                val brandLabel = WatchEcosystem.labelForHealthConnectPackage(originPkg)
                val workoutKind = if (session.exerciseType == ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL) {
                    "Treadmill Run"
                } else {
                    "Run"
                }
                val title = session.title?.takeIf { it.isNotBlank() }?.let { raw ->
                    if (raw.contains(brandLabel, ignoreCase = true)) raw else "$raw ($brandLabel)"
                } ?: "$brandLabel $workoutKind"

                val externalId = session.metadata.id.ifBlank {
                    "${originPkg}_${session.startTime.epochSecond}"
                }

                imported.add(
                    ImportedWatchRun(
                        externalId = externalId,
                        sourcePackage = originPkg,
                        sourceLabel = brandLabel,
                        title = title,
                        distanceMiles = distanceMiles,
                        durationSeconds = durationSeconds,
                        avgPace = paceFormatted,
                        avgHeartRate = avgHr,
                        calories = calories,
                        completedAtIso = session.endTime.toString()
                    )
                )
            }
            imported.sortedByDescending { it.completedAtIso }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private suspend fun readTotalDistanceMeters(
        client: HealthConnectClient,
        range: TimeRangeFilter,
        originFilter: Set<DataOrigin>
    ): Double {
        return try {
            val byOrigin = client.readRecords(
                ReadRecordsRequest(
                    recordType = DistanceRecord::class,
                    timeRangeFilter = range,
                    dataOriginFilter = originFilter
                )
            ).records
            val records = byOrigin.ifEmpty {
                client.readRecords(
                    ReadRecordsRequest(
                        recordType = DistanceRecord::class,
                        timeRangeFilter = range
                    )
                ).records
            }
            records.sumOf { it.distance.inMeters }
        } catch (_: Exception) {
            0.0
        }
    }

    private suspend fun readTotalCaloriesKcal(
        client: HealthConnectClient,
        range: TimeRangeFilter,
        originFilter: Set<DataOrigin>
    ): Double {
        return try {
            val byOrigin = client.readRecords(
                ReadRecordsRequest(
                    recordType = TotalCaloriesBurnedRecord::class,
                    timeRangeFilter = range,
                    dataOriginFilter = originFilter
                )
            ).records
            val records = byOrigin.ifEmpty {
                client.readRecords(
                    ReadRecordsRequest(
                        recordType = TotalCaloriesBurnedRecord::class,
                        timeRangeFilter = range
                    )
                ).records
            }
            records.sumOf { it.energy.inKilocalories }
        } catch (_: Exception) {
            0.0
        }
    }

    private suspend fun readAverageHeartRate(
        client: HealthConnectClient,
        range: TimeRangeFilter,
        originFilter: Set<DataOrigin>
    ): Int {
        return try {
            val byOrigin = client.readRecords(
                ReadRecordsRequest(
                    recordType = HeartRateRecord::class,
                    timeRangeFilter = range,
                    dataOriginFilter = originFilter
                )
            ).records
            val records = byOrigin.ifEmpty {
                client.readRecords(
                    ReadRecordsRequest(
                        recordType = HeartRateRecord::class,
                        timeRangeFilter = range
                    )
                ).records
            }
            val bpms = records.flatMap { rec -> rec.samples.map { it.beatsPerMinute } }
                .filter { it in 30L..240L }
            if (bpms.isEmpty()) 0 else bpms.average().roundToInt()
        } catch (_: Exception) {
            0
        }
    }

    suspend fun writeRunningWorkout(
        title: String,
        startTime: Instant,
        endTime: Instant,
        distanceMiles: Double,
        caloriesKcal: Double
    ): Boolean {
        if (checkAvailability() != HealthConnectAvailability.AVAILABLE) return false
        if (!hasAllPermissions()) return false
        return try {
            val client = HealthConnectClient.getOrCreate(appContext)
            val offset = ZoneOffset.systemDefault().rules.getOffset(startTime)
            val records = listOf(
                ExerciseSessionRecord(
                    startTime = startTime,
                    startZoneOffset = offset,
                    endTime = endTime,
                    endZoneOffset = offset,
                    exerciseType = ExerciseSessionRecord.EXERCISE_TYPE_RUNNING,
                    title = title
                ),
                DistanceRecord(
                    startTime = startTime,
                    startZoneOffset = offset,
                    endTime = endTime,
                    endZoneOffset = offset,
                    distance = Length.meters(distanceMiles * GpsMathEngine.METERS_PER_MILE)
                ),
                TotalCaloriesBurnedRecord(
                    startTime = startTime,
                    startZoneOffset = offset,
                    endTime = endTime,
                    endZoneOffset = offset,
                    energy = Energy.kilocalories(caloriesKcal)
                )
            )
            client.insertRecords(records)
            true
        } catch (_: Exception) {
            false
        }
    }
}
