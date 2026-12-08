package com.dreamscoping.pocketlagoon.data

/** Pure economy transition. Idempotency and persistence belong to the enclosing Room transaction. */
internal object SettlementRules {
    fun apply(current: GamePrefs, fish: FishCatchEntity, disposition: CatchDisposition, baitId: String?): GamePrefs {
        require(disposition != CatchDisposition.LEGACY)
        require(fish.coinValue >= 0 && fish.keepXpValue >= 0 && fish.xpValue >= 0 && fish.tokenValue >= 0)
        var next = when (disposition) {
            CatchDisposition.SOLD -> current.copy(coins = add(current.coins, fish.coinValue),
                anglerXp = add(current.anglerXp, fish.keepXpValue))
            CatchDisposition.RELEASED -> current.copy(anglerXp = add(current.anglerXp, fish.xpValue),
                trophyTokens = add(current.trophyTokens, fish.tokenValue))
            CatchDisposition.LOCKER -> current
            CatchDisposition.LEGACY -> error("Not a settlement action")
        }
        if (baitId != null) {
            require(TackleCatalog.naturalBaits.any { it.id == baitId }) { "Not natural bait: $baitId" }
            val count = next.baitCount(baitId)
            // A previous cast's asynchronous debit may have used the final bait before the
            // UI observed it. The fish already exists: allow saving it without a negative debit.
            next = next.copy(baitCounts = next.baitCounts + (baitId to (count - 1).coerceAtLeast(0)))
            if (count <= 1 && next.equippedLureId == baitId) {
                next = next.copy(equippedLureId = next.findFirstUsableTackleId() ?: baitId)
            }
        }
        return next
    }

    private fun add(value: Int, delta: Int): Int =
        (value.toLong() + delta).coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
}
