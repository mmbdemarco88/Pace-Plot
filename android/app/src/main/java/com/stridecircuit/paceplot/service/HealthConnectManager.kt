package com.stridecircuit.paceplot.service

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Length
import com.stridecircuit.paceplot.domain.GpsMathEngine
import java.time.Instant
import java.time.ZoneOffset

enum class HealthConnectAvailability {
    AVAILABLE,
    UPDATE_REQUIRED,
    UNAVAILABLE
}

/**
 * Android Jetpack Health Connect integration for zero-cloud-fee sync with
 * Google Fit, Samsung Health, Garmin/Strava bridges, and Pixel Watch.
 */
class HealthConnectManager(context: Context) {

    private val appContext = context.applicationContext

    val requiredPermissions: Set<String> = setOf(
        HealthPermission.getReadPermission(HeartRateRecord::class),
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
