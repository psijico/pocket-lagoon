package com.dreamscoping.pocketlagoon.widget

import android.content.Context
import android.graphics.Bitmap
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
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

class TrophyWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TrophyWidget()
}

class TrophyWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        SpeciesCatalog.ensureLoaded(context)
        val db = AppDatabase.getInstance(context)
        val prefsRepo = GamePrefsRepository(context)
        // Newest pin first; it gets the caption and swims in front
        val tankCatches = db.catchDao().getPinnedCatches()
        val pinnedCatch = tankCatches.firstOrNull()
        val prefs = prefsRepo.getCurrentPrefs()
        val isTrapFull = prefs.isTrapFull(System.currentTimeMillis())

        val tankFish = tankCatches.mapNotNull { catchEntity ->
            SpeciesCatalog.byId(catchEntity.speciesId)?.let { TankFish(it, it.variantById(catchEntity.variantId)) }
        }
        val variant = tankFish.firstOrNull()?.variant

        // Memory-safe 640px RGB_565 backdrop (theme frame + glass sheen); the fish is laid out beside the text
        val compressedTankBitmap = FishSpriteRenderer.renderForGlanceWidget(
            context = context,
            theme = prefs.widgetTheme,
            widthPx = FishSpriteRenderer.GLANCE_MAX_WIDTH,
            heightPx = FishSpriteRenderer.GLANCE_MAX_HEIGHT
        )

        // The tank's fish swim in place via a ViewFlipper of pre-rendered frames
        val swimmingFish = if (tankFish.isNotEmpty()) {
            RemoteViews(context.packageName, R.layout.widget_fish_flipper).apply {
                // Updates can be re-applied onto the live flipper, where addView appends; without
                // this the previously pinned fish keeps flipping in alongside the new one.
                removeAllViews(R.id.fish_flipper)
                TankRenderer.renderFrames(tankFish, prefs.equippedTankDecor).forEach { frame ->
                    addView(
                        R.id.fish_flipper,
                        RemoteViews(context.packageName, R.layout.widget_fish_frame).apply {
                            setImageViewBitmap(R.id.fish_frame, frame)
                        }
                    )
                }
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
                tankMates = (tankCatches.size - 1).coerceAtLeast(0),
                tankCompositeBitmap = compressedTankBitmap,
                swimmingFish = swimmingFish,
                latinName = resolvedLatinName,
                variantLabel = resolvedVariantLabel,
                theme = prefs.widgetTheme,
                isTrapFull = isTrapFull
            )
        }
    }
}

private data class WidgetThemeStyle(
    val label: String,
    val primaryText: Color,
    val secondaryText: Color,
    val chipBg: Color
)

private fun styleFor(theme: WidgetTheme): WidgetThemeStyle = when (theme) {
    WidgetTheme.LIVE_TANK -> WidgetThemeStyle(
        label = "LIVE TANK",
        primaryText = Color(0xFFF0FBFF),
        secondaryText = Color(0xFFB3E6F2),
        chipBg = Color(0xCC14647B)
    )

    WidgetTheme.WOOD_PLAQUE -> WidgetThemeStyle(
        label = "WOOD PLAQUE",
        primaryText = Color(0xFFFFF4DE),
        secondaryText = Color(0xFFE6C896),
        chipBg = Color(0xCC472512)
    )

    WidgetTheme.REEF_TANK -> WidgetThemeStyle(
        label = "REEF TANK",
        primaryText = Color(0xFFF2FFF9),
        secondaryText = Color(0xFFFFD4C4),
        chipBg = Color(0xCC0E5A68)
    )

    WidgetTheme.NIGHT_GLOW -> WidgetThemeStyle(
        label = "NIGHT GLOW",
        primaryText = Color(0xFFEBFBFF),
        secondaryText = Color(0xFF7AF7E4),
        chipBg = Color(0xCC20255E)
    )
}

@Composable
private fun TrophyWidgetContent(
    pinnedCatch: FishCatchEntity?,
    tankMates: Int,
    tankCompositeBitmap: Bitmap,
    swimmingFish: RemoteViews?,
    latinName: String,
    variantLabel: String,
    theme: WidgetTheme,
    isTrapFull: Boolean
) {
    val style = styleFor(theme)
    val widgetSize = LocalSize.current
    val isCompactWidth = widgetSize.width < 245.dp

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(20.dp)
            .background(ImageProvider(tankCompositeBitmap))
            // Opens the newest tank fish's page in the Trophy Room (or just the app when the tank is empty)
            .clickable(
                if (pinnedCatch != null) {
                    actionStartActivity<MainActivity>(actionParametersOf(MainActivity.OpenCatchKey to pinnedCatch.id))
                } else {
                    actionStartActivity<MainActivity>()
                }
            )
            .padding(10.dp)
    ) {
        Column(
            modifier = GlanceModifier.fillMaxSize(),
            verticalAlignment = Alignment.Vertical.CenterVertically
        ) {
            // Top bar: TRAP FULL! indicator only when there is something to collect
            if (isTrapFull) Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.Vertical.CenterVertically
            ) {
                Spacer(modifier = GlanceModifier.defaultWeight())

                run {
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

            Spacer(modifier = GlanceModifier.height(5.dp))

            if (pinnedCatch != null) {
                // The fish gets its own slot beside the caption, so large fish can't cover the text
                val fishWidth = (widgetSize.width * 0.42f).coerceIn(84.dp, 170.dp)
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Vertical.CenterVertically
                ) {
                    Box(
                        modifier = GlanceModifier.size(width = fishWidth, height = fishWidth * 0.55f),
                        contentAlignment = Alignment.Center
                    ) {
                        if (swimmingFish != null) {
                            AndroidRemoteViews(remoteViews = swimmingFish, modifier = GlanceModifier.fillMaxSize())
                        }
                    }
                    Spacer(modifier = GlanceModifier.width(8.dp))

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
                                fontSize = 13.sp,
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
                        val metaLine = when {
                            tankMates > 0 -> "+$tankMates tank mate${if (tankMates == 1) "" else "s"} • $locationText"
                            !isCompactWidth && variantLabel.isNotBlank() -> "$locationText • $variantLabel"
                            else -> locationText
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
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Vertical.CenterVertically
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.fish_silhouette_empty),
                        contentDescription = "Tank empty",
                        contentScale = ContentScale.Fit,
                        modifier = GlanceModifier.size(width = 88.dp, height = 56.dp)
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
