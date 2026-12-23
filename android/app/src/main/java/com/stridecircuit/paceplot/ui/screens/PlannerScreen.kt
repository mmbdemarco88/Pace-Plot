package com.stridecircuit.paceplot.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.EditLocationAlt
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.stridecircuit.paceplot.domain.CompletedRunSummary
import com.stridecircuit.paceplot.domain.GeocodedPlace
import com.stridecircuit.paceplot.domain.GpsMathEngine
import com.stridecircuit.paceplot.domain.LatLngPoint
import com.stridecircuit.paceplot.domain.LoopGoalMode
import com.stridecircuit.paceplot.domain.PlannedRoute
import com.stridecircuit.paceplot.domain.RunTelemetry
import com.stridecircuit.paceplot.domain.SurfaceStyle
import com.stridecircuit.paceplot.domain.UnitSystem
import com.stridecircuit.paceplot.ui.PacePlotUiState
import com.stridecircuit.paceplot.ui.components.MapLibreMapView
import com.stridecircuit.paceplot.ui.theme.AmberCaution
import com.stridecircuit.paceplot.ui.theme.CrimsonSos
import com.stridecircuit.paceplot.ui.theme.EmeraldSafe
import com.stridecircuit.paceplot.ui.theme.Obsidian900
import com.stridecircuit.paceplot.ui.theme.Terracotta
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlannerScreen(
    state: PacePlotUiState,
    telemetry: RunTelemetry,
    liveHrBpm: Int?,
    onSearchQueryChange: (String) -> Unit,
    onSelectPlace: (GeocodedPlace) -> Unit,
    onUseMyLocation: () -> Unit,
    onToggleUnitSystem: () -> Unit,
    onGoalModeChange: (LoopGoalMode) -> Unit,
    onDistanceChange: (Double) -> Unit,
    onDistanceChangeFinished: () -> Unit,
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
    onExportGpx: () -> Unit,
    onStartNav: (simulate: Boolean) -> Unit,
    onPauseResume: () -> Unit,
    onToggleMute: () -> Unit,
    onStopRun: () -> Unit,
    onDismissRunSummary: () -> Unit,
    onShareRunSummary: (CompletedRunSummary) -> Unit
) {
    val unit = state.unitSystem
    val alternatePaths = state.routeOptions
        .filterIndexed { idx, _ -> idx != state.selectedRouteIndex }
        .map { it.path }

    val mapWeight = when {
        telemetry.isNavigating -> 0.56f
        state.isEditRouteMode -> 0.78f
        else -> 0.44f
    }

    // Post-Run Celebration Summary Modal
    state.completedRunSummary?.let { summary ->
        PostRunSummaryDialog(
            summary = summary,
            unitSystem = unit,
            onShare = { onShareRunSummary(summary) },
            onDismiss = onDismissRunSummary
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .animateContentSize()
    ) {
        // Interactive Map Canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(mapWeight)
        ) {
            MapLibreMapView(
                center = state.origin,
                routePath = state.activeRoute?.path.orEmpty(),
                alternatePaths = alternatePaths,
                breadcrumbPath = if (telemetry.isNavigating) telemetry.breadcrumbs else emptyList(),
                runnerPoint = if (telemetry.isNavigating) telemetry.currentPoint else null,
                customWaypoints = state.customWaypoints,
                isEditRouteMode = state.isEditRouteMode && !telemetry.isNavigating,
                onMapTap = onMapTapWaypoint,
                modifier = Modifier.fillMaxSize()
            )

            // 1. Active Turn-by-Turn Navigation Banner
            if (telemetry.isNavigating) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (telemetry.isOffRoute) CrimsonSos else MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp)
                        .align(Alignment.TopCenter)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(if (telemetry.isOffRoute) Color.White.copy(alpha = 0.2f) else Terracotta)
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
                                color = if (telemetry.isOffRoute) Color.White else MaterialTheme.colorScheme.onSurface,
                                maxLines = 2
                            )
                        }
                        if (telemetry.distanceToNextTurnMeters > 0) {
                            Text(
                                text = "${telemetry.distanceToNextTurnMeters.roundToInt()}m",
                                style = MaterialTheme.typography.titleLarge,
                                fontFamily = FontFamily.Monospace,
                                color = if (telemetry.isOffRoute) Color.White else Terracotta
                            )
                        }
                    }
                }
            }
            // 2. Pro Full-Focus Reshape Studio HUD
            else if (state.isEditRouteMode) {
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
                    onUndo = onUndoWaypoint,
                    onReset = onClearWaypoints,
                    onDone = onToggleEditRouteMode,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp)
                        .align(Alignment.BottomCenter)
                )
            }
            // 3. Normal Planner Overlays: Search + Weather + Unit Toggle + Reshape Pill + My Location FAB
            else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        shadowElevation = 6.dp,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = state.searchQuery,
                            onValueChange = onSearchQueryChange,
                            placeholder = {
                                Text(
                                    state.locationName,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
                            trailingIcon = {
                                if (state.searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { onSearchQueryChange("") }) {
                                        Icon(Icons.Default.Close, contentDescription = "Clear")
                                    }
                                } else {
                                    IconButton(onClick = onUseMyLocation) {
                                        if (state.isLocatingUser) {
                                            CircularProgressIndicator(
                                                color = Terracotta,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        } else {
                                            Icon(
                                                Icons.Default.MyLocation,
                                                contentDescription = "Use My Location",
                                                tint = Terracotta
                                            )
                                        }
                                    }
                                }
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    if (state.searchResults.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            shadowElevation = 8.dp,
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
                                            .clickable { onSelectPlace(place) }
                                            .padding(horizontal = 14.dp, vertical = 10.dp)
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

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 8.dp)
                    ) {
                        state.weather?.let { weather ->
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                                shadowElevation = 4.dp
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Icon(
                                        Icons.Default.WbSunny,
                                        contentDescription = null,
                                        tint = AmberCaution,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "${unit.formatTemperature(weather.tempF)} • ${weather.condition} • ${weather.rainProbPct}% rain",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }

                        // Instant mi / km Unit Toggle Pill
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Obsidian900.copy(alpha = 0.90f),
                            shadowElevation = 4.dp,
                            modifier = Modifier.clickable { onToggleUnitSystem() }
                        ) {
                            Text(
                                text = if (unit == UnitSystem.IMPERIAL) "MI ⇄ KM" else "KM ⇄ MI",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                // Bottom-left: Sleek Reshape Route Studio entry pill
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Obsidian900.copy(alpha = 0.92f),
                    shadowElevation = 6.dp,
                    border = BorderStroke(1.dp, Terracotta.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 12.dp, bottom = 12.dp)
                        .clickable { onToggleEditRouteMode() }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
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

                // Bottom-right: Floating My Location FAB
                FloatingActionButton(
                    onClick = onUseMyLocation,
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = Terracotta,
                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 6.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 12.dp, bottom = 12.dp)
                        .size(46.dp)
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

        // Bottom Sheet Container
        Surface(
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            tonalElevation = 3.dp,
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f - mapWeight)
        ) {
            when {
                telemetry.isNavigating -> ActiveRunHud(
                    telemetry = telemetry,
                    unitSystem = unit,
                    liveHrBpm = liveHrBpm,
                    onPauseResume = onPauseResume,
                    onToggleMute = onToggleMute,
                    onStopRun = onStopRun
                )

                state.isEditRouteMode -> ReshapeSummaryStrip(
                    route = state.activeRoute,
                    pinCount = state.customWaypoints.size,
                    onSaveRoute = onSaveRoute,
                    onStartNav = {
                        onToggleEditRouteMode()
                        onStartNav(false)
                    }
                )

                else -> RoutePlannerControls(
                    state = state,
                    onGoalModeChange = onGoalModeChange,
                    onDistanceChange = onDistanceChange,
                    onDistanceChangeFinished = onDistanceChangeFinished,
                    onDurationChange = onDurationChange,
                    onDurationChangeFinished = onDurationChangeFinished,
                    onPaceChange = onPaceChange,
                    onSurfaceChange = onSurfaceChange,
                    onSelectRouteOption = onSelectRouteOption,
                    onRegenerateAiRoutes = onRegenerateAiRoutes,
                    onSaveRoute = onSaveRoute,
                    onExportGpx = onExportGpx,
                    onStartNav = onStartNav
                )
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
                    OutlinedButton(
                        onClick = onShare,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share")
                    }
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = Terracotta),
                        modifier = Modifier.weight(1.2f)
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
private fun ReshapeSummaryStrip(
    route: PlannedRoute?,
    pinCount: Int,
    onSaveRoute: () -> Unit,
    onStartNav: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = route?.title ?: "Custom Loop",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = route?.let {
                    "Sidewalks ${it.safety.sidewalkCoveragePct}% • Lit ${it.safety.litCoveragePct}% • $pinCount pin${if (pinCount == 1) "" else "s"}"
                } ?: "Tap map to customize route",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onSaveRoute) {
                Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            Button(
                onClick = onStartNav,
                colors = ButtonDefaults.buttonColors(containerColor = Terracotta)
            ) {
                Icon(Icons.AutoMirrored.Filled.DirectionsRun, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Run")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RoutePlannerControls(
    state: PacePlotUiState,
    onGoalModeChange: (LoopGoalMode) -> Unit,
    onDistanceChange: (Double) -> Unit,
    onDistanceChangeFinished: () -> Unit,
    onDurationChange: (Int) -> Unit,
    onDurationChangeFinished: () -> Unit,
    onPaceChange: (Int) -> Unit,
    onSurfaceChange: (SurfaceStyle) -> Unit,
    onSelectRouteOption: (Int) -> Unit,
    onRegenerateAiRoutes: () -> Unit,
    onSaveRoute: () -> Unit,
    onExportGpx: () -> Unit,
    onStartNav: (simulate: Boolean) -> Unit
) {
    val route = state.activeRoute
    val unit = state.unitSystem
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 14.dp),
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

        // Section Header: AI Curated Loops + Regenerate Action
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

        // Horizontal Carousel of AI-Generated Route Cards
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

        // Goal Mode Segmented Switcher (By Distance / By Time)
        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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

            // Distance Slider OR Time Slider + Pace Selector
            if (state.loopGoalMode == LoopGoalMode.DISTANCE) {
                Column {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Target Distance", style = MaterialTheme.typography.labelLarge)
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

            // Primary Start Voice Nav CTA + Compact Sim / Save / GPX Actions
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = { onStartNav(false) },
                    enabled = route != null,
                    colors = ButtonDefaults.buttonColors(containerColor = Terracotta),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1.6f)
                        .height(50.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.DirectionsRun, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Start Voice Nav", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = { onStartNav(true) },
                    enabled = route != null,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier.height(50.dp)
                ) {
                    Text("Sim", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onSaveRoute,
                    enabled = route != null,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier.height(50.dp)
                ) {
                    Icon(Icons.Default.BookmarkAdd, contentDescription = "Save Route", modifier = Modifier.size(18.dp))
                }
                OutlinedButton(
                    onClick = onExportGpx,
                    enabled = route != null,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier.height(50.dp)
                ) {
                    Icon(Icons.Default.Share, contentDescription = "Export GPX", modifier = Modifier.size(18.dp))
                }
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

            // Compact Safety Breakdown Strip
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
private fun ActiveRunHud(
    telemetry: RunTelemetry,
    unitSystem: UnitSystem,
    liveHrBpm: Int?,
    onPauseResume: () -> Unit,
    onToggleMute: () -> Unit,
    onStopRun: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            MetricTile(
                label = "DISTANCE",
                value = unitSystem.formatDistanceValueOnly(telemetry.distanceMiles),
                unit = unitSystem.distanceUnit,
                modifier = Modifier.weight(1f)
            )
            MetricTile(
                label = "PACE",
                value = unitSystem.formatPaceFromSecondsPerMile(telemetry.currentPaceSecondsPerMile),
                unit = unitSystem.paceUnit,
                modifier = Modifier.weight(1f)
            )
            MetricTile(
                label = "TIME",
                value = GpsMathEngine.formatElapsedTime(telemetry.elapsedSeconds),
                unit = if (telemetry.isSimulationMode) "SIM" else "LIVE",
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            MetricTile(
                label = "HEART RATE",
                value = liveHrBpm?.toString() ?: "--",
                unit = "bpm",
                modifier = Modifier.weight(1f)
            )
            MetricTile(
                label = "CALORIES",
                value = telemetry.caloriesBurned.toString(),
                unit = "kcal",
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedButton(
                onClick = onToggleMute,
                modifier = Modifier.height(50.dp)
            ) {
                Icon(
                    if (telemetry.isVoiceMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = "Toggle Voice"
                )
            }
            Button(
                onClick = onPauseResume,
                colors = ButtonDefaults.buttonColors(containerColor = Terracotta),
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
            ) {
                Icon(
                    if (telemetry.isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                    contentDescription = null
                )
                Spacer(Modifier.width(6.dp))
                Text(if (telemetry.isPaused) "Resume" else "Pause", fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = onStopRun,
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonSos),
                modifier = Modifier.height(50.dp)
            ) {
                Icon(Icons.Default.Stop, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("Finish")
            }
        }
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
