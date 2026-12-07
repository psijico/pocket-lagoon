package com.dreamscoping.pocketlagoon.data

import kotlin.random.Random

object WeightedSpawnEngine {
    const val PREFERRED_LURE_MULTIPLIER = 1.75
    const val PREFERRED_BIOME_MORPH_MULTIPLIER = 1.5
    const val RARE_LUCK_WEIGHT_PER_LEVEL = 1.0
    const val TROPHY_LUCK_WEIGHT_PER_LEVEL = 0.5
    const val TENSION_SNAP_LURE_BREAK_CHANCE = 0.35f

    fun computeCoverSnagChance(tackle: LureItem, biome: WaterBody): Float {
        if (tackle.isConsumable || tackle.snagRisk <= 0f) return 0f
        return (tackle.snagRisk + biome.coverSnagBonus).coerceIn(0.02f, 0.055f)
    }

    fun rollCoverSnag(
        tackle: LureItem,
        biome: WaterBody,
        random: Random = Random.Default
    ): Boolean {
        val chance = computeCoverSnagChance(tackle, biome)
        return chance > 0f && random.nextFloat() < chance
    }

    fun rollTensionBreakOff(
        tackle: LureItem,
        random: Random = Random.Default
    ): Boolean {
        if (tackle.isConsumable) return false
        return random.nextFloat() < TENSION_SNAP_LURE_BREAK_CHANCE
    }

    fun computeEffectiveWeight(
        species: SpeciesDef,
        equippedLureId: String,
        rodLuckLevel: Int
    ): Double {
        val safeLuck = rodLuckLevel.coerceAtLeast(0)
        var weight = species.baseSpawnWeight

        if (species.preferredLureId == equippedLureId) {
            weight *= PREFERRED_LURE_MULTIPLIER
        }

        weight += when (species.rarity) {
            Rarity.RARE -> RARE_LUCK_WEIGHT_PER_LEVEL * safeLuck
            Rarity.TROPHY -> TROPHY_LUCK_WEIGHT_PER_LEVEL * safeLuck
            Rarity.COMMON, Rarity.UNCOMMON -> 0.0
        }

        return weight.coerceAtLeast(0.01)
    }

    /**
     * Pool weight used by [rollCatch]. [tierCountInPool] is how many species of this
     * rarity remain in the draw pool, so a biome with many commons does not drown out
     * the rare tiers. Luck scales that share. [computeEffectiveWeight] keeps the older
     * flat-luck formula for callers and tests that pass a single species.
     */
    fun computeNormalizedWeight(
        species: SpeciesDef,
        equippedLureId: String,
        rodLuckLevel: Int,
        tierCountInPool: Int
    ): Double {
        val safeLuck = rodLuckLevel.coerceAtLeast(0)
        val share = species.baseSpawnWeight / tierCountInPool.coerceAtLeast(1).toDouble()
        var weight = share
        if (species.preferredLureId == equippedLureId) {
            weight *= PREFERRED_LURE_MULTIPLIER
        }
        val luckMultiplier = when (species.rarity) {
            Rarity.RARE -> 1.0 + 0.08 * safeLuck
            Rarity.TROPHY -> 1.0 + 0.12 * safeLuck
            Rarity.COMMON, Rarity.UNCOMMON -> 1.0
        }
        return (weight * luckMultiplier).coerceAtLeast(0.01)
    }

    fun rollCatch(
        pool: List<SpeciesDef>,
        equippedLureId: String,
        rodLuckLevel: Int,
        random: Random = Random.Default
    ): SpeciesDef {
        require(pool.isNotEmpty()) { "Spawn pool must not be empty" }

        val lure = TackleCatalog.lureById(equippedLureId)
        val compatible = pool.filter { lure.isCompatibleWith(it.rarity) }
        val drawPool = compatible.ifEmpty { pool }
        val tierCounts = drawPool.groupingBy { it.rarity }.eachCount()
        val weightedPool = drawPool.map { species ->
            species to computeNormalizedWeight(
                species = species,
                equippedLureId = equippedLureId,
                rodLuckLevel = rodLuckLevel,
                tierCountInPool = tierCounts[species.rarity] ?: 1
            )
        }
        val totalWeight = weightedPool.sumOf { it.second }
        var draw = random.nextDouble() * totalWeight

        for ((species, weight) in weightedPool) {
            draw -= weight
            if (draw <= 0.0) {
                return species
            }
        }
        return drawPool.last()
    }

    fun computeVariantEffectiveWeight(
        variant: FishColorVariant,
        currentBiome: WaterBody
    ): Double {
        val boost = if (currentBiome in variant.preferredBiomes) {
            PREFERRED_BIOME_MORPH_MULTIPLIER
        } else {
            1.0
        }
        return (variant.spawnWeight * boost).coerceAtLeast(0.01)
    }

    fun rollColorVariant(
        species: SpeciesDef,
        currentBiome: WaterBody,
        random: Random = Random.Default
    ): FishColorVariant {
        val variants = species.variants
        require(variants.isNotEmpty()) { "Species ${species.id} must define at least one color variant" }
        if (variants.size == 1) return variants.first()

        val weighted = variants.map { it to computeVariantEffectiveWeight(it, currentBiome) }
        val totalWeight = weighted.sumOf { it.second }
        var draw = random.nextDouble() * totalWeight

        for ((variant, weight) in weighted) {
            draw -= weight
            if (draw <= 0.0) {
                return variant
            }
        }
        return variants.last()
    }
}
