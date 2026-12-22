package com.stridecircuit.paceplot.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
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
import com.stridecircuit.paceplot.domain.GeocodedPlace
import com.stridecircuit.paceplot.domain.GpsMathEngine
import com.stridecircuit.paceplot.domain.RunTelemetry
import com.stridecircuit.paceplot.domain.SurfaceStyle
import com.stridecircuit.paceplot.ui.PacePlotUiState
import com.stridecircuit.paceplot.ui.components.MapLibreMapView
import com.stridecircuit.paceplot.ui.theme.AmberCaution
import com.stridecircuit.paceplot.ui.theme.CrimsonSos
import com.stridecircuit.paceplot.ui.theme.EmeraldSafe
import com.stridecircuit.paceplot.ui.theme.Terracotta
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlannerScreen(
    state: PacePlotUiState,
    telemetry: RunTelemetry,
    liveHrBpm: Int?,
    onSearchQueryChange: (String) -> Unit,
    onSelectPlace: (GeocodedPlace) -> Unit,
    onDistanceChange: (Double) -> Unit,
    onDistanceChangeFinished: () -> Unit,
    onSurfaceChange: (SurfaceStyle) -> Unit,
    onCycleVariant: () -> Unit,
    onSaveRoute: () -> Unit,
    onExportGpx: () -> Unit,
    onStartNav: (simulate: Boolean) -> Unit,
    onPauseResume: () -> Unit,
    onToggleMute: () -> Unit,
    onStopRun: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        // Top Map Container with floating search bar & weather pill
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(if (telemetry.isNavigating) 0.56f else 0.46f)
        ) {
            MapLibreMapView(
                center = state.origin,
                routePath = state.activeRoute?.path.orEmpty(),
                runnerPoint = if (telemetry.isNavigating) telemetry.currentPoint else null,
                modifier = Modifier.fillMaxSize()
            )

            // Floating Search + Weather overlay when planning
            if (!telemetry.isNavigating) {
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

                    state.weather?.let { weather ->
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                            shadowElevation = 4.dp,
                            modifier = Modifier.padding(top = 8.dp)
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
                                    text = "${weather.tempF}°F • ${weather.condition} • ${weather.rainProbPct}% rain",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            } else {
                // Active Turn-by-Turn Banner overlay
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
                            Icon(
                                Icons.Default.Explore,
                                contentDescription = null,
                                tint = Color.White
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (telemetry.isOffRoute) "OFF ROUTE — RETURN TO LOOP" else "NEXT MANEUVER",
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
        }

        // Bottom Panel: Active Run HUD vs Route Planner Controls
        Surface(
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            tonalElevation = 3.dp,
            shadowElevation = 10.dp,
            modifier = Modifier
                .fillMaxWidth()
                .weight(if (telemetry.isNavigating) 0.44f else 0.54f)
        ) {
            if (telemetry.isNavigating) {
                ActiveRunHud(
                    telemetry = telemetry,
                    liveHrBpm = liveHrBpm,
                    onPauseResume = onPauseResume,
                    onToggleMute = onToggleMute,
                    onStopRun = onStopRun
                )
            } else {
                RoutePlannerControls(
                    state = state,
                    onDistanceChange = onDistanceChange,
                    onDistanceChangeFinished = onDistanceChangeFinished,
                    onSurfaceChange = onSurfaceChange,
                    onCycleVariant = onCycleVariant,
                    onSaveRoute = onSaveRoute,
                    onExportGpx = onExportGpx,
                    onStartNav = onStartNav
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RoutePlannerControls(
    state: PacePlotUiState,
    onDistanceChange: (Double) -> Unit,
    onDistanceChangeFinished: () -> Unit,
    onSurfaceChange: (SurfaceStyle) -> Unit,
    onCycleVariant: () -> Unit,
    onSaveRoute: () -> Unit,
    onExportGpx: () -> Unit,
    onStartNav: (simulate: Boolean) -> Unit
) {
    val route = state.activeRoute
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (state.isGeneratingRoute) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = Terracotta)
        }

        // Header + Safety Grade Badge
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = route?.title ?: "Generating Safe Loop...",
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = route?.let {
                        String.format(
                            Locale.US,
                            "%.2f mi • ~%d min • +%d ft • %s",
                            it.distanceMiles,
                            it.estimatedMinutes,
                            it.elevationGainFeet,
                            it.safety.trafficSeparationLabel
                        )
                    } ?: "Calculating pedestrian-safe OSM loop...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            route?.let {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = EmeraldSafe.copy(alpha = 0.16f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            Icons.Default.Shield,
                            contentDescription = null,
                            tint = EmeraldSafe,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "${it.safety.grade} ${it.safety.score}",
                            style = MaterialTheme.typography.labelLarge,
                            color = EmeraldSafe,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Target Distance Slider
        Column {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Target Loop Distance", style = MaterialTheme.typography.labelLarge)
                Text(
                    text = String.format(Locale.US, "%.1f mi", state.targetDistanceMiles),
                    style = MaterialTheme.typography.labelLarge,
                    fontFamily = FontFamily.Monospace,
                    color = Terracotta
                )
            }
            Slider(
                value = state.targetDistanceMiles.toFloat(),
                onValueChange = { onDistanceChange(it.toDouble()) },
                onValueChangeFinished = onDistanceChangeFinished,
                valueRange = 1.0f..15.0f
            )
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

        // Secondary actions row: New Loop Variant, Save, GPX Export
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedButton(
                onClick = onCycleVariant,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Loop #${(state.variantIndex + 1)}", maxLines = 1)
            }
            OutlinedButton(
                onClick = onSaveRoute,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Save", maxLines = 1)
            }
            OutlinedButton(
                onClick = onExportGpx,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("GPX", maxLines = 1)
            }
        }

        // Primary Start Voice Nav CTA + Demo Simulation CTA
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Button(
                onClick = { onStartNav(false) },
                enabled = route != null,
                colors = ButtonDefaults.buttonColors(containerColor = Terracotta),
                modifier = Modifier
                    .weight(1.4f)
                    .height(50.dp)
            ) {
                Icon(Icons.Default.DirectionsRun, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Start Voice Nav", fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = { onStartNav(true) },
                enabled = route != null,
                modifier = Modifier
                    .weight(0.8f)
                    .height(50.dp)
            ) {
                Text("Sim Run", maxLines = 1)
            }
        }
    }
}

@Composable
private fun ActiveRunHud(
    telemetry: RunTelemetry,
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
                value = String.format(Locale.US, "%.2f", telemetry.distanceMiles),
                unit = "mi",
                modifier = Modifier.weight(1f)
            )
            MetricTile(
                label = "PACE",
                value = telemetry.currentPaceFormatted,
                unit = "/mi",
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
                    if (telemetry.isVoiceMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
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
