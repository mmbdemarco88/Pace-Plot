package com.stridecircuit.paceplot.domain

import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

data class TrainingPaces(
    val recoveryFormatted: String,
    val easyFormatted: String,
    val marathonFormatted: String,
    val tempoFormatted: String,
    val intervalFormatted: String
)

/**
 * Generates customized 4-week running training plans with VDOT-style pace zones,
 * matching Pace Plot's web training engine.
 */
object TrainingPlanGenerator {

    fun calculatePaces(basePaceSeconds: Int): TrainingPaces {
        val safe = basePaceSeconds.coerceIn(300, 900)
        return TrainingPaces(
            recoveryFormatted = formatPaceWithUnit(safe + 80),
            easyFormatted = formatPaceWithUnit(safe + 55),
            marathonFormatted = formatPaceWithUnit(safe + 30),
            tempoFormatted = formatPaceWithUnit(safe + 15),
            intervalFormatted = formatPaceWithUnit(max(260, safe - 25))
        )
    }

    fun formatPaceWithUnit(totalSeconds: Int): String {
        val mins = totalSeconds / 60
        val secs = totalSeconds % 60
        return String.format(Locale.US, "%d'%02d\"/mi", mins, secs)
    }

    fun formatFinishTime(totalSeconds: Int): String {
        val hours = totalSeconds / 3600
        val mins = (totalSeconds % 3600) / 60
        val secs = totalSeconds % 60
        return if (hours > 0) {
            String.format(Locale.US, "%dh %02dm", hours, mins)
        } else {
            String.format(Locale.US, "%dm %02ds", mins, secs)
        }
    }

    fun generate4WeekPlan(goal: TrainingGoal, basePaceSeconds: Int = 510): TrainingPlan {
        val safeBase = basePaceSeconds.coerceIn(300, 900)
        val paces = calculatePaces(safeBase)
        val predictedFinishSec = (goal.targetDistanceMiles * safeBase).roundToInt()

        val scale = when (goal) {
            TrainingGoal.FIVE_K -> 1.0
            TrainingGoal.TEN_K -> 1.45
            TrainingGoal.HALF -> 2.1
            TrainingGoal.MARATHON -> 2.85
            TrainingGoal.BASE -> 1.15
        }

        fun roundHalf(miles: Double): Double = (miles * 2.0).roundToInt() / 2.0

        val weeks = listOf(
            TrainingWeek(
                weekNumber = 1,
                title = "Week 1: Aerobic Base & Rhythm",
                focus = "Establish aerobic volume & relaxed cadence",
                targetMiles = roundHalf(13.5 * scale),
                days = listOf(
                    TrainingDay("Mon", "Easy Aerobic Run", roundHalf(3.0 * scale), "easy", paces.easyFormatted, "Zone 2", "Relaxed greenway loop with 4x20s light strides."),
                    TrainingDay("Wed", "${goal.title} Speed Intervals", roundHalf(3.5 * scale), "interval", paces.intervalFormatted, "Zone 4", "1 mi warmup, structured intervals with jog recovery, 1 mi cooldown."),
                    TrainingDay("Fri", "Recovery Maintenance", roundHalf(2.5 * scale), "easy", paces.recoveryFormatted, "Zone 1-2", "Conversational pace on 100% lit sidewalk path."),
                    TrainingDay("Sun", "Aerobic Long Run", roundHalf(4.5 * scale), "long", paces.easyFormatted, "Zone 2", "Steady endurance run through park trails.")
                )
            ),
            TrainingWeek(
                weekNumber = 2,
                title = "Week 2: Lactate Threshold Build",
                focus = "Raise threshold tolerance for sustained speed",
                targetMiles = roundHalf(15.0 * scale),
                days = listOf(
                    TrainingDay("Mon", "Base Stride Run", roundHalf(3.5 * scale), "easy", paces.easyFormatted, "Zone 2", "Smooth rhythm with consistent ~170 spm cadence."),
                    TrainingDay("Wed", "Threshold Cruise Tempo", roundHalf(4.0 * scale), "tempo", paces.tempoFormatted, "Zone 3", "Warmup, continuous threshold tempo block, cooldown."),
                    TrainingDay("Fri", "Active Recovery", roundHalf(2.5 * scale), "easy", paces.recoveryFormatted, "Zone 1", "Gentle restorative jog or brisk walk."),
                    TrainingDay("Sun", "Progressive Long Run", roundHalf(5.0 * scale), "long", paces.easyFormatted, "Zone 2", "Negative split: run the final mile 15s faster.")
                )
            ),
            TrainingWeek(
                weekNumber = 3,
                title = "Week 3: Peak Volume & Race Simulation",
                focus = "Peak training stimulus before pre-event taper",
                targetMiles = roundHalf(17.0 * scale),
                days = listOf(
                    TrainingDay("Mon", "Aerobic Maintenance", roundHalf(4.0 * scale), "easy", paces.easyFormatted, "Zone 2", "Continuous easy run along trail greenway."),
                    TrainingDay("Wed", "Race Pace Simulation", roundHalf(4.5 * scale), "interval", paces.intervalFormatted, "Zone 4-5", "Target race-pace repeats with structured jog rest."),
                    TrainingDay("Fri", "Easy Shakeout", roundHalf(3.0 * scale), "easy", paces.recoveryFormatted, "Zone 2", "Relaxed form check and post-run mobility."),
                    TrainingDay("Sun", "Peak Endurance Long Run", roundHalf(5.5 * scale), "long", paces.marathonFormatted, "Zone 2-3", "Confidence-building endurance bank.")
                )
            ),
            TrainingWeek(
                weekNumber = 4,
                title = "Week 4: Strategic Taper & Execution",
                focus = "Full glycogen recharge & race-day freshness",
                targetMiles = roundHalf(11.5 * scale),
                days = listOf(
                    TrainingDay("Mon", "Taper Easy Run", roundHalf(3.0 * scale), "easy", paces.easyFormatted, "Zone 2", "Keep legs snappy without accumulating fatigue."),
                    TrainingDay("Wed", "Sharpener Strides", roundHalf(3.0 * scale), "tempo", paces.tempoFormatted, "Zone 3", "Short race-pace pickups with full recovery."),
                    TrainingDay("Fri", "Pre-Race Shakeout", roundHalf(2.0 * scale), "easy", paces.recoveryFormatted, "Zone 1", "Very easy 15–20 min jog to stay loose."),
                    TrainingDay("Sun", "${goal.title} Goal Run", goal.targetDistanceMiles, "race", formatPaceWithUnit(safeBase), "Zone 4-5", "Execute even splits and finish strong!")
                )
            )
        )

        return TrainingPlan(
            goal = goal,
            basePaceSeconds = safeBase,
            predictedFinishFormatted = formatFinishTime(predictedFinishSec),
            weeks = weeks
        )
    }
}
