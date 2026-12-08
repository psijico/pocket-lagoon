package com.dreamscoping.pocketlagoon.data

enum class Rarity(
    val tier: Int,
    val label: String,
    val baseSpawnWeight: Double,
    val coinMultiplier: Float,
    val baseXp: Int,
    val releaseTrophyTokens: Int
) {
    COMMON(
        tier = 1,
        label = "Common",
        baseSpawnWeight = 60.0,
        coinMultiplier = 1.0f,
        baseXp = 35,
        releaseTrophyTokens = 0
    ),
    UNCOMMON(
        tier = 2,
        label = "Uncommon",
        baseSpawnWeight = 25.0,
        coinMultiplier = 1.45f,
        baseXp = 60,
        releaseTrophyTokens = 1
    ),
    RARE(
        tier = 3,
        label = "Rare",
        baseSpawnWeight = 11.0,
        coinMultiplier = 2.0f,
        baseXp = 95,
        releaseTrophyTokens = 2
    ),
    TROPHY(
        tier = 4,
        label = "Trophy",
        baseSpawnWeight = 4.0,
        coinMultiplier = 3.0f,
        baseXp = 155,
        releaseTrophyTokens = 4
    )
}

enum class DepthZone(
    val displayName: String,
    val shortLabel: String,
    val minYFraction: Float,
    val maxYFraction: Float,
    val shadowAlpha: Float
) {
    SURFACE(
        displayName = "Surface",
        shortLabel = "Top",
        minYFraction = 0.14f,
        maxYFraction = 0.34f,
        shadowAlpha = 0.80f
    ),
    MID_COLUMN(
        displayName = "Mid-Column",
        shortLabel = "Mid",
        minYFraction = 0.39f,
        maxYFraction = 0.63f,
        shadowAlpha = 0.66f
    ),
    BOTTOM(
        displayName = "Bottom",
        shortLabel = "Deep",
        minYFraction = 0.68f,
        maxYFraction = 0.88f,
        shadowAlpha = 0.52f
    );

    val centerYFraction: Float
        get() = (minYFraction + maxYFraction) * 0.5f
}

enum class WaterBody(
    val displayName: String,
    val subtitle: String,
    val timeOfDayLabel: String,
    val requiredRank: Int,
    val coverSnagBonus: Float
) {
    FRESHWATER_CANAL(
        displayName = "Freshwater Canal",
        subtitle = "Dawn-mist Florida canals with sunfish, bass & colorful exotics",
        timeOfDayLabel = "Dawn Mist",
        requiredRank = 1,
        coverSnagBonus = 0.0f
    ),
    LILY_PADS_SWAMP(
        displayName = "Lily Pads & Swamp",
        subtitle = "Shaded cypress sloughs hiding pickerel, bowfin & gar",
        timeOfDayLabel = "Shaded Swamp",
        requiredRank = 4,
        coverSnagBonus = 0.012f
    ),
    DEEP_RIVER_SPRINGS(
        displayName = "Deep River Springs",
        subtitle = "Crystal karst spring runs with river bass, catfish & sturgeon",
        timeOfDayLabel = "Spring Boil",
        requiredRank = 7,
        coverSnagBonus = 0.004f
    ),
    BRACKISH_ESTUARY(
        displayName = "Brackish Estuary & Mangroves",
        subtitle = "Golden-hour mangrove creeks where fresh & tidal waters mix",
        timeOfDayLabel = "Golden Hour",
        requiredRank = 10,
        coverSnagBonus = 0.012f
    ),
    GRASS_FLATS(
        displayName = "Grass Flats",
        subtitle = "Sunlit turquoise seagrass shallows with bonefish, seatrout & permit",
        timeOfDayLabel = "High Sun",
        requiredRank = 13,
        coverSnagBonus = 0.004f
    ),
    OFFSHORE_REEF_PIER(
        displayName = "Offshore Reef & Pier",
        subtitle = "Deep blue pilings & coral ledges for snappers, groupers & pelagics",
        timeOfDayLabel = "Deep Blue",
        requiredRank = 16,
        coverSnagBonus = 0.014f
    );

    companion object {
        fun fromStoredName(name: String?): WaterBody = when (name) {
            "LILY_PADS" -> LILY_PADS_SWAMP
            "BRACKISH_FLATS" -> BRACKISH_ESTUARY
            null -> FRESHWATER_CANAL
            else -> runCatching { valueOf(name) }.getOrDefault(FRESHWATER_CANAL)
        }
    }
}

enum class WidgetTheme(
    val displayName: String,
    val subtitle: String,
    val tokenCost: Int
) {
    LIVE_TANK(
        displayName = "Live Tank",
        subtitle = "Illuminated glass aquarium backdrop",
        tokenCost = 0
    ),
    WOOD_PLAQUE(
        displayName = "Wood Plaque",
        subtitle = "Warm cedar mount with brass trim",
        tokenCost = 3
    ),
    REEF_TANK(
        displayName = "Reef Tank",
        subtitle = "Turquoise coral lagoon with coral trim",
        tokenCost = 6
    ),
    NIGHT_GLOW(
        displayName = "Night Glow",
        subtitle = "Bioluminescent midnight tank with neon aura",
        tokenCost = 10
    )
}
