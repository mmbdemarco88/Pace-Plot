package com.stridecircuit.paceplot.service

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.stridecircuit.paceplot.domain.LatLngPoint
import kotlinx.coroutines.tasks.await

/**
 * Fetches a fresh high-accuracy GPS fix (with last-known location fallback)
 * for the "My Location" button on the Planner map.
 */
class CurrentLocationProvider(context: Context) {

    private val appContext = context.applicationContext
    private val client = LocationServices.getFusedLocationProviderClient(appContext)

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    @SuppressLint("MissingPermission")
    suspend fun fetchCurrentLocation(): LatLngPoint? {
        if (!hasLocationPermission()) return null
        return try {
            val tokenSource = CancellationTokenSource()
            val fresh = client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, tokenSource.token).await()
            if (fresh != null) {
                LatLngPoint(fresh.latitude, fresh.longitude)
            } else {
                val last = client.lastLocation.await()
                last?.let { LatLngPoint(it.latitude, it.longitude) }
            }
        } catch (_: Exception) {
            try {
                val last = client.lastLocation.await()
                last?.let { LatLngPoint(it.latitude, it.longitude) }
            } catch (_: Exception) {
                null
            }
        }
    }
}
