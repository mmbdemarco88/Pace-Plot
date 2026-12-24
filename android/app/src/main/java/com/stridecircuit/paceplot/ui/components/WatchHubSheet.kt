package com.stridecircuit.paceplot.ui.components

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.stridecircuit.paceplot.domain.DiscoveredBleWatch
import com.stridecircuit.paceplot.domain.PlannedRoute
import com.stridecircuit.paceplot.domain.UnitSystem
import com.stridecircuit.paceplot.domain.WatchBrand
import com.stridecircuit.paceplot.domain.WatchEcosystem
import com.stridecircuit.paceplot.service.BleHeartRateState
import com.stridecircuit.paceplot.service.HealthConnectAvailability
import com.stridecircuit.paceplot.service.WearableBridgeState
import com.stridecircuit.paceplot.ui.theme.AmberCaution
import com.stridecircuit.paceplot.ui.theme.CrimsonSos
import com.stridecircuit.paceplot.ui.theme.EmeraldSafe
import com.stridecircuit.paceplot.ui.theme.Obsidian800
import com.stridecircuit.paceplot.ui.theme.Obsidian900
import com.stridecircuit.paceplot.ui.theme.Obsidian950
import com.stridecircuit.paceplot.ui.theme.SkyBlue
import com.stridecircuit.paceplot.ui.theme.Terracotta

/**
 * Connected Watches Hub Card displayed inside HealthScreen, unifying Samsung Galaxy Watch,
 * Google Pixel Watch, and Garmin Watch status, 2-way Health Connect workout import, and the
 * upgraded multi-watch BLE Heart Rate Broadcast scanner.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConnectedWatchesHubCard(
    wearableState: WearableBridgeState,
    bleHrState: BleHeartRateState,
    healthConnectAvailability: HealthConnectAvailability,
    healthConnectAuthorized: Boolean,
    healthConnectCanReadRuns: Boolean,
    isImportingWatchRuns: Boolean,
    onRefreshWatches: () -> Unit,
    onRequestHealthConnect: () -> Unit,
    onImportWatchRuns: () -> Unit,
    onScanBleHr: () -> Unit,
    onConnectBleDevice: (String) -> Unit,
    onReconnectLastBle: () -> Unit,
    onDisconnectBleHr: () -> Unit
) {
    var showGarminTip by remember { mutableStateOf(false) }

    val galaxyNode = wearableState.connectedNodes.firstOrNull { it.brand == WatchBrand.GALAXY_WATCH }
    val pixelNode = wearableState.connectedNodes.firstOrNull { it.brand == WatchBrand.PIXEL_WATCH }
    val genericWearNode = wearableState.connectedNodes.firstOrNull {
        it.brand != WatchBrand.GALAXY_WATCH && it.brand != WatchBrand.PIXEL_WATCH
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Obsidian900),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header + Refresh action
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Terracotta.copy(alpha = 0.18f))
                    ) {
                        Icon(
                            Icons.Default.Watch,
                            contentDescription = null,
                            tint = Terracotta,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Connected Watches",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = wearableState.statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (wearableState.connectedNodes.isNotEmpty()) EmeraldSafe else Color(0xFF9CA3AF),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = onRefreshWatches,
                    enabled = !wearableState.isRefreshing
                ) {
                    if (wearableState.isRefreshing) {
                        CircularProgressIndicator(
                            color = Terracotta,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = "Refresh watches",
                            tint = Color.White.copy(alpha = 0.8f)
                        )
                    }
                }
            }

            // 3-Brand Ecosystem Status Tiles: Galaxy Watch, Pixel Watch, Garmin
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                WatchBrandStatusPill(
                    name = "Galaxy Watch",
                    status = when {
                        galaxyNode != null -> "Linked"
                        wearableState.isSamsungHealthInstalled -> "HC Ready"
                        else -> "Standby"
                    },
                    isActive = galaxyNode != null,
                    isReady = wearableState.isSamsungHealthInstalled || wearableState.installedApps.galaxyWearable,
                    modifier = Modifier.weight(1f)
                )
                WatchBrandStatusPill(
                    name = "Pixel Watch",
                    status = when {
                        pixelNode != null || genericWearNode != null -> "Linked"
                        wearableState.isFitbitInstalled || wearableState.installedApps.googleFit -> "HC Ready"
                        else -> "Standby"
                    },
                    isActive = pixelNode != null || genericWearNode != null,
                    isReady = wearableState.isFitbitInstalled || wearableState.installedApps.googleFit || wearableState.installedApps.wearOs,
                    modifier = Modifier.weight(1f)
                )
                WatchBrandStatusPill(
                    name = "Garmin",
                    status = when {
                        bleHrState.isConnected && bleHrState.deviceName?.contains("garmin", true) == true -> "Live HR"
                        wearableState.isGarminConnectInstalled -> "GPX Ready"
                        else -> "BLE / GPX"
                    },
                    isActive = bleHrState.isConnected && bleHrState.deviceName?.contains("garmin", true) == true,
                    isReady = wearableState.isGarminConnectInstalled,
                    modifier = Modifier.weight(1f)
                )
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            // 2-Way Health Connect Watch Sync Section
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.FitnessCenter,
                            contentDescription = null,
                            tint = EmeraldSafe,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "2-Way Health Connect Sync",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (healthConnectAuthorized) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = EmeraldSafe.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "Authorized",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldSafe,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (!healthConnectAuthorized) {
                        OutlinedButton(
                            onClick = onRequestHealthConnect,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, EmeraldSafe.copy(alpha = 0.5f)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = EmeraldSafe,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = if (healthConnectAvailability == HealthConnectAvailability.AVAILABLE) {
                                    "Authorize Health Connect"
                                } else {
                                    "HC Status"
                                },
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                    Button(
                        onClick = if (healthConnectCanReadRuns) onImportWatchRuns else onRequestHealthConnect,
                        enabled = !isImportingWatchRuns,
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldSafe),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (isImportingWatchRuns) {
                            CircularProgressIndicator(
                                color = Obsidian950,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(15.dp)
                            )
                        } else {
                            Icon(
                                Icons.Default.Sync,
                                contentDescription = null,
                                tint = Obsidian950,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isImportingWatchRuns) "Importing..." else "Import Watch Runs",
                            color = Obsidian950,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            // BLE Watch / Garmin HR Broadcast Scanner Section
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Bluetooth,
                            contentDescription = null,
                            tint = if (bleHrState.isConnected) SkyBlue else Terracotta,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Watch / Strap Live HR",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    bleHrState.source?.let { src ->
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = CrimsonSos.copy(alpha = 0.18f)
                        ) {
                            Text(
                                text = "$src${bleHrState.liveBpm?.let { " • $it bpm" } ?: ""}",
                                style = MaterialTheme.typography.labelSmall,
                                color = CrimsonSos,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = if (bleHrState.isConnected) onDisconnectBleHr else onScanBleHr,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (bleHrState.isConnected) Obsidian800 else Terracotta
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        if (bleHrState.isScanning) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                        } else {
                            Icon(
                                if (bleHrState.isConnected) Icons.Default.Favorite else Icons.Default.Bluetooth,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(
                            text = when {
                                bleHrState.isConnected -> "Disconnect ${bleHrState.deviceName?.take(14) ?: "HR"}"
                                bleHrState.isScanning -> "Scanning..."
                                else -> "Scan Watch / HR Strap"
                            },
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }

                    if (!bleHrState.isConnected && bleHrState.lastConnectedAddress != null) {
                        FilledTonalButton(
                            onClick = onReconnectLastBle,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "Reconnect Last",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                // Discovered BLE watches / HR straps with 1-tap Pair
                if (bleHrState.discoveredDevices.isNotEmpty() && !bleHrState.isConnected) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        bleHrState.discoveredDevices.take(5).forEach { device ->
                            DiscoveredBleWatchRow(
                                device = device,
                                onPair = { onConnectBleDevice(device.address) }
                            )
                        }
                    }
                }

                // Collapsible Garmin quick-tip
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Obsidian800,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showGarminTip = !showGarminTip }
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Info,
                                    contentDescription = null,
                                    tint = AmberCaution,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Garmin Broadcast HR Tip",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.9f),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Icon(
                                if (showGarminTip) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.6f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        AnimatedVisibility(visible = showGarminTip) {
                            Text(
                                text = "Garmin: Settings → Sensors → Wrist HR → Broadcast Heart Rate. Keep Pace Plot open to tap Pair when your watch appears.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFCBD5E1),
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WatchBrandStatusPill(
    name: String,
    status: String,
    isActive: Boolean,
    isReady: Boolean,
    modifier: Modifier = Modifier
) {
    val accent = when {
        isActive -> EmeraldSafe
        isReady -> SkyBlue
        else -> Color(0xFF6B7280)
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Obsidian800,
        border = BorderStroke(1.dp, accent.copy(alpha = if (isActive) 0.7f else 0.25f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                Text(
                    text = name,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = status,
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun DiscoveredBleWatchRow(
    device: DiscoveredBleWatch,
    onPair: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Obsidian800,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = device.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${device.brand.displayLabel} • ${WatchEcosystem.formatRssiQuality(device.rssi)} (${device.rssi} dBm)",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF9CA3AF),
                    fontFamily = FontFamily.Monospace
                )
            }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = onPair,
                colors = ButtonDefaults.buttonColors(containerColor = Terracotta),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                modifier = Modifier.height(34.dp)
            ) {
                Text("Pair", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/**
 * 1-Tap "Send Loop to Watch" Modal Bottom Sheet supporting:
 * 1. Native Wear OS companion sync (Galaxy Watch / Pixel Watch)
 * 2. Garmin Connect `.gpx` Course handoff
 * 3. Samsung Health / universal watch `.gpx` handoff
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SendToWatchModalSheet(
    route: PlannedRoute,
    unitSystem: UnitSystem,
    wearableState: WearableBridgeState,
    onSendToWearOs: () -> Unit,
    onSendToGarmin: () -> Unit,
    onSendToSamsungOrOther: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Obsidian900,
        contentColor = Color.White,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Terracotta.copy(alpha = 0.2f))
                ) {
                    Icon(
                        Icons.Default.Watch,
                        contentDescription = null,
                        tint = Terracotta,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Send Loop to Watch",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = "${route.title} • ${unitSystem.formatDistance(route.distanceMiles)} • Safety ${route.safety.grade}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF9CA3AF),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Option 1: Wear OS (Galaxy Watch / Pixel Watch)
            val wearSubtitle = when {
                wearableState.connectedNodes.isNotEmpty() ->
                    "Push directly to ${wearableState.connectedNodes.joinToString(", ") { it.displayName }} via Wearable Data Layer"
                else ->
                    "Queue route & turn cues for the Pace Plot Wear OS app on Galaxy / Pixel Watch"
            }
            WatchExportOptionCard(
                icon = Icons.Default.Watch,
                accentColor = EmeraldSafe,
                title = "Sync to Galaxy / Pixel Watch (Wear OS)",
                subtitle = wearSubtitle,
                badgeText = if (wearableState.connectedNodes.isNotEmpty()) "Live Link" else "Wear OS",
                isBusy = wearableState.isSendingRoute,
                onClick = onSendToWearOs
            )

            // Option 2: Garmin Connect Course GPX
            WatchExportOptionCard(
                icon = Icons.Default.Route,
                accentColor = SkyBlue,
                title = "Send Course to Garmin Connect",
                subtitle = if (wearableState.isGarminConnectInstalled) {
                    "Hands off GPX course with turn waypoints directly to Garmin Connect"
                } else {
                    "Export GPX course with turn cues for Forerunner, Fenix, Venu & Epix"
                },
                badgeText = if (wearableState.isGarminConnectInstalled) "Installed" else "GPX",
                onClick = onSendToGarmin
            )

            // Option 3: Samsung Health / Other Watch App
            WatchExportOptionCard(
                icon = Icons.Default.Share,
                accentColor = Terracotta,
                title = "Open GPX in Samsung Health / Other Watch App",
                subtitle = "Universal GPX 1.1 export for Samsung Health, COROS, Suunto & Strava",
                badgeText = "GPX 1.1",
                onClick = onSendToSamsungOrOther
            )

            wearableState.lastSyncedRouteTitle?.let { lastTitle ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = EmeraldSafe.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, EmeraldSafe.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = EmeraldSafe,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Last Wear OS sync: $lastTitle",
                            style = MaterialTheme.typography.labelMedium,
                            color = EmeraldSafe,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WatchExportOptionCard(
    icon: ImageVector,
    accentColor: Color,
    title: String,
    subtitle: String,
    badgeText: String,
    isBusy: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Obsidian800,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.28f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !isBusy, onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accentColor.copy(alpha = 0.16f))
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        color = accentColor,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(21.dp))
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.weight(1f, fill = false),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = accentColor.copy(alpha = 0.18f)
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = accentColor,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF9CA3AF)
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.45f)
            )
        }
    }
}
