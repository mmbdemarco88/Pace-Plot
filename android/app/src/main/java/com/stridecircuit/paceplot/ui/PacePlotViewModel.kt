package com.stridecircuit.paceplot.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.stridecircuit.paceplot.PacePlotApplication
import com.stridecircuit.paceplot.auth.AuthUser
import com.stridecircuit.paceplot.auth.GoogleSignInManager
import com.stridecircuit.paceplot.auth.SignInResult
import com.stridecircuit.paceplot.data.local.EmergencyContactEntity
import com.stridecircuit.paceplot.data.local.RunActivityEntity
import com.stridecircuit.paceplot.data.local.SavedRouteEntity
import com.stridecircuit.paceplot.domain.BeaconState
import com.stridecircuit.paceplot.domain.CompletedRunSummary
import com.stridecircuit.paceplot.domain.GeocodedPlace
import com.stridecircuit.paceplot.domain.GpsMathEngine
import com.stridecircuit.paceplot.domain.LatLngPoint
import com.stridecircuit.paceplot.domain.LoopGoalMode
import com.stridecircuit.paceplot.domain.MapThemePreference
import com.stridecircuit.paceplot.domain.PlannedRoute
import com.stridecircuit.paceplot.domain.RaceEvent
import com.stridecircuit.paceplot.domain.RunTelemetry
import com.stridecircuit.paceplot.domain.RunnerBadgesEngine
import com.stridecircuit.paceplot.domain.SafeRouteCalculator
import com.stridecircuit.paceplot.domain.SubscriptionStatus
import com.stridecircuit.paceplot.domain.SurfaceStyle
import com.stridecircuit.paceplot.domain.TrainingDay
import com.stridecircuit.paceplot.domain.TrainingGoal
import com.stridecircuit.paceplot.domain.TrainingPlan
import com.stridecircuit.paceplot.domain.TrainingPlanGenerator
import com.stridecircuit.paceplot.domain.UnitSystem
import com.stridecircuit.paceplot.domain.WeatherSnapshot
import com.stridecircuit.paceplot.service.BleHeartRateManager
import com.stridecircuit.paceplot.service.BleHeartRateState
import com.stridecircuit.paceplot.service.CurrentLocationProvider
import com.stridecircuit.paceplot.service.HealthConnectAvailability
import com.stridecircuit.paceplot.service.HealthConnectManager
import com.stridecircuit.paceplot.service.NavigationService
import com.stridecircuit.paceplot.service.SafeGuardMonitor
import com.stridecircuit.paceplot.service.VoiceGuidanceEngine
import com.stridecircuit.paceplot.service.WatchCourseExporter
import com.stridecircuit.paceplot.service.WearableBridgeManager
import com.stridecircuit.paceplot.service.WearableBridgeState
import com.stridecircuit.paceplot.ui.components.RunShareCardRenderer
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import kotlin.math.max
import kotlin.math.roundToInt

data class PacePlotUiState(
    val origin: LatLngPoint = LatLngPoint(41.3857, -81.7058), // Default fallback before first GPS fix
    val locationName: String = "Parma Park Greenway",
    val unitSystem: UnitSystem = UnitSystem.IMPERIAL,
    val mapThemePreference: MapThemePreference = MapThemePreference.AUTO,
    val loopGoalMode: LoopGoalMode = LoopGoalMode.DISTANCE,
    val targetDistanceMiles: Double = 3.1,
    val targetDurationMinutes: Int = 30,
    val targetPaceSeconds: Int = 510, // 8'30"/mi
    val surfaceStyle: SurfaceStyle = SurfaceStyle.GREENWAYS,
    val variantIndex: Int = 0,
    val routeOptions: List<PlannedRoute> = emptyList(),
    val selectedRouteIndex: Int = 0,
    val activeRoute: PlannedRoute? = null,
    val isGeneratingRoute: Boolean = false,
    val isLocatingUser: Boolean = false,
    val isEditRouteMode: Boolean = false,
    val customWaypoints: List<LatLngPoint> = emptyList(),
    val searchQuery: String = "",
    val searchResults: List<GeocodedPlace> = emptyList(),
    val isSearching: Boolean = false,
    val weather: WeatherSnapshot? = null,
    val selectedTrainingGoal: TrainingGoal = TrainingGoal.FIVE_K,
    val selectedTrainingWeekIndex: Int = 0,
    val trainingPlan: TrainingPlan = TrainingPlanGenerator.generate4WeekPlan(TrainingGoal.FIVE_K, 510),
    val subscriptionStatus: SubscriptionStatus = SubscriptionStatus.TRIAL_ACTIVE,
    val healthConnectAvailability: HealthConnectAvailability = HealthConnectAvailability.UNAVAILABLE,
    val healthConnectAuthorized: Boolean = false,
    val healthConnectCanReadRuns: Boolean = false,
    val isImportingWatchRuns: Boolean = false,
    val isCloudSynced: Boolean = false,
    val isSyncingCloud: Boolean = false,
    val isSigningIn: Boolean = false,
    val completedRunSummary: CompletedRunSummary? = null,
    val statusBanner: String? = null
)

class PacePlotViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as PacePlotApplication
    private val prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val repository = app.repository
    private val voiceEngine = VoiceGuidanceEngine(application)
    private val googleSignInManager = GoogleSignInManager()
    private val currentLocationProvider = CurrentLocationProvider(application)
    val bleHeartRateManager = BleHeartRateManager(application)
    val healthConnectManager = HealthConnectManager(application)

    val wearableBridgeManager: WearableBridgeManager = WearableBridgeManager(
        context = application,
        onWearHeartRate = { bpm, watchName ->
            bleHeartRateManager.ingestWearOsHeartRate(bpm, watchName)
        },
        onWearCommand = { cmd ->
            viewModelScope.launch {
                handleWearOsCommand(cmd)
            }
        }
    )

    private var runStartInstant: Instant? = null
    private var searchJob: Job? = null
    private var routeJob: Job? = null
    private var aiRefreshSeed: Int = 0

    val safeGuardMonitor: SafeGuardMonitor = SafeGuardMonitor(
        context = application,
        scope = viewModelScope,
        onSosDispatchNeeded = { beacon ->
            val contacts = repository.getEmergencyContactsSnapshot()
            val lastLoc = telemetry.value.currentPoint ?: _uiState.value.origin
            val sent = safeGuardMonitor.dispatchEmergencySms(contacts, lastLoc)
            repository.syncBeacon(
                beacon = beacon,
                point = lastLoc,
                pace = telemetry.value.currentPaceFormatted,
                distanceMiles = telemetry.value.distanceMiles,
                routeTitle = _uiState.value.activeRoute?.title ?: "Safe Loop"
            )
            _uiState.update {
                it.copy(
                    statusBanner = if (sent > 0) {
                        "SOS alert dispatched to $sent emergency contact(s)"
                    } else {
                        "SOS triggered — emergency SMS composer opened"
                    }
                )
            }
        }
    )

    private val _uiState = MutableStateFlow(
        PacePlotUiState(
            unitSystem = loadStoredUnitSystem(),
            mapThemePreference = loadStoredMapTheme()
        )
    )
    val uiState: StateFlow<PacePlotUiState> = _uiState.asStateFlow()

    val authUser: StateFlow<AuthUser?> = googleSignInManager.currentUser
    val telemetry: StateFlow<RunTelemetry> = NavigationService.telemetry
    val beaconState: StateFlow<BeaconState> = safeGuardMonitor.state
    val bleHrState: StateFlow<BleHeartRateState> = bleHeartRateManager.state
    val wearableState: StateFlow<WearableBridgeState> = wearableBridgeManager.state

    val savedRoutes: StateFlow<List<SavedRouteEntity>> = repository.savedRoutes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val emergencyContacts: StateFlow<List<EmergencyContactEntity>> = repository.emergencyContacts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val runActivities: StateFlow<List<RunActivityEntity>> = repository.runActivities
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val trainingCompletions: StateFlow<Map<String, Boolean>> = repository.trainingCompletions
        .let { flow ->
            MutableStateFlow<Map<String, Boolean>>(emptyMap()).also { out ->
                viewModelScope.launch {
                    flow.collect { list ->
                        out.value = list.associate { it.workoutKey to it.completed }
                    }
                }
            }
        }

    val raceEvents: List<RaceEvent> = repository.getRunRaceUsaEvents()

    init {
        NavigationService.activeUnitSystem = _uiState.value.unitSystem
        wearableBridgeManager.startListening()
        refreshEnvironmentStatus()
        refreshWatchEcosystem()
        if (currentLocationProvider.hasLocationPermission()) {
            useMyLocation()
        } else {
            generateRoute()
            refreshWeather()
        }
        observeTelemetryAndReroutes()
        observeAuthForTwoWayCloudSync()
    }

    private fun handleWearOsCommand(command: String) {
        when (command) {
            WearableBridgeManager.CMD_PAUSE_RESUME -> {
                if (telemetry.value.isNavigating) {
                    pauseOrResumeNavigation()
                }
            }
            WearableBridgeManager.CMD_START_SIM -> {
                if (!telemetry.value.isNavigating && _uiState.value.activeRoute != null) {
                    startNavigation(simulate = true)
                }
            }
            WearableBridgeManager.CMD_START_GPS -> {
                if (!telemetry.value.isNavigating && _uiState.value.activeRoute != null) {
                    startNavigation(simulate = false)
                }
            }
            WearableBridgeManager.CMD_STOP_RUN -> {
                if (telemetry.value.isNavigating) {
                    stopAndSaveRun()
                }
            }
        }
    }

    private fun loadStoredUnitSystem(): UnitSystem {
        val raw = prefs.getString(KEY_UNIT_SYSTEM, UnitSystem.IMPERIAL.name)
        return UnitSystem.entries.firstOrNull { it.name == raw } ?: UnitSystem.IMPERIAL
    }

    private fun loadStoredMapTheme(): MapThemePreference {
        val raw = prefs.getString(KEY_MAP_THEME, MapThemePreference.AUTO.name)
        return MapThemePreference.entries.firstOrNull { it.name == raw } ?: MapThemePreference.AUTO
    }

    fun cycleMapThemePreference() {
        val next = when (_uiState.value.mapThemePreference) {
            MapThemePreference.AUTO -> MapThemePreference.DARK
            MapThemePreference.DARK -> MapThemePreference.LIGHT
            MapThemePreference.LIGHT -> MapThemePreference.AUTO
        }
        prefs.edit().putString(KEY_MAP_THEME, next.name).apply()
        _uiState.update { it.copy(mapThemePreference = next) }
    }

    fun toggleUnitSystem() {
        val next = if (_uiState.value.unitSystem == UnitSystem.IMPERIAL) {
            UnitSystem.METRIC
        } else {
            UnitSystem.IMPERIAL
        }
        prefs.edit().putString(KEY_UNIT_SYSTEM, next.name).apply()
        NavigationService.activeUnitSystem = next
        _uiState.update {
            it.copy(
                unitSystem = next,
                statusBanner = "Switched units to ${if (next == UnitSystem.METRIC) "Metric (km)" else "Imperial (mi)"}"
            )
        }
    }

    private fun refreshEnvironmentStatus() {
        viewModelScope.launch {
            val availability = healthConnectManager.checkAvailability()
            val authorized = healthConnectManager.hasAllPermissions()
            val canReadRuns = healthConnectManager.hasReadExercisePermissions()
            _uiState.update {
                it.copy(
                    healthConnectAvailability = availability,
                    healthConnectAuthorized = authorized,
                    healthConnectCanReadRuns = canReadRuns,
                    isCloudSynced = repository.firebaseSync.isCloudConnected()
                )
            }
        }
    }

    fun onHealthConnectPermissionsResult() {
        viewModelScope.launch {
            val availability = healthConnectManager.checkAvailability()
            val authorized = healthConnectManager.hasAllPermissions()
            val canReadRuns = healthConnectManager.hasReadExercisePermissions()
            _uiState.update {
                it.copy(
                    healthConnectAvailability = availability,
                    healthConnectAuthorized = authorized,
                    healthConnectCanReadRuns = canReadRuns
                )
            }
            if (canReadRuns) {
                importRunsFromHealthConnect()
            } else if (availability != HealthConnectAvailability.AVAILABLE) {
                _uiState.update {
                    it.copy(statusBanner = "Install or update Health Connect from Google Play to sync watch runs")
                }
            }
        }
    }

    fun refreshWatchEcosystem() {
        viewModelScope.launch {
            wearableBridgeManager.refreshNodesAndApps()
        }
    }

    fun importRunsFromHealthConnect(daysBack: Long = 30) {
        if (_uiState.value.isImportingWatchRuns) return
        viewModelScope.launch {
            _uiState.update { it.copy(isImportingWatchRuns = true) }
            val canRead = healthConnectManager.hasReadExercisePermissions()
            if (!canRead) {
                _uiState.update {
                    it.copy(
                        isImportingWatchRuns = false,
                        healthConnectCanReadRuns = false,
                        statusBanner = "Authorize Health Connect first to import watch runs"
                    )
                }
                return@launch
            }
            val watchRuns = healthConnectManager.readRecentWatchRuns(daysBack)
            val importedCount = repository.importWatchRuns(watchRuns)
            val msg = when {
                importedCount > 0 -> "Imported $importedCount new run${if (importedCount == 1) "" else "s"} from Health Connect"
                watchRuns.isNotEmpty() -> "Watch runs already up to date (${watchRuns.size} checked)"
                else -> "No recent watch runs found in Health Connect (last ${daysBack}d)"
            }
            _uiState.update {
                it.copy(
                    isImportingWatchRuns = false,
                    healthConnectCanReadRuns = true,
                    statusBanner = msg
                )
            }
        }
    }

    private fun observeAuthForTwoWayCloudSync() {
        viewModelScope.launch {
            var lastSyncedUid: String? = null
            authUser.collect { user ->
                if (user != null && user.uid != lastSyncedUid) {
                    lastSyncedUid = user.uid
                    _uiState.update { it.copy(isSyncingCloud = true, isCloudSynced = true) }
                    val ok = repository.performFullCloudSync()
                    _uiState.update {
                        it.copy(
                            isSyncingCloud = false,
                            isCloudSynced = ok || repository.firebaseSync.isCloudConnected()
                        )
                    }
                } else if (user == null) {
                    lastSyncedUid = null
                }
            }
        }
    }

    fun syncCloudNow() {
        if (_uiState.value.isSyncingCloud) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncingCloud = true) }
            val ok = repository.performFullCloudSync()
            _uiState.update {
                it.copy(
                    isSyncingCloud = false,
                    isCloudSynced = ok,
                    statusBanner = if (ok) "Cloud routes, contacts & runs synced" else "Sign in with Google to sync with cloud"
                )
            }
        }
    }

    private fun observeTelemetryAndReroutes() {
        viewModelScope.launch {
            var lastSyncElapsed = -10L
            telemetry.collect { t ->
                // Pause SafeGuard immobility timer whenever the runner explicitly pauses their run
                safeGuardMonitor.setRunPaused(t.isPaused)

                if (t.isNavigating) {
                    wearableBridgeManager.pushLiveTelemetryToWearOs(
                        telemetry = t,
                        routeTitle = _uiState.value.activeRoute?.title ?: "Safe Loop",
                        unitSystem = _uiState.value.unitSystem,
                        liveHrBpm = bleHrState.value.liveBpm,
                        force = false
                    )
                }

                if (t.isNavigating && beaconState.value.isBeaconActive && (t.elapsedSeconds - lastSyncElapsed >= 10L)) {
                    lastSyncElapsed = t.elapsedSeconds
                    val route = _uiState.value.activeRoute
                    val remMiles = max(0.0, (route?.distanceMiles ?: _uiState.value.targetDistanceMiles) - t.distanceMiles)
                    val etaMins = max(1, ((remMiles * _uiState.value.targetPaceSeconds) / 60.0).roundToInt())
                    val etaText = "${etaMins}m remaining"
                    val point = t.currentPoint ?: _uiState.value.origin
                    val synced = repository.syncBeacon(
                        beacon = beaconState.value,
                        point = point,
                        pace = t.currentPaceFormatted,
                        distanceMiles = t.distanceMiles,
                        routeTitle = route?.title ?: "Safe Loop"
                    )
                    safeGuardMonitor.updateLiveStatus(
                        etaText = etaText,
                        syncedIso = if (synced) Instant.now().toString() else null
                    )
                }
            }
        }

        viewModelScope.launch {
            NavigationService.reroutedRoute.collect { rerouted ->
                if (rerouted != null && telemetry.value.isNavigating) {
                    _uiState.update {
                        it.copy(
                            activeRoute = rerouted,
                            statusBanner = "Auto-rerouted back onto your safe loop"
                        )
                    }
                }
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        searchJob?.cancel()
        if (query.trim().length < 2) {
            _uiState.update { it.copy(searchResults = emptyList(), isSearching = false) }
            return
        }
        searchJob = viewModelScope.launch {
            _uiState.update { it.copy(isSearching = true) }
            delay(300L) // Debounce Nominatim/Photon requests
            val results = repository.searchPlaces(query)
            _uiState.update { it.copy(searchResults = results, isSearching = false) }
        }
    }

    fun selectGeocodedPlace(place: GeocodedPlace) {
        searchJob?.cancel()
        _uiState.update {
            it.copy(
                origin = place.point,
                locationName = place.displayName,
                searchQuery = "",
                searchResults = emptyList(),
                variantIndex = 0,
                customWaypoints = emptyList(),
                isEditRouteMode = false
            )
        }
        generateRoute()
        refreshWeather()
    }

    fun useMyLocation() {
        if (_uiState.value.isLocatingUser) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLocatingUser = true) }
            val fix = currentLocationProvider.fetchCurrentLocation()
            if (fix == null) {
                _uiState.update {
                    it.copy(
                        isLocatingUser = false,
                        statusBanner = "Could not get GPS fix — check Location is turned on"
                    )
                }
                return@launch
            }
            val label = repository.reverseGeocode(fix)
            _uiState.update {
                it.copy(
                    origin = fix,
                    locationName = label,
                    searchQuery = "",
                    searchResults = emptyList(),
                    variantIndex = 0,
                    customWaypoints = emptyList(),
                    isEditRouteMode = false,
                    isLocatingUser = false,
                    statusBanner = "Centered on $label"
                )
            }
            generateRoute()
            refreshWeather()
        }
    }

    fun setLoopGoalMode(mode: LoopGoalMode) {
        _uiState.update { state ->
            val updatedDist = if (mode == LoopGoalMode.TIME) {
                SafeRouteCalculator.distanceMilesForDuration(state.targetDurationMinutes, state.targetPaceSeconds)
            } else {
                state.targetDistanceMiles
            }
            state.copy(
                loopGoalMode = mode,
                targetDistanceMiles = updatedDist,
                customWaypoints = emptyList()
            )
        }
        generateRoute()
    }

    fun updateTargetDistance(miles: Double) {
        val rounded = (miles * 10.0).roundToInt() / 10.0
        _uiState.update {
            it.copy(
                targetDistanceMiles = rounded.coerceIn(0.5, 26.2),
                customWaypoints = emptyList()
            )
        }
    }

    fun updateTargetDurationMinutes(minutes: Int) {
        val clamped = minutes.coerceIn(10, 120)
        _uiState.update { state ->
            val miles = SafeRouteCalculator.distanceMilesForDuration(clamped, state.targetPaceSeconds)
            state.copy(
                targetDurationMinutes = clamped,
                targetDistanceMiles = miles,
                customWaypoints = emptyList()
            )
        }
    }

    fun updateTargetPace(secondsPerMile: Int) {
        val clamped = secondsPerMile.coerceIn(330, 840)
        _uiState.update { state ->
            val updatedDist = if (state.loopGoalMode == LoopGoalMode.TIME) {
                SafeRouteCalculator.distanceMilesForDuration(state.targetDurationMinutes, clamped)
            } else {
                state.targetDistanceMiles
            }
            state.copy(
                targetPaceSeconds = clamped,
                targetDistanceMiles = updatedDist,
                trainingPlan = TrainingPlanGenerator.generate4WeekPlan(state.selectedTrainingGoal, clamped)
            )
        }
        if (_uiState.value.loopGoalMode == LoopGoalMode.TIME) {
            generateRoute()
        }
    }

    fun updateSurfaceStyle(style: SurfaceStyle) {
        _uiState.update { it.copy(surfaceStyle = style, variantIndex = 0) }
        generateRoute()
    }

    fun selectRouteOption(index: Int) {
        val options = _uiState.value.routeOptions
        if (index !in options.indices) return
        _uiState.update {
            it.copy(
                selectedRouteIndex = index,
                variantIndex = index,
                activeRoute = options[index],
                customWaypoints = emptyList()
            )
        }
    }

    fun toggleEditRouteMode() {
        val next = !_uiState.value.isEditRouteMode
        _uiState.update {
            it.copy(
                isEditRouteMode = next,
                statusBanner = null
            )
        }
    }

    fun addRouteWaypoint(point: LatLngPoint) {
        val current = _uiState.value.customWaypoints
        val existingIndex = current.indexOfFirst {
            GpsMathEngine.haversineDistanceMeters(it, point) <= 45.0
        }
        val updated = if (existingIndex >= 0) {
            current.toMutableList().apply { removeAt(existingIndex) }
        } else {
            (current + point).takeLast(6)
        }
        _uiState.update { it.copy(customWaypoints = updated) }
        generateRoute()
    }

    fun undoLastWaypoint() {
        val current = _uiState.value.customWaypoints
        if (current.isEmpty()) return
        _uiState.update { it.copy(customWaypoints = current.dropLast(1)) }
        generateRoute()
    }

    fun clearWaypoints() {
        if (_uiState.value.customWaypoints.isEmpty()) {
            _uiState.update { it.copy(isEditRouteMode = false) }
            return
        }
        _uiState.update { it.copy(customWaypoints = emptyList(), isEditRouteMode = false) }
        generateRoute()
    }

    fun refreshAiRoutes() {
        aiRefreshSeed++
        _uiState.update {
            it.copy(
                customWaypoints = emptyList(),
                isEditRouteMode = false,
                selectedRouteIndex = 0
            )
        }
        generateRoute(notifyRefreshed = true)
    }

    fun generateRoute(notifyRefreshed: Boolean = false) {
        val state = _uiState.value
        val effectiveDistance = if (state.loopGoalMode == LoopGoalMode.TIME) {
            SafeRouteCalculator.distanceMilesForDuration(state.targetDurationMinutes, state.targetPaceSeconds)
        } else {
            state.targetDistanceMiles
        }
        routeJob?.cancel()
        routeJob = viewModelScope.launch {
            _uiState.update { it.copy(isGeneratingRoute = true) }
            if (state.customWaypoints.isNotEmpty()) {
                val customRoute = repository.generateLoop(
                    origin = state.origin,
                    targetDistanceMiles = effectiveDistance,
                    locationName = state.locationName,
                    surfaceStyle = state.surfaceStyle,
                    targetPaceSeconds = state.targetPaceSeconds,
                    variantIndex = state.variantIndex,
                    viaPoints = state.customWaypoints
                )
                _uiState.update {
                    it.copy(
                        activeRoute = customRoute,
                        isGeneratingRoute = false
                    )
                }
            } else {
                val options = repository.generateAiRouteOptions(
                    origin = state.origin,
                    targetDistanceMiles = effectiveDistance,
                    locationName = state.locationName,
                    surfaceStyle = state.surfaceStyle,
                    targetPaceSeconds = state.targetPaceSeconds,
                    rotationSeed = aiRefreshSeed
                )
                val selectedIdx = state.selectedRouteIndex.coerceIn(0, (options.size - 1).coerceAtLeast(0))
                _uiState.update {
                    it.copy(
                        routeOptions = options,
                        selectedRouteIndex = selectedIdx,
                        activeRoute = options.getOrNull(selectedIdx),
                        isGeneratingRoute = false,
                        statusBanner = if (notifyRefreshed) "Generated 3 fresh AI safe loops" else it.statusBanner
                    )
                }
            }
        }
    }

    fun planFromRaceEvent(event: RaceEvent) {
        _uiState.update {
            it.copy(
                origin = event.startLine,
                locationName = "${event.name} (${event.cityState})",
                targetDistanceMiles = event.distanceMiles,
                surfaceStyle = event.surfaceStyle,
                variantIndex = 0,
                customWaypoints = emptyList(),
                isEditRouteMode = false,
                statusBanner = "Loaded ${event.name} start line"
            )
        }
        generateRoute()
        refreshWeather()
    }

    fun loadSavedRoute(entity: SavedRouteEntity) {
        val planned = repository.toPlannedRoute(entity, _uiState.value.targetPaceSeconds)
        val firstPt = planned.path.firstOrNull() ?: _uiState.value.origin
        _uiState.update {
            it.copy(
                origin = firstPt,
                locationName = entity.locationName,
                targetDistanceMiles = entity.distanceMiles,
                surfaceStyle = planned.surfaceStyle,
                activeRoute = planned,
                customWaypoints = emptyList(),
                statusBanner = "Loaded saved route: ${entity.title}"
            )
        }
    }

    fun saveCurrentRoute() {
        val route = _uiState.value.activeRoute ?: return
        viewModelScope.launch {
            repository.saveRoute(route)
            _uiState.update { it.copy(statusBanner = "Saved \"${route.title}\"") }
        }
    }

    fun deleteSavedRoute(id: String) {
        viewModelScope.launch { repository.deleteSavedRoute(id) }
    }

    fun startNavigation(simulate: Boolean) {
        val state = _uiState.value
        val route = state.activeRoute ?: return
        runStartInstant = Instant.now()
        safeGuardMonitor.setRunPaused(false)
        NavigationService.start(
            context = app,
            route = route,
            simulate = simulate,
            unitSystem = state.unitSystem,
            paceSeconds = state.targetPaceSeconds
        )
        if (beaconState.value.isBeaconActive) {
            safeGuardMonitor.setBeaconActive(true)
        }
        viewModelScope.launch {
            wearableBridgeManager.sendRouteToWearOs(route, state.unitSystem)
            wearableBridgeManager.pushLiveTelemetryToWearOs(
                telemetry = telemetry.value.copy(isNavigating = true, isPaused = false),
                routeTitle = route.title,
                unitSystem = state.unitSystem,
                liveHrBpm = bleHrState.value.liveBpm,
                force = true
            )
        }
    }

    fun pauseOrResumeNavigation() {
        val willPause = !telemetry.value.isPaused
        safeGuardMonitor.setRunPaused(willPause)
        val action = if (willPause) NavigationService.ACTION_PAUSE else NavigationService.ACTION_RESUME
        NavigationService.sendAction(app, action)
        viewModelScope.launch {
            wearableBridgeManager.pushLiveTelemetryToWearOs(
                telemetry = telemetry.value.copy(isPaused = willPause),
                routeTitle = _uiState.value.activeRoute?.title ?: "Safe Loop",
                unitSystem = _uiState.value.unitSystem,
                liveHrBpm = bleHrState.value.liveBpm,
                force = true
            )
        }
    }

    fun toggleVoiceMute() {
        NavigationService.sendAction(app, NavigationService.ACTION_TOGGLE_MUTE)
    }

    fun stopAndSaveRun() {
        val current = telemetry.value
        val route = _uiState.value.activeRoute
        safeGuardMonitor.setRunPaused(false)
        NavigationService.sendAction(app, NavigationService.ACTION_STOP)
        viewModelScope.launch {
            wearableBridgeManager.pushLiveTelemetryToWearOs(
                telemetry = current.copy(isNavigating = false, isPaused = false),
                routeTitle = route?.title ?: "Safe Loop",
                unitSystem = _uiState.value.unitSystem,
                liveHrBpm = bleHrState.value.liveBpm,
                force = true
            )
        }

        if (current.elapsedSeconds >= 5L || current.distanceMiles >= 0.05) {
            val endTime = Instant.now()
            val startTime = runStartInstant ?: endTime.minusSeconds(current.elapsedSeconds)
            val avgHr = bleHrState.value.liveBpm ?: 148
            val calories = max(12, current.caloriesBurned)
            val title = route?.title ?: "Pace Plot Safe Run"
            viewModelScope.launch {
                val previousRuns = repository.getRunActivitiesSnapshot()
                val contactCount = repository.getEmergencyContactsSnapshot().size
                val savedEntity = repository.recordRunActivity(
                    routeTitle = title,
                    distanceMiles = current.distanceMiles,
                    durationSeconds = current.elapsedSeconds,
                    avgPace = current.currentPaceFormatted,
                    avgHeartRate = avgHr,
                    calories = calories
                )
                val newBadges = RunnerBadgesEngine.newlyUnlockedBadges(
                    previousActivities = previousRuns,
                    updatedActivities = listOf(savedEntity) + previousRuns,
                    emergencyContactCount = contactCount
                )
                healthConnectManager.writeRunningWorkout(
                    title = title,
                    startTime = startTime,
                    endTime = endTime,
                    distanceMiles = current.distanceMiles,
                    caloriesKcal = calories.toDouble()
                )
                val trace = if (current.breadcrumbs.size >= 2) {
                    current.breadcrumbs
                } else {
                    route?.path.orEmpty()
                }
                _uiState.update {
                    it.copy(
                        completedRunSummary = CompletedRunSummary(
                            routeTitle = title,
                            distanceMiles = current.distanceMiles,
                            durationSeconds = current.elapsedSeconds,
                            avgPaceSecondsPerMile = current.currentPaceSecondsPerMile,
                            avgPaceFormatted = current.currentPaceFormatted,
                            avgHeartRate = avgHr,
                            calories = calories,
                            newlyUnlockedBadges = newBadges,
                            completedAtIso = savedEntity.completedAtIso,
                            tracePath = trace
                        )
                    )
                }
            }
        }
    }

    fun dismissCompletedRunSummary() {
        _uiState.update { it.copy(completedRunSummary = null) }
    }

    fun createRunSummaryShareIntent(summary: CompletedRunSummary): Intent {
        return RunShareCardRenderer.createShareIntent(
            context = app,
            summary = summary,
            unitSystem = _uiState.value.unitSystem
        )
    }

    fun applyDistancePreset(miles: Double) {
        _uiState.update {
            it.copy(
                loopGoalMode = LoopGoalMode.DISTANCE,
                targetDistanceMiles = miles.coerceIn(0.5, 26.2),
                customWaypoints = emptyList()
            )
        }
        generateRoute()
    }

    fun applyDurationPreset(minutes: Int) {
        val clamped = minutes.coerceIn(10, 120)
        _uiState.update { state ->
            val miles = SafeRouteCalculator.distanceMilesForDuration(clamped, state.targetPaceSeconds)
            state.copy(
                loopGoalMode = LoopGoalMode.TIME,
                targetDurationMinutes = clamped,
                targetDistanceMiles = miles,
                customWaypoints = emptyList()
            )
        }
        generateRoute()
    }

    fun planFromTrainingWorkout(day: TrainingDay) {
        val parsedPaceSec = parseWorkoutPaceSeconds(day.targetPace) ?: _uiState.value.targetPaceSeconds
        _uiState.update {
            it.copy(
                loopGoalMode = LoopGoalMode.DISTANCE,
                targetDistanceMiles = day.distanceMiles.coerceIn(0.5, 26.2),
                targetPaceSeconds = parsedPaceSec,
                customWaypoints = emptyList(),
                isEditRouteMode = false,
                selectedRouteIndex = 0,
                statusBanner = "Mapped ${day.dayOfWeek} workout: ${day.title}"
            )
        }
        generateRoute()
    }

    private fun parseWorkoutPaceSeconds(paceStr: String): Int? {
        // Parses e.g. "8'15\"/mi" -> 495 seconds
        val match = Regex("""(\d+)'(\d{2})""").find(paceStr) ?: return null
        val mins = match.groupValues[1].toIntOrNull() ?: return null
        val secs = match.groupValues[2].toIntOrNull() ?: return null
        return (mins * 60 + secs).coerceIn(260, 960)
    }

    fun sendActiveRouteToWearOs() {
        val state = _uiState.value
        val route = state.activeRoute ?: return
        viewModelScope.launch {
            val ok = wearableBridgeManager.sendRouteToWearOs(route, state.unitSystem)
            _uiState.update {
                it.copy(
                    statusBanner = if (ok) {
                        wearableBridgeManager.state.value.statusMessage
                    } else {
                        "No Wear OS watch active — open Pace Plot on your watch or export GPX"
                    }
                )
            }
        }
    }

    fun createGarminCourseIntent(): Intent? {
        val route = _uiState.value.activeRoute ?: return null
        return WatchCourseExporter.createGarminConnectCourseIntent(app, route)
    }

    fun createSamsungHealthGpxIntent(): Intent? {
        val route = _uiState.value.activeRoute ?: return null
        return WatchCourseExporter.createSamsungHealthGpxIntent(app, route)
    }

    fun createGpxShareIntent(): Intent? {
        val route = _uiState.value.activeRoute ?: return null
        return WatchCourseExporter.createUniversalGpxShareIntent(app, route)
    }

    fun addEmergencyContact(name: String, phone: String, role: String) {
        viewModelScope.launch {
            repository.addEmergencyContact(name, phone, role)
            _uiState.update { it.copy(statusBanner = "Added emergency contact: $name") }
        }
    }

    fun deleteEmergencyContact(id: String) {
        viewModelScope.launch { repository.deleteEmergencyContact(id) }
    }

    fun toggleSafeGuardBeacon(active: Boolean) {
        safeGuardMonitor.setBeaconActive(active)
    }

    fun toggleImmobilityMonitor(enabled: Boolean) {
        safeGuardMonitor.setImmobilityMonitorEnabled(enabled)
    }

    fun triggerManualSos() {
        safeGuardMonitor.triggerSosCountdown(voiceEngine)
    }

    fun cancelSos() {
        safeGuardMonitor.cancelSosCountdown(voiceEngine)
    }

    fun selectTrainingGoal(goal: TrainingGoal) {
        _uiState.update {
            it.copy(
                selectedTrainingGoal = goal,
                selectedTrainingWeekIndex = 0,
                trainingPlan = TrainingPlanGenerator.generate4WeekPlan(goal, it.targetPaceSeconds)
            )
        }
    }

    fun selectTrainingWeek(index: Int) {
        _uiState.update { it.copy(selectedTrainingWeekIndex = index.coerceIn(0, 3)) }
    }

    fun toggleTrainingWorkout(goalId: String, weekNum: Int, dayOfWeek: String, completed: Boolean) {
        viewModelScope.launch {
            repository.toggleTrainingWorkout("$goalId-w$weekNum-$dayOfWeek", completed)
        }
    }

    fun refreshWeather() {
        val origin = _uiState.value.origin
        viewModelScope.launch {
            val snapshot = repository.fetchWeather(origin)
            _uiState.update { it.copy(weather = snapshot) }
        }
    }

    fun signInWithGoogle(activityContext: Context) {
        if (_uiState.value.isSigningIn) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSigningIn = true) }
            when (val res = googleSignInManager.signInWithGoogle(activityContext)) {
                is SignInResult.Success -> {
                    repository.performFullCloudSync()
                    _uiState.update {
                        it.copy(
                            isSigningIn = false,
                            isCloudSynced = true,
                            statusBanner = "Signed in as ${res.user.displayName} & synced cloud data"
                        )
                    }
                }
                SignInResult.Cancelled -> _uiState.update {
                    it.copy(isSigningIn = false)
                }
                is SignInResult.Failure -> _uiState.update {
                    it.copy(
                        isSigningIn = false,
                        statusBanner = res.message
                    )
                }
            }
        }
    }

    fun signOut(activityContext: Context) {
        viewModelScope.launch {
            googleSignInManager.signOut(activityContext)
            _uiState.update {
                it.copy(
                    isCloudSynced = false,
                    statusBanner = "Signed out — offline Room storage still active"
                )
            }
        }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }

    override fun onCleared() {
        searchJob?.cancel()
        routeJob?.cancel()
        googleSignInManager.shutdown()
        safeGuardMonitor.shutdown()
        wearableBridgeManager.stopListening()
        bleHeartRateManager.disconnect()
        voiceEngine.shutdown()
        super.onCleared()
    }

    companion object {
        private const val PREFS_NAME = "paceplot_android_prefs"
        private const val KEY_UNIT_SYSTEM = "unit_system"
        private const val KEY_MAP_THEME = "map_theme"
    }
}
