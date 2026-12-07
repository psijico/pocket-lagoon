package com.dreamscoping.pocketlagoon.data

enum class PatternType {
    COUNTERSHADE_CLEAN,
    LATERAL_LINE_STRIPE,
    VERTICAL_BARS,
    MOTTLED_NET,
    SPOTTED_BODY,
    TAIL_OCELLUS,
    MULTI_TAIL_OCELLUS,
    BANDED_REEF,
    PELAGIC_IRIDESCENT
}

enum class FishBodyShape {
    SUNFISH,
    BASS,
    CATFISH,
    PIKE_GAR,
    BOWFIN,
    SNOOK,
    DRUM,
    TROUT_MACKEREL,
    SNAPPER_GRUNT,
    FLATFISH,
    GROUPER_HOGFISH,
    SHARK_RAY,
    EEL,
    TARPON_JACK,
    MAHI_PELAGIC,
    BILLFISH
}

data class FishColorVariant(
    val variantId: String,
    val label: String,
    val bioNote: String,
    val spawnWeight: Double,
    val preferredBiomes: Set<WaterBody> = emptySet(),
    val dorsalHex: Long,
    val flankHex: Long,
    val ventralHex: Long,
    val finHex: Long,
    val patternHex: Long,
    val patternType: PatternType
)
