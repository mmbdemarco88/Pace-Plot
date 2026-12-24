package com.stridecircuit.paceplot.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.EditLocationAlt
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.material3.rememberStandardBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.stridecircuit.paceplot.domain.BeaconState
import com.stridecircuit.paceplot.domain.CompletedRunSummary
import com.stridecircuit.paceplot.domain.GeocodedPlace
import com.stridecircuit.paceplot.domain.GpsMathEngine
import com.stridecircuit.paceplot.domain.HeartRateZoneCalculator
import com.stridecircuit.paceplot.domain.LatLngPoint
import com.stridecircuit.paceplot.domain.LoopGoalMode
import com.stridecircuit.paceplot.domain.MapThemePreference
import com.stridecircuit.paceplot.domain.PlannedRoute
import com.stridecircuit.paceplot.domain.RunTelemetry
import com.stridecircuit.paceplot.domain.SurfaceStyle
import com.stridecircuit.paceplot.domain.UnitSystem
import com.stridecircuit.paceplot.ui.PacePlotUiState
import com.stridecircuit.paceplot.ui.components.HoldActionButton
import com.stridecircuit.paceplot.ui.components.MapLibreMapView
import com.stridecircuit.paceplot.ui.theme.AmberCaution
import com.stridecircuit.paceplot.ui.theme.CrimsonSos
import com.stridecircuit.paceplot.ui.theme.EmeraldSafe
import com.stridecircuit.paceplot.ui.theme.Obsidian900
import com.stridecircuit.paceplot.ui.theme.Obsidian950
import com.stridecircuit.paceplot.ui.theme.Terracotta
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlannerScreen(
    state: PacePlotUiState,
    telemetry: RunTelemetry,
    beaconState: BeaconState,
    liveHrBpm: Int?,
    onSearchQueryChange: (String) -> Unit,
    onSelectPlace: (GeocodedPlace) -> Unit,
    onUseMyLocation: () -> Unit,
    onToggleUnitSystem: () -> Unit,
    onCycleMapTheme: () -> Unit,
    onGoalModeChange: (LoopGoalMode) -> Unit,
    onApplyDistancePreset: (Double) -> Unit,
    onDistanceChange: (Double) -> Unit,
    onDistanceChangeFinished: () -> Unit,
    onApplyDurationPreset: (Int) -> Unit,
    onDurationChange: (Int) -> Unit,
    onDurationChangeFinished: () -> Unit,
    onPaceChange: (Int) -> Unit,
    onSurfaceChange: (SurfaceStyle) -> Unit,
    onSelectRouteOption: (Int) -> Unit,
    onRegenerateAiRoutes: () -> Unit,
    onToggleEditRouteMode: () -> Unit,
    onMapTapWaypoint: (LatLngPoint) -> Unit,
    onUndoWaypoint: () -> Unit,
    onClearWaypoints: () -> Unit,
    onSaveRoute: () -> Unit,
    onOpenSendToWatch: () -> Unit,
    onExportGpx: () -> Unit,
    onStartNav: (simulate: Boolean) -> Unit,
    onPauseResume: () -> Unit,
    onToggleMute: () -> Unit,
    onStopRun: () -> Unit,
    onToggleSafeGuardFromCockpit: () -> Unit,
    onDismissRunSummary: () -> Unit,
    onShareRunSummary: (CompletedRunSummary) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val systemDark = isSystemInDarkTheme()
    val isDarkMap = when (state.mapThemePreference) {
        MapThemePreference.AUTO -> systemDark
        MapThemePreference.DARK -> true
        MapThemePreference.LIGHT -> false
    }

    val unit = state.unitSystem
    val alternatePaths = state.routeOptions
        .filterIndexed { idx, _ -> idx != state.selectedRouteIndex }
        .map { it.path }

    // Post-Run Celebration Summary Modal with Visual PNG Story Share
    state.completedRunSummary?.let { summary ->
        PostRunSummaryDialog(
            summary = summary,
            unitSystem = unit,
            onShare = { onShareRunSummary(summary) },
            onDismiss = onDismissRunSummary
        )
    }

    // ---------------------------------------------------------
    // MODE A: Dedicated Full-Screen Active Run Cockpit
    // ---------------------------------------------------------
    if (telemetry.isNavigating) {
        val cockpitBottomPx = with(density) { 290.dp.roundToPx() }
        Box(modifier = Modifier.fillMaxSize()) {
            MapLibreMapView(
                center = state.origin,
                routePath = state.activeRoute?.path.orEmpty(),
                alternatePaths = emptyList(),
                breadcrumbPath = telemetry.breadcrumbs,
                runnerPoint = telemetry.currentPoint,
                customWaypoints = emptyList(),
                isDarkMap = isDarkMap,
                bottomPaddingPx = cockpitBottomPx,
                isEditRouteMode = false,
                modifier = Modifier.fillMaxSize()
            )

            // Top Turn-by-Turn Banner + In-Run SafeGuard Quick-Shield
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .align(Alignment.TopCenter),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (telemetry.isOffRoute) CrimsonSos else Obsidian900.copy(alpha = 0.94f),
                    shadowElevation = 10.dp,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(if (telemetry.isOffRoute) Color.White.copy(alpha = 0.22f) else Terracotta)
                        ) {
                            Icon(Icons.Default.Explore, contentDescription = null, tint = Color.White)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    telemetry.isRerouting -> "REROUTING BACK TO SAFE LOOP..."
                                    telemetry.isOffRoute -> "OFF ROUTE — AUTO-CONNECTING"
                                    else -> "NEXT MANEUVER"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (telemetry.isOffRoute) Color.White else Terracotta
                            )
                            Text(
                                text = telemetry.nextInstruction,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                maxLines = 2
                            )
                        }
                        if (telemetry.distanceToNextTurnMeters > 0) {
                            Text(
                                text = "${telemetry.distanceToNextTurnMeters.roundToInt()}m",
                                style = MaterialTheme.typography.titleLarge,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                        }
                    }
                }

                // In-Run SafeGuard Quick-Shield + Map Night Toggle Row
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (beaconState.isBeaconActive) {
                            EmeraldSafe.copy(alpha = 0.92f)
                        } else {
                            Obsidian900.copy(alpha = 0.88f)
                        },
                        shadowElevation = 6.dp,
                        modifier = Modifier.clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleSafeGuardFromCockpit()
                        }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                Icons.Default.Shield,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (beaconState.isBeaconActive) {
                                    "SafeGuard Live • ${beaconState.batteryPct}%"
                                } else {
                                    "Arm SafeGuard Beacon"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    MapThemePill(
                        preference = state.mapThemePreference,
                        isDarkMap = isDarkMap,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onCycleMapTheme()
                        }
                    )
                }
            }

            // Sunlight-Glanceable Bottom Cockpit HUD (46sp Hero Pace/Distance + Hold to Finish)
            ActiveRunCockpitHud(
                telemetry = telemetry,
                plannedDistanceMiles = state.activeRoute?.distanceMiles ?: state.targetDistanceMiles,
                unitSystem = unit,
                liveHrBpm = liveHrBpm,
                onPauseResume = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onPauseResume()
                },
                onToggleMute = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggleMute()
                },
                onStopRun = onStopRun,
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
            )
        }
        return
    }

    // ---------------------------------------------------------
    // MODE B: Full-Focus Reshape Studio
    // ---------------------------------------------------------
    if (state.isEditRouteMode) {
        Box(modifier = Modifier.fillMaxSize()) {
            MapLibreMapView(
                center = state.origin,
                routePath = state.activeRoute?.path.orEmpty(),
                alternatePaths = emptyList(),
                breadcrumbPath = emptyList(),
                runnerPoint = null,
                customWaypoints = state.customWaypoints,
                isDarkMap = isDarkMap,
                bottomPaddingPx = with(density) { 130.dp.roundToPx() },
                isEditRouteMode = true,
                onMapTap = { pt ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onMapTapWaypoint(pt)
                },
                modifier = Modifier.fillMaxSize()
            )

            ReshapeStudioTopHud(
                route = state.activeRoute,
                unitSystem = unit,
                pinCount = state.customWaypoints.size,
                isSnapping = state.isGeneratingRoute,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp)
                    .align(Alignment.TopCenter)
            )

            ReshapeStudioBottomDock(
                hasPins = state.customWaypoints.isNotEmpty(),
                onUndo = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onUndoWaypoint()
                },
                onReset = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onClearWaypoints()
                },
                onDone = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggleEditRouteMode()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 16.dp)
                    .align(Alignment.BottomCenter)
            )
        }
        return
    }

    // ---------------------------------------------------------
    // MODE C: Full-Bleed Spatial Map + 3-Detent BottomSheetScaffold
    // ---------------------------------------------------------
    val sheetState = rememberStandardBottomSheetState(
        initialValue = SheetValue.Expanded,
        skipHiddenState = true
    )
    val scaffoldState = rememberBottomSheetScaffoldState(bottomSheetState = sheetState)
    val peekHeight = 152.dp
    val mapBottomPadPx = with(density) {
        if (sheetState.targetValue == SheetValue.PartiallyExpanded) {
            175.dp.roundToPx()
        } else {
            340.dp.roundToPx()
        }
    }

    BottomSheetScaffold(
        scaffoldState = scaffoldState,
        sheetPeekHeight = peekHeight,
        sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        sheetContainerColor = MaterialTheme.colorScheme.surface,
        sheetTonalElevation = 4.dp,
        sheetShadowElevation = 14.dp,
        sheetDragHandle = { BottomSheetDefaults.DragHandle(color = Terracotta.copy(alpha = 0.45f)) },
        sheetContent = {
            RoutePlannerSheetContent(
                state = state,
                isCollapsedPeek = sheetState.currentValue == SheetValue.PartiallyExpanded &&
                    sheetState.targetValue == SheetValue.PartiallyExpanded,
                onGoalModeChange = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onGoalModeChange(it)
                },
                onApplyDistancePreset = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onApplyDistancePreset(it)
                },
                onDistanceChange = onDistanceChange,
                onDistanceChangeFinished = onDistanceChangeFinished,
                onApplyDurationPreset = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onApplyDurationPreset(it)
                },
                onDurationChange = onDurationChange,
                onDurationChangeFinished = onDurationChangeFinished,
                onPaceChange = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onPaceChange(it)
                },
                onSurfaceChange = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSurfaceChange(it)
                },
                onSelectRouteOption = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectRouteOption(it)
                },
                onRegenerateAiRoutes = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onRegenerateAiRoutes()
                },
                onSaveRoute = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSaveRoute()
                },
                onOpenSendToWatch = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onOpenSendToWatch()
                },
                onExportGpx = onExportGpx,
                onStartNav = onStartNav
            )
        }
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // 100% Full-Screen Edge-to-Edge Vector Map
            MapLibreMapView(
                center = state.origin,
                routePath = state.activeRoute?.path.orEmpty(),
                alternatePaths = alternatePaths,
                breadcrumbPath = emptyList(),
                runnerPoint = null,
                customWaypoints = state.customWaypoints,
                isDarkMap = isDarkMap,
                bottomPaddingPx = mapBottomPadPx,
                isEditRouteMode = false,
                modifier = Modifier.fillMaxSize()
            )

            // Top Glassmorphic Search Pill + Context Pills (Weather, MI/KM, Day/Night Map)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .align(Alignment.TopCenter)
            ) {
                GlassSearchPill(
                    query = state.searchQuery,
                    placeholder = state.locationName,
                    isSearching = state.isSearching,
                    onQueryChange = onSearchQueryChange
                )

                AnimatedVisibility(
                    visible = state.searchResults.isNotEmpty(),
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        shadowElevation = 10.dp,
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                    ) {
                        Column {
                            state.searchResults.take(4).forEach { place ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSelectPlace(place)
                                        }
                                        .padding(horizontal = 16.dp, vertical = 11.dp)
                                ) {
                                    Text(
                                        text = place.displayName,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = place.secondaryText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                // Weather + Unit Toggle + Map Day/Night Toggle Row
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 8.dp)
                ) {
                    state.weather?.let { weather ->
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.93f),
                            shadowElevation = 4.dp
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    Icons.Default.WbSunny,
                                    contentDescription = null,
                                    tint = AmberCaution,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = "${unit.formatTemperature(weather.tempF)} • ${weather.condition}",
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Obsidian900.copy(alpha = 0.90f),
                        shadowElevation = 4.dp,
                        modifier = Modifier.clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleUnitSystem()
                        }
                    ) {
                        Text(
                            text = if (unit == UnitSystem.IMPERIAL) "MI" else "KM",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                        )
                    }

                    MapThemePill(
                        preference = state.mapThemePreference,
                        isDarkMap = isDarkMap,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onCycleMapTheme()
                        }
                    )
                }
            }

            // Floating Map Action Controls (anchored cleanly above Peek height)
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(start = 12.dp, end = 12.dp, bottom = peekHeight + 12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Obsidian900.copy(alpha = 0.92f),
                    shadowElevation = 6.dp,
                    border = BorderStroke(1.dp, Terracotta.copy(alpha = 0.6f)),
                    modifier = Modifier.clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleEditRouteMode()
                    }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            Icons.Default.EditLocationAlt,
                            contentDescription = "Reshape on Map",
                            tint = Terracotta,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (state.customWaypoints.isNotEmpty()) {
                                "Edit Pins (${state.customWaypoints.size})"
                            } else {
                                "Reshape on Map"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                    }
                }

                FloatingActionButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onUseMyLocation()
                    },
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = Terracotta,
                    shape = CircleShape,
                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 6.dp),
                    modifier = Modifier.size(46.dp)
                ) {
                    if (state.isLocatingUser) {
                        CircularProgressIndicator(
                            color = Terracotta,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        Icon(
                            Icons.Default.MyLocation,
                            contentDescription = "My Location",
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassSearchPill(
    query: String,
    placeholder: String,
    isSearching: Boolean,
    onQueryChange: (String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        shadowElevation = 8.dp,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            Icon(
                Icons.Default.Search,
                contentDescription = "Search",
                tint = Terracotta,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(10.dp))
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier.weight(1f)
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(Terracotta),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (isSearching) {
                CircularProgressIndicator(
                    color = Terracotta,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(16.dp)
                )
            } else if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Clear",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MapThemePill(
    preference: MapThemePreference,
    isDarkMap: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = Obsidian900.copy(alpha = 0.90f),
        shadowElevation = 4.dp,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Icon(
                imageVector = if (isDarkMap) Icons.Default.DarkMode else Icons.Default.LightMode,
                contentDescription = "Map Style",
                tint = if (isDarkMap) AmberCaution else Color.White,
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = preference.label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun ActiveRunCockpitHud(
    telemetry: RunTelemetry,
    plannedDistanceMiles: Double,
    unitSystem: UnitSystem,
    liveHrBpm: Int?,
    onPauseResume: () -> Unit,
    onToggleMute: () -> Unit,
    onStopRun: () -> Unit,
    modifier: Modifier = Modifier
) {
    val loopProgress = if (plannedDistanceMiles > 0.05) {
        (telemetry.distanceMiles / plannedDistanceMiles).toFloat().coerceIn(0f, 1f)
    } else {
        0f
    }
    val hrZone = liveHrBpm?.let { HeartRateZoneCalculator.zoneForBpm(it) }

    Surface(
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = Obsidian950.copy(alpha = 0.96f),
        shadowElevation = 18.dp,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Loop Progress Bar + Status Row
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (telemetry.isPaused) "RUN PAUSED" else "LOOP PROGRESS • ${(loopProgress * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (telemetry.isPaused) AmberCaution else EmeraldSafe,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (hrZone != null) {
                            "♥ $liveHrBpm bpm • Z${hrZone.zoneNumber} ${hrZone.name}"
                        } else {
                            "${telemetry.caloriesBurned} kcal • ${if (telemetry.isSimulationMode) "SIM MODE" else "GPS LIVE"}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                }
                LinearProgressIndicator(
                    progress = { loopProgress },
                    color = EmeraldSafe,
                    trackColor = Color.White.copy(alpha = 0.14f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(50))
                )
            }

            // Massive 46sp Sunlight-Glanceable Hero Readouts (Distance & Current Pace)
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "DISTANCE (${unitSystem.distanceUnit.uppercase()})",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.62f)
                    )
                    Text(
                        text = unitSystem.formatDistanceValueOnly(telemetry.distanceMiles),
                        style = MaterialTheme.typography.displayLarge,
                        color = Color.White
                    )
                }
                Column(
                    horizontalAlignment = Alignment.End,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "PACE (${unitSystem.paceUnit})",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.62f)
                    )
                    Text(
                        text = unitSystem.formatPaceFromSecondsPerMile(telemetry.currentPaceSecondsPerMile),
                        style = MaterialTheme.typography.displayLarge,
                        color = Terracotta
                    )
                }
            }

            // Secondary Compact Readout Strip (Elapsed Time + Calories + HR)
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.06f))
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                CockpitMiniStat("TIME", GpsMathEngine.formatElapsedTime(telemetry.elapsedSeconds))
                CockpitMiniStat("ENERGY", "${telemetry.caloriesBurned} kcal")
                CockpitMiniStat("HEART RATE", liveHrBpm?.let { "$it bpm" } ?: "-- bpm")
            }

            // Sweaty-Thumb Safe Action Dock: Voice Mute + Pause/Resume + Hold-to-Finish
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = onToggleMute,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                    modifier = Modifier.height(52.dp)
                ) {
                    Icon(
                        if (telemetry.isVoiceMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = "Toggle Voice",
                        tint = Color.White
                    )
                }

                Button(
                    onClick = onPauseResume,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (telemetry.isPaused) EmeraldSafe else Terracotta
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                ) {
                    Icon(
                        if (telemetry.isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                        contentDescription = null,
                        tint = Color.White
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (telemetry.isPaused) "Resume" else "Pause",
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }

                HoldActionButton(
                    label = "Hold Finish",
                    holdingLabel = "Finishing...",
                    icon = Icons.Default.Stop,
                    containerColor = CrimsonSos,
                    onHoldComplete = onStopRun,
                    modifier = Modifier
                        .weight(1.05f)
                        .height(52.dp)
                )
            }
        }
    }
}

@Composable
private fun CockpitMiniStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.55f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RoutePlannerSheetContent(
    state: PacePlotUiState,
    isCollapsedPeek: Boolean,
    onGoalModeChange: (LoopGoalMode) -> Unit,
    onApplyDistancePreset: (Double) -> Unit,
    onDistanceChange: (Double) -> Unit,
    onDistanceChangeFinished: () -> Unit,
    onApplyDurationPreset: (Int) -> Unit,
    onDurationChange: (Int) -> Unit,
    onDurationChangeFinished: () -> Unit,
    onPaceChange: (Int) -> Unit,
    onSurfaceChange: (SurfaceStyle) -> Unit,
    onSelectRouteOption: (Int) -> Unit,
    onRegenerateAiRoutes: () -> Unit,
    onSaveRoute: () -> Unit,
    onOpenSendToWatch: () -> Unit,
    onExportGpx: () -> Unit,
    onStartNav: (simulate: Boolean) -> Unit
) {
    val route = state.activeRoute
    val unit = state.unitSystem

    // Compact Peek Bar when runner drags sheet down to explore full-screen map
    if (isCollapsedPeek) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = route?.title ?: "Generating Safe Loop...",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = route?.let {
                        "${unit.formatDistance(it.distanceMiles)} • ~${it.estimatedMinutes}m • Safety ${it.safety.grade}"
                    } ?: "Pull up for AI route options",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(10.dp))
            Button(
                onClick = { onStartNav(false) },
                enabled = route != null,
                colors = ButtonDefaults.buttonColors(containerColor = Terracotta),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.height(46.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.DirectionsRun, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Start", fontWeight = FontWeight.Bold)
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (state.isGeneratingRoute) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                color = Terracotta
            )
        }

        // Section Header: AI Curated Loops + Refresh AI Pill
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = Terracotta,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (state.customWaypoints.isNotEmpty()) "Custom Reshaped Route" else "AI Safe Loops",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.clickable(enabled = !state.isGeneratingRoute) { onRegenerateAiRoutes() }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    if (state.isGeneratingRoute) {
                        CircularProgressIndicator(
                            color = Terracotta,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(13.dp)
                        )
                    } else {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = null,
                            tint = Terracotta,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = if (state.isGeneratingRoute) "Generating..." else "Refresh AI",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (state.isGeneratingRoute) Terracotta else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Horizontal Carousel of 3 AI-Generated Route Cards
        if (state.routeOptions.isNotEmpty() && state.customWaypoints.isEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                itemsIndexed(state.routeOptions) { idx, option ->
                    AiRouteOptionCard(
                        route = option,
                        unitSystem = unit,
                        isSelected = idx == state.selectedRouteIndex,
                        onClick = { onSelectRouteOption(idx) }
                    )
                }
            }
        } else if (route != null) {
            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                AiRouteOptionCard(
                    route = route,
                    unitSystem = unit,
                    isSelected = true,
                    onClick = {},
                    fullWidth = true
                )
            }
        }

        // Primary Start Voice Nav CTA + Compact Sim / Save / Watch / GPX Actions (Placed high for instant thumb reach!)
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            Button(
                onClick = { onStartNav(false) },
                enabled = route != null,
                colors = ButtonDefaults.buttonColors(containerColor = Terracotta),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 10.dp),
                modifier = Modifier
                    .weight(1.5f)
                    .height(50.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.DirectionsRun, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(5.dp))
                Text("Start Voice Nav", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
                onClick = { onStartNav(true) },
                enabled = route != null,
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 10.dp),
                modifier = Modifier.height(50.dp)
            ) {
                Text("Sim", maxLines = 1)
            }
            OutlinedButton(
                onClick = onSaveRoute,
                enabled = route != null,
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 9.dp),
                modifier = Modifier.height(50.dp)
            ) {
                Icon(Icons.Default.BookmarkAdd, contentDescription = "Save Route", modifier = Modifier.size(18.dp))
            }
            OutlinedButton(
                onClick = onOpenSendToWatch,
                enabled = route != null,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, EmeraldSafe.copy(alpha = 0.55f)),
                contentPadding = PaddingValues(horizontal = 9.dp),
                modifier = Modifier.height(50.dp)
            ) {
                Icon(
                    Icons.Default.Watch,
                    contentDescription = "Send to Watch",
                    tint = EmeraldSafe,
                    modifier = Modifier.size(18.dp)
                )
            }
            OutlinedButton(
                onClick = onExportGpx,
                enabled = route != null,
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 9.dp),
                modifier = Modifier.height(50.dp)
            ) {
                Icon(Icons.Default.Share, contentDescription = "Export GPX", modifier = Modifier.size(18.dp))
            }
        }

        // Goal Mode Segmented Switcher + 1-Tap Preset Chips + Fine Slider
        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    LoopGoalMode.entries.forEach { mode ->
                        val active = state.loopGoalMode == mode
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) Terracotta else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onGoalModeChange(mode) }
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(vertical = 8.dp)
                            ) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            if (state.loopGoalMode == LoopGoalMode.DISTANCE) {
                // 1-Tap Race & Loop Distance Quick-Chips
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val presets = if (unit == UnitSystem.METRIC) {
                        listOf(1.86 to "3K", 3.11 to "5K", 4.97 to "8K", 6.21 to "10K", 13.11 to "Half")
                    } else {
                        listOf(2.0 to "2 mi", 3.1 to "5K", 5.0 to "5 mi", 6.2 to "10K", 13.1 to "Half")
                    }
                    presets.forEach { (miles, label) ->
                        val selected = kotlin.math.abs(state.targetDistanceMiles - miles) < 0.15
                        FilterChip(
                            selected = selected,
                            onClick = { onApplyDistancePreset(miles) },
                            label = { Text(label, maxLines = 1) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Column {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Fine-Tune Distance", style = MaterialTheme.typography.labelLarge)
                        Text(
                            text = unit.formatDistance(state.targetDistanceMiles, decimals = 1),
                            style = MaterialTheme.typography.labelLarge,
                            fontFamily = FontFamily.Monospace,
                            color = Terracotta,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Slider(
                        value = state.targetDistanceMiles.toFloat(),
                        onValueChange = { onDistanceChange(it.toDouble()) },
                        onValueChangeFinished = onDistanceChangeFinished,
                        valueRange = 1.0f..15.0f
                    )
                }
            } else {
                // 1-Tap Duration Quick-Chips
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    listOf(20, 30, 45, 60, 90).forEach { mins ->
                        FilterChip(
                            selected = state.targetDurationMinutes == mins,
                            onClick = { onApplyDurationPreset(mins) },
                            label = { Text("${mins}m", maxLines = 1) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Target Run Time", style = MaterialTheme.typography.labelLarge)
                        Text(
                            text = "${state.targetDurationMinutes} min (~${unit.formatDistance(state.targetDistanceMiles, decimals = 1)})",
                            style = MaterialTheme.typography.labelLarge,
                            fontFamily = FontFamily.Monospace,
                            color = Terracotta,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Slider(
                        value = state.targetDurationMinutes.toFloat(),
                        onValueChange = { onDurationChange(it.roundToInt()) },
                        onValueChangeFinished = onDurationChangeFinished,
                        valueRange = 10f..120f
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(450, 510, 570, 630, 720).forEach { sec ->
                            val label = unit.formatPaceFromSecondsPerMile(sec) + unit.paceUnit
                            FilterChip(
                                selected = state.targetPaceSeconds == sec,
                                onClick = { onPaceChange(sec) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }

            // Surface Style Chips
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SurfaceStyle.entries.forEach { style ->
                    FilterChip(
                        selected = state.surfaceStyle == style,
                        onClick = { onSurfaceChange(style) },
                        label = { Text(style.label) }
                    )
                }
            }
        }
    }
}

@Composable
private fun PostRunSummaryDialog(
    summary: CompletedRunSummary,
    unitSystem: UnitSystem,
    onShare: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(EmeraldSafe.copy(alpha = 0.18f))
                    ) {
                        Icon(
                            Icons.Default.EmojiEvents,
                            contentDescription = null,
                            tint = EmeraldSafe,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Run Complete!",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = summary.routeTitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    MetricTile(
                        label = "DISTANCE",
                        value = unitSystem.formatDistanceValueOnly(summary.distanceMiles),
                        unit = unitSystem.distanceUnit,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "TIME",
                        value = GpsMathEngine.formatElapsedTime(summary.durationSeconds),
                        unit = "total",
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "AVG PACE",
                        value = unitSystem.formatPaceFromSecondsPerMile(summary.avgPaceSecondsPerMile),
                        unit = unitSystem.paceUnit,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    MetricTile(
                        label = "CALORIES",
                        value = summary.calories.toString(),
                        unit = "kcal",
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "AVG HR",
                        value = summary.avgHeartRate.toString(),
                        unit = "bpm",
                        modifier = Modifier.weight(1f)
                    )
                }

                if (summary.newlyUnlockedBadges.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Terracotta.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, Terracotta.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "NEW BADGE${if (summary.newlyUnlockedBadges.size > 1) "S" else ""} UNLOCKED!",
                                style = MaterialTheme.typography.labelSmall,
                                color = Terracotta,
                                fontWeight = FontWeight.Bold
                            )
                            summary.newlyUnlockedBadges.forEach { badge ->
                                Text(
                                    text = "★ ${badge.title} — ${badge.subtitle}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = onShare,
                        colors = ButtonDefaults.buttonColors(containerColor = Obsidian900),
                        modifier = Modifier.weight(1.2f)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share Story Card", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = Terracotta),
                        modifier = Modifier.weight(0.9f)
                    ) {
                        Text("Done", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReshapeStudioTopHud(
    route: PlannedRoute?,
    unitSystem: UnitSystem,
    pinCount: Int,
    isSnapping: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Obsidian900.copy(alpha = 0.94f),
        shadowElevation = 10.dp,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.EditLocationAlt,
                        contentDescription = null,
                        tint = AmberCaution,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Reshape Studio",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (isSnapping) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            color = Terracotta,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Snapping...", style = MaterialTheme.typography.labelSmall, color = Terracotta)
                    }
                } else if (route != null) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${unitSystem.formatDistance(route.distanceMiles)} • ${route.estimatedMinutes}m",
                            style = MaterialTheme.typography.labelLarge,
                            fontFamily = FontFamily.Monospace,
                            color = Color.White
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = EmeraldSafe.copy(alpha = 0.2f)
                        ) {
                            Text(
                                text = "${route.safety.grade} ${route.safety.score}",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldSafe,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
            Text(
                text = if (pinCount == 0) {
                    "Tap any street, park, or trail on the map to pull your loop there."
                } else {
                    "$pinCount custom pin${if (pinCount == 1) "" else "s"} active • Tap a pin to remove, or tap elsewhere to extend."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.78f)
            )
        }
    }
}

@Composable
private fun ReshapeStudioBottomDock(
    hasPins: Boolean,
    onUndo: () -> Unit,
    onReset: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Obsidian900.copy(alpha = 0.94f),
        shadowElevation = 10.dp,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            OutlinedButton(
                onClick = onUndo,
                enabled = hasPins,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Undo", color = if (hasPins) Color.White else Color.White.copy(alpha = 0.4f))
            }
            OutlinedButton(
                onClick = onReset,
                enabled = hasPins,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    Icons.Default.DeleteSweep,
                    contentDescription = null,
                    tint = if (hasPins) CrimsonSos else Color.White.copy(alpha = 0.4f),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text("Reset", color = if (hasPins) Color.White else Color.White.copy(alpha = 0.4f))
            }
            Button(
                onClick = onDone,
                colors = ButtonDefaults.buttonColors(containerColor = Terracotta),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                modifier = Modifier.weight(1.2f)
            ) {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Done", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun AiRouteOptionCard(
    route: PlannedRoute,
    unitSystem: UnitSystem,
    isSelected: Boolean,
    onClick: () -> Unit,
    fullWidth: Boolean = false
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.surface
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
            }
        ),
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) Terracotta else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isSelected) 4.dp else 0.dp),
        modifier = if (fullWidth) Modifier.fillMaxWidth() else Modifier.width(258.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isSelected) Terracotta.copy(alpha = 0.14f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = route.aiTag,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) Terracotta else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = EmeraldSafe.copy(alpha = 0.16f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Icon(
                            Icons.Default.Shield,
                            contentDescription = null,
                            tint = EmeraldSafe,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = "${route.safety.grade} ${route.safety.score}",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldSafe,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Text(
                text = route.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = unitSystem.formatDistance(route.distanceMiles),
                    style = MaterialTheme.typography.labelLarge,
                    fontFamily = FontFamily.Monospace,
                    color = Terracotta,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "~${route.estimatedMinutes} min",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = unitSystem.formatElevation(route.elevationGainFeet),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SafetyMicroPill("Sidewalks ${route.safety.sidewalkCoveragePct}%")
                SafetyMicroPill("Lit ${route.safety.litCoveragePct}%")
            }
        }
    }
}

@Composable
private fun SafetyMicroPill(text: String) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    unit: String,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp, horizontal = 6.dp)
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.ExtraBold
            )
            Text(unit, style = MaterialTheme.typography.labelSmall, color = Terracotta)
        }
    }
}
