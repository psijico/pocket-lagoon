package com.dreamscoping.pocketlagoon

import com.dreamscoping.pocketlagoon.data.DepthZone
import com.dreamscoping.pocketlagoon.data.FishBodyShape
import com.dreamscoping.pocketlagoon.data.FishFormatters
import com.dreamscoping.pocketlagoon.data.GamePrefs
import com.dreamscoping.pocketlagoon.data.GamePrefsRepository
import com.dreamscoping.pocketlagoon.data.PatternType
import com.dreamscoping.pocketlagoon.data.Rarity
import com.dreamscoping.pocketlagoon.data.SpeciesCatalog
import com.dreamscoping.pocketlagoon.data.TackleCatalog
import com.dreamscoping.pocketlagoon.data.VisualAssetRegistry
import com.dreamscoping.pocketlagoon.data.WaterBody
import com.dreamscoping.pocketlagoon.data.WeightedSpawnEngine
import com.dreamscoping.pocketlagoon.data.WidgetTheme
import com.dreamscoping.pocketlagoon.game.ActiveShadow
import com.dreamscoping.pocketlagoon.game.FishSpriteRenderer
import com.dreamscoping.pocketlagoon.game.FishingEngine
import com.dreamscoping.pocketlagoon.game.ShadowBehavior
import com.dreamscoping.pocketlagoon.game.WaterScene
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File
import kotlin.random.Random

class FishingEngineTest {

    companion object {
        private val BINOMIAL_REGEX = Regex("^[A-Z][a-z]+ [a-z]+$")

        @BeforeClass
        @JvmStatic
        fun loadSpeciesAsset() {
            val candidates = listOf(
                File("src/main/assets/species_catalog.json"),
                File("app/src/main/assets/species_catalog.json")
            )
            val assetFile = candidates.firstOrNull { it.exists() }
                ?: error("Could not locate species_catalog.json in ${candidates.map { it.absolutePath }}")
            assetFile.inputStream().use { SpeciesCatalog.loadFromStream(it) }
        }
    }

    @Test
    fun speciesCatalog_everySpeciesHasValidBinomialLatinNameDescriptionColorVariantsAndNativeBiomes() {
        val all = SpeciesCatalog.all
        assertTrue("Expected >= 102 unique species, got ${all.size}", all.size >= 102)
        assertEquals("Duplicate species IDs found", all.size, all.map { it.id }.toSet().size)
        assertEquals(6, WaterBody.entries.size)

        val validLureIds = TackleCatalog.lures.map { it.id }.toSet()
        val seenVariantIds = HashSet<String>()
        val seenDescriptions = HashSet<String>()

        all.forEach { sp ->
            assertTrue("Blank latinName for ${sp.id}", sp.latinName.isNotBlank())
            assertTrue(
                "Invalid two-word binomial '${sp.latinName}' for ${sp.id}",
                BINOMIAL_REGEX.matches(sp.latinName)
            )
            assertTrue(
                "Description shorter than 40 chars for ${sp.id}: ${sp.description.length}",
                sp.description.isNotBlank() && sp.description.length >= 40
            )
            assertTrue("Duplicate description found on ${sp.id}", seenDescriptions.add(sp.description))
            assertTrue("Empty nativeBiomes for ${sp.id}", sp.nativeBiomes.isNotEmpty())
            assertTrue("Invalid weight bounds for ${sp.id}", sp.minWeightOz in 1 until sp.maxWeightOz)
            assertTrue("Invalid length bounds for ${sp.id}", sp.minLengthTenthsIn in 1 until sp.maxLengthTenthsIn)
            assertTrue("Unknown preferred lure ${sp.preferredLureId} for ${sp.id}", sp.preferredLureId in validLureIds)
            assertNotEquals("Missing drawable for ${sp.id}", 0, sp.drawableRes)
            assertTrue(
                "Expected 2..4 valid colorVariants for ${sp.id}, got ${sp.colorVariants.size}",
                sp.colorVariants.size in 2..4
            )
            sp.colorVariants.forEach { v ->
                assertTrue("Duplicate variantId ${v.variantId}", seenVariantIds.add(v.variantId))
                assertTrue("Blank label for ${v.variantId}", v.label.isNotBlank())
                assertTrue("Blank bioNote for ${v.variantId}", v.bioNote.isNotBlank())
                assertTrue("Non-positive spawnWeight for ${v.variantId}", v.spawnWeight > 0.0)
                assertTrue("Missing opaque alpha on dorsalHex for ${v.variantId}", (v.dorsalHex ushr 24) == 0xFFL)
            }
        }

        // Spot-check iconic binomial names
        assertEquals("Micropterus salmoides", SpeciesCatalog.byId("largemouth_bass")?.latinName)
        assertEquals("Centropomus undecimalis", SpeciesCatalog.byId("common_snook")?.latinName)
        assertEquals("Sciaenops ocellatus", SpeciesCatalog.byId("red_drum")?.latinName)
        assertEquals("Amia calva", SpeciesCatalog.byId("bowfin")?.latinName)
        assertEquals("Istiophorus platypterus", SpeciesCatalog.byId("atlantic_sailfish")?.latinName)

        // All 9 pattern types and all 6 biomes x 4 rarities covered
        val usedPatterns = all.flatMap { it.colorVariants }.map { it.patternType }.toSet()
        assertEquals(PatternType.entries.toSet(), usedPatterns)

        WaterBody.entries.forEach { biome ->
            val pool = SpeciesCatalog.forWaterBody(biome)
            assertTrue("Expected populated biome $biome", pool.size >= 20)
            assertEquals(
                "Expected all 4 rarity tiers in $biome",
                Rarity.entries.toSet(),
                pool.map { it.rarity }.toSet()
            )
        }
    }

    @Test
    fun fishFormatters_renderWeightLengthAndBiomeLocationsCleanly() {
        assertEquals("11 oz", FishFormatters.formatWeight(11))
        assertEquals("2 lb", FishFormatters.formatWeight(32))
        assertEquals("7 lb 6 oz", FishFormatters.formatWeight(118))
        assertEquals("22.5 in", FishFormatters.formatLength(225))
        assertEquals("Freshwater Canal", FishFormatters.formatLocation(WaterBody.FRESHWATER_CANAL))
        assertEquals("Brackish Estuary & Mangroves", FishFormatters.formatLocation(WaterBody.BRACKISH_ESTUARY))
    }

    @Test
    fun weightedSpawnEngine_appliesLureRodLuckAndPreferredBiomeMorphBoost() {
        val catfish = SpeciesCatalog.byId("channel_catfish")!!
        val tarpon = SpeciesCatalog.byId("tarpon")!!
        val bluegill = SpeciesCatalog.byId("bluegill")!!
        val redDrum = SpeciesCatalog.byId("red_drum")!!

        assertEquals(11.0, WeightedSpawnEngine.computeEffectiveWeight(catfish, "bobber_worm", 0), 0.001)
        assertEquals(22.25, WeightedSpawnEngine.computeEffectiveWeight(catfish, "crankbait_shad", 3), 0.001)
        assertEquals(9.0, WeightedSpawnEngine.computeEffectiveWeight(tarpon, "bucktail_jig", 4), 0.001)
        assertEquals(105.0, WeightedSpawnEngine.computeEffectiveWeight(bluegill, "bobber_worm", 5), 0.001)

        val estuaryCopper = redDrum.variantById("red_drum_estuary_copper")
        assertEquals(
            estuaryCopper.spawnWeight * 1.5,
            WeightedSpawnEngine.computeVariantEffectiveWeight(estuaryCopper, WaterBody.BRACKISH_ESTUARY),
            0.001
        )
        assertEquals(
            estuaryCopper.spawnWeight,
            WeightedSpawnEngine.computeVariantEffectiveWeight(estuaryCopper, WaterBody.OFFSHORE_REEF_PIER),
            0.001
        )
    }

    @Test
    fun rollHookedFish_persistsLatinNameVariantAndLockerFields() {
        val rod = TackleCatalog.rodById("coastal_trophy")
        val lure = TackleCatalog.lureById("gold_spoon")
        val rng = Random(77)

        val hooked = FishingEngine.rollHookedFish(
            spot = WaterBody.BRACKISH_ESTUARY,
            rod = rod,
            lure = lure,
            castPower = 0.85f,
            previousCatchCountForSpecies = { 0 },
            random = rng
        )
        assertTrue(hooked.variant in hooked.species.colorVariants)

        val entity = hooked.toEntity(
            caughtAtEpochMs = 555_000L,
            isPinned = true,
            isInLocker = true
        )
        assertEquals(hooked.species.latinName, entity.latinName)
        assertEquals(hooked.variant.variantId, entity.variantId)
        assertEquals(hooked.variant.label, entity.variantLabel)
        assertTrue(entity.isPinnedToWidget)
        assertTrue(entity.isInLocker)
        assertEquals(hooked.sellCoins, entity.coinValue)
        assertEquals(hooked.releaseXp, entity.xpValue)
        assertEquals(hooked.releaseTrophyTokens, entity.tokenValue)
    }

    @Test
    fun widgetThemesRankGatingAndTrapThreshold_matchSpec() {
        assertEquals(
            setOf(
                WidgetTheme.LIVE_TANK,
                WidgetTheme.WOOD_PLAQUE,
                WidgetTheme.REEF_TANK,
                WidgetTheme.NIGHT_GLOW
            ),
            WidgetTheme.entries.toSet()
        )
        assertEquals(12, WaterBody.OFFSHORE_REEF_PIER.requiredRank)
        assertTrue(GamePrefs(anglerXp = 2750).isSpotUnlocked(WaterBody.OFFSHORE_REEF_PIER))
        assertFalse(GamePrefs(anglerXp = 2500).isSpotUnlocked(WaterBody.OFFSHORE_REEF_PIER))

        val baseTime = 1_000_000L
        val prefs = GamePrefs(trapLastCollectedMs = baseTime)
        assertFalse(prefs.isTrapFull(baseTime + GamePrefsRepository.TRAP_DURATION_MS - 1_000L))
        assertTrue(prefs.isTrapFull(baseTime + GamePrefsRepository.TRAP_DURATION_MS))
    }

    @Test
    fun naturalBaitsCascadeDownward_andTier3And4ArtificialLuresFilterLowTiers() {
        val tier1Worms = TackleCatalog.lureById("bobber_worm")
        val tier2Minnows = TackleCatalog.lureById("live_minnows")
        val tier3Shrimp = TackleCatalog.lureById("live_shrimp_bait")
        val tier4Ballyhoo = TackleCatalog.lureById("rigged_ballyhoo")

        // Natural bait full cascade (<= bait.tier) and -25% inspect timer
        assertEquals(0.75f, tier1Worms.inspectTimeMultiplier, 0.001f)
        assertTrue(tier1Worms.isCompatibleWith(Rarity.COMMON))
        assertFalse(tier1Worms.isCompatibleWith(Rarity.UNCOMMON))

        assertTrue(tier2Minnows.isCompatibleWith(Rarity.COMMON))
        assertTrue(tier2Minnows.isCompatibleWith(Rarity.UNCOMMON))
        assertFalse(tier2Minnows.isCompatibleWith(Rarity.RARE))

        assertTrue(tier3Shrimp.isCompatibleWith(Rarity.COMMON))
        assertTrue(tier3Shrimp.isCompatibleWith(Rarity.UNCOMMON))
        assertTrue(tier3Shrimp.isCompatibleWith(Rarity.RARE))
        assertFalse(tier3Shrimp.isCompatibleWith(Rarity.TROPHY))

        Rarity.entries.forEach { assertTrue(tier4Ballyhoo.isCompatibleWith(it)) }

        // Artificial lures filter low-tier bycatch
        val tier3Crankbait = TackleCatalog.lureById("crankbait_shad")
        assertFalse(tier3Crankbait.isCompatibleWith(Rarity.COMMON))
        assertTrue(tier3Crankbait.isCompatibleWith(Rarity.UNCOMMON))
        assertTrue(tier3Crankbait.isCompatibleWith(Rarity.RARE))
        assertTrue(tier3Crankbait.isCompatibleWith(Rarity.TROPHY))

        val tier4Bucktail = TackleCatalog.lureById("bucktail_jig")
        assertFalse(tier4Bucktail.isCompatibleWith(Rarity.COMMON))
        assertFalse(tier4Bucktail.isCompatibleWith(Rarity.UNCOMMON))
        assertTrue(tier4Bucktail.isCompatibleWith(Rarity.RARE))
        assertTrue(tier4Bucktail.isCompatibleWith(Rarity.TROPHY))
    }

    @Test
    fun snaggedLure_retainsUnlockedFlagMarksUnavailableAutoSwitchesAndDiscounts50Percent() {
        val crankbait = TackleCatalog.lureById("crankbait_shad")
        assertEquals((crankbait.costCoins * 0.5).toInt(), crankbait.replacementCost)

        val beforeSnag = GamePrefs(
            coins = 200,
            equippedLureId = crankbait.id,
            unlockedLureIds = setOf(crankbait.id),
            brokenLureIds = emptySet(),
            baitCounts = mapOf("bobber_worm" to 4)
        )
        val afterSnag = beforeSnag.withBrokenArtificialLure(crankbait.id)
        val availability = afterSnag.lureAvailability(crankbait.id)

        assertTrue("Snagged lure must stay unlocked", availability.isUnlocked)
        assertFalse("Snagged lure must be unavailable until replaced", availability.isAvailable)
        assertEquals("Should auto-switch to available bait", "bobber_worm", afterSnag.equippedLureId)

        // Emergency Dig for Worms only triggers when 0 total bait & 0 unbroken lures
        val softlocked = GamePrefs(
            coins = 0,
            unlockedLureIds = setOf(crankbait.id),
            brokenLureIds = setOf(crankbait.id),
            baitCounts = mapOf("bobber_worm" to 0)
        )
        assertTrue(softlocked.canDigForFreeWorms())
        assertFalse(afterSnag.canDigForFreeWorms())
    }

    @Test
    fun passiveTrapCollection_grantsCoinsAndRankAppropriateNaturalBait() {
        val rank1Prefs = GamePrefs(coins = 50, anglerXp = 0, baitCounts = emptyMap())
        val (updated1, reward1) = rank1Prefs.withTrapCollected(nowMs = 500_000L)
        assertEquals(50 + GamePrefsRepository.TRAP_REWARD_COINS, updated1.coins)
        assertEquals("bobber_worm", reward1.baitItem.id)
        assertEquals(reward1.baitQuantity, updated1.baitCount("bobber_worm"))

        val rank3Prefs = GamePrefs(coins = 50, anglerXp = 500, baitCounts = emptyMap())
        val (_, reward3) = rank3Prefs.withTrapCollected(nowMs = 500_000L)
        assertEquals("live_minnows", reward3.baitItem.id)

        val rank6Prefs = GamePrefs(coins = 50, anglerXp = 1250, baitCounts = emptyMap())
        val (updated6, reward6) = rank6Prefs.withTrapCollected(nowMs = 500_000L)
        assertEquals("live_shrimp_bait", reward6.baitItem.id)
        assertEquals(reward6.baitQuantity, updated6.baitCount("live_shrimp_bait"))
    }

    @Test
    fun underwaterShadowAi_nibblesThenBitesCompatibleTackle_andRejectsIncompatibleWithQuestionMark() {
        val rod = TackleCatalog.rodById("cane_pole")
        val worms = TackleCatalog.lureById("bobber_worm") // Tier 1
        val trophyPlug = TackleCatalog.lureById("offshore_skirt") // Tier 4 (ignores COMMON/UNCOMMON)
        val bluegill = SpeciesCatalog.byId("bluegill")!! // COMMON

        val hookedBluegill = FishingEngine.buildHookedFish(
            chosen = bluegill,
            spot = WaterBody.FRESHWATER_CANAL,
            lure = worms,
            castPower = 0.7f,
            random = Random(11)
        )

        // 1. Compatible Tier 1 Worms -> APPROACHING -> INSPECTING -> NIBBLING -> BITING
        var shadows = listOf(
            ActiveShadow(
                id = 1L,
                hookedFish = hookedBluegill,
                depthZone = DepthZone.BOTTOM,
                xNorm = 0.50f,
                yNorm = 0.75f,
                facingRight = true,
                speedPerSec = 0.08f,
                sizeScale = 0.7f
            )
        )
        var sawNibble = false
        var sawBite = false
        val rng = Random(42)
        repeat(120) {
            val tick = WaterScene.tickShadows(
                shadows = shadows,
                dtSec = 0.05f,
                isCastWaiting = true,
                bobberXNorm = 0.50f,
                bobberYNorm = 0.75f,
                equippedTackle = worms,
                random = rng
            )
            shadows = tick.shadows
            if (tick.nibblePulseEvent) sawNibble = true
            if (tick.bitingShadow != null) sawBite = true
        }
        assertTrue("Expected at least one nibble before bite", sawNibble)
        assertTrue("Expected compatible shadow to commit to BITING", sawBite)

        // 2. Incompatible Tier 4 Artificial Lure vs COMMON Bluegill -> REJECTED with '?'
        var rejectedShadows = listOf(
            ActiveShadow(
                id = 2L,
                hookedFish = hookedBluegill,
                depthZone = DepthZone.SURFACE,
                xNorm = 0.50f,
                yNorm = 0.24f,
                facingRight = true,
                speedPerSec = 0.08f,
                sizeScale = 0.7f
            )
        )
        var sawRejectionWithQuestionMark = false
        repeat(60) {
            val tick = WaterScene.tickShadows(
                shadows = rejectedShadows,
                dtSec = 0.05f,
                isCastWaiting = true,
                bobberXNorm = 0.50f,
                bobberYNorm = 0.24f,
                equippedTackle = trophyPlug,
                random = rng
            )
            rejectedShadows = tick.shadows
            if (tick.rejectedShadow?.showQuestionMark == true &&
                tick.rejectedShadow?.behavior == ShadowBehavior.REJECTED
            ) {
                sawRejectionWithQuestionMark = true
            }
        }
        assertTrue("Expected incompatible shadow to show '?' and reject", sawRejectionWithQuestionMark)
    }

    @Test
    fun visualAssetRegistryAndDownsampler_resolveEveryFamilyBiomeThemeTackleAndSampleSize() {
        FishBodyShape.entries.forEach { shape ->
            assertNotEquals("Missing grayscale base for $shape", 0, VisualAssetRegistry.grayscaleBaseRes(shape))
        }
        PatternType.entries.filter { it != PatternType.COUNTERSHADE_CLEAN }.forEach { pattern ->
            assertNotEquals("Missing mask for $pattern", 0, VisualAssetRegistry.patternMaskRes(pattern) ?: 0)
        }
        assertNotEquals(0, VisualAssetRegistry.bellyMaskRes())
        assertNotEquals(0, VisualAssetRegistry.finsMaskRes())
        assertNotEquals(0, VisualAssetRegistry.tankGlassOverlayRes())

        WaterBody.entries.forEach { biome ->
            val layers = VisualAssetRegistry.biomeLayers(biome)
            assertNotEquals(0, layers.backgroundRes)
            assertNotEquals(0, layers.waterDepthOverlayRes)
            assertNotEquals(0, layers.forePropsRes)
        }
        WidgetTheme.entries.forEach { theme ->
            assertNotEquals(0, VisualAssetRegistry.widgetThemeFrameRes(theme))
        }
        Rarity.entries.forEach { rarity ->
            assertNotEquals(0, VisualAssetRegistry.rarityBadgeRes(rarity))
        }
        DepthZone.entries.forEach { zone ->
            assertNotEquals(0, VisualAssetRegistry.depthShadowRes(zone))
        }
        TackleCatalog.lures.forEach { tackle ->
            assertNotEquals("Missing icon for ${tackle.id}", 0, VisualAssetRegistry.tackleIconRes(tackle.id))
        }

        // Verify safe Bitmap downsampling calculation
        assertEquals(1, FishSpriteRenderer.calculateInSampleSize(512, 308, 384, 232))
        assertEquals(2, FishSpriteRenderer.calculateInSampleSize(2048, 1232, 640, 320))
        assertEquals(8, FishSpriteRenderer.calculateInSampleSize(4096, 2464, 512, 308))
    }

    @Test
    fun castLanding_isBilaterallySymmetricalAndReachesFullWaterRange() {
        val powers = listOf(0.15f, 0.50f, 0.80f, 1.0f)
        val angles = listOf(0.25f, 0.60f, 1.0f)

        DepthZone.entries.forEach { zone ->
            powers.forEach { power ->
                val center = FishingEngine.computeCastLanding(zone, power, 0f)
                assertEquals("Center cast must land at x=0.50", 0.50f, center.xNorm, 0.0001f)
                assertTrue(
                    "Landing Y must stay inside playable water bounds",
                    center.yNorm in FishingEngine.WATER_MIN_Y_NORM..FishingEngine.WATER_MAX_Y_NORM
                )

                angles.forEach { angle ->
                    val left = FishingEngine.computeCastLanding(zone, power, -angle)
                    val right = FishingEngine.computeCastLanding(zone, power, angle)
                    assertTrue("Negative angle must land left of center", left.xNorm < 0.50f)
                    assertTrue("Positive angle must land right of center", right.xNorm > 0.50f)
                    assertEquals(
                        "Left and right casts must be bilaterally symmetrical around x=0.50",
                        1.0f,
                        left.xNorm + right.xNorm,
                        0.0001f
                    )
                    assertEquals(left.yNorm, right.yNorm, 0.0001f)
                }
            }

            // Full power cast must reach far out near the horizon even for bottom baits
            val farCast = FishingEngine.computeCastLanding(zone, 1.0f, 0f)
            val nearCast = FishingEngine.computeCastLanding(zone, 0.1f, 0f)
            assertTrue("Full power cast should reach far water (<= 0.15)", farCast.yNorm <= 0.15f)
            assertTrue("Low power cast should land near dock (>= 0.70)", nearCast.yNorm >= 0.70f)
            assertTrue(
                "Far cast distance in feet should exceed near cast",
                FishingEngine.computeCastDistanceFeet(farCast.yNorm) >
                    FishingEngine.computeCastDistanceFeet(nearCast.yNorm)
            )
        }
    }

    @Test
    fun reelingProfile_smallFishReelInSignificantlyFasterThanLargeTrophyFish() {
        val canePole = TackleCatalog.rodById("cane_pole")
        val worms = TackleCatalog.lureById("bobber_worm")
        val bluegill = SpeciesCatalog.byId("bluegill")!!
        val tarpon = SpeciesCatalog.byId("tarpon")!!

        val smallBluegill = FishingEngine.buildHookedFish(
            chosen = bluegill,
            spot = WaterBody.FRESHWATER_CANAL,
            lure = worms,
            castPower = 0.5f,
            random = Random(3)
        ).copy(weightOz = 6)

        val giantTarpon = FishingEngine.buildHookedFish(
            chosen = tarpon,
            spot = WaterBody.OFFSHORE_REEF_PIER,
            lure = TackleCatalog.lureById("bucktail_jig"),
            castPower = 0.85f,
            random = Random(3)
        ).copy(weightOz = 960)

        val smallProfile = FishingEngine.computeReelingProfile(smallBluegill, canePole)
        val trophyProfile = FishingEngine.computeReelingProfile(giantTarpon, canePole)

        val smallSteadyReelSec = (1f - smallProfile.startingProgress) / smallProfile.reelGainPerSec
        val trophySteadyReelSec = (1f - trophyProfile.startingProgress) / trophyProfile.reelGainPerSec

        assertTrue(
            "Small 6 oz fish should reel in within ~3.0s steady (was ${smallSteadyReelSec}s)",
            smallSteadyReelSec <= 3.0f
        )
        assertTrue(
            "Giant trophy fish should take much longer to reel in than a small fish ($trophySteadyReelSec vs $smallSteadyReelSec)",
            trophySteadyReelSec >= smallSteadyReelSec * 2.2f
        )
        assertTrue(
            "Small fish should build less line tension than a giant trophy",
            smallProfile.steadyTensionRisePerSec < trophyProfile.steadyTensionRisePerSec
        )
    }
}
