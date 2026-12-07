package com.dreamscoping.pocketlagoon.widget

import android.content.Context
import android.graphics.Bitmap
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontStyle
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.dreamscoping.pocketlagoon.MainActivity
import com.dreamscoping.pocketlagoon.R
import com.dreamscoping.pocketlagoon.data.AppDatabase
import com.dreamscoping.pocketlagoon.data.FishCatchEntity
import com.dreamscoping.pocketlagoon.data.FishFormatters
import com.dreamscoping.pocketlagoon.data.GamePrefsRepository
import com.dreamscoping.pocketlagoon.data.Rarity
import com.dreamscoping.pocketlagoon.data.SpeciesCatalog
import com.dreamscoping.pocketlagoon.data.WidgetTheme
import com.dreamscoping.pocketlagoon.game.FishSpriteRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class TrophyWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TrophyWidget()
}

class TrophyWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = withContext(Dispatchers.IO) {
            SpeciesCatalog.ensureLoaded(context)
            val db = AppDatabase.getInstance(context)
            val prefsRepo = GamePrefsRepository(context)
            val pinnedCatch = db.catchDao().getPinnedCatch()
            val prefs = prefsRepo.getCurrentPrefs()
            val isTrapFull = prefs.isTrapFull(System.currentTimeMillis())
            WidgetDataSnapshot(
                pinnedCatch = pinnedCatch,
                theme = prefs.widgetTheme,
                isTrapFull = isTrapFull
            )
        }

        val pinnedCatch = snapshot.pinnedCatch
        val species = pinnedCatch?.let { SpeciesCatalog.byId(it.speciesId) }
        val variant = if (pinnedCatch != null && species != null) {
            species.variantById(pinnedCatch.variantId)
        } else {
            null
        }

        // Render only the morph-tinted fish sprite as aspect-true ARGB_8888 (~195 KB),
        // keeping the frame as a scalable rounded XML drawable (zero fitXY stretch or API 26-30 black corners).
        val fishBitmap: Bitmap? = if (species != null && variant != null) {
            withContext(Dispatchers.Default) {
                FishSpriteRenderer.renderFishForWidget(
                    context = context,
                    species = species,
                    variant = variant
                )
            }
        } else {
            null
        }

        val resolvedLatinName = pinnedCatch?.let {
            SpeciesCatalog.resolveLatinName(it.speciesId, it.latinName)
        }.orEmpty()
        val resolvedVariantLabel = pinnedCatch?.let { catchEntity ->
            catchEntity.variantLabel.ifBlank { variant?.label.orEmpty() }
        }.orEmpty()

        provideContent {
            TrophyWidgetContent(
                pinnedCatch = pinnedCatch,
                fishBitmap = fishBitmap,
                latinName = resolvedLatinName,
                variantLabel = resolvedVariantLabel,
                theme = snapshot.theme,
                isTrapFull = snapshot.isTrapFull
            )
        }
    }
}

private data class WidgetDataSnapshot(
    val pinnedCatch: FishCatchEntity?,
    val theme: WidgetTheme,
    val isTrapFull: Boolean
)

private data class WidgetThemeStyle(
    val label: String,
    @DrawableRes val frameDrawableRes: Int,
    val primaryText: Color,
    val secondaryText: Color,
    val chipBg: Color,
    val stageBg: Color
)

private fun styleFor(theme: WidgetTheme): WidgetThemeStyle = when (theme) {
    WidgetTheme.LIVE_TANK -> WidgetThemeStyle(
        label = "LIVE TANK",
        frameDrawableRes = R.drawable.widget_frame_bg_live_tank,
        primaryText = Color(0xFFF0FBFF),
        secondaryText = Color(0xFFB3E6F2),
        chipBg = Color(0xCC14647B),
        stageBg = Color(0x38072330)
    )

    WidgetTheme.WOOD_PLAQUE -> WidgetThemeStyle(
        label = "WOOD PLAQUE",
        frameDrawableRes = R.drawable.widget_frame_bg_wood_plaque,
        primaryText = Color(0xFFFFF4DE),
        secondaryText = Color(0xFFE6C896),
        chipBg = Color(0xCC472512),
        stageBg = Color(0x38281308)
    )

    WidgetTheme.REEF_TANK -> WidgetThemeStyle(
        label = "REEF TANK",
        frameDrawableRes = R.drawable.widget_frame_bg_reef_tank,
        primaryText = Color(0xFFF2FFF9),
        secondaryText = Color(0xFFFFD4C4),
        chipBg = Color(0xCC0E5A68),
        stageBg = Color(0x38072B36)
    )

    WidgetTheme.NIGHT_GLOW -> WidgetThemeStyle(
        label = "NIGHT GLOW",
        frameDrawableRes = R.drawable.widget_frame_bg_night_glow,
        primaryText = Color(0xFFEBFBFF),
        secondaryText = Color(0xFF7AF7E4),
        chipBg = Color(0xCC20255E),
        stageBg = Color(0x4505071A)
    )
}

@Composable
private fun TrophyWidgetContent(
    pinnedCatch: FishCatchEntity?,
    fishBitmap: Bitmap?,
    latinName: String,
    variantLabel: String,
    theme: WidgetTheme,
    isTrapFull: Boolean
) {
    val style = styleFor(theme)
    val widgetSize = LocalSize.current
    val isCompactWidth = widgetSize.width < 235.dp
    val isWideWidth = widgetSize.width >= 310.dp
    val fishStageWidth = when {
        isCompactWidth -> 88.dp
        isWideWidth -> 136.dp
        else -> 112.dp
    }

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ImageProvider(style.frameDrawableRes))
            .cornerRadius(20.dp)
            .clickable(actionStartActivity<MainActivity>())
    ) {
        // Subtle aquarium glass sheen overlay for non-plaque tank themes
        if (theme != WidgetTheme.WOOD_PLAQUE) {
            Image(
                provider = ImageProvider(R.drawable.widget_tank_glass_overlay),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = GlanceModifier.fillMaxSize()
            )
        }

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .padding(10.dp),
            verticalAlignment = Alignment.Vertical.CenterVertically
        ) {
            // Top bar: Theme badge + TRAP FULL! indicator
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.Vertical.CenterVertically
            ) {
                Box(
                    modifier = GlanceModifier
                        .background(style.chipBg)
                        .cornerRadius(8.dp)
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = style.label,
                        style = TextStyle(
                            color = ColorProvider(style.secondaryText),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }

                Spacer(modifier = GlanceModifier.defaultWeight())

                if (isTrapFull) {
                    Box(
                        modifier = GlanceModifier
                            .background(Color(0xFFE85D3F))
                            .cornerRadius(8.dp)
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "TRAP FULL!",
                            style = TextStyle(
                                color = ColorProvider(Color.White),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
            }

            Spacer(modifier = GlanceModifier.height(6.dp))

            if (pinnedCatch != null) {
                Row(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .defaultWeight(),
                    verticalAlignment = Alignment.Vertical.CenterVertically
                ) {
                    // Dedicated aspect-preserving fish showcase stage (no fitXY distortion or text overlap)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = GlanceModifier
                            .width(fishStageWidth)
                            .fillMaxHeight()
                            .background(style.stageBg)
                            .cornerRadius(12.dp)
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        if (fishBitmap != null) {
                            Image(
                                provider = ImageProvider(fishBitmap),
                                contentDescription = "${pinnedCatch.commonName} (${variantLabel.ifBlank { "default morph" }})",
                                contentScale = ContentScale.Fit,
                                modifier = GlanceModifier.fillMaxSize()
                            )
                        } else {
                            Image(
                                provider = ImageProvider(R.drawable.fish_silhouette_empty),
                                contentDescription = pinnedCatch.commonName,
                                contentScale = ContentScale.Fit,
                                modifier = GlanceModifier.fillMaxSize()
                            )
                        }
                    }

                    Spacer(modifier = GlanceModifier.width(10.dp))

                    Column(
                        modifier = GlanceModifier.defaultWeight(),
                        verticalAlignment = Alignment.Vertical.CenterVertically
                    ) {
                        Box(
                            modifier = GlanceModifier
                                .background(rarityBadgeColor(pinnedCatch.rarity))
                                .cornerRadius(6.dp)
                                .padding(horizontal = 6.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = rarityHeaderText(pinnedCatch.rarity),
                                style = TextStyle(
                                    color = ColorProvider(Color(0xFF15191C)),
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }

                        Text(
                            text = pinnedCatch.commonName,
                            maxLines = 1,
                            style = TextStyle(
                                color = ColorProvider(style.primaryText),
                                fontSize = if (isCompactWidth) 12.sp else 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )

                        if (!isCompactWidth && latinName.isNotBlank()) {
                            Text(
                                text = latinName,
                                maxLines = 1,
                                style = TextStyle(
                                    color = ColorProvider(style.secondaryText.copy(alpha = 0.9f)),
                                    fontSize = 10.sp,
                                    fontStyle = FontStyle.Italic
                                )
                            )
                        }

                        Text(
                            text = "${FishFormatters.formatWeight(pinnedCatch.weightOz)}  •  ${FishFormatters.formatLength(pinnedCatch.lengthTenthsIn)}",
                            maxLines = 1,
                            style = TextStyle(
                                color = ColorProvider(style.primaryText.copy(alpha = 0.95f)),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        )

                        val locationText = FishFormatters.formatLocation(pinnedCatch.waterBody)
                        val metaLine = if (!isCompactWidth && variantLabel.isNotBlank()) {
                            "$locationText • $variantLabel"
                        } else {
                            locationText
                        }
                        Text(
                            text = metaLine,
                            maxLines = 1,
                            style = TextStyle(
                                color = ColorProvider(style.secondaryText.copy(alpha = 0.85f)),
                                fontSize = 9.sp
                            )
                        )
                    }
                }
            } else {
                Row(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .defaultWeight(),
                    verticalAlignment = Alignment.Vertical.CenterVertically
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.fish_silhouette_empty),
                        contentDescription = "Tank empty",
                        contentScale = ContentScale.Fit,
                        modifier = GlanceModifier.size(width = 84.dp, height = 54.dp)
                    )

                    Spacer(modifier = GlanceModifier.width(10.dp))

                    Column(modifier = GlanceModifier.defaultWeight()) {
                        Text(
                            text = "Pocket Lagoon Tank",
                            style = TextStyle(
                                color = ColorProvider(style.primaryText),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Spacer(modifier = GlanceModifier.height(2.dp))
                        Text(
                            text = "Tank empty — tap to pick a fish!",
                            maxLines = 2,
                            style = TextStyle(
                                color = ColorProvider(style.secondaryText),
                                fontSize = 11.sp
                            )
                        )
                    }
                }
            }
        }
    }
}

private fun rarityHeaderText(rarity: Rarity): String = when (rarity) {
    Rarity.COMMON -> "COMMON CATCH"
    Rarity.UNCOMMON -> "UNCOMMON CATCH"
    Rarity.RARE -> "RARE CATCH"
    Rarity.TROPHY -> "TROPHY CATCH"
}

private fun rarityBadgeColor(rarity: Rarity): Color = when (rarity) {
    Rarity.COMMON -> Color(0xFFD6E2E8)
    Rarity.UNCOMMON -> Color(0xFF7BE0A3)
    Rarity.RARE -> Color(0xFF7AC6FF)
    Rarity.TROPHY -> Color(0xFFF6C652)
}
