package com.stridecircuit.paceplot.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "saved_routes")
data class SavedRouteEntity(
    @PrimaryKey val id: String,
    val title: String,
    val locationName: String,
    val distanceMiles: Double,
    val safetyScore: String,
    val elevationGainFeet: Int,
    val surfaceStyleName: String,
    val pathJson: String,
    val createdAtIso: String,
    val syncedToCloud: Boolean = false
)

@Entity(tableName = "emergency_contacts")
data class EmergencyContactEntity(
    @PrimaryKey val id: String,
    val name: String,
    val phone: String,
    val role: String,
    val createdAtIso: String,
    val syncedToCloud: Boolean = false
)

@Entity(tableName = "run_activities")
data class RunActivityEntity(
    @PrimaryKey val id: String,
    val routeTitle: String,
    val distanceMiles: Double,
    val durationSeconds: Long,
    val avgPace: String,
    val avgHeartRate: Int,
    val calories: Int,
    val completedAtIso: String,
    val syncedToCloud: Boolean = false
)

@Entity(tableName = "training_completions")
data class TrainingCompletionEntity(
    @PrimaryKey val workoutKey: String, // e.g. "5k-w1-Mon"
    val completed: Boolean
)
