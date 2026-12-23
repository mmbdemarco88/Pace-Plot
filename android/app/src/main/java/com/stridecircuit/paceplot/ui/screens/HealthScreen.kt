package com.stridecircuit.paceplot.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.stridecircuit.paceplot.data.local.RunActivityEntity
import com.stridecircuit.paceplot.domain.GpsMathEngine
import com.stridecircuit.paceplot.domain.HeartRateZoneCalculator
import com.stridecircuit.paceplot.domain.RunnerBadge
import com.stridecircuit.paceplot.domain.RunnerBadgesEngine
import com.stridecircuit.paceplot.domain.TrainingGoal
import com.stridecircuit.paceplot.service.BleHeartRateState
import com.stridecircuit.paceplot.service.HealthConnectAvailability
import com.stridecircuit.paceplot.ui.PacePlotUiState
import com.stridecircuit.paceplot.ui.theme.CrimsonSos
import com.stridecircuit.paceplot.ui.theme.EmeraldSafe
import com.stridecircuit.paceplot.ui.theme.Terracotta

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HealthScreen(
    state: PacePlotUiState,
    bleHrState: BleHeartRateState,
    activities: List<RunActivityEntity>,
    emergencyContactCount: Int,
    completions: Map<String, Boolean>,
    onScanBleHr: () -> Unit,
    onDisconnectBleHr: () -> Unit,
    onRequestHealthConnect: () -> Unit,
    onSelectGoal: (TrainingGoal) -> Unit,
    onSelectWeek: (Int) -> Unit,
    onToggleWorkout: (goalId: String, weekNum: Int, dayOfWeek: String, completed: Boolean) -> Unit
) {
    val unit = state.unitSystem
    val activeBpm = bleHrState.liveBpm ?: 144
    val hrZone = HeartRateZoneCalculator.zoneForBpm(activeBpm)
    val selectedWeek = state.trainingPlan.weeks[state.selectedTrainingWeekIndex.coerceIn(0, 3)]
    val badges = remember(activities, emergencyContactCount) {
        RunnerBadgesEngine.evaluateBadges(activities, emergencyContactCount)
    }
    val unlockedCount = badges.count { it.unlocked }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Health & Training", style = MaterialTheme.typography.headlineMedium)

        // Runner Achievements & Badges Showcase
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = Terracotta)
                Spacer(Modifier.width(6.dp))
                Text("Runner Badges", style = MaterialTheme.typography.titleLarge)
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = EmeraldSafe.copy(alpha = 0.15f)
            ) {
                Text(
                    text = "$unlockedCount / ${badges.size} Unlocked",
                    style = MaterialTheme.typography.labelSmall,
                    color = EmeraldSafe,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(badges) { badge ->
                RunnerBadgeCard(badge = badge)
            }
        }

        // Biometrics & BLE Heart Rate Card
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Favorite, contentDescription = null, tint = CrimsonSos)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("Live Heart Rate Zone", style = MaterialTheme.typography.titleMedium)
                            Text(
                                bleHrState.statusMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = if (bleHrState.liveBpm != null) "${bleHrState.liveBpm} bpm" else "Zone ${hrZone.zoneNumber}",
                        style = MaterialTheme.typography.titleLarge,
                        fontFamily = FontFamily.Monospace,
                        color = Terracotta,
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    "Zone ${hrZone.zoneNumber}: ${hrZone.name} (${hrZone.minBpm}–${hrZone.maxBpm} bpm) • ${hrZone.description}",
                    style = MaterialTheme.typography.bodyMedium
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = if (bleHrState.isConnected) onDisconnectBleHr else onScanBleHr,
                        colors = ButtonDefaults.buttonColors(containerColor = Terracotta),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Bluetooth, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            when {
                                bleHrState.isConnected -> "Disconnect HR"
                                bleHrState.isScanning -> "Scanning..."
                                else -> "Pair BLE HR"
                            }
                        )
                    }
                    OutlinedButton(
                        onClick = onRequestHealthConnect,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.FitnessCenter, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            when {
                                state.healthConnectAuthorized -> "HC Synced"
                                state.healthConnectAvailability == HealthConnectAvailability.AVAILABLE -> "Connect HC"
                                else -> "HC Status"
                            }
                        )
                    }
                }
            }
        }

        // 4-Week Race Training Plan Generator
        Text("4-Week Race Training Plan", style = MaterialTheme.typography.titleLarge)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TrainingGoal.entries.forEach { goal ->
                FilterChip(
                    selected = state.selectedTrainingGoal == goal,
                    onClick = { onSelectGoal(goal) },
                    label = { Text(goal.title) }
                )
            }
        }

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(selectedWeek.title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Est. Finish: ${state.trainingPlan.predictedFinishFormatted}",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldSafe
                    )
                }
                Text(
                    "${selectedWeek.focus} • ${unit.formatDistance(selectedWeek.targetMiles, decimals = 1)} target",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (0..3).forEach { idx ->
                        FilterChip(
                            selected = state.selectedTrainingWeekIndex == idx,
                            onClick = { onSelectWeek(idx) },
                            label = { Text("W${idx + 1}") }
                        )
                    }
                }

                selectedWeek.days.forEach { day ->
                    val key = "${state.selectedTrainingGoal.id}-w${selectedWeek.weekNumber}-${day.dayOfWeek}"
                    val done = completions[key] == true
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Checkbox(
                                checked = done,
                                onCheckedChange = {
                                    onToggleWorkout(
                                        state.selectedTrainingGoal.id,
                                        selectedWeek.weekNumber,
                                        day.dayOfWeek,
                                        it
                                    )
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "${day.dayOfWeek} • ${day.title} (${unit.formatDistance(day.distanceMiles, decimals = 1)})",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    "${day.targetPace} • ${day.hrZone} — ${day.description}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // Recent Completed Runs
        Text("Recent Runs (${activities.size})", style = MaterialTheme.typography.titleLarge)
        if (activities.isEmpty()) {
            Text(
                "Finish a run or Sim Run from the Planner tab to log distance, pace, calories, badges, and Health Connect workouts.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            activities.take(10).forEach { run ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(run.routeTitle, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${GpsMathEngine.formatElapsedTime(run.durationSeconds)} • ${run.avgPace}/mi • ${run.calories} kcal",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = unit.formatDistance(run.distanceMiles),
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = FontFamily.Monospace,
                            color = Terracotta,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun RunnerBadgeCard(badge: RunnerBadge) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (badge.unlocked) {
                MaterialTheme.colorScheme.surface
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
            }
        ),
        border = BorderStroke(
            width = if (badge.unlocked) 1.5.dp else 1.dp,
            color = if (badge.unlocked) EmeraldSafe else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
        ),
        modifier = Modifier.width(168.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (badge.unlocked) EmeraldSafe.copy(alpha = 0.16f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)
                ) {
                    Text(
                        text = badge.category,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (badge.unlocked) EmeraldSafe else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Icon(
                    imageVector = if (badge.unlocked) Icons.Default.EmojiEvents else Icons.Default.Lock,
                    contentDescription = null,
                    tint = if (badge.unlocked) Terracotta else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = badge.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = badge.subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
