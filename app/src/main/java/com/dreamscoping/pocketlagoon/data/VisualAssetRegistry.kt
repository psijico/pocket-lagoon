package com.dreamscoping.pocketlagoon.data

import androidx.annotation.DrawableRes
import com.dreamscoping.pocketlagoon.R

data class BiomeLayerAssets(
    @DrawableRes val backgroundRes: Int,
    @DrawableRes val waterDepthOverlayRes: Int,
    @DrawableRes val forePropsRes: Int
)

/** Bitmap art the game still ships. Fish themselves are painted in code (see FishArtPainter). */
object VisualAssetRegistry {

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
