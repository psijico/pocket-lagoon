package com.dreamscoping.pocketlagoon.data

import androidx.annotation.DrawableRes
import com.dreamscoping.pocketlagoon.R

data class BiomeLayerAssets(
    @DrawableRes val backgroundRes: Int,
    @DrawableRes val waterDepthOverlayRes: Int,
    @DrawableRes val forePropsRes: Int
)

object VisualAssetRegistry {

    @DrawableRes
    fun grayscaleBaseRes(shape: FishBodyShape): Int = when (shape) {
        FishBodyShape.SUNFISH -> R.drawable.base_sunfish_deep
        FishBodyShape.BASS -> R.drawable.base_bass_perch
        FishBodyShape.PIKE_GAR -> R.drawable.base_gar_pike_elongate
        FishBodyShape.CATFISH -> R.drawable.base_catfish_barbel
        FishBodyShape.FLATFISH -> R.drawable.base_flatfish
        FishBodyShape.DRUM -> R.drawable.base_drum_croaker
        FishBodyShape.SNAPPER_GRUNT -> R.drawable.base_snapper_grunt
        FishBodyShape.GROUPER_HOGFISH -> R.drawable.base_grouper_heavy
        FishBodyShape.TARPON_JACK -> R.drawable.base_jack_pompano
        FishBodyShape.TROUT_MACKEREL -> R.drawable.base_mackerel_tuna_pelagic
        FishBodyShape.BILLFISH -> R.drawable.base_billfish
        FishBodyShape.SHARK_RAY -> R.drawable.base_shark
        FishBodyShape.EEL -> R.drawable.base_eel
        FishBodyShape.SNOOK -> R.drawable.base_tarpon_herring
        FishBodyShape.BOWFIN -> R.drawable.base_bowfin_ancient
        FishBodyShape.MAHI_PELAGIC -> R.drawable.base_mahi_pelagic
    }

    @DrawableRes
    fun patternMaskRes(patternType: PatternType): Int? = when (patternType) {
        PatternType.COUNTERSHADE_CLEAN -> null
        PatternType.LATERAL_LINE_STRIPE -> R.drawable.mask_stripes
        PatternType.VERTICAL_BARS -> R.drawable.mask_bars
        PatternType.MOTTLED_NET -> R.drawable.mask_mottled
        PatternType.SPOTTED_BODY -> R.drawable.mask_spots
        PatternType.TAIL_OCELLUS -> R.drawable.mask_ocellus
        PatternType.MULTI_TAIL_OCELLUS -> R.drawable.mask_multi_ocellus
        PatternType.BANDED_REEF -> R.drawable.mask_banded_reef
        PatternType.PELAGIC_IRIDESCENT -> R.drawable.mask_pelagic
    }

    @DrawableRes
    fun bellyMaskRes(): Int = R.drawable.mask_belly

    @DrawableRes
    fun finsMaskRes(): Int = R.drawable.mask_fins

    @DrawableRes
    fun depthShadowRes(zone: DepthZone): Int = when (zone) {
        DepthZone.SURFACE -> R.drawable.shadow_surface
        DepthZone.MID_COLUMN -> R.drawable.shadow_mid
        DepthZone.BOTTOM -> R.drawable.shadow_bottom
    }

    fun biomeLayers(biome: WaterBody): BiomeLayerAssets = when (biome) {
        WaterBody.FRESHWATER_CANAL -> BiomeLayerAssets(
            backgroundRes = R.drawable.biome_canal_background,
            waterDepthOverlayRes = R.drawable.biome_canal_water_depth_overlay,
            forePropsRes = R.drawable.biome_canal_fore_props
        )

        WaterBody.LILY_PADS_SWAMP -> BiomeLayerAssets(
            backgroundRes = R.drawable.biome_swamp_background,
            waterDepthOverlayRes = R.drawable.biome_swamp_water_depth_overlay,
            forePropsRes = R.drawable.biome_swamp_fore_props
        )

        WaterBody.DEEP_RIVER_SPRINGS -> BiomeLayerAssets(
            backgroundRes = R.drawable.biome_springs_background,
            waterDepthOverlayRes = R.drawable.biome_springs_water_depth_overlay,
            forePropsRes = R.drawable.biome_springs_fore_props
        )

        WaterBody.BRACKISH_ESTUARY -> BiomeLayerAssets(
            backgroundRes = R.drawable.biome_estuary_background,
            waterDepthOverlayRes = R.drawable.biome_estuary_water_depth_overlay,
            forePropsRes = R.drawable.biome_estuary_fore_props
        )

        WaterBody.GRASS_FLATS -> BiomeLayerAssets(
            backgroundRes = R.drawable.biome_flats_background,
            waterDepthOverlayRes = R.drawable.biome_flats_water_depth_overlay,
            forePropsRes = R.drawable.biome_flats_fore_props
        )

        WaterBody.OFFSHORE_REEF_PIER -> BiomeLayerAssets(
            backgroundRes = R.drawable.biome_offshore_background,
            waterDepthOverlayRes = R.drawable.biome_offshore_water_depth_overlay,
            forePropsRes = R.drawable.biome_offshore_fore_props
        )
    }

    @DrawableRes
    fun widgetThemeFrameRes(theme: WidgetTheme): Int = when (theme) {
        WidgetTheme.LIVE_TANK -> R.drawable.widget_frame_live_tank
        WidgetTheme.WOOD_PLAQUE -> R.drawable.widget_frame_wood_plaque
        WidgetTheme.REEF_TANK -> R.drawable.widget_frame_reef_tank
        WidgetTheme.NIGHT_GLOW -> R.drawable.widget_frame_night_glow
    }

    @DrawableRes
    fun tankGlassOverlayRes(): Int = R.drawable.widget_tank_glass_overlay

    @DrawableRes
    fun rarityBadgeRes(rarity: Rarity): Int = when (rarity) {
        Rarity.COMMON -> R.drawable.badge_rarity_common
        Rarity.UNCOMMON -> R.drawable.badge_rarity_uncommon
        Rarity.RARE -> R.drawable.badge_rarity_rare
        Rarity.TROPHY -> R.drawable.badge_rarity_trophy
    }

    @DrawableRes
    fun tackleIconRes(tackleId: String): Int = when (tackleId) {
        "bobber_worm" -> R.drawable.tackle_worm
        "cut_squid" -> R.drawable.tackle_cut_squid
        "live_minnows" -> R.drawable.tackle_live_minnows
        "live_shrimp_bait" -> R.drawable.tackle_live_shrimp
        "live_finger_mullet" -> R.drawable.tackle_finger_mullet
        "rigged_ballyhoo" -> R.drawable.tackle_rigged_ballyhoo
        "heavy_cut_bait" -> R.drawable.tackle_heavy_cut_bait
        "topwater_frog" -> R.drawable.tackle_topwater_frog
        "live_shrimp_jig" -> R.drawable.tackle_shrimp_jig
        "crankbait_shad" -> R.drawable.tackle_crankbait
        "gold_spoon" -> R.drawable.tackle_gold_spoon
        "bucktail_jig" -> R.drawable.tackle_bucktail_jig
        "offshore_skirt" -> R.drawable.tackle_trophy_plug
        else -> R.drawable.tackle_worm
    }
}
