package com.dreamscoping.pocketlagoon

import com.dreamscoping.pocketlagoon.data.Rarity
import com.dreamscoping.pocketlagoon.data.SpeciesCatalog
import com.dreamscoping.pocketlagoon.data.TackleCatalog
import com.dreamscoping.pocketlagoon.data.WaterBody
import com.dreamscoping.pocketlagoon.data.WeightedSpawnEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File
import kotlin.random.Random

class CatalogSpawnTest {

    @Test
    fun everySpeciesHasADepthAndAPreferredLureThatAcceptsItsRarity() {
        val all = SpeciesCatalog.all
        assertEquals(113, all.size)
        all.forEach { species ->
            val lure = TackleCatalog.lureById(species.preferredLureId)
            assertEquals(species.preferredLureId, lure.id)
            assertTrue(
                "${species.id} ${species.rarity} prefers ${species.preferredLureId}, which rejects that rarity",
                lure.isCompatibleWith(species.rarity)
            )
        }
        TackleCatalog.naturalBaits.forEach { bait ->
            assertTrue(
                "${bait.id} is never a preferred lure",
                all.any { it.preferredLureId == bait.id }
            )
        }
    }

    @Test
    fun normalizedWeightDividesTheRarityShareAndScalesRareLuck() {
        val bluegill = SpeciesCatalog.byId("bluegill")!!
        assertEquals(
            105.0,
            WeightedSpawnEngine.computeNormalizedWeight(bluegill, "bobber_worm", 5, 1),
            0.001
        )
        assertEquals(
            60.0 / 17.0,
            WeightedSpawnEngine.computeNormalizedWeight(bluegill, "cut_squid", 0, 17),
            0.001
        )

        val tarpon = SpeciesCatalog.byId("tarpon")!!
        val plain = WeightedSpawnEngine.computeNormalizedWeight(tarpon, "bobber_worm", 0, 6)
        val lucky = WeightedSpawnEngine.computeNormalizedWeight(tarpon, "bobber_worm", 8, 6)
        assertEquals(4.0 / 6.0, plain, 0.001)
        assertEquals(plain * (1.0 + 0.12 * 8), lucky, 0.001)
    }

    @Test
    fun tierFourLureDoesNotRollCommonOrUncommonWhenThePoolHasHigherTiers() {
        val pool = SpeciesCatalog.forWaterBody(WaterBody.OFFSHORE_REEF_PIER)
        assertTrue(pool.any { it.rarity == Rarity.RARE || it.rarity == Rarity.TROPHY })
        repeat(30) { seed ->
            val rolled = WeightedSpawnEngine.rollCatch(
                pool = pool,
                equippedLureId = "bucktail_jig",
                rodLuckLevel = 0,
                random = Random(seed)
            )
            assertTrue(
                "Rolled ${rolled.id} ${rolled.rarity} on a tier-4 lure",
                rolled.rarity == Rarity.RARE || rolled.rarity == Rarity.TROPHY
            )
        }
    }

    companion object {
        @BeforeClass
        @JvmStatic
        fun loadSpeciesAsset() {
            val candidates = listOf(
                File("src/main/assets/species_catalog.json"),
                File("app/src/main/assets/species_catalog.json")
            )
            val assetFile = candidates.firstOrNull { it.exists() }
                ?: error("Could not locate species_catalog.json")
            assetFile.inputStream().use { SpeciesCatalog.loadFromStream(it) }
        }
    }
}
