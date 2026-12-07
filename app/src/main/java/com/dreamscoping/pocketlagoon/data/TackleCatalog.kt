package com.dreamscoping.pocketlagoon.data

enum class TackleCategory(val displayName: String) {
    NATURAL_BAIT("Natural Bait"),
    ARTIFICIAL_LURE("Artificial Lure")
}

data class RodItem(
    val id: String,
    val tier: Int,
    val name: String,
    val description: String,
    val costCoins: Int,
    val rodLuckLevel: Int,
    val tensionToleranceMultiplier: Float,
    val reelSpeedMultiplier: Float
)

data class LureItem(
    val id: String,
    val name: String,
    val description: String,
    val category: TackleCategory,
    val isConsumable: Boolean,
    val tier: Int,
    val depthZone: DepthZone,
    val costCoins: Int,
    val packSize: Int = 1,
    val snagRisk: Float = 0f,
    val biteSpeedMultiplier: Float = 1.0f
) {
    val replacementCost: Int
        get() = (costCoins * 0.5).toInt().coerceAtLeast(1)

    /**
     * Natural Baits cascade downward (accept all fish tiers <= bait.tier).
     * Artificial Lures filter out lower-tier bycatch:
     * - Tier 3 ignores COMMON (Tier 1)
     * - Tier 4 ignores COMMON & UNCOMMON (Tiers 1–2)
     */
    fun isCompatibleWith(rarity: Rarity): Boolean = when (category) {
        TackleCategory.NATURAL_BAIT -> rarity.tier <= tier
        TackleCategory.ARTIFICIAL_LURE -> when {
            tier >= 4 -> rarity.tier >= Rarity.RARE.tier
            tier == 3 -> rarity.tier >= Rarity.UNCOMMON.tier
            else -> true
        }
    }

    /** Natural baits grant a -25% faster inspect/bite timer. */
    val inspectTimeMultiplier: Float
        get() = if (category == TackleCategory.NATURAL_BAIT) 0.75f else 1.0f
}

typealias TackleItem = LureItem

object TackleCatalog {
    const val DEFAULT_ROD_ID = "cane_pole"
    const val DEFAULT_LURE_ID = "bobber_worm"
    const val EMERGENCY_WORM_ID = "bobber_worm"
    const val EMERGENCY_WORM_GRANT = 5
    const val STARTING_WORM_COUNT = 10

    val rods: List<RodItem> = listOf(
        RodItem(
            id = "cane_pole",
            tier = 1,
            name = "Bamboo Cane Pole",
            description = "Tier 1 starter rod. Nimble for dawn canals & panfish.",
            costCoins = 0,
            rodLuckLevel = 0,
            tensionToleranceMultiplier = 1.0f,
            reelSpeedMultiplier = 1.0f
        ),
        RodItem(
            id = "fiberglass_spinner",
            tier = 2,
            name = "Fiberglass Spinner",
            description = "Tier 2 flex tip cushions swamp & spring runs (+1 Luck, +20% tolerance).",
            costCoins = 80,
            rodLuckLevel = 1,
            tensionToleranceMultiplier = 1.20f,
            reelSpeedMultiplier = 1.12f
        ),
        RodItem(
            id = "graphite_pro",
            tier = 3,
            name = "Graphite Marsh Rod",
            description = "Tier 3 crisp backbone for pickerel, gar & bass (+3 Luck, +42% tolerance).",
            costCoins = 190,
            rodLuckLevel = 3,
            tensionToleranceMultiplier = 1.42f,
            reelSpeedMultiplier = 1.24f
        ),
        RodItem(
            id = "coastal_trophy",
            tier = 4,
            name = "Coastal Flats Rig",
            description = "Tier 4 salt-sealed drag for snook, drum & tarpon (+5 Luck, +68% tolerance).",
            costCoins = 360,
            rodLuckLevel = 5,
            tensionToleranceMultiplier = 1.68f,
            reelSpeedMultiplier = 1.38f
        ),
        RodItem(
            id = "offshore_heavy",
            tier = 5,
            name = "Offshore Reef & Pier Heavy",
            description = "Tier 5 deep-blue lever drag built for grouper, mahi & sailfish (+8 Luck, +95% tolerance).",
            costCoins = 620,
            rodLuckLevel = 8,
            tensionToleranceMultiplier = 1.95f,
            reelSpeedMultiplier = 1.52f
        )
    )

    val naturalBaits: List<LureItem> = listOf(
        LureItem(
            id = "bobber_worm",
            name = "Red Wiggler Worms",
            description = "Tier 1 bottom bait. Cascades to Common fish with -25% faster bites.",
            category = TackleCategory.NATURAL_BAIT,
            isConsumable = true,
            tier = 1,
            depthZone = DepthZone.BOTTOM,
            costCoins = 15,
            packSize = 5,
            snagRisk = 0f,
            biteSpeedMultiplier = 1.25f
        ),
        LureItem(
            id = "cut_squid",
            name = "Fresh Cut Squid",
            description = "Tier 1 mid-water bait. Draws Common panfish, grunts & schoolies fast.",
            category = TackleCategory.NATURAL_BAIT,
            isConsumable = true,
            tier = 1,
            depthZone = DepthZone.MID_COLUMN,
            costCoins = 18,
            packSize = 5,
            snagRisk = 0f,
            biteSpeedMultiplier = 1.25f
        ),
        LureItem(
            id = "live_minnows",
            name = "Live Minnows",
            description = "Tier 2 mid-water bait. Cascades across Common & Uncommon shadows (-25% timer).",
            category = TackleCategory.NATURAL_BAIT,
            isConsumable = true,
            tier = 2,
            depthZone = DepthZone.MID_COLUMN,
            costCoins = 35,
            packSize = 5,
            snagRisk = 0f,
            biteSpeedMultiplier = 1.30f
        ),
        LureItem(
            id = "live_shrimp_bait",
            name = "Live Shrimp & Shiners",
            description = "Tier 3 bottom/estuary bait. Cascades across Common, Uncommon & Rare fish.",
            category = TackleCategory.NATURAL_BAIT,
            isConsumable = true,
            tier = 3,
            depthZone = DepthZone.BOTTOM,
            costCoins = 60,
            packSize = 5,
            snagRisk = 0f,
            biteSpeedMultiplier = 1.35f
        ),
        LureItem(
            id = "live_finger_mullet",
            name = "Live Finger Mullet",
            description = "Tier 3 surface bait. Cascades across Common, Uncommon & Rare surface hunters.",
            category = TackleCategory.NATURAL_BAIT,
            isConsumable = true,
            tier = 3,
            depthZone = DepthZone.SURFACE,
            costCoins = 65,
            packSize = 5,
            snagRisk = 0f,
            biteSpeedMultiplier = 1.35f
        ),
        LureItem(
            id = "rigged_ballyhoo",
            name = "Rigged Ballyhoo",
            description = "Tier 4 topwater natural bait. Attracts every tier up to Trophy pelagics.",
            category = TackleCategory.NATURAL_BAIT,
            isConsumable = true,
            tier = 4,
            depthZone = DepthZone.SURFACE,
            costCoins = 95,
            packSize = 4,
            snagRisk = 0f,
            biteSpeedMultiplier = 1.40f
        ),
        LureItem(
            id = "heavy_cut_bait",
            name = "Heavy Cut Bait",
            description = "Tier 4 deep natural bait. Attracts every bottom tier up to Trophy monsters.",
            category = TackleCategory.NATURAL_BAIT,
            isConsumable = true,
            tier = 4,
            depthZone = DepthZone.BOTTOM,
            costCoins = 95,
            packSize = 4,
            snagRisk = 0f,
            biteSpeedMultiplier = 1.40f
        )
    )

    val artificialLures: List<LureItem> = listOf(
        LureItem(
            id = "topwater_frog",
            name = "Hollow-Body Frog",
            description = "Tier 2 topwater lure. Reusable with 1.75x boost for Bass, Bowfin & Snakehead.",
            category = TackleCategory.ARTIFICIAL_LURE,
            isConsumable = false,
            tier = 2,
            depthZone = DepthZone.SURFACE,
            costCoins = 65,
            packSize = 1,
            snagRisk = 0.022f,
            biteSpeedMultiplier = 1.05f
        ),
        LureItem(
            id = "live_shrimp_jig",
            name = "Soft Plastic Shrimp Jig",
            description = "Tier 2 sinking jig. Reusable with 1.75x boost for Snook, Snappers, Flounder & Bonefish.",
            category = TackleCategory.ARTIFICIAL_LURE,
            isConsumable = false,
            tier = 2,
            depthZone = DepthZone.BOTTOM,
            costCoins = 90,
            packSize = 1,
            snagRisk = 0.028f,
            biteSpeedMultiplier = 1.10f
        ),
        LureItem(
            id = "crankbait_shad",
            name = "Silver Shad Crankbait",
            description = "Tier 3 mid-runner. Filters out Common bycatch & boosts Pickerel, Catfish & Gar 1.75x.",
            category = TackleCategory.ARTIFICIAL_LURE,
            isConsumable = false,
            tier = 3,
            depthZone = DepthZone.MID_COLUMN,
            costCoins = 140,
            packSize = 1,
            snagRisk = 0.030f,
            biteSpeedMultiplier = 1.14f
        ),
        LureItem(
            id = "gold_spoon",
            name = "Flash Gold Spoon",
            description = "Tier 3 mid-swimbait. Filters out Common bycatch & boosts Red Drum, Seatrout & Mackerel 1.75x.",
            category = TackleCategory.ARTIFICIAL_LURE,
            isConsumable = false,
            tier = 3,
            depthZone = DepthZone.MID_COLUMN,
            costCoins = 170,
            packSize = 1,
            snagRisk = 0.026f,
            biteSpeedMultiplier = 1.18f
        ),
        LureItem(
            id = "bucktail_jig",
            name = "Heavy Reef Bucktail",
            description = "Tier 4 deep trophy lure. Filters out Common & Uncommon; 1.75x boost for Tarpon & Groupers.",
            category = TackleCategory.ARTIFICIAL_LURE,
            isConsumable = false,
            tier = 4,
            depthZone = DepthZone.BOTTOM,
            costCoins = 320,
            packSize = 1,
            snagRisk = 0.036f,
            biteSpeedMultiplier = 1.22f
        ),
        LureItem(
            id = "offshore_skirt",
            name = "Trophy Topwater Plug",
            description = "Tier 4 surface trophy lure. Filters out Common & Uncommon; 1.75x boost for Mahi & Sailfish.",
            category = TackleCategory.ARTIFICIAL_LURE,
            isConsumable = false,
            tier = 4,
            depthZone = DepthZone.SURFACE,
            costCoins = 440,
            packSize = 1,
            snagRisk = 0.030f,
            biteSpeedMultiplier = 1.26f
        )
    )

    val lures: List<LureItem> = naturalBaits + artificialLures

    fun rodById(id: String): RodItem = rods.firstOrNull { it.id == id } ?: rods.first()

    fun lureById(id: String): LureItem = lures.firstOrNull { it.id == id } ?: naturalBaits.first()

    /** Rank-scaled natural bait reward granted when collecting the 3-hour passive Crab Trap / Minnow Bucket. */
    fun trapBaitRewardForRank(anglerRank: Int): Pair<LureItem, Int> = when {
        anglerRank >= 9 -> lureById("rigged_ballyhoo") to 4
        anglerRank >= 5 -> lureById("live_shrimp_bait") to 5
        anglerRank >= 3 -> lureById("live_minnows") to 5
        else -> lureById("bobber_worm") to 5
    }
}
