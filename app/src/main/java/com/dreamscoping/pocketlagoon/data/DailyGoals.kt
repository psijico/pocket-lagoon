package com.dreamscoping.pocketlagoon.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random

enum class GoalKind { CATCH_ANY, CATCH_ON_DEPTH, CATCH_UNCOMMON_PLUS, RELEASE }

data class DailyGoal(
    val index: Int,
    val kind: GoalKind,
    val target: Int,
    val rewardCoins: Int,
    val depth: DepthZone? = null
) {
    val title: String
        get() = when (kind) {
            GoalKind.CATCH_ANY -> "Land $target fish"
            GoalKind.CATCH_ON_DEPTH -> "Land $target fish on ${depth?.displayName ?: "any"} bait"
            GoalKind.CATCH_UNCOMMON_PLUS -> if (target == 1) "Land an Uncommon or rarer fish" else "Land $target Uncommon+ fish"
            GoalKind.RELEASE -> "Release $target fish"
        }
}

data class GoalStatus(val goal: DailyGoal, val progress: Int, val claimed: Boolean) {
    val isComplete: Boolean get() = progress >= goal.target
    val canClaim: Boolean get() = isComplete && !claimed
}

data class DailyGoalsState(
    val dayKey: String,
    val goals: List<GoalStatus>,
    val bonusClaimed: Boolean,
    val streakDays: Int
) {
    val allClaimed: Boolean get() = goals.all { it.claimed }
    val canClaimBonus: Boolean get() = allClaimed && !bonusClaimed
    val bonusTokens: Int get() = DailyGoals.bonusTokensFor(streakDays.coerceAtLeast(1))
}

/**
 * Three small goals a day, the same for everyone on a given date. Progress is derived from that
 * day's catches; only claims are stored (see [GamePrefs.dailyClaims]). Rewards are coins plus a
 * token bonus for finishing all three, never XP, so ranks keep their intended pace.
 */
object DailyGoals {
    const val GOALS_PER_DAY = 3
    private const val BONUS_SUFFIX = "bonus"
    private const val CLAIM_HISTORY_DAYS = 14L

    fun today(zone: ZoneId = ZoneId.systemDefault()): LocalDate = LocalDate.now(zone)

    fun dayKey(date: LocalDate): String = date.toString()

    fun goalClaimKey(date: LocalDate, index: Int): String = "${dayKey(date)}#$index"

    fun bonusClaimKey(date: LocalDate): String = "${dayKey(date)}#$BONUS_SUFFIX"

    fun goalsFor(date: LocalDate): List<DailyGoal> {
        val random = Random(date.toEpochDay() * 7919L + 17L)
        val depth = DepthZone.entries[random.nextInt(DepthZone.entries.size)]
        val third = if (random.nextBoolean()) {
            DailyGoal(2, GoalKind.CATCH_UNCOMMON_PLUS, target = 1, rewardCoins = 60)
        } else {
            DailyGoal(2, GoalKind.RELEASE, target = 3, rewardCoins = 50)
        }
        return listOf(
            DailyGoal(0, GoalKind.CATCH_ANY, target = 5 + random.nextInt(3), rewardCoins = 40),
            DailyGoal(1, GoalKind.CATCH_ON_DEPTH, target = 3, rewardCoins = 55, depth = depth),
            third
        )
    }

    fun progress(goal: DailyGoal, todaysCatches: List<FishCatchEntity>): Int = when (goal.kind) {
        GoalKind.CATCH_ANY -> todaysCatches.size
        GoalKind.CATCH_ON_DEPTH -> todaysCatches.count { TackleCatalog.lureById(it.lureId).depthZone == goal.depth }
        GoalKind.CATCH_UNCOMMON_PLUS -> todaysCatches.count { it.rarity.ordinal >= Rarity.UNCOMMON.ordinal }
        GoalKind.RELEASE -> todaysCatches.count { it.disposition == CatchDisposition.RELEASED.name }
    }.coerceAtMost(goal.target)

    fun catchesOn(date: LocalDate, catches: List<FishCatchEntity>, zone: ZoneId = ZoneId.systemDefault()): List<FishCatchEntity> =
        catches.filter { Instant.ofEpochMilli(it.caughtAtEpochMs).atZone(zone).toLocalDate() == date }

    fun state(
        date: LocalDate,
        catches: List<FishCatchEntity>,
        claims: Set<String>,
        zone: ZoneId = ZoneId.systemDefault()
    ): DailyGoalsState {
        val todays = catchesOn(date, catches, zone)
        return DailyGoalsState(
            dayKey = dayKey(date),
            goals = goalsFor(date).map { goal ->
                GoalStatus(goal, progress(goal, todays), goalClaimKey(date, goal.index) in claims)
            },
            bonusClaimed = bonusClaimKey(date) in claims,
            streakDays = streak(claims, date)
        )
    }

    /** Consecutive days with at least one claimed goal, ending today (or yesterday, if today has none yet). */
    fun streak(claims: Set<String>, today: LocalDate): Int {
        val claimedDays = claims.mapNotNull { key ->
            runCatching { LocalDate.parse(key.substringBefore('#')) }.getOrNull()
        }.toSet()
        var day = if (today in claimedDays) today else today.minusDays(1)
        var count = 0
        while (day in claimedDays) {
            count++
            day = day.minusDays(1)
        }
        return count
    }

    /** Finishing all three goals pays 1 token, +1 from a 3-day streak and +1 more from a 7-day streak. */
    fun bonusTokensFor(streakDays: Int): Int = 1 + (if (streakDays >= 3) 1 else 0) + (if (streakDays >= 7) 1 else 0)

    /** Keeps claim history short; a streak only ever needs the recent past. */
    fun pruneClaims(claims: Set<String>, today: LocalDate): Set<String> = claims.filterTo(HashSet()) { key ->
        val day = runCatching { LocalDate.parse(key.substringBefore('#')) }.getOrNull() ?: return@filterTo false
        !day.isBefore(today.minusDays(CLAIM_HISTORY_DAYS))
    }
}
