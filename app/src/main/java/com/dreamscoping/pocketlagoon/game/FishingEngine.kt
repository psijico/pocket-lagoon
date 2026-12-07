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
import kotlin.math.roundToLong
import kotlin.random.Random

data class CastLanding(
    val xNorm: Float,
    val yNorm: Float
)

/**
 * Immutable snapshot of the gear and spot a cast was made with. Everything that resolves the cast
 * (fight profile, bait consumption, snag/break-off rolls, rewards, persisted lureId) reads from here,
 * so Store purchases or equip changes mid-fight only affect the *next* cast.
 */
data class CastSession(
    val id: String,
    val lure: LureItem,
    val rod: RodItem,
    val spot: WaterBody,
    val castPower: Float,
    /** True only for hold-and-release button casts landed in [FishingEngine.SWEET_SPOT]. */
    val isSkillCast: Boolean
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
        tokenValue = releaseTrophyTokens,
        keepXpValue = keepXp
    )
}

object FishingEngine {

    /** Button-cast power range that counts as a skill cast (longer bite window). */
    val SWEET_SPOT = 0.65f..0.95f

    const val BASE_BITE_WINDOW_MS = 1950L
    const val SKILL_CAST_BITE_WINDOW_BONUS = 1.25f

    fun biteWindowMs(session: CastSession?): Long =
        if (session?.isSkillCast == true) {
            (BASE_BITE_WINDOW_MS * SKILL_CAST_BITE_WINDOW_BONUS).roundToLong()
        } else {
            BASE_BITE_WINDOW_MS
        }

    fun rollHookedFish(
        spot: WaterBody,
        rod: RodItem,
        lure: LureItem,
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
            previousCatchCountForSpecies = previousCatchCountForSpecies,
            previousBestWeightForSpecies = previousBestWeightForSpecies,
            random = random
        )
    }

    fun buildHookedFish(
        chosen: SpeciesDef,
        spot: WaterBody,
        lure: LureItem,
        previousCatchCountForSpecies: (String) -> Int = { 0 },
        previousBestWeightForSpecies: (String) -> Int? = { null },
        random: Random = Random.Default
    ): HookedFish {
        val variant = WeightedSpawnEngine.rollColorVariant(
            species = chosen,
            currentBiome = spot,
            random = random
        )

        // Size is fixed when the fish is spawned (it is already visible as a silhouette), so cast
        // skill does not influence it. Range matches the old always-nudged distribution (0.12..1.0).
        val sizeFraction = (0.12f + random.nextFloat() * 0.88f).coerceIn(0.05f, 1.0f)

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

        val unsettled = HookedFish(
            species = chosen,
            variant = variant,
            rarity = chosen.rarity,
            weightOz = weightOz,
            lengthTenthsIn = lengthTenthsIn,
            sellCoins = sellCoins,
            keepXp = 0,
            releaseXp = 0,
            releaseTrophyTokens = chosen.baseTokenValue,
            isFirstDiscovery = false,
            isNewPersonalBest = false,
            waterBody = spot,
            lureId = lure.id
        )
        return settleProgress(
            fish = unsettled,
            previousCatchCount = previousCatchCountForSpecies(chosen.id),
            previousBestWeightOz = previousBestWeightForSpecies(chosen.id)
        )
    }

    /**
     * Recomputes first-discovery / personal-best flags and the XP they drive from catch history.
     * Called again at hook-set so a fish spawned before an earlier catch of the same species
     * doesn't keep a stale 2x bonus.
     */
    fun settleProgress(
        fish: HookedFish,
        previousCatchCount: Int,
        previousBestWeightOz: Int?
    ): HookedFish {
        val isFirstDiscovery = previousCatchCount == 0
        val isNewPersonalBest = !isFirstDiscovery && previousBestWeightOz != null && fish.weightOz > previousBestWeightOz
        val xpMultiplier = if (isFirstDiscovery || isNewPersonalBest) 2 else 1
        val keepXp = fish.species.baseXpValue * xpMultiplier
        return fish.copy(
            keepXp = keepXp,
            releaseXp = (keepXp * 1.5f).roundToInt(),
            isFirstDiscovery = isFirstDiscovery,
            isNewPersonalBest = isNewPersonalBest
        )
    }

    /** Finalizes a spawned fish for the cast that hooked it: authoritative history + cast gear/spot. */
    fun settleForCast(
        fish: HookedFish,
        session: CastSession,
        history: List<FishCatchEntity>
    ): HookedFish {
        val sameSpecies = history.filter { it.speciesId == fish.species.id }
        return settleProgress(
            fish = fish,
            previousCatchCount = sameSpecies.size,
            previousBestWeightOz = sameSpecies.maxOfOrNull { it.weightOz }
        ).copy(waterBody = session.spot, lureId = session.lure.id)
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
