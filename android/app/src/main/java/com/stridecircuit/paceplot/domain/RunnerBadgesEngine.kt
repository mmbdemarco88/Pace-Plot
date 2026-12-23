package com.stridecircuit.paceplot.domain

import com.stridecircuit.paceplot.data.local.RunActivityEntity
import java.time.Instant
import java.time.ZoneId

/**
 * Evaluates runner achievement badges from local/synced run history and SafeGuard setup,
 * matching Pace Plot's web badges system (`src/badges.js`).
 */
object RunnerBadgesEngine {

    fun evaluateBadges(
        activities: List<RunActivityEntity>,
        emergencyContactCount: Int,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<RunnerBadge> {
        val maxSingleRunMiles = activities.maxOfOrNull { it.distanceMiles } ?: 0.0
        val lifetimeMiles = activities.sumOf { it.distanceMiles }

        val hasEarlyBird = activities.any { entity ->
            parseLocalHour(entity.completedAtIso, zoneId) in 3..6
        }
        val hasNightOwl = activities.any { entity ->
            val h = parseLocalHour(entity.completedAtIso, zoneId)
            h >= 20 || h in 0..2
        }

        return listOf(
            RunnerBadge(
                id = "early_bird",
                title = "Early Bird",
                subtitle = "Run before 7:00 AM",
                category = "Habit",
                requirement = "Complete a run before 7:00 AM local time.",
                unlocked = hasEarlyBird
            ),
            RunnerBadge(
                id = "night_owl",
                title = "Night Owl",
                subtitle = "Safe run after 8:00 PM",
                category = "Safety",
                requirement = "Complete a well-lit loop after 8:00 PM.",
                unlocked = hasNightOwl
            ),
            RunnerBadge(
                id = "pace_5k",
                title = "5K Finisher",
                subtitle = "3.1+ mi single run",
                category = "Distance",
                requirement = "Finish a 5K distance run (3.10+ miles).",
                unlocked = maxSingleRunMiles >= 3.08
            ),
            RunnerBadge(
                id = "pace_10k",
                title = "10K Crusher",
                subtitle = "6.2+ mi single run",
                category = "Distance",
                requirement = "Complete a continuous 10K run (6.20+ miles).",
                unlocked = maxSingleRunMiles >= 6.18
            ),
            RunnerBadge(
                id = "half_marathon",
                title = "Half Marathon",
                subtitle = "13.1+ lifetime miles",
                category = "Endurance",
                requirement = "Accumulate 13.1+ total miles in Pace Plot.",
                unlocked = lifetimeMiles >= 13.1
            ),
            RunnerBadge(
                id = "marathon_milestone",
                title = "Marathon Legend",
                subtitle = "26.2+ lifetime miles",
                category = "Legend",
                requirement = "Surpass 26.2+ lifetime miles in Pace Plot.",
                unlocked = lifetimeMiles >= 26.2
            ),
            RunnerBadge(
                id = "safeguard_guardian",
                title = "SafeGuard Guardian",
                subtitle = "Emergency contact linked",
                category = "Safety",
                requirement = "Add at least one Stride SafeGuard emergency contact.",
                unlocked = emergencyContactCount > 0
            )
        )
    }

    fun newlyUnlockedBadges(
        previousActivities: List<RunActivityEntity>,
        updatedActivities: List<RunActivityEntity>,
        emergencyContactCount: Int,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<RunnerBadge> {
        val beforeUnlocked = evaluateBadges(previousActivities, emergencyContactCount, zoneId)
            .filter { it.unlocked }
            .map { it.id }
            .toSet()
        return evaluateBadges(updatedActivities, emergencyContactCount, zoneId)
            .filter { it.unlocked && it.id !in beforeUnlocked }
    }

    private fun parseLocalHour(iso: String, zoneId: ZoneId): Int {
        return try {
            Instant.parse(iso).atZone(zoneId).hour
        } catch (_: Exception) {
            12
        }
    }
}
