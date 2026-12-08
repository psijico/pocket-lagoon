package com.dreamscoping.pocketlagoon.data

data class SpotMasteryStatus(
    val spot: WaterBody,
    val caughtSpecies: Int,
    val totalSpecies: Int,
    val claimed: Boolean
) {
    val isMastered: Boolean get() = totalSpecies > 0 && caughtSpecies >= totalSpecies
    val canClaim: Boolean get() = isMastered && !claimed
    val rewardCoins: Int get() = SpotMastery.rewardCoins(spot)
    val rewardTokens: Int get() = SpotMastery.rewardTokens(spot)
}

/** A spot is mastered once every species native to it has been caught there. */
object SpotMastery {
    fun rewardCoins(spot: WaterBody): Int = 150 + 100 * spot.ordinal

    fun rewardTokens(spot: WaterBody): Int = 2 + spot.ordinal / 2

    fun status(spot: WaterBody, catches: List<FishCatchEntity>, claimed: Set<WaterBody>): SpotMasteryStatus {
        val native = SpeciesCatalog.forWaterBody(spot).mapTo(HashSet()) { it.id }
        val caught = catches.asSequence()
            .filter { it.waterBody == spot && it.speciesId in native }
            .mapTo(HashSet()) { it.speciesId }
        return SpotMasteryStatus(spot, caught.size, native.size, spot in claimed)
    }

    fun all(catches: List<FishCatchEntity>, claimed: Set<WaterBody>): Map<WaterBody, SpotMasteryStatus> =
        WaterBody.entries.associateWith { status(it, catches, claimed) }
}
