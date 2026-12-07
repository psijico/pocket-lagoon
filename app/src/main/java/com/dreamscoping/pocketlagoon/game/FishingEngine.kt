package com.dreamscoping.pocketlagoon.game

import com.dreamscoping.pocketlagoon.data.DepthZone
import com.dreamscoping.pocketlagoon.data.FishCatchEntity
import com.dreamscoping.pocketlagoon.data.FishColorVariant
import com.dreamscoping.pocketlagoon.data.LureItem
import com.dreamscoping.pocketlagoon.data.Rarity
import com.dreamscoping.pocketlagoon.data.RodItem
import com.dreamscoping.pocketlagoon.data.SpeciesCatalog
import com.dreamscoping.pocketlagoon.data.SpeciesDef
import com.dreamscoping.pocketlagoon.data.WaterBody
import com.dreamscoping.pocketlagoon.data.WeightedSpawnEngine
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.random.Random

data class CastLanding(
    val xNorm: Float,
    val yNorm: Float
)

data class ReelingProfile(
    val startingProgress: Float,
    val startingTension: Float,
    val reelGainPerSec: Float,
    val steadyTensionRisePerSec: Float,
    val surgeTensionRisePerSec: Float,
    val calmTensionDropPerSec: Float,
    val surgeTensionDropPerSec: Float,
    val calmPullBackPerSec: Float,
    val surgePullBackPerSec: Float,
    val initialCalmMinSec: Float,
    val initialCalmMaxSec: Float,
    val surgeDurationSec: Float,
    val calmDurationSec: Float,
    val surgeProgressPenalty: Float
)

data class HookedFish(
    val species: SpeciesDef,
    val variant: FishColorVariant,
    val rarity: Rarity,
    val weightOz: Int,
    val lengthTenthsIn: Int,
    val sellCoins: Int,
    val keepXp: Int,
    val releaseXp: Int,
    val releaseTrophyTokens: Int,
    val isFirstDiscovery: Boolean,
    val isNewPersonalBest: Boolean,
    val waterBody: WaterBody,
    val lureId: String
) {
    val hasDoubleXpBonus: Boolean
        get() = isFirstDiscovery || isNewPersonalBest

    fun toEntity(
        caughtAtEpochMs: Long,
        isPinned: Boolean,
        isInLocker: Boolean = false
    ): FishCatchEntity = FishCatchEntity(
        speciesId = species.id,
        commonName = species.commonName,
        latinName = species.latinName,
        variantId = variant.variantId,
        variantLabel = variant.label,
        weightOz = weightOz,
        lengthTenthsIn = lengthTenthsIn,
        rarity = rarity,
        waterBody = waterBody,
        lureId = lureId,
        caughtAtEpochMs = caughtAtEpochMs,
        isPinnedToWidget = isPinned,
        isInLocker = isInLocker,
        coinValue = sellCoins,
        xpValue = releaseXp,
        tokenValue = releaseTrophyTokens
    )
}

object FishingEngine {

    fun rollHookedFish(
        spot: WaterBody,
        rod: RodItem,
        lure: LureItem,
        castPower: Float,
        previousCatchCountForSpecies: (String) -> Int = { 0 },
        previousBestWeightForSpecies: (String) -> Int? = { null },
        random: Random = Random.Default
    ): HookedFish {
        val pool = SpeciesCatalog.forWaterBody(spot).ifEmpty { SpeciesCatalog.all }
        val chosen = WeightedSpawnEngine.rollCatch(
            pool = pool,
            equippedLureId = lure.id,
            rodLuckLevel = rod.rodLuckLevel,
            random = random
        )
        return buildHookedFish(
            chosen = chosen,
            spot = spot,
            lure = lure,
            castPower = castPower,
            previousCatchCountForSpecies = previousCatchCountForSpecies,
            previousBestWeightForSpecies = previousBestWeightForSpecies,
            random = random
        )
    }

    fun buildHookedFish(
        chosen: SpeciesDef,
        spot: WaterBody,
        lure: LureItem,
        castPower: Float,
        previousCatchCountForSpecies: (String) -> Int = { 0 },
        previousBestWeightForSpecies: (String) -> Int? = { null },
        random: Random = Random.Default
    ): HookedFish {
        val variant = WeightedSpawnEngine.rollColorVariant(
            species = chosen,
            currentBiome = spot,
            random = random
        )

        // Sweet-spot casts (0.65..0.95) nudge fish size upward slightly
        val sweetSpotNudge = if (castPower in 0.65f..0.95f) 0.14f else 0f
        val sizeFraction = (random.nextFloat() * 0.88f + sweetSpotNudge).coerceIn(0.05f, 1.0f)

        val weightOz = (chosen.minWeightOz + (chosen.maxWeightOz - chosen.minWeightOz) * sizeFraction)
            .roundToInt()
            .coerceIn(chosen.minWeightOz, chosen.maxWeightOz)

        val lengthFraction = (sizeFraction + (random.nextFloat() - 0.5f) * 0.12f).coerceIn(0.05f, 1.0f)
        val lengthTenthsIn = (chosen.minLengthTenthsIn +
            (chosen.maxLengthTenthsIn - chosen.minLengthTenthsIn) * lengthFraction)
            .roundToInt()
            .coerceIn(chosen.minLengthTenthsIn, chosen.maxLengthTenthsIn)

        val weightMultiplier = 0.85f + sizeFraction * 0.65f
        val sellCoins = (chosen.baseCoinValue * chosen.rarity.coinMultiplier * weightMultiplier)
            .roundToInt()
            .coerceAtLeast(10)

        val prevCount = previousCatchCountForSpecies(chosen.id)
        val prevBest = previousBestWeightForSpecies(chosen.id)
        val isFirstDiscovery = prevCount == 0
        val isNewPersonalBest = !isFirstDiscovery && prevBest != null && weightOz > prevBest

        val xpMultiplier = if (isFirstDiscovery || isNewPersonalBest) 2 else 1
        val keepXp = chosen.baseXpValue * xpMultiplier
        val releaseXp = (keepXp * 1.5f).roundToInt()
        val releaseTokens = chosen.baseTokenValue

        return HookedFish(
            species = chosen,
            variant = variant,
            rarity = chosen.rarity,
            weightOz = weightOz,
            lengthTenthsIn = lengthTenthsIn,
            sellCoins = sellCoins,
            keepXp = keepXp,
            releaseXp = releaseXp,
            releaseTrophyTokens = releaseTokens,
            isFirstDiscovery = isFirstDiscovery,
            isNewPersonalBest = isNewPersonalBest,
            waterBody = spot,
            lureId = lure.id
        )
    }

    fun computeBiteWaitMs(lure: LureItem, random: Random = Random.Default): Long {
        val baseMs = random.nextLong(2100L, 4200L)
        return (baseMs / lure.biteSpeedMultiplier).toLong().coerceIn(1400L, 4200L)
    }

    const val WATER_MIN_Y_NORM = 0.08f
    const val WATER_MAX_Y_NORM = 0.88f

    /**
     * Computes a bilaterally symmetrical bobber landing point across the full water surface
     * from a centered rod (`xNorm = 0.50f`).
     * - [castAngle] in `-1f..+1f` (`-45°` far left to `+45°` far right; `0f` = dead center).
     * - [castPower] in `0.05f..1f` reaches from near the dock (`0.84f`) all the way to far water (`0.10f`).
     */
    fun computeCastLanding(
        depthZone: DepthZone,
        castPower: Float,
        castAngle: Float
    ): CastLanding {
        val clampedPower = castPower.coerceIn(0.05f, 1.0f)
        val clampedAngle = castAngle.coerceIn(-1.0f, 1.0f)
        val lateralReach = 0.24f + clampedPower * 0.16f
        val xNorm = (0.50f + clampedAngle * lateralReach).coerceIn(0.08f, 0.92f)
        // Full-water reach: low power lands near dock (0.84f), full power casts far out (0.10f)
        val yNorm = (0.84f - clampedPower * 0.74f).coerceIn(WATER_MIN_Y_NORM, WATER_MAX_Y_NORM)
        return CastLanding(xNorm = xNorm, yNorm = yNorm)
    }

    /** Approximate cozy cast distance in feet (8 ft near dock up to 52 ft far out near horizon). */
    fun computeCastDistanceFeet(yNorm: Float): Int {
        val normalizedFar = (1f - ((yNorm - WATER_MIN_Y_NORM) / (WATER_MAX_Y_NORM - WATER_MIN_Y_NORM)))
            .coerceIn(0f, 1f)
        return (8f + normalizedFar * 44f).roundToInt()
    }

    /** Resolves which depth band a dropped bobber sits in. */
    fun depthZoneForYNorm(yNorm: Float): DepthZone = when {
        yNorm <= 0.36f -> DepthZone.SURFACE
        yNorm <= 0.65f -> DepthZone.MID_COLUMN
        else -> DepthZone.BOTTOM
    }

    /**
     * Scales reel-in speed, tension build, and surge cadence by both actual rolled fish weight
     * and species fight difficulty so small panfish reel in briskly (~2-3s) while heavy trophies
     * still deliver a thrilling multi-surge battle.
     */
    fun computeReelingProfile(
        fish: HookedFish,
        rod: RodItem
    ): ReelingProfile {
        val minLog = ln(4.0).toFloat()
        val maxLog = ln(640.0).toFloat()
        val weightLog = ln(fish.weightOz.coerceAtLeast(2).toDouble()).toFloat()
        val sizeHeaviness = ((weightLog - minLog) / (maxLog - minLog)).coerceIn(0f, 1f)
        val fightLoad = (sizeHeaviness * 0.60f + fish.species.fightDifficulty * 0.40f).coerceIn(0.08f, 1f)

        val startingProgress = (0.34f - fightLoad * 0.12f).coerceIn(0.20f, 0.34f)
        val startingTension = (0.18f + fightLoad * 0.10f).coerceIn(0.18f, 0.28f)
        val reelGainPerSec = ((0.35f - fightLoad * 0.245f).coerceIn(0.095f, 0.35f)) * rod.reelSpeedMultiplier
        val steadyTensionRise = (0.11f + fightLoad * 0.22f) / rod.tensionToleranceMultiplier
        val surgeTensionRise = (0.30f + fightLoad * 0.48f) / rod.tensionToleranceMultiplier
        val calmPullBack = 0.008f + fightLoad * 0.014f
        val surgePullBack = 0.018f + fightLoad * 0.036f
        val initialCalmMin = (2.25f - fightLoad * 0.95f).coerceIn(1.20f, 2.25f)
        val initialCalmMax = (initialCalmMin + 0.75f).coerceAtLeast(initialCalmMin + 0.35f)
        val surgeDuration = (0.55f + fightLoad * 0.85f).coerceIn(0.55f, 1.45f)
        val calmDuration = (1.95f - fightLoad * 0.55f).coerceIn(1.30f, 2.00f)

        return ReelingProfile(
            startingProgress = startingProgress,
            startingTension = startingTension,
            reelGainPerSec = reelGainPerSec,
            steadyTensionRisePerSec = steadyTensionRise,
            surgeTensionRisePerSec = surgeTensionRise,
            calmTensionDropPerSec = 0.46f,
            surgeTensionDropPerSec = 0.28f,
            calmPullBackPerSec = calmPullBack,
            surgePullBackPerSec = surgePullBack,
            initialCalmMinSec = initialCalmMin,
            initialCalmMaxSec = initialCalmMax,
            surgeDurationSec = surgeDuration,
            calmDurationSec = calmDuration,
            surgeProgressPenalty = 0.55f
        )
    }
}
