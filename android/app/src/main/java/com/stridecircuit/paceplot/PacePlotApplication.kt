package com.stridecircuit.paceplot

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.stridecircuit.paceplot.data.PacePlotRepository
import com.stridecircuit.paceplot.data.local.PacePlotDatabase
import org.maplibre.android.MapLibre

class PacePlotApplication : Application() {

    lateinit var repository: PacePlotRepository
        private set

    override fun onCreate() {
        super.onCreate()
        MapLibre.getInstance(this)
        createNotificationChannels()
        val database = PacePlotDatabase.getInstance(this)
        repository = PacePlotRepository(database)
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val navChannel = NotificationChannel(
                CHANNEL_NAVIGATION,
                getString(R.string.notification_channel_nav),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Live distance, pace, and turn-by-turn cues during active runs"
            }

            val safeGuardChannel = NotificationChannel(
                CHANNEL_SAFEGUARD,
                getString(R.string.notification_channel_safeguard),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Stride SafeGuard emergency countdown and beacon alerts"
            }

            val mgr = getSystemService(NotificationManager::class.java)
            mgr.createNotificationChannel(navChannel)
            mgr.createNotificationChannel(safeGuardChannel)
        }
    }

    companion object {
        const val CHANNEL_NAVIGATION = "paceplot_navigation"
        const val CHANNEL_SAFEGUARD = "paceplot_safeguard"
    }
}
