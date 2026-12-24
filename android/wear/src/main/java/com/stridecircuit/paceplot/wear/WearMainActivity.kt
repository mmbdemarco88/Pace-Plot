package com.stridecircuit.paceplot.wear

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.ButtonDefaults
import androidx.wear.compose.material.Card
import androidx.wear.compose.material.CardDefaults
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.Colors
import androidx.wear.compose.material.CompactChip
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.PositionIndicator
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.TimeText
import androidx.wear.compose.material.Vignette
import androidx.wear.compose.material.VignettePosition
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

private val WearObsidian = Color(0xFF0B0F17)
private val WearSurface = Color(0xFF151C2A)
private val WearTerracotta = Color(0xFFC2571A)
private val WearEmerald = Color(0xFF10B981)
private val WearCrimson = Color(0xFFEF4444)
private val WearMuted = Color(0xFF9CA3AF)

private val PacePlotWearColors = Colors(
    primary = WearTerracotta,
    primaryVariant = Color(0xFF9A3E0E),
    secondary = WearEmerald,
    secondaryVariant = Color(0xFF059669),
    background = WearObsidian,
    surface = WearSurface,
    error = WearCrimson,
    onPrimary = Color.White,
    onSecondary = WearObsidian,
    onBackground = Color.White,
    onSurface = Color.White,
    onSurfaceVariant = WearMuted,
    onError = Color.White
)

class WearMainActivity : ComponentActivity() {

    private val activityScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var bridgeClient: WearBridgeClient
    private lateinit var hrStreamer: WristHeartRateStreamer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        bridgeClient = WearBridgeClient(this)
        hrStreamer = WristHeartRateStreamer(this) { bpm ->
            activityScope.launch {
                bridgeClient.sendHeartRate(bpm)
            }
        }

        setContent {
            MaterialTheme(colors = PacePlotWearColors) {
                PacePlotWearApp(
                    bridgeClient = bridgeClient,
                    hrStreamer = hrStreamer
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        bridgeClient.start()
        activityScope.launch {
            bridgeClient.refreshPhoneAndCachedRoute()
        }
        if (hrStreamer.hasBodySensorsPermission()) {
            hrStreamer.start()
        }
    }

    override fun onPause() {
        hrStreamer.stop()
        bridgeClient.stop()
        super.onPause()
    }

    override fun onDestroy() {
        hrStreamer.stop()
        bridgeClient.stop()
        activityScope.cancel()
        super.onDestroy()
    }
}

@Composable
private fun PacePlotWearApp(
    bridgeClient: WearBridgeClient,
    hrStreamer: WristHeartRateStreamer
) {
    val listState = rememberScalingLazyListState()
    val scope = rememberCoroutineScope()
    val bridgeState by bridgeClient.state.collectAsStateWithLifecycle()
    val hrState by hrStreamer.state.collectAsStateWithLifecycle()

    val bodySensorLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            hrStreamer.start()
        }
    }

    LaunchedEffect(Unit) {
        if (!hrStreamer.hasBodySensorsPermission()) {
            bodySensorLauncher.launch(Manifest.permission.BODY_SENSORS)
        } else {
            hrStreamer.start()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            hrStreamer.stop()
        }
    }

    val liveTelemetry = bridgeState.liveTelemetry
    val syncedRoute = bridgeState.syncedRoute
    val displayBpm = hrState.liveBpm ?: liveTelemetry?.liveHrBpm?.takeIf { it > 0 }

    Scaffold(
        timeText = { TimeText() },
        vignette = { Vignette(vignettePosition = VignettePosition.TopAndBottom) },
        positionIndicator = { PositionIndicator(scalingLazyListState = listState) },
        modifier = Modifier
            .fillMaxSize()
            .background(WearObsidian)
    ) {
        ScalingLazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                top = 28.dp,
                bottom = 32.dp,
                start = 10.dp,
                end = 10.dp
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .background(WearObsidian)
        ) {
            // Top Brand & Phone Link Status Pill
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(WearSurface)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (bridgeState.isPhoneConnected) WearEmerald else WearTerracotta)
                    )
                    Text(
                        text = if (bridgeState.isPhoneConnected) "Phone Linked" else "Pace Plot",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1
                    )
                }
            }

            if (liveTelemetry != null && liveTelemetry.isNavigating) {
                // ------------------------------------------------
                // LIVE WRIST RUN COCKPIT
                // ------------------------------------------------
                item {
                    Card(
                        onClick = {},
                        enabled = false,
                        backgroundPainter = CardDefaults.cardBackgroundPainter(
                            startBackgroundColor = if (liveTelemetry.isOffRoute) WearCrimson else WearSurface,
                            endBackgroundColor = if (liveTelemetry.isOffRoute) Color(0xFF991B1B) else WearSurface
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Default.Navigation,
                                        contentDescription = null,
                                        tint = if (liveTelemetry.isOffRoute) Color.White else WearTerracotta,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = when {
                                            liveTelemetry.isOffRoute -> "OFF ROUTE"
                                            liveTelemetry.isPaused -> "PAUSED"
                                            else -> "NEXT TURN"
                                        },
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (liveTelemetry.isOffRoute) Color.White else WearTerracotta
                                    )
                                }
                                if (liveTelemetry.distanceToTurnMeters > 0) {
                                    Text(
                                        text = "${liveTelemetry.distanceToTurnMeters}m",
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }
                            Text(
                                text = liveTelemetry.nextInstruction,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Hero Pace & Distance
                item {
                    Row(
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(WearSurface)
                            .padding(vertical = 8.dp, horizontal = 6.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("PACE", fontSize = 9.sp, color = WearMuted)
                            Text(
                                text = liveTelemetry.paceFormatted,
                                fontSize = 18.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.ExtraBold,
                                color = WearTerracotta
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(liveTelemetry.distanceUnit.uppercase(), fontSize = 9.sp, color = WearMuted)
                            Text(
                                text = liveTelemetry.distanceFormatted,
                                fontSize = 18.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                        }
                    }
                }

                // Elapsed Time & Live Optical HR
                item {
                    Row(
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = liveTelemetry.elapsedFormatted,
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Favorite,
                                contentDescription = null,
                                tint = WearCrimson,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = displayBpm?.let { "$it" } ?: "--",
                                fontSize = 13.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }

                // Tactile Pause/Resume + Stop Controls
                item {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                scope.launch { bridgeClient.sendCommand(WearBridgeClient.CMD_PAUSE_RESUME) }
                            },
                            colors = ButtonDefaults.buttonColors(
                                backgroundColor = if (liveTelemetry.isPaused) WearEmerald else WearTerracotta
                            ),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = if (liveTelemetry.isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                contentDescription = if (liveTelemetry.isPaused) "Resume" else "Pause",
                                tint = if (liveTelemetry.isPaused) WearObsidian else Color.White
                            )
                        }
                        Button(
                            onClick = {
                                scope.launch { bridgeClient.sendCommand(WearBridgeClient.CMD_STOP_RUN) }
                            },
                            colors = ButtonDefaults.buttonColors(backgroundColor = WearCrimson),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Stop,
                                contentDescription = "Stop Run",
                                tint = Color.White
                            )
                        }
                    }
                }
            } else {
                // ------------------------------------------------
                // SYNCED ROUTE CARD & OPTICAL HR MONITOR
                // ------------------------------------------------
                item {
                    Card(
                        onClick = {
                            scope.launch { bridgeClient.refreshPhoneAndCachedRoute() }
                        },
                        backgroundPainter = CardDefaults.cardBackgroundPainter(
                            startBackgroundColor = WearSurface,
                            endBackgroundColor = WearSurface
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (syncedRoute != null) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "AI SAFE LOOP",
                                        fontSize = 10.sp,
                                        color = WearTerracotta,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(WearEmerald.copy(alpha = 0.2f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Shield,
                                            contentDescription = null,
                                            tint = WearEmerald,
                                            modifier = Modifier.size(10.dp)
                                        )
                                        Spacer(Modifier.width(2.dp))
                                        Text(
                                            text = syncedRoute.safetyGrade,
                                            fontSize = 10.sp,
                                            color = WearEmerald,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }
                                Text(
                                    text = syncedRoute.title,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${syncedRoute.distanceFormatted} • ~${syncedRoute.estimatedMinutes}m",
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = WearEmerald
                                )
                            }
                        } else {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "No Route Synced",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "Tap Send to Watch on Pace Plot phone app.",
                                    fontSize = 11.sp,
                                    color = WearMuted,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                if (syncedRoute != null) {
                    item {
                        Chip(
                            onClick = {
                                scope.launch { bridgeClient.sendCommand(WearBridgeClient.CMD_START_GPS) }
                            },
                            label = {
                                Text(
                                    text = "Start GPS Run",
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            },
                            icon = {
                                Icon(
                                    Icons.AutoMirrored.Filled.DirectionsRun,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            colors = ChipDefaults.primaryChipColors(
                                backgroundColor = WearTerracotta,
                                contentColor = Color.White
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    item {
                        CompactChip(
                            onClick = {
                                scope.launch { bridgeClient.sendCommand(WearBridgeClient.CMD_START_SIM) }
                            },
                            label = { Text("Sim Run", fontSize = 11.sp) },
                            colors = ChipDefaults.secondaryChipColors(
                                backgroundColor = WearSurface,
                                contentColor = Color.White
                            )
                        )
                    }
                }

                // Live Wrist Heart Rate Card
                item {
                    if (!hrState.permissionGranted) {
                        CompactChip(
                            onClick = { bodySensorLauncher.launch(Manifest.permission.BODY_SENSORS) },
                            label = { Text("Allow Wrist HR", fontSize = 11.sp) },
                            icon = {
                                Icon(
                                    Icons.Default.Favorite,
                                    contentDescription = null,
                                    tint = WearCrimson,
                                    modifier = Modifier.size(15.dp)
                                )
                            },
                            colors = ChipDefaults.secondaryChipColors(
                                backgroundColor = WearSurface,
                                contentColor = Color.White
                            )
                        )
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(WearSurface)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                Icons.Default.Favorite,
                                contentDescription = null,
                                tint = if (displayBpm != null) WearCrimson else WearMuted,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = displayBpm?.let { "$it bpm live" } ?: "HR Ready",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}
