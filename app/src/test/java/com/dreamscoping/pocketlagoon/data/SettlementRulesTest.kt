package com.dreamscoping.pocketlagoon.data

import androidx.datastore.preferences.core.*
import org.junit.Assert.*
import org.junit.Test

class SettlementRulesTest {
    private val fish = FishCatchEntity(speciesId = "bluegill", commonName = "Bluegill", weightOz = 6,
        lengthTenthsIn = 60, rarity = Rarity.COMMON, waterBody = WaterBody.FRESHWATER_CANAL,
        lureId = "bobber_worm", caughtAtEpochMs = 1L, coinValue = 20, keepXpValue = 70,
        xpValue = 105, tokenValue = 2)

    @Test fun sellReleaseAndLockerHaveDistinctRewardsAndConsumeExactlyOneBait() {
        val base = GamePrefs(coins = 60, anglerXp = 10, baitCounts = mapOf("bobber_worm" to 2))
        val sell = SettlementRules.apply(base, fish, CatchDisposition.SOLD, "bobber_worm")
        assertEquals(80, sell.coins); assertEquals(80, sell.anglerXp); assertEquals(1, sell.baitCount("bobber_worm"))
        val release = SettlementRules.apply(base, fish, CatchDisposition.RELEASED, null)
        assertEquals(60, release.coins); assertEquals(115, release.anglerXp); assertEquals(2, release.trophyTokens)
        val stash = SettlementRules.apply(base, fish, CatchDisposition.LOCKER, "bobber_worm")
        assertEquals(60, stash.coins); assertEquals(10, stash.anglerXp); assertEquals(1, stash.baitCount("bobber_worm"))
    }

    @Test fun finalBaitSwitchesToAvailableTackleWithoutTouchingOtherBaits() {
        val base = GamePrefs(baitCounts = mapOf("bobber_worm" to 1, "live_minnows" to 4))
        val result = SettlementRules.apply(base, fish, CatchDisposition.SOLD, "bobber_worm")
        assertEquals(0, result.baitCount("bobber_worm")); assertEquals(4, result.baitCount("live_minnows"))
        assertEquals("live_minnows", result.equippedLureId)
    }

    @Test fun alreadySpentLastBaitDoesNotTrapAnExistingCatch() {
        val result = SettlementRules.apply(GamePrefs(baitCounts = emptyMap()), fish, CatchDisposition.SOLD, "bobber_worm")
        assertEquals(80, result.coins)
        assertEquals(70, result.anglerXp)
        assertEquals(0, result.baitCount("bobber_worm"))
    }

    @Test fun codecPreservesTypesAndEveryPreferenceAcrossRoundTrip() {
        val original = mutablePreferencesOf(intPreferencesKey("coins") to 123,
            intPreferencesKey("angler_xp") to 456, intPreferencesKey("trophy_tokens") to 7,
            stringSetPreferencesKey("bait_counts") to setOf("bobber_worm:3", "live_minnows:2"),
            longPreferencesKey("trap_last_collected_ms") to 9876543210123L,
            booleanPreferencesKey("vibrations_enabled") to false,
            stringPreferencesKey("equipped_rod_id") to "coastal_trophy",
            stringSetPreferencesKey("empty") to emptySet())
        val encoded = PlayerStateCodec.encode(original)
        assertFalse(encoded.preferencesJson.contains("angler_xp"))
        assertEquals(original.asMap(), PlayerStateCodec.decode(encoded).asMap())
    }

    @Test fun rewardArithmeticDoesNotOverflow() {
        val result = SettlementRules.apply(GamePrefs(coins = Int.MAX_VALUE, anglerXp = Int.MAX_VALUE),
            fish, CatchDisposition.SOLD, null)
        assertEquals(Int.MAX_VALUE, result.coins); assertEquals(Int.MAX_VALUE, result.anglerXp)
    }
}
