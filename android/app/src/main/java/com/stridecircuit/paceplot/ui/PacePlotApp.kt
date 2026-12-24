package com.stridecircuit.paceplot.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.stridecircuit.paceplot.ui.components.SendToWatchModalSheet
import com.stridecircuit.paceplot.ui.screens.HealthScreen
import com.stridecircuit.paceplot.ui.screens.PlannerScreen
import com.stridecircuit.paceplot.ui.screens.RacesSavedScreen
import com.stridecircuit.paceplot.ui.screens.SafeGuardScreen

private data class NavTab(val label: String, val icon: ImageVector)

@Composable
fun PacePlotApp(vm: PacePlotViewModel = viewModel()) {
    val context = LocalContext.current
    val uiState by vm.uiState.collectAsStateWithLifecycle()
    val authUser by vm.authUser.collectAsStateWithLifecycle()
    val telemetry by vm.telemetry.collectAsStateWithLifecycle()
    val beaconState by vm.beaconState.collectAsStateWithLifecycle()
    val bleHrState by vm.bleHrState.collectAsStateWithLifecycle()
    val wearableState by vm.wearableState.collectAsStateWithLifecycle()
    val savedRoutes by vm.savedRoutes.collectAsStateWithLifecycle()
    val contacts by vm.emergencyContacts.collectAsStateWithLifecycle()
    val activities by vm.runActivities.collectAsStateWithLifecycle()
    val completions by vm.trainingCompletions.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    var showSendToWatchSheet by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    val runtimePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        vm.startNavigation(simulate = false)
    }

    val myLocationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        vm.useMyLocation()
    }

    val blePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        vm.bleHeartRateManager.startScan()
    }

    val healthConnectLauncher = rememberLauncherForActivityResult(
        contract = PermissionController.createRequestPermissionResultContract()
    ) { _ ->
        vm.onHealthConnectPermissionsResult()
    }

    LaunchedEffect(telemetry.isNavigating) {
        if (telemetry.isNavigating) {
            selectedTab = 0
        }
    }

    LaunchedEffect(uiState.statusBanner) {
        uiState.statusBanner?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            vm.dismissBanner()
        }
    }

    val activeRoute = uiState.activeRoute
    if (showSendToWatchSheet && activeRoute != null) {
        SendToWatchModalSheet(
            route = activeRoute,
            unitSystem = uiState.unitSystem,
            wearableState = wearableState,
            onSendToWearOs = {
                vm.sendActiveRouteToWearOs()
                showSendToWatchSheet = false
            },
            onSendToGarmin = {
                showSendToWatchSheet = false
                vm.createGarminCourseIntent()?.let { intent ->
                    runCatching { context.startActivity(intent) }
                }
            },
            onSendToSamsungOrOther = {
                showSendToWatchSheet = false
                vm.createSamsungHealthGpxIntent()?.let { intent ->
                    runCatching { context.startActivity(intent) }
                }
            },
            onDismiss = { showSendToWatchSheet = false }
        )
    }

    val tabs = listOf(
        NavTab("Plan", Icons.Default.Map),
        NavTab("SafeGuard", Icons.Default.Shield),
        NavTab("Health", Icons.Default.Favorite),
        NavTab("Races", Icons.Default.EmojiEvents)
    )

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            AnimatedVisibility(
                visible = !telemetry.isNavigating,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut()
            ) {
                NavigationBar {
                    tabs.forEachIndexed { idx, tab ->
                        NavigationBarItem(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (selectedTab) {
                0 -> PlannerScreen(
                    state = uiState,
                    telemetry = telemetry,
                    beaconState = beaconState,
                    liveHrBpm = bleHrState.liveBpm,
                    onSearchQueryChange = vm::updateSearchQuery,
                    onSelectPlace = vm::selectGeocodedPlace,
                    onUseMyLocation = {
                        myLocationPermissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    },
                    onToggleUnitSystem = vm::toggleUnitSystem,
                    onCycleMapTheme = vm::cycleMapThemePreference,
                    onGoalModeChange = vm::setLoopGoalMode,
                    onApplyDistancePreset = vm::applyDistancePreset,
                    onDistanceChange = vm::updateTargetDistance,
                    onDistanceChangeFinished = vm::generateRoute,
                    onApplyDurationPreset = vm::applyDurationPreset,
                    onDurationChange = vm::updateTargetDurationMinutes,
                    onDurationChangeFinished = vm::generateRoute,
                    onPaceChange = vm::updateTargetPace,
                    onSurfaceChange = vm::updateSurfaceStyle,
                    onSelectRouteOption = vm::selectRouteOption,
                    onRegenerateAiRoutes = vm::refreshAiRoutes,
                    onToggleEditRouteMode = vm::toggleEditRouteMode,
                    onMapTapWaypoint = vm::addRouteWaypoint,
                    onUndoWaypoint = vm::undoLastWaypoint,
                    onClearWaypoints = vm::clearWaypoints,
                    onSaveRoute = vm::saveCurrentRoute,
                    onOpenSendToWatch = {
                        vm.refreshWatchEcosystem()
                        if (uiState.activeRoute != null) {
                            showSendToWatchSheet = true
                        }
                    },
                    onExportGpx = {
                        vm.createGpxShareIntent()?.let { intent ->
                            context.startActivity(intent)
                        }
                    },
                    onStartNav = { simulate ->
                        if (simulate) {
                            vm.startNavigation(simulate = true)
                        } else {
                            val perms = buildList {
                                add(Manifest.permission.ACCESS_FINE_LOCATION)
                                add(Manifest.permission.ACCESS_COARSE_LOCATION)
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    add(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            }.toTypedArray()
                            runtimePermissionLauncher.launch(perms)
                        }
                    },
                    onPauseResume = vm::pauseOrResumeNavigation,
                    onToggleMute = vm::toggleVoiceMute,
                    onStopRun = vm::stopAndSaveRun,
                    onToggleSafeGuardFromCockpit = {
                        vm.toggleSafeGuardBeacon(!beaconState.isBeaconActive)
                    },
                    onDismissRunSummary = vm::dismissCompletedRunSummary,
                    onShareRunSummary = { summary ->
                        val intent = vm.createRunSummaryShareIntent(summary)
                        context.startActivity(Intent.createChooser(intent, "Share Run Story Card"))
                    }
                )

                1 -> SafeGuardScreen(
                    beaconState = beaconState,
                    contacts = contacts,
                    onToggleBeacon = vm::toggleSafeGuardBeacon,
                    onToggleImmobility = vm::toggleImmobilityMonitor,
                    onShareBeaconLink = { shareUrl ->
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(
                                Intent.EXTRA_TEXT,
                                "Track my live run with Stride SafeGuard™ on Pace Plot: $shareUrl"
                            )
                        }
                        context.startActivity(Intent.createChooser(intent, "Share Live Beacon"))
                    },
                    onTriggerSos = vm::triggerManualSos,
                    onCancelSos = vm::cancelSos,
                    onAddContact = vm::addEmergencyContact,
                    onDeleteContact = vm::deleteEmergencyContact
                )

                2 -> HealthScreen(
                    state = uiState,
                    bleHrState = bleHrState,
                    wearableState = wearableState,
                    activities = activities,
                    emergencyContactCount = contacts.size,
                    completions = completions,
                    onRefreshWatches = vm::refreshWatchEcosystem,
                    onScanBleHr = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            blePermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.BLUETOOTH_SCAN,
                                    Manifest.permission.BLUETOOTH_CONNECT
                                )
                            )
                        } else {
                            vm.bleHeartRateManager.startScan()
                        }
                    },
                    onConnectBleDevice = { address ->
                        vm.bleHeartRateManager.connectToDevice(address)
                    },
                    onReconnectLastBle = {
                        if (!vm.bleHeartRateManager.reconnectLastDevice()) {
                            vm.bleHeartRateManager.startScan()
                        }
                    },
                    onDisconnectBleHr = { vm.bleHeartRateManager.disconnect() },
                    onRequestHealthConnect = {
                        healthConnectLauncher.launch(vm.healthConnectManager.requiredPermissions)
                    },
                    onImportWatchRuns = { vm.importRunsFromHealthConnect() },
                    onSelectGoal = vm::selectTrainingGoal,
                    onSelectWeek = vm::selectTrainingWeek,
                    onToggleWorkout = vm::toggleTrainingWorkout,
                    onMapWorkout = { day ->
                        vm.planFromTrainingWorkout(day)
                        selectedTab = 0
                    }
                )

                3 -> RacesSavedScreen(
                    raceEvents = vm.raceEvents,
                    savedRoutes = savedRoutes,
                    unitSystem = uiState.unitSystem,
                    subscriptionStatus = uiState.subscriptionStatus,
                    authUser = authUser,
                    isSigningIn = uiState.isSigningIn,
                    isSyncingCloud = uiState.isSyncingCloud,
                    onSignInWithGoogle = { vm.signInWithGoogle(context) },
                    onSignOut = { vm.signOut(context) },
                    onSyncCloudNow = vm::syncCloudNow,
                    onPlanFromRace = { event ->
                        vm.planFromRaceEvent(event)
                        selectedTab = 0
                    },
                    onLoadSavedRoute = { entity ->
                        vm.loadSavedRoute(entity)
                        selectedTab = 0
                    },
                    onDeleteSavedRoute = vm::deleteSavedRoute
                )
            }
        }
    }
}
