package com.dreamscoping.pocketlagoon.data

object TackleAdvisor {

    /**
     * Baits and lures the fish at [spot] prefer, best first. Each species votes for its preferred
     * tackle with its share of its rarity tier, mirroring how [WeightedSpawnEngine] draws fish.
     */
    fun bestTackleFor(spot: WaterBody, limit: Int = 3): List<LureItem> {
        val pool = SpeciesCatalog.forWaterBody(spot)
        val tierCounts = pool.groupingBy { it.rarity }.eachCount()
        return pool
            .groupBy { it.preferredLureId }
            .mapValues { (_, fans) -> fans.sumOf { it.baseSpawnWeight / (tierCounts[it.rarity] ?: 1) } }
            .entries
            .sortedByDescending { it.value }
            .mapNotNull { (id, _) -> TackleCatalog.lures.firstOrNull { it.id == id } }
            .take(limit)
    }

    /** Where most of the fish at [spot] feed. */
    fun dominantDepth(spot: WaterBody): DepthZone? =
        SpeciesCatalog.forWaterBody(spot).groupingBy { it.depthZone }.eachCount().maxByOrNull { it.value }?.key

    /** Equipped first, then what the player can use now, then by depth (top to bottom) and tier. */
    fun organize(items: List<LureItem>, prefs: GamePrefs): List<LureItem> = items.sortedWith(
        compareByDescending<LureItem> { it.id == prefs.equippedLureId }
            .thenByDescending { prefs.isTackleUsable(it) }
            .thenBy { it.depthZone.ordinal }
            .thenBy { it.tier }
            .thenBy { it.costCoins }
    )
}
