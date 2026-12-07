package com.dreamscoping.pocketlagoon

import com.dreamscoping.pocketlagoon.data.SpeciesCatalog
import com.dreamscoping.pocketlagoon.data.TackleCatalog
import com.dreamscoping.pocketlagoon.data.WaterBody
import com.dreamscoping.pocketlagoon.game.CastSession
import com.dreamscoping.pocketlagoon.game.FishingEngine
import com.dreamscoping.pocketlagoon.game.WaterScene
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File
import kotlin.random.Random

class CastSessionTest {

    companion object {
        @BeforeClass
        @JvmStatic
        fun loadSpeciesAsset() {
            val assetFile = listOf(
                File("src/main/assets/species_catalog.json"),
                File("app/src/main/assets/species_catalog.json")
            ).first { it.exists() }
            assetFile.inputStream().use { SpeciesCatalog.loadFromStream(it) }
        }

        private fun session(isSkillCast: Boolean = false) = CastSession(
            id = "cast-1",
            lure = TackleCatalog.lureById("gold_spoon"),
            rod = TackleCatalog.rodById("graphite_pro"),
            spot = WaterBody.BRACKISH_ESTUARY,
            castPower = 0.8f,
            isSkillCast = isSkillCast
        )
    }

    @Test
    fun settleForCast_dropsStaleFirstDiscoveryOnceSpeciesWasCaught() {
        val bluegill = SpeciesCatalog.byId("bluegill")!!
        val spawned = FishingEngine.buildHookedFish(
            chosen = bluegill,
            spot = WaterBody.FRESHWATER_CANAL,
            lure = TackleCatalog.lureById("bobber_worm"),
            random = Random(5)
        )
        assertTrue("Spawned with empty history is a first discovery", spawned.isFirstDiscovery)

        // Another bluegill was caught (and persisted) after this shadow spawned.
        val earlierCatch = spawned.copy(weightOz = spawned.weightOz + 5).toEntity(
            caughtAtEpochMs = 1L,
            isPinned = false
        )
        val settled = FishingEngine.settleForCast(spawned, session(), listOf(earlierCatch))

        assertFalse(settled.isFirstDiscovery)
        assertFalse("Lighter than the recorded best is not a PB", settled.isNewPersonalBest)
        assertEquals(bluegill.baseXpValue, settled.keepXp)
        assertEquals("Persisted lure is the cast's lure, not the spawn-time one", "gold_spoon", settled.lureId)
        assertEquals(WaterBody.BRACKISH_ESTUARY, settled.waterBody)
        assertEquals("Visible size is preserved", spawned.weightOz, settled.weightOz)
    }

    @Test
    fun settleForCast_awardsDoubleXpForNewPersonalBest() {
        val bass = SpeciesCatalog.byId("largemouth_bass")!!
        val spawned = FishingEngine.buildHookedFish(
            chosen = bass,
            spot = WaterBody.FRESHWATER_CANAL,
            lure = TackleCatalog.lureById("bobber_worm"),
            random = Random(9)
        )
        val lighterCatch = spawned.copy(weightOz = spawned.weightOz - 1).toEntity(1L, isPinned = false)
        val settled = FishingEngine.settleForCast(spawned, session(), listOf(lighterCatch))

        assertTrue(settled.isNewPersonalBest)
        assertEquals(bass.baseXpValue * 2, settled.keepXp)
    }

    @Test
    fun spawnedSizeNoLongerDependsOnCastPower_andCoversFullRange() {
        val species = SpeciesCatalog.byId("largemouth_bass")!!
        val rng = Random(1)
        val fractions = (0 until 400).map {
            val fish = FishingEngine.buildHookedFish(
                chosen = species,
                spot = WaterBody.FRESHWATER_CANAL,
                lure = TackleCatalog.lureById("bobber_worm"),
                random = rng
            )
            (fish.weightOz - species.minWeightOz).toFloat() / (species.maxWeightOz - species.minWeightOz)
        }
        assertTrue(fractions.all { it >= 0.11f })
        assertTrue("Max-size fish remain reachable", fractions.any { it >= 0.97f })
    }

    @Test
    fun skillCastExtendsBiteWindow_andDragCastsDoNot() {
        assertEquals(FishingEngine.BASE_BITE_WINDOW_MS, FishingEngine.biteWindowMs(session(isSkillCast = false)))
        assertEquals(FishingEngine.BASE_BITE_WINDOW_MS, FishingEngine.biteWindowMs(null))
        assertTrue(FishingEngine.biteWindowMs(session(isSkillCast = true)) > FishingEngine.BASE_BITE_WINDOW_MS)
    }

    @Test
    fun fasterBitingTackleShortensShadowTimers() {
        val worms = TackleCatalog.lureById("bobber_worm")
        val ballyhoo = TackleCatalog.lureById("rigged_ballyhoo")
        assertTrue(WaterScene.tackleTimerScale(ballyhoo) < WaterScene.tackleTimerScale(worms))
        assertTrue(WaterScene.tackleTimerScale(worms) < 1f)
    }
}
