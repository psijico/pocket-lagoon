package com.dreamscoping.pocketlagoon

import com.dreamscoping.pocketlagoon.data.CatchDisposition
import com.dreamscoping.pocketlagoon.data.DailyGoals
import com.dreamscoping.pocketlagoon.data.DepthZone
import com.dreamscoping.pocketlagoon.data.FishCatchEntity
import com.dreamscoping.pocketlagoon.data.GoalKind
import com.dreamscoping.pocketlagoon.data.Rarity
import com.dreamscoping.pocketlagoon.data.TackleCatalog
import com.dreamscoping.pocketlagoon.data.WaterBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class DailyGoalsTest {
    private val day = LocalDate.of(2026, 12, 8)
    private val zone = ZoneOffset.UTC

    private fun fish(
        lureId: String = "bobber_worm",
        rarity: Rarity = Rarity.COMMON,
        disposition: CatchDisposition = CatchDisposition.SOLD,
        on: LocalDate = day
    ) = FishCatchEntity(
        speciesId = "bluegill", commonName = "Bluegill", weightOz = 8, lengthTenthsIn = 60, rarity = rarity,
        waterBody = WaterBody.FRESHWATER_CANAL, lureId = lureId,
        caughtAtEpochMs = on.atTime(12, 0).toInstant(zone).toEpochMilli(), disposition = disposition.name
    )

    @Test
    fun sameDateGivesSameThreeGoals() {
        val goals = DailyGoals.goalsFor(day)
        assertEquals(goals, DailyGoals.goalsFor(day))
        assertEquals(3, goals.size)
        assertEquals(GoalKind.CATCH_ANY, goals[0].kind)
        assertEquals(GoalKind.CATCH_ON_DEPTH, goals[1].kind)
        assertTrue(goals[2].kind == GoalKind.CATCH_UNCOMMON_PLUS || goals[2].kind == GoalKind.RELEASE)
        assertTrue(goals.all { it.rewardCoins > 0 })
    }

    @Test
    fun progressCountsOnlyTodaysMatchingCatchesAndCapsAtTarget() {
        val goals = DailyGoals.goalsFor(day)
        val depth = goals[1].depth!!
        val depthLure = TackleCatalog.lures.first { it.depthZone == depth }.id
        val otherLure = TackleCatalog.lures.first { it.depthZone != depth }.id
        val catches = List(9) { fish(lureId = depthLure) } +
            fish(lureId = otherLure, rarity = Rarity.RARE, disposition = CatchDisposition.RELEASED) +
            fish(on = day.minusDays(1))
        val state = DailyGoals.state(day, catches, emptySet(), zone)

        assertEquals(goals[0].target, state.goals[0].progress)
        assertEquals(3, state.goals[1].progress)
        assertEquals(1, state.goals[2].progress)
        assertTrue(state.goals[0].canClaim)
    }

    @Test
    fun claimsMarkGoalsAndBonusOnlyAfterAllThree() {
        val claims = setOf(DailyGoals.goalClaimKey(day, 0), DailyGoals.goalClaimKey(day, 1))
        val partial = DailyGoals.state(day, emptyList(), claims, zone)
        assertTrue(partial.goals[0].claimed && partial.goals[1].claimed)
        assertFalse(partial.canClaimBonus)

        val all = DailyGoals.state(day, emptyList(), claims + DailyGoals.goalClaimKey(day, 2), zone)
        assertTrue(all.canClaimBonus)
        val done = DailyGoals.state(day, emptyList(), claims + DailyGoals.goalClaimKey(day, 2) + DailyGoals.bonusClaimKey(day), zone)
        assertFalse(done.canClaimBonus)
    }

    @Test
    fun streakCountsConsecutiveDaysAndSurvivesUntilTodayIsPlayed() {
        val claims = (1L..4L).map { DailyGoals.goalClaimKey(day.minusDays(it), 0) }.toSet()
        assertEquals("yesterday's streak still counts this morning", 4, DailyGoals.streak(claims, day))
        assertEquals(5, DailyGoals.streak(claims + DailyGoals.goalClaimKey(day, 1), day))
        val gap = setOf(DailyGoals.goalClaimKey(day.minusDays(3), 0))
        assertEquals(0, DailyGoals.streak(gap, day))
        assertEquals(1, DailyGoals.bonusTokensFor(1))
        assertEquals(2, DailyGoals.bonusTokensFor(3))
        assertEquals(3, DailyGoals.bonusTokensFor(7))
    }

    @Test
    fun pruningDropsOnlyOldAndMalformedClaims() {
        val recent = DailyGoals.goalClaimKey(day.minusDays(2), 0)
        val old = DailyGoals.goalClaimKey(day.minusDays(40), 0)
        assertEquals(setOf(recent), DailyGoals.pruneClaims(setOf(recent, old, "garbage"), day))
    }

    @Test
    fun depthGoalNamesTheDepth() {
        val goal = DailyGoals.goalsFor(day)[1]
        assertTrue(goal.title.contains(goal.depth!!.displayName))
        assertTrue(DepthZone.entries.contains(goal.depth))
    }
}
