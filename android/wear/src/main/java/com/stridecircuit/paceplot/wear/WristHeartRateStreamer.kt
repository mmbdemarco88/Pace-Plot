package com.stridecircuit.paceplot.wear

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.roundToInt

data class WristHrState(
    val liveBpm: Int? = null,
    val isStreaming: Boolean = false,
    val sensorAvailable: Boolean = true,
    val permissionGranted: Boolean = false
)

/**
 * Streams real-time optical wrist heart rate from `Sensor.TYPE_HEART_RATE` on
 * Samsung Galaxy Watch and Google Pixel Watch and invokes [onHeartRateSample]
 * at most once every 2 seconds.
 */
class WristHeartRateStreamer(
    context: Context,
    private val onHeartRateSample: (bpm: Int) -> Unit
) : SensorEventListener {

    private val appContext = context.applicationContext
    private val sensorManager = appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val heartRateSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_HEART_RATE)

    @Volatile
    private var lastEmitMs = 0L

    private val _state = MutableStateFlow(
        WristHrState(
            sensorAvailable = heartRateSensor != null,
            permissionGranted = hasBodySensorsPermission()
        )
    )
    val state: StateFlow<WristHrState> = _state.asStateFlow()

    fun hasBodySensorsPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.BODY_SENSORS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun start() {
        val granted = hasBodySensorsPermission()
        val sensor = heartRateSensor
        val mgr = sensorManager
        if (!granted || sensor == null || mgr == null) {
            _state.update {
                it.copy(
                    permissionGranted = granted,
                    sensorAvailable = sensor != null,
                    isStreaming = false
                )
            }
            return
        }
        runCatching {
            mgr.unregisterListener(this)
            mgr.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL)
            _state.update {
                it.copy(permissionGranted = true, sensorAvailable = true, isStreaming = true)
            }
        }
    }

    fun stop() {
        runCatching { sensorManager?.unregisterListener(this) }
        _state.update { it.copy(isStreaming = false) }
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_HEART_RATE) return
        val bpm = event.values.firstOrNull()?.roundToInt() ?: return
        if (bpm !in 30..240) return

        _state.update { it.copy(liveBpm = bpm, isStreaming = true) }

        val nowMs = System.currentTimeMillis()
        if (nowMs - lastEmitMs >= EMIT_INTERVAL_MS) {
            lastEmitMs = nowMs
            onHeartRateSample(bpm)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    companion object {
        private const val EMIT_INTERVAL_MS = 2_000L
    }
}
