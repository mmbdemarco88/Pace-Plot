package com.stridecircuit.paceplot.service

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import com.stridecircuit.paceplot.BuildConfig
import com.stridecircuit.paceplot.data.local.EmergencyContactEntity
import com.stridecircuit.paceplot.domain.BeaconState
import com.stridecircuit.paceplot.domain.LatLngPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Stride SafeGuard™ Emergency Live Beacon & Immobility Monitor.
 * - Generates a shareable `stride-safe-<token>` tracking session.
 * - Monitors accelerometer + movement to trigger a 45-second audible/haptic SOS countdown
 *   if a runner stops unexpectedly for > 3 minutes (180s).
 * - Dispatches emergency coordinates via native SmsManager (or SMS composer intent fallback).
 */
class SafeGuardMonitor(
    context: Context,
    private val scope: CoroutineScope,
    private val onSosDispatchNeeded: suspend (BeaconState) -> Unit
) : SensorEventListener {

    private val appContext = context.applicationContext
    private val sensorManager = appContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val accelerometer: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private val sessionId = "stride-safe-${UUID.randomUUID().toString().replace("-", "").take(6)}"
    private var monitorJob: Job? = null
    private var countdownJob: Job? = null
    private var lastMotionTimestampMs: Long = System.currentTimeMillis()
    @Volatile
    private var isRunPaused: Boolean = false

    fun setRunPaused(paused: Boolean) {
        isRunPaused = paused
        if (paused) {
            lastMotionTimestampMs = System.currentTimeMillis()
            _state.update { it.copy(stationarySeconds = 0) }
        } else {
            lastMotionTimestampMs = System.currentTimeMillis()
        }
    }

    private val _state = MutableStateFlow(
        BeaconState(
            sessionId = sessionId,
            shareUrl = "${BuildConfig.BEACON_BASE_URL}$sessionId",
            batteryPct = readBatteryPercent()
        )
    )
    val state: StateFlow<BeaconState> = _state.asStateFlow()

    fun setBeaconActive(active: Boolean) {
        _state.update {
            it.copy(
                isBeaconActive = active,
                batteryPct = readBatteryPercent(),
                etaText = if (active) "Live Tracking Active" else "Standby"
            )
        }
        if (active && _state.value.isImmobilityMonitorEnabled) {
            startImmobilityWatch()
        } else {
            stopImmobilityWatch()
        }
    }

    fun setImmobilityMonitorEnabled(enabled: Boolean) {
        _state.update { it.copy(isImmobilityMonitorEnabled = enabled) }
        if (enabled && _state.value.isBeaconActive) {
            startImmobilityWatch()
        } else {
            stopImmobilityWatch()
        }
    }

    fun updateLiveStatus(etaText: String, syncedIso: String?) {
        _state.update {
            it.copy(
                batteryPct = readBatteryPercent(),
                etaText = etaText,
                lastSyncedIso = syncedIso ?: it.lastSyncedIso
            )
        }
    }

    fun triggerSosCountdown(voiceEngine: VoiceGuidanceEngine? = null) {
        if (_state.value.isSosCountdownActive) return
        countdownJob?.cancel()
        _state.update {
            it.copy(
                isSosCountdownActive = true,
                sosSecondsRemaining = SOS_COUNTDOWN_SECONDS,
                sosDispatched = false
            )
        }
        voiceEngine?.vibrateTurnPulse(urgent = true)
        voiceEngine?.speak("Stride SafeGuard alert. Are you okay? Emergency alert will send in 45 seconds unless cancelled.")

        countdownJob = scope.launch {
            var remaining = SOS_COUNTDOWN_SECONDS
            while (isActive && remaining > 0) {
                delay(1000L)
                remaining--
                _state.update { it.copy(sosSecondsRemaining = remaining) }
                if (remaining == 15 || remaining == 5) {
                    voiceEngine?.vibrateTurnPulse(urgent = true)
                    voiceEngine?.speak("$remaining seconds until emergency alert.")
                }
            }
            if (isActive && _state.value.isSosCountdownActive) {
                _state.update { it.copy(isSosCountdownActive = false, sosDispatched = true) }
                onSosDispatchNeeded(_state.value)
            }
        }
    }

    fun cancelSosCountdown(voiceEngine: VoiceGuidanceEngine? = null) {
        countdownJob?.cancel()
        lastMotionTimestampMs = System.currentTimeMillis()
        _state.update {
            it.copy(
                isSosCountdownActive = false,
                sosSecondsRemaining = SOS_COUNTDOWN_SECONDS,
                sosDispatched = false,
                stationarySeconds = 0
            )
        }
        voiceEngine?.speak("SafeGuard alert cancelled. Stay safe.")
    }

    /**
     * Sends emergency coordinates to contacts via native SmsManager when SEND_SMS is granted,
     * otherwise returns a pre-filled SMS Intent for instant user confirmation.
     */
    fun dispatchEmergencySms(
        contacts: List<EmergencyContactEntity>,
        lastLocation: LatLngPoint?
    ): Int {
        if (contacts.isEmpty()) return 0
        val coordsText = if (lastLocation != null) {
            String.format(Locale.US, "https://maps.google.com/?q=%.5f,%.5f", lastLocation.lat, lastLocation.lng)
        } else {
            "Location unavailable"
        }
        val message = "PACE PLOT SOS: Runner needs assistance! Live Beacon: ${_state.value.shareUrl} | GPS: $coordsText | Battery: ${_state.value.batteryPct}%"

        val hasSmsPermission = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.SEND_SMS
        ) == PackageManager.PERMISSION_GRANTED

        if (hasSmsPermission) {
            val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                appContext.getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            }
            var sentCount = 0
            for (contact in contacts) {
                try {
                    val parts = smsManager.divideMessage(message)
                    smsManager.sendMultipartTextMessage(contact.phone, null, parts, null, null)
                    sentCount++
                } catch (_: Exception) {
                }
            }
            return sentCount
        } else {
            // Safe fallback: open SMS composer with primary contact pre-addressed
            val primaryPhone = contacts.first().phone
            val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$primaryPhone")).apply {
                putExtra("sms_body", message)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                appContext.startActivity(intent)
            } catch (_: Exception) {
            }
            return 0
        }
    }

    private fun startImmobilityWatch() {
        lastMotionTimestampMs = System.currentTimeMillis()
        accelerometer?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
        }
        monitorJob?.cancel()
        monitorJob = scope.launch {
            while (isActive) {
                delay(1000L)
                if (isRunPaused) {
                    lastMotionTimestampMs = System.currentTimeMillis()
                    if (_state.value.stationarySeconds != 0) {
                        _state.update { it.copy(stationarySeconds = 0) }
                    }
                    continue
                }
                val stationarySec = ((System.currentTimeMillis() - lastMotionTimestampMs) / 1000L).toInt()
                _state.update { it.copy(stationarySeconds = stationarySec) }
                if (stationarySec >= IMMOBILITY_THRESHOLD_SECONDS && !_state.value.isSosCountdownActive && !_state.value.sosDispatched) {
                    triggerSosCountdown()
                }
            }
        }
    }

    private fun stopImmobilityWatch() {
        monitorJob?.cancel()
        sensorManager.unregisterListener(this)
        _state.update { it.copy(stationarySeconds = 0) }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type != Sensor.TYPE_ACCELEROMETER) return
        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]
        val magnitude = sqrt((x * x + y * y + z * z).toDouble())
        // Deviation from standard gravity (~9.81 m/s^2) indicates active movement
        if (abs(magnitude - 9.81) > 1.35) {
            lastMotionTimestampMs = System.currentTimeMillis()
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun readBatteryPercent(): Int {
        val intent = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        return if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt() else 92
    }

    fun shutdown() {
        stopImmobilityWatch()
        countdownJob?.cancel()
    }

    companion object {
        const val SOS_COUNTDOWN_SECONDS = 45
        const val IMMOBILITY_THRESHOLD_SECONDS = 180 // 3 minutes per ANDROID_ARCHITECTURE.md
    }
}
