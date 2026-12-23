package com.stridecircuit.paceplot.service

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.stridecircuit.paceplot.MainActivity
import com.stridecircuit.paceplot.PacePlotApplication
import com.stridecircuit.paceplot.R
import com.stridecircuit.paceplot.domain.GpsMathEngine
import com.stridecircuit.paceplot.domain.LatLngPoint
import com.stridecircuit.paceplot.domain.PlannedRoute
import com.stridecircuit.paceplot.domain.RunTelemetry
import com.stridecircuit.paceplot.domain.UnitSystem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Foreground Navigation Service (`FOREGROUND_SERVICE_LOCATION`) managing continuous GPS polling,
 * 35m spoken turn warnings, 14m haptic pulses, spoken mile/km split coaching,
 * segment-accurate off-route detection with automatic OSRM rejoin rerouting,
 * and an indoor/emulator simulation mode.
 */
class NavigationService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var voiceEngine: VoiceGuidanceEngine

    private var timerJob: Job? = null
    private var simJob: Job? = null
    private var rerouteJob: Job? = null
    private var lastAcceptedCoord: LatLngPoint? = null
    private var lastSpokenStepIndex = -1
    private var lastHapticStepIndex = -1
    private var lastOffRouteSpokenMs = 0L
    private var offRouteSinceMs: Long? = null
    private var lastRerouteAttemptMs = 0L

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val loc = result.lastLocation ?: return
            if (_telemetry.value.isPaused || !_telemetry.value.isNavigating) return
            val point = LatLngPoint(loc.latitude, loc.longitude)
            val speed = if (loc.hasSpeed()) loc.speed else null
            handleLocationFix(point, loc.accuracy, speed)
        }
    }

    override fun onCreate() {
        super.onCreate()
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        voiceEngine = VoiceGuidanceEngine(this)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val simulate = intent.getBooleanExtra(EXTRA_SIMULATE, false)
                startNavigation(simulate)
            }
            ACTION_PAUSE -> togglePause(true)
            ACTION_RESUME -> togglePause(false)
            ACTION_TOGGLE_MUTE -> {
                val muted = !_telemetry.value.isVoiceMuted
                voiceEngine.isMuted = muted
                _telemetry.update { it.copy(isVoiceMuted = muted) }
            }
            ACTION_STOP -> stopNavigation()
        }
        return START_STICKY
    }

    private fun startNavigation(simulate: Boolean) {
        val route = activeRoute
        // In live GPS mode, wait for the first real GPS fix instead of seeding from route[0],
        // preventing >250m teleport rejections when starting slightly away from the loop pin.
        lastAcceptedCoord = if (simulate) route?.path?.firstOrNull() else null
        lastSpokenStepIndex = -1
        lastHapticStepIndex = -1
        offRouteSinceMs = null
        lastRerouteAttemptMs = 0L
        _reroutedRoute.value = null

        val firstInstruction = route?.steps?.firstOrNull()?.instruction ?: "Follow your safe loop"
        _telemetry.value = RunTelemetry(
            isNavigating = true,
            isPaused = false,
            isSimulationMode = simulate,
            currentPoint = lastAcceptedCoord ?: route?.path?.firstOrNull(),
            breadcrumbs = listOfNotNull(lastAcceptedCoord),
            nextInstruction = firstInstruction,
            isVoiceMuted = voiceEngine.isMuted
        )

        startForeground(NOTIFICATION_ID, buildNotification(_telemetry.value))
        voiceEngine.speak("Starting Pace Plot navigation. $firstInstruction")

        startElapsedTimer()
        if (simulate) {
            startSimulationLoop(route)
        } else {
            startLiveGpsUpdates()
        }
    }

    private fun startElapsedTimer() {
        timerJob?.cancel()
        timerJob = serviceScope.launch {
            while (isActive) {
                delay(1000L)
                val current = _telemetry.value
                if (current.isNavigating && !current.isPaused) {
                    val nextElapsed = current.elapsedSeconds + 1L
                    val pace = GpsMathEngine.computeLiveGpsPace(current.distanceMiles, nextElapsed)
                    val calories = (current.distanceMiles * 105.0).roundToInt()
                    val updated = current.copy(
                        elapsedSeconds = nextElapsed,
                        currentPaceFormatted = if (pace.secondsPerMile != null) pace.formatted else current.currentPaceFormatted,
                        currentPaceSecondsPerMile = pace.secondsPerMile ?: current.currentPaceSecondsPerMile,
                        caloriesBurned = calories
                    )
                    _telemetry.value = updated
                    updateNotification(updated)
                }
            }
        }
    }

    private fun startLiveGpsUpdates() {
        val hasFine = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasFine) {
            startSimulationLoop(activeRoute)
            return
        }
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 2000L)
            .setMinUpdateIntervalMillis(1000L)
            .setMinUpdateDistanceMeters(2f)
            .build()
        try {
            fusedLocationClient.requestLocationUpdates(request, locationCallback, Looper.getMainLooper())
        } catch (_: SecurityException) {
            startSimulationLoop(activeRoute)
        }
    }

    private fun startSimulationLoop(route: PlannedRoute?) {
        simJob?.cancel()
        val path = route?.path ?: return
        if (path.size < 2) return
        if (lastAcceptedCoord == null) {
            lastAcceptedCoord = path.first()
        }
        simJob = serviceScope.launch {
            var idx = 1
            while (isActive && idx < path.size) {
                delay(1400L)
                if (_telemetry.value.isPaused) continue
                val pt = path[idx]
                handleLocationFix(pt, accuracyMeters = 5f, speedMps = 3.15f)
                idx++
            }
            if (isActive && _telemetry.value.isNavigating) {
                voiceEngine.speak("Loop complete! Great run with Pace Plot.")
                voiceEngine.vibrateTurnPulse(urgent = false)
            }
        }
    }

    private fun handleLocationFix(point: LatLngPoint, accuracyMeters: Float, speedMps: Float?) {
        val movement = GpsMathEngine.evaluateGpsFixMovement(lastAcceptedCoord, point, accuracyMeters)
        val current = _telemetry.value
        val newDistance = if (movement.accepted) current.distanceMiles + movement.deltaMiles else current.distanceMiles
        if (movement.accepted) {
            lastAcceptedCoord = point
        }

        val route = activeRoute
        val offRouteMeters = if (route != null) {
            GpsMathEngine.minDistanceToRouteMeters(point, route.path)
        } else {
            0.0
        }
        val isOffRoute = route != null && offRouteMeters > GpsMathEngine.OFF_ROUTE_THRESHOLD_METERS
        val nowMs = System.currentTimeMillis()

        if (isOffRoute) {
            if (offRouteSinceMs == null) offRouteSinceMs = nowMs
            if (nowMs - lastOffRouteSpokenMs > 25_000L) {
                lastOffRouteSpokenMs = nowMs
                voiceEngine.speak("Off route. Calculating safe connector back to your loop.")
                voiceEngine.vibrateTurnPulse(urgent = true)
            }
            val offDurationMs = nowMs - (offRouteSinceMs ?: nowMs)
            if (offDurationMs >= 10_000L &&
                nowMs - lastRerouteAttemptMs >= 25_000L &&
                rerouteJob?.isActive != true
            ) {
                lastRerouteAttemptMs = nowMs
                triggerAutoReroute(point, route)
            }
        } else {
            offRouteSinceMs = null
        }

        var stepIndex = current.currentStepIndex
        var nextInstruction = current.nextInstruction
        var distToTurn = current.distanceToNextTurnMeters

        if (route != null && route.steps.isNotEmpty()) {
            val progress = GpsMathEngine.evaluateStepProgression(
                point = point,
                steps = route.steps,
                currentStepIndex = stepIndex,
                lastSpokenStepIndex = lastSpokenStepIndex,
                lastHapticStepIndex = lastHapticStepIndex
            )
            val evaluatedStepIdx = stepIndex.coerceIn(0, route.steps.lastIndex)
            distToTurn = progress.distanceToManeuverMeters
            nextInstruction = route.steps[progress.nextStepIndex.coerceIn(0, route.steps.lastIndex)].instruction

            if (progress.shouldSpeakAdvanceWarning) {
                lastSpokenStepIndex = evaluatedStepIdx
                val step = route.steps[evaluatedStepIdx]
                voiceEngine.speak("In ${distToTurn.roundToInt()} meters, ${step.instruction}")
            }
            if (progress.shouldVibrateTurn) {
                lastHapticStepIndex = evaluatedStepIdx
                voiceEngine.vibrateTurnPulse(urgent = false)
            }
            stepIndex = progress.nextStepIndex
        }

        val pace = GpsMathEngine.computeLiveGpsPace(newDistance, current.elapsedSeconds, speedMps)
        val effectivePaceSec = pace.secondsPerMile ?: current.currentPaceSecondsPerMile

        // Spoken Mile / Kilometer Split Audio Coaching
        val unit = activeUnitSystem
        val completedSplits = unit.toDisplayDistance(newDistance).toInt()
        var lastAnnounced = current.lastAnnouncedSplit
        if (completedSplits >= 1 && completedSplits > lastAnnounced) {
            lastAnnounced = completedSplits
            val spokenPace = formatSpokenPace(effectivePaceSec, unit)
            voiceEngine.speak(
                "${unit.splitSingular} $completedSplits complete. $spokenPace",
                flush = false
            )
            voiceEngine.vibrateTurnPulse(urgent = false)
        }

        val updatedBreadcrumbs = if (movement.accepted) {
            (current.breadcrumbs + point).takeLast(1500)
        } else {
            current.breadcrumbs
        }

        val updated = current.copy(
            distanceMiles = newDistance,
            currentPaceFormatted = if (pace.secondsPerMile != null) pace.formatted else current.currentPaceFormatted,
            currentPaceSecondsPerMile = effectivePaceSec,
            currentPoint = point,
            breadcrumbs = updatedBreadcrumbs,
            currentStepIndex = stepIndex,
            nextInstruction = nextInstruction,
            distanceToNextTurnMeters = distToTurn,
            isOffRoute = isOffRoute,
            lastAnnouncedSplit = lastAnnounced,
            caloriesBurned = (newDistance * 105.0).roundToInt()
        )
        _telemetry.value = updated
        updateNotification(updated)
    }

    private fun triggerAutoReroute(runnerPoint: LatLngPoint, currentRoute: PlannedRoute) {
        rerouteJob = serviceScope.launch {
            _telemetry.update { it.copy(isRerouting = true) }
            val app = application as? PacePlotApplication
            val rejoined = app?.repository?.generateOffRouteRejoin(
                runnerPoint = runnerPoint,
                activeRoute = currentRoute,
                targetPaceSeconds = targetPaceSeconds
            )
            if (rejoined != null && _telemetry.value.isNavigating) {
                activeRoute = rejoined
                _reroutedRoute.value = rejoined
                lastSpokenStepIndex = -1
                lastHapticStepIndex = -1
                offRouteSinceMs = null
                val firstCue = rejoined.steps.firstOrNull()?.instruction ?: "Continue toward loop"
                _telemetry.update {
                    it.copy(
                        currentStepIndex = 0,
                        nextInstruction = firstCue,
                        isOffRoute = false,
                        isRerouting = false
                    )
                }
                voiceEngine.speak("Rerouted. $firstCue")
            } else {
                _telemetry.update { it.copy(isRerouting = false) }
            }
        }
    }

    private fun formatSpokenPace(secondsPerMile: Int?, unit: UnitSystem): String {
        if (secondsPerMile == null || secondsPerMile <= 0) return "Keep up the steady rhythm."
        val displaySec = if (unit == UnitSystem.METRIC) {
            (secondsPerMile / 1.609344).roundToInt()
        } else {
            secondsPerMile
        }
        val mins = displaySec / 60
        val secs = displaySec % 60
        return "Average pace $mins minutes $secs seconds per ${unit.splitSingular.lowercase()}."
    }

    private fun togglePause(paused: Boolean) {
        _telemetry.update { it.copy(isPaused = paused) }
        voiceEngine.speak(if (paused) "Run paused." else "Resuming run.")
        updateNotification(_telemetry.value)
    }

    private fun stopNavigation() {
        timerJob?.cancel()
        simJob?.cancel()
        rerouteJob?.cancel()
        try {
            fusedLocationClient.removeLocationUpdates(locationCallback)
        } catch (_: Exception) {
        }
        _telemetry.update { it.copy(isNavigating = false, isPaused = false, isRerouting = false) }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun buildNotification(state: RunTelemetry): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingOpen = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val unit = activeUnitSystem
        val distText = unit.formatDistance(state.distanceMiles)
        val paceText = unit.formatPaceFromSecondsPerMile(state.currentPaceSecondsPerMile)
        val timeText = GpsMathEngine.formatElapsedTime(state.elapsedSeconds)
        return NotificationCompat.Builder(this, PacePlotApplication.CHANNEL_NAVIGATION)
            .setSmallIcon(R.drawable.ic_launcher_paceplot)
            .setContentTitle("Pace Plot • $distText • $paceText${unit.paceUnit}")
            .setContentText("$timeText — ${state.nextInstruction}")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pendingOpen)
            .build()
    }

    private fun updateNotification(state: RunTelemetry) {
        val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        mgr.notify(NOTIFICATION_ID, buildNotification(state))
    }

    override fun onDestroy() {
        timerJob?.cancel()
        simJob?.cancel()
        rerouteJob?.cancel()
        voiceEngine.shutdown()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.stridecircuit.paceplot.action.START_NAV"
        const val ACTION_PAUSE = "com.stridecircuit.paceplot.action.PAUSE_NAV"
        const val ACTION_RESUME = "com.stridecircuit.paceplot.action.RESUME_NAV"
        const val ACTION_TOGGLE_MUTE = "com.stridecircuit.paceplot.action.TOGGLE_MUTE"
        const val ACTION_STOP = "com.stridecircuit.paceplot.action.STOP_NAV"
        const val EXTRA_SIMULATE = "extra_simulate"
        private const val NOTIFICATION_ID = 4101

        @Volatile
        var activeRoute: PlannedRoute? = null

        @Volatile
        var activeUnitSystem: UnitSystem = UnitSystem.IMPERIAL

        @Volatile
        var targetPaceSeconds: Int = 510

        private val _telemetry = MutableStateFlow(RunTelemetry())
        val telemetry: StateFlow<RunTelemetry> = _telemetry.asStateFlow()

        private val _reroutedRoute = MutableStateFlow<PlannedRoute?>(null)
        val reroutedRoute: StateFlow<PlannedRoute?> = _reroutedRoute.asStateFlow()

        fun start(
            context: Context,
            route: PlannedRoute,
            simulate: Boolean,
            unitSystem: UnitSystem = UnitSystem.IMPERIAL,
            paceSeconds: Int = 510
        ) {
            activeRoute = route
            activeUnitSystem = unitSystem
            targetPaceSeconds = paceSeconds
            val intent = Intent(context, NavigationService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_SIMULATE, simulate)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun sendAction(context: Context, action: String) {
            val intent = Intent(context, NavigationService::class.java).apply {
                this.action = action
            }
            context.startService(intent)
        }
    }
}
