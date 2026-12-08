package com.dreamscoping.pocketlagoon

import com.dreamscoping.pocketlagoon.data.GamePrefs
import com.dreamscoping.pocketlagoon.data.Rarity
import com.dreamscoping.pocketlagoon.data.WaterBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressionTest {

    @Test
    fun eachRankCostsMoreThanTheLast() {
        val costs = (1..20).map { GamePrefs.xpToReachRank(it + 1) - GamePrefs.xpToReachRank(it) }
        assertEquals(GamePrefs.BASE_XP_PER_RANK, costs.first())
        assertTrue(costs.zipWithNext().all { (a, b) -> b - a == GamePrefs.XP_PER_RANK_GROWTH })
        (1..20).forEach { rank ->
            assertEquals(rank, GamePrefs.computeAnglerRank(GamePrefs.xpToReachRank(rank)))
            if (rank > 1) assertEquals(rank - 1, GamePrefs.computeAnglerRank(GamePrefs.xpToReachRank(rank) - 1))
        }
    }

    @Test
    fun everyZoneNeedsMoreXpThanBefore() {
        val legacyZoneXp = mapOf(
            WaterBody.LILY_PADS_SWAMP to 500, WaterBody.DEEP_RIVER_SPRINGS to 1000, WaterBody.BRACKISH_ESTUARY to 1500,
            WaterBody.GRASS_FLATS to 2000, WaterBody.OFFSHORE_REEF_PIER to 2750
        )
        legacyZoneXp.forEach { (spot, oldXp) ->
            val newXp = GamePrefs.xpToReachRank(spot.requiredRank)
            assertTrue("$spot now needs $newXp XP", newXp > oldXp)
            assertTrue(GamePrefs(anglerXp = newXp).isSpotUnlocked(spot))
            assertFalse(GamePrefs(anglerXp = newXp - 1).isSpotUnlocked(spot))
        }
        val spotRanks = WaterBody.entries.map { it.requiredRank }
        assertEquals(spotRanks.sorted(), spotRanks)
    }

    @Test
    fun spotsEarnedUnderTheOldCurveStayUnlocked() {
        // 4,535 XP used to be rank 19 with every spot open; it is now rank 9
        val veteran = GamePrefs(anglerXp = 4535, grandfatheredSpots = GamePrefs.legacyUnlockedSpots(4535))
        assertEquals(9, veteran.anglerRank)
        assertTrue(WaterBody.entries.all { veteran.isSpotUnlocked(it) })

        assertEquals(setOf(WaterBody.FRESHWATER_CANAL), GamePrefs.legacyUnlockedSpots(0))
        assertEquals(
            setOf(WaterBody.FRESHWATER_CANAL, WaterBody.LILY_PADS_SWAMP),
            GamePrefs.legacyUnlockedSpots(600)
        )
    }

    @Test
    fun rarityTiersAreUntouched() {
        assertEquals(listOf(1, 2, 3, 4), Rarity.entries.map { it.tier })
    }
}
