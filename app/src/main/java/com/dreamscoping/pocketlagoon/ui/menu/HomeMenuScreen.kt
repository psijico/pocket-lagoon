package com.dreamscoping.pocketlagoon.ui.menu

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Phishing
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Stars
import androidx.compose.material.icons.rounded.TipsAndUpdates
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dreamscoping.pocketlagoon.data.DepthZone
import com.dreamscoping.pocketlagoon.data.GamePrefs
import com.dreamscoping.pocketlagoon.data.LureItem
import com.dreamscoping.pocketlagoon.data.RodItem
import com.dreamscoping.pocketlagoon.data.SpeciesCatalog
import com.dreamscoping.pocketlagoon.data.TackleAdvisor
import com.dreamscoping.pocketlagoon.data.TackleCatalog
import com.dreamscoping.pocketlagoon.data.VisualAssetRegistry
import com.dreamscoping.pocketlagoon.data.WaterBody
import com.dreamscoping.pocketlagoon.game.FishSpriteRenderer
import com.dreamscoping.pocketlagoon.game.FishingUiState
import com.dreamscoping.pocketlagoon.ui.theme.MintRipple
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class BiomeAccent(
    val primary: Color,
    val badgeBg: Color,
    val badgeText: Color
)

private fun biomeAccentFor(spot: WaterBody): BiomeAccent = when (spot) {
    WaterBody.FRESHWATER_CANAL -> BiomeAccent(
        primary = Color(0xFFFFC95C),
        badgeBg = Color(0xFFFFCA5C),
        badgeText = Color(0xFF241604)
    )
    WaterBody.LILY_PADS_SWAMP -> BiomeAccent(
        primary = Color(0xFF52E5A8),
        badgeBg = Color(0xFF52E5A8),
        badgeText = Color(0xFF07291B)
    )
    WaterBody.DEEP_RIVER_SPRINGS -> BiomeAccent(
        primary = Color(0xFF56E2FF),
        badgeBg = Color(0xFF56E2FF),
        badgeText = Color(0xFF062530)
    )
    WaterBody.BRACKISH_ESTUARY -> BiomeAccent(
        primary = Color(0xFFFF8E63),
        badgeBg = Color(0xFFFF8E63),
        badgeText = Color(0xFF2B1005)
    )
    WaterBody.GRASS_FLATS -> BiomeAccent(
        primary = Color(0xFF47F0DC),
        badgeBg = Color(0xFF47F0DC),
        badgeText = Color(0xFF062925)
    )
    WaterBody.OFFSHORE_REEF_PIER -> BiomeAccent(
        primary = Color(0xFF6AB2FF),
        badgeBg = Color(0xFF6AB2FF),
        badgeText = Color(0xFF071D36)
    )
}

private fun depthColorFor(zone: DepthZone): Color = when (zone) {
    DepthZone.SURFACE -> Color(0xFF5CE1FF)
    DepthZone.MID_COLUMN -> Color(0xFF5EF2C3)
    DepthZone.BOTTOM -> Color(0xFFFFC866)
}

/**
 * Biome art is decoded once per process off the main thread, so scrolling the Dock never
 * blocks a frame on bitmap decoding.
 */
private object BiomeArtCache {
    private val cache = LruCache<Int, ImageBitmap>(WaterBody.entries.size)

    operator fun get(resId: Int): ImageBitmap? = cache.get(resId)

    fun put(resId: Int, bitmap: ImageBitmap) {
        cache.put(resId, bitmap)
    }
}

@Composable
private fun rememberBiomeArt(spot: WaterBody): ImageBitmap? {
    val context = LocalContext.current
    val resId = remember(spot) { VisualAssetRegistry.biomeLayers(spot).backgroundRes }
    val art by produceState(initialValue = BiomeArtCache[resId], resId) {
        if (value == null) {
            value = withContext(Dispatchers.IO) {
                FishSpriteRenderer.decodeSampledBitmap(
                    context.resources, resId, 540, 330, Bitmap.Config.RGB_565
                )?.asImageBitmap()
            }?.also { BiomeArtCache.put(resId, it) }
        }
    }
    return art
}

@Composable
fun HomeMenuScreen(
    uiState: FishingUiState,
    onStartFishing: () -> Unit,
    onSelectLocationAndFish: (WaterBody) -> Unit,
    onOpenStore: () -> Unit,
    onOpenTrophyRoom: () -> Unit,
    onEquipTackle: (LureItem) -> Unit,
    onBuyOrEquipRod: (RodItem) -> Unit,
    onDigForFreeWorms: () -> Unit,
    onCollectTrap: () -> Unit,
    onToggleVibrations: (Boolean) -> Unit,
    onReplayTutorial: () -> Unit,
    modifier: Modifier = Modifier
) {
    val prefs = uiState.prefs
    val discoveredCount = remember(uiState.catches) {
        uiState.catches.mapTo(HashSet()) { it.speciesId }.size
    }
    val unlockedRods = remember(prefs.unlockedRodIds, prefs.equippedRodId) {
        TackleCatalog.rods
            .filter { it.id in prefs.unlockedRodIds }
            .sortedByDescending { it.id == prefs.equippedRodId }
    }
    // Only what the player can use right now (equipped first, then top-water to bottom)
    val usableTackle = remember(prefs.baitCounts, prefs.unlockedLureIds, prefs.brokenLureIds, prefs.equippedLureId) {
        TackleAdvisor.organize(TackleCatalog.lures.filter { prefs.isTackleUsable(it) }, prefs)
    }
    val speciesPerSpot = remember {
        WaterBody.entries.associateWith { SpeciesCatalog.forWaterBody(it).size }
    }
    val bestPerSpot = remember {
        WaterBody.entries.associateWith { TackleAdvisor.bestTackleFor(it) }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF15536B), Color(0xFF12465B), Color(0xFF0D3243))
                )
            ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "header") {
            DockHeader(
                prefs = prefs,
                discoveredCount = discoveredCount,
                totalSpeciesCount = SpeciesCatalog.all.size.coerceAtLeast(1),
                onOpenTrophyRoom = onOpenTrophyRoom,
                onToggleVibrations = onToggleVibrations
            )
        }

        item(key = "status") {
            AnimatedVisibility(
                visible = uiState.statusMessage != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF207285),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, Color(0x8878F7E6), RoundedCornerShape(14.dp))
                ) {
                    Text(
                        text = uiState.statusMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }

        item(key = "continue") {
            ContinueFishingCard(
                spot = prefs.activeSpot,
                rod = uiState.equippedRod,
                lure = uiState.equippedLure,
                baitCount = prefs.baitCount(uiState.equippedLure.id),
                onStartFishing = onStartFishing
            )
        }

        item(key = "quick-actions") {
            val trapReady = uiState.isTrapFull
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickActionTile(
                    icon = Icons.Rounded.Inventory2,
                    title = if (trapReady) "Trap full!" else "Crab Trap",
                    subtitle = if (trapReady) "Tap to collect" else "Ready in ${uiState.trapRemainingFormatted}",
                    gradientColors = if (trapReady) {
                        listOf(Color(0xFFFF6B57), Color(0xFFD63B3B))
                    } else {
                        listOf(Color(0xFF2F7FB5), Color(0xFF1E568A))
                    },
                    onClick = onCollectTrap,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
                QuickActionTile(
                    icon = Icons.Rounded.School,
                    title = "How to play",
                    subtitle = "Replay the tutorial",
                    gradientColors = listOf(Color(0xFF28B59B), Color(0xFF197A82)),
                    onClick = onReplayTutorial,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }
        }

        item(key = "tackle") {
            TackleSection(
                prefs = prefs,
                unlockedRods = unlockedRods,
                usableTackle = usableTackle,
                bestHere = bestPerSpot.getValue(prefs.activeSpot),
                onEquipTackle = onEquipTackle,
                onBuyOrEquipRod = onBuyOrEquipRod,
                onDigForFreeWorms = onDigForFreeWorms,
                onOpenStore = onOpenStore
            )
        }

        item(key = "spots-header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, start = 2.dp, end = 2.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    text = "Fishing spots",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${WaterBody.entries.count { prefs.isSpotUnlocked(it) }}/${WaterBody.entries.size} unlocked",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFFC2ECF5)
                )
            }
        }

        items(WaterBody.entries, key = { it.name }) { spot ->
            SpotCard(
                spot = spot,
                speciesCount = speciesPerSpot.getValue(spot),
                bestTackle = bestPerSpot.getValue(spot),
                unlocked = prefs.isSpotUnlocked(spot),
                isSelected = prefs.activeSpot == spot,
                onClick = { onSelectLocationAndFish(spot) }
            )
        }
    }
}

@Composable
private fun DockHeader(
    prefs: GamePrefs,
    discoveredCount: Int,
    totalSpeciesCount: Int,
    onOpenTrophyRoom: () -> Unit,
    onToggleVibrations: (Boolean) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF1E6E85), Color(0xFF19586E), Color(0xFF285575))
                )
            )
            .border(1.5.dp, Color(0x558CF5E8), RoundedCornerShape(22.dp))
            .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Pocket Lagoon",
                style = MaterialTheme.typography.titleLarge,
                color = Color(0xFFFFDF7A),
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { onToggleVibrations(!prefs.vibrationsEnabled) }) {
                Icon(
                    imageVector = Icons.Rounded.Vibration,
                    contentDescription = if (prefs.vibrationsEnabled) "Turn vibrations off" else "Turn vibrations on",
                    tint = if (prefs.vibrationsEnabled) Color(0xFFFFB28A) else Color(0x80B4CCD4)
                )
            }
        }

        Row(
            modifier = Modifier.padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Stars,
                contentDescription = null,
                tint = Color(0xFFFFD55E),
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "Rank ${prefs.anglerRank}",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
                fontWeight = FontWeight.ExtraBold
            )
            LinearProgressIndicator(
                progress = { prefs.rankProgressFraction },
                modifier = Modifier
                    .weight(1f)
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = Color(0xFF5EF2D6),
                trackColor = Color(0x5509222E)
            )
            Text(
                text = "${prefs.xpIntoCurrentRank}/${prefs.xpForNextRank} XP",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFE0FAFF),
                fontWeight = FontWeight.SemiBold
            )
        }

        Row(
            modifier = Modifier.padding(end = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatChip(
                icon = Icons.Rounded.MonetizationOn,
                iconTint = Color(0xFFFFD55E),
                label = "${prefs.coins}",
                description = "Coins",
                modifier = Modifier.weight(1f)
            )
            StatChip(
                icon = Icons.Rounded.EmojiEvents,
                iconTint = Color(0xFF66FFE0),
                label = "${prefs.trophyTokens}",
                description = "Trophy tokens",
                modifier = Modifier.weight(1f)
            )
            StatChip(
                icon = Icons.Rounded.Phishing,
                iconTint = Color(0xFF9EDBFF),
                label = "$discoveredCount/$totalSpeciesCount",
                description = "Species discovered",
                onClick = onOpenTrophyRoom,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun StatChip(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    description: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0x40091F2A))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = iconTint,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = Color.White,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1
        )
    }
}

@Composable
private fun ContinueFishingCard(
    spot: WaterBody,
    rod: RodItem,
    lure: LureItem,
    baitCount: Int,
    onStartFishing: () -> Unit
) {
    val art = rememberBiomeArt(spot)
    val accent = remember(spot) { biomeAccentFor(spot) }
    val tackleLine = if (lure.isConsumable) "${rod.name} · ${lure.name} x$baitCount" else "${rod.name} · ${lure.name}"

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(176.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xFF164A5E))
            .border(2.dp, accent.primary, RoundedCornerShape(24.dp))
    ) {
        if (art != null) {
            Image(
                bitmap = art,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0x22081C26), Color(0x99081C26), Color(0xE6071A24))
                    )
                )
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "CONTINUE FISHING · ${spot.timeOfDayLabel.uppercase()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent.primary,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = spot.displayName,
                    fontSize = 22.sp,
                    lineHeight = 26.sp,
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = tackleLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFE4F6FC),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Button(
                onClick = onStartFishing,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent.badgeBg,
                    contentColor = accent.badgeText
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Icon(imageVector = Icons.Rounded.PlayArrow, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Cast off", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    gradientColors: List<Color>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.verticalGradient(gradientColors))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(24.dp)
        )
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xF2FFFDF5),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TackleSection(
    prefs: GamePrefs,
    unlockedRods: List<RodItem>,
    usableTackle: List<LureItem>,
    bestHere: List<LureItem>,
    onEquipTackle: (LureItem) -> Unit,
    onBuyOrEquipRod: (RodItem) -> Unit,
    onDigForFreeWorms: () -> Unit,
    onOpenStore: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF164C60))
            .border(1.5.dp, Color(0x4D7BECE0), RoundedCornerShape(20.dp))
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Your tackle",
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.weight(1f)
            )
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onOpenStore)
                    .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Store",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color(0xFFFFD66B),
                    fontWeight = FontWeight.Bold
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = Color(0xFFFFD66B),
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        if (bestHere.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .padding(horizontal = 14.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0x33F4B860))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.TipsAndUpdates,
                    contentDescription = null,
                    tint = Color(0xFFF4B860),
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Best at ${prefs.activeSpot.displayName}: ${bestHere.joinToString { it.name }}",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFFFFE6BC),
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            items(unlockedRods, key = { it.id }) { rod ->
                val equipped = rod.id == prefs.equippedRodId
                Text(
                    text = rod.name,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (equipped) Color(0xFF1E170B) else Color(0xFFE0F6FC),
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (equipped) Color(0xFFFFCA5C) else Color(0x550C2B3A))
                        .border(1.dp, if (equipped) Color(0xFFFFF1C2) else Color(0x44FFFFFF), CircleShape)
                        .clickable { onBuyOrEquipRod(rod) }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        if (prefs.canDigForFreeWorms()) {
            Button(
                onClick = onDigForFreeWorms,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MintRipple,
                    contentColor = Color(0xFF07241D)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
            ) {
                Text("Out of bait! Dig for 5 free worms", fontWeight = FontWeight.ExtraBold)
            }
        }

        if (usableTackle.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(usableTackle, key = { it.id }) { item ->
                    TackleCard(
                        item = item,
                        isEquipped = prefs.equippedLureId == item.id,
                        isBestHere = bestHere.any { it.id == item.id },
                        badgeText = when {
                            prefs.equippedLureId == item.id -> "ACTIVE"
                            item.isConsumable -> "x${prefs.baitCount(item.id)}"
                            else -> "EQUIP"
                        },
                        onClick = { onEquipTackle(item) }
                    )
                }
            }
        }
    }
}

@Composable
private fun TackleCard(
    item: LureItem,
    isEquipped: Boolean,
    isBestHere: Boolean,
    badgeText: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(104.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (isEquipped) Color(0xFF287D8C) else Color(0xFF1B5B70))
            .border(
                width = if (isEquipped) 2.dp else 1.dp,
                color = if (isEquipped) Color(0xFFFFD66B) else Color(0x558CF2E6),
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Image(
            painter = painterResource(VisualAssetRegistry.tackleIconRes(item.id)),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0x550A222E))
                .padding(4.dp)
        )
        Text(
            text = item.name,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = if (isBestHere) "★ ${item.depthZone.shortLabel} · T${item.tier}" else "${item.depthZone.shortLabel} · T${item.tier}",
            style = MaterialTheme.typography.labelSmall,
            color = if (isBestHere) Color(0xFFFFD66B) else depthColorFor(item.depthZone),
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = badgeText,
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFF141B1E),
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            modifier = Modifier
                .clip(CircleShape)
                .background(if (isEquipped) Color(0xFFFFD15C) else Color(0xFF2AD1A8))
                .padding(horizontal = 9.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun SpotCard(
    spot: WaterBody,
    speciesCount: Int,
    bestTackle: List<LureItem>,
    unlocked: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val art = rememberBiomeArt(spot)
    val accent = remember(spot) { biomeAccentFor(spot) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(96.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF164A5E))
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (unlocked) accent.primary.copy(alpha = if (isSelected) 1f else 0.6f) else Color(0x44FFFFFF),
                shape = RoundedCornerShape(20.dp)
            )
            .clickable(onClick = onClick)
    ) {
        if (art != null) {
            Image(
                bitmap = art,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(if (unlocked) 1f else 0.45f)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    // Dark only behind the text so the scenery shows on the right
                    Brush.horizontalGradient(
                        colors = listOf(Color(0xCC071A24), Color(0x66081C26), Color(0x00081C26))
                    )
                )
        )
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = spot.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${spot.timeOfDayLabel} · $speciesCount species",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (unlocked) accent.primary else Color(0xFFB4CCD4),
                    fontWeight = FontWeight.SemiBold
                )
                if (bestTackle.isNotEmpty()) {
                    Text(
                        text = "Best bait: ${bestTackle.take(2).joinToString(" · ") { it.name }}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFE4F6FC),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            when {
                !unlocked -> SpotBadge(
                    icon = Icons.Rounded.Lock,
                    text = "Rank ${spot.requiredRank}",
                    background = Color(0xD90A1F2B),
                    content = Color.White
                )
                isSelected -> SpotBadge(
                    icon = Icons.Rounded.CheckCircle,
                    text = "Here",
                    background = accent.badgeBg,
                    content = accent.badgeText
                )
                else -> SpotBadge(
                    icon = Icons.Rounded.PlayArrow,
                    text = "Fish",
                    background = Color(0xD90A1F2B),
                    content = accent.primary
                )
            }
        }
    }
}

@Composable
private fun SpotBadge(
    icon: ImageVector,
    text: String,
    background: Color,
    content: Color
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(background)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = content,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = content,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1
        )
    }
}
