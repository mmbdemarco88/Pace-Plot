package com.stridecircuit.paceplot.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        SavedRouteEntity::class,
        EmergencyContactEntity::class,
        RunActivityEntity::class,
        TrainingCompletionEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class PacePlotDatabase : RoomDatabase() {
    abstract fun savedRouteDao(): SavedRouteDao
    abstract fun emergencyContactDao(): EmergencyContactDao
    abstract fun runActivityDao(): RunActivityDao
    abstract fun trainingCompletionDao(): TrainingCompletionDao

    companion object {
        @Volatile
        private var INSTANCE: PacePlotDatabase? = null

        fun getInstance(context: Context): PacePlotDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PacePlotDatabase::class.java,
                    "paceplot_offline.db"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
