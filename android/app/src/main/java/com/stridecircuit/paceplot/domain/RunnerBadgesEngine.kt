package com.stridecircuit.paceplot.domain

import com.stridecircuit.paceplot.data.local.RunActivityEntity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/**
 * Evaluates runner achievement badges and 7-day volume/streak analytics from local/synced
 * run history and SafeGuard setup, matching Pace Plot's web badges system (`src/badges.js`).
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

    /**
     * Computes a rolling 7-day daily mileage chart, 7-day run count, and active daily run streak.
     */
    fun computeSevenDaySummary(
        activities: List<RunActivityEntity>,
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): WeeklyVolumeSummary {
        val datedRuns = activities.mapNotNull { entity ->
            parseLocalDate(entity.completedAtIso, zoneId)?.let { date -> date to entity.distanceMiles }
        }
        val milesByDate = datedRuns.groupBy({ it.first }, { it.second })
            .mapValues { (_, list) -> list.sum() }

        val startDay = today.minusDays(6)
        val points = (0L..6L).map { offset ->
            val date = startDay.plusDays(offset)
            val shortDay = date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.US)
            DailyVolumePoint(
                dayLabel = shortDay,
                miles = milesByDate[date] ?: 0.0,
                isToday = date == today
            )
        }

        val total7dMiles = points.sumOf { it.miles }
        val runsIn7d = datedRuns.count { (date, _) -> !date.isBefore(startDay) && !date.isAfter(today) }

        val activeDates = milesByDate.filterValues { it > 0.0 }.keys
        var streak = 0
        var cursor = if (today in activeDates) today else today.minusDays(1)
        while (cursor in activeDates) {
            streak++
            cursor = cursor.minusDays(1)
        }

        return WeeklyVolumeSummary(
            dailyPoints = points,
            totalMiles = total7dMiles,
            runCountLast7Days = runsIn7d,
            activeStreakDays = streak
        )
    }

    private fun parseLocalDate(iso: String, zoneId: ZoneId): LocalDate? {
        return try {
            Instant.parse(iso).atZone(zoneId).toLocalDate()
        } catch (_: Exception) {
            null
        }
    }

    private fun parseLocalHour(iso: String, zoneId: ZoneId): Int {
        return try {
            Instant.parse(iso).atZone(zoneId).hour
        } catch (_: Exception) {
            12
        }
    }
}
