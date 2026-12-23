package com.stridecircuit.paceplot.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SavedRouteDao {
    @Query("SELECT * FROM saved_routes ORDER BY createdAtIso DESC")
    fun observeAll(): Flow<List<SavedRouteEntity>>

    @Query("SELECT * FROM saved_routes WHERE syncedToCloud = 0")
    suspend fun getUnsynced(): List<SavedRouteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(route: SavedRouteEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(routes: List<SavedRouteEntity>)

    @Query("DELETE FROM saved_routes WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface EmergencyContactDao {
    @Query("SELECT * FROM emergency_contacts ORDER BY createdAtIso DESC")
    fun observeAll(): Flow<List<EmergencyContactEntity>>

    @Query("SELECT * FROM emergency_contacts")
    suspend fun getAllSnapshot(): List<EmergencyContactEntity>

    @Query("SELECT * FROM emergency_contacts WHERE syncedToCloud = 0")
    suspend fun getUnsynced(): List<EmergencyContactEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(contact: EmergencyContactEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(contacts: List<EmergencyContactEntity>)

    @Query("DELETE FROM emergency_contacts WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface RunActivityDao {
    @Query("SELECT * FROM run_activities ORDER BY completedAtIso DESC")
    fun observeAll(): Flow<List<RunActivityEntity>>

    @Query("SELECT * FROM run_activities ORDER BY completedAtIso DESC")
    suspend fun getAllSnapshot(): List<RunActivityEntity>

    @Query("SELECT * FROM run_activities WHERE syncedToCloud = 0")
    suspend fun getUnsynced(): List<RunActivityEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(activity: RunActivityEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(activities: List<RunActivityEntity>)
}

@Dao
interface TrainingCompletionDao {
    @Query("SELECT * FROM training_completions")
    fun observeAll(): Flow<List<TrainingCompletionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: TrainingCompletionEntity)
}
