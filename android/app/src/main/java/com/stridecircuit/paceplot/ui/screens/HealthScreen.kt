package com.stridecircuit.paceplot.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Map
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.stridecircuit.paceplot.data.local.RunActivityEntity
import com.stridecircuit.paceplot.domain.GpsMathEngine
import com.stridecircuit.paceplot.domain.HeartRateZoneCalculator
import com.stridecircuit.paceplot.domain.RunnerBadge
import com.stridecircuit.paceplot.domain.RunnerBadgesEngine
import com.stridecircuit.paceplot.domain.TrainingDay
import com.stridecircuit.paceplot.domain.TrainingGoal
import com.stridecircuit.paceplot.domain.UnitSystem
import com.stridecircuit.paceplot.domain.WeeklyVolumeSummary
import com.stridecircuit.paceplot.service.BleHeartRateState
import com.stridecircuit.paceplot.service.HealthConnectAvailability
import com.stridecircuit.paceplot.ui.PacePlotUiState
import com.stridecircuit.paceplot.ui.theme.AmberCaution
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
    onToggleWorkout: (goalId: String, weekNum: Int, dayOfWeek: String, completed: Boolean) -> Unit,
    onMapWorkout: (TrainingDay) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val unit = state.unitSystem
    val liveBpm = bleHrState.liveBpm
    val allZones = remember { HeartRateZoneCalculator.zonesForMaxHr() }
    val activeZone = remember(liveBpm) { liveBpm?.let { HeartRateZoneCalculator.zoneForBpm(it) } }
    val selectedWeek = state.trainingPlan.weeks[state.selectedTrainingWeekIndex.coerceIn(0, 3)]

    val weeklySummary = remember(activities) {
        RunnerBadgesEngine.computeSevenDaySummary(activities)
    }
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

        // 1. 7-Day Volume & Streak Summary Card
        SevenDayVolumeCard(
            summary = weeklySummary,
            unitSystem = unit
        )

        // 2. Runner Achievements & Badges Showcase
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

        // 3. Honest 5-Zone Biometrics & BLE Heart Rate Spectrum Card
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            Icons.Default.Favorite,
                            contentDescription = null,
                            tint = if (liveBpm != null) CrimsonSos else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("Heart Rate Spectrum", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = if (liveBpm != null) {
                                    bleHrState.statusMessage
                                } else {
                                    "Pair a Bluetooth LE sensor for live zone coaching"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (liveBpm != null) {
                        Text(
                            text = "$liveBpm bpm",
                            style = MaterialTheme.typography.titleLarge,
                            fontFamily = FontFamily.Monospace,
                            color = CrimsonSos,
                            fontWeight = FontWeight.ExtraBold
                        )
                    } else {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surface
                        ) {
                            Text(
                                text = "No sensor paired",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                // 5-Zone Horizontal Spectrum Bar
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val zoneColors = listOf(
                        EmeraldSafe,
                        Color(0xFF38BDF8),
                        AmberCaution,
                        Terracotta,
                        CrimsonSos
                    )
                    allZones.forEachIndexed { index, zone ->
                        val color = zoneColors.getOrElse(index) { Terracotta }
                        val isCurrent = activeZone?.zoneNumber == zone.zoneNumber
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isCurrent) color.copy(alpha = 0.25f)
                                    else MaterialTheme.colorScheme.surface.copy(alpha = 0.55f)
                                )
                                .border(
                                    width = if (isCurrent) 1.5.dp else 0.5.dp,
                                    color = if (isCurrent) color else color.copy(alpha = 0.35f),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .padding(vertical = 7.dp, horizontal = 2.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.72f)
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(if (liveBpm == null || isCurrent) color else color.copy(alpha = 0.4f))
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Z${zone.zoneNumber}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isCurrent) FontWeight.ExtraBold else FontWeight.SemiBold,
                                color = if (isCurrent) color else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${zone.minBpm}-${zone.maxBpm}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }

                if (activeZone != null) {
                    Text(
                        text = "Active Zone ${activeZone.zoneNumber}: ${activeZone.name} (${activeZone.minBpm}–${activeZone.maxBpm} bpm) • ${activeZone.description}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                }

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

        // 4. Actionable 4-Week Race Training Plan Generator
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
                        color = EmeraldSafe,
                        fontWeight = FontWeight.Bold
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
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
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
                            Row(
                                horizontalArrangement = Arrangement.End,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onMapWorkout(day)
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Map,
                                        contentDescription = null,
                                        tint = Terracotta,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Map ${unit.formatDistance(day.distanceMiles, decimals = 1)} Loop",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. Recent Completed Runs
        Text("Recent Runs (${activities.size})", style = MaterialTheme.typography.titleLarge)
        if (activities.isEmpty()) {
            Text(
                "Finish a run or Sim Run from the Plan tab to log distance, pace, calories, 7-day volume, badges, and Health Connect workouts.",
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
private fun SevenDayVolumeCard(
    summary: WeeklyVolumeSummary,
    unitSystem: UnitSystem
) {
    val maxDayMiles = (summary.dailyPoints.maxOfOrNull { it.miles } ?: 0.0).coerceAtLeast(3.1)

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Text(
                        text = "LAST 7 DAYS VOLUME",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold
                    )
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = unitSystem.formatDistance(summary.totalMiles, decimals = 1),
                            style = MaterialTheme.typography.headlineMedium,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold,
                            color = Terracotta
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "• ${summary.runCountLast7Days} ${if (summary.runCountLast7Days == 1) "run" else "runs"}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 3.dp)
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (summary.activeStreakDays > 0) {
                        Terracotta.copy(alpha = 0.16f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            Icons.Default.LocalFireDepartment,
                            contentDescription = null,
                            tint = if (summary.activeStreakDays > 0) Terracotta else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "${summary.activeStreakDays}d Streak",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (summary.activeStreakDays > 0) Terracotta else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 7-Day Bar Chart
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(86.dp)
            ) {
                summary.dailyPoints.forEach { point ->
                    val fraction = (point.miles / maxDayMiles).toFloat().coerceIn(0f, 1f)
                    val barHeightDp = if (point.miles > 0.0) {
                        (12f + fraction * 44f).dp
                    } else {
                        6.dp
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (point.miles > 0.0) {
                            Text(
                                text = unitSystem.formatDistanceValueOnly(point.miles, decimals = 1),
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = if (point.isToday) Terracotta else EmeraldSafe,
                                maxLines = 1
                            )
                            Spacer(Modifier.height(3.dp))
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.65f)
                                .height(barHeightDp)
                                .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 3.dp, bottomEnd = 3.dp))
                                .background(
                                    when {
                                        point.miles > 0.0 && point.isToday -> Terracotta
                                        point.miles > 0.0 -> EmeraldSafe
                                        point.isToday -> Terracotta.copy(alpha = 0.28f)
                                        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)
                                    }
                                )
                        )
                        Spacer(Modifier.height(5.dp))
                        Text(
                            text = point.dayLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (point.isToday) FontWeight.ExtraBold else FontWeight.Normal,
                            color = if (point.isToday) Terracotta else MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 1
                        )
                    }
                }
            }
        }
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
