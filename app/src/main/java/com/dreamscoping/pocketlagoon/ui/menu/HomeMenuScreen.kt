package com.dreamscoping.pocketlagoon.ui.menu

import android.graphics.Bitmap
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Phishing
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stars
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dreamscoping.pocketlagoon.R
import com.dreamscoping.pocketlagoon.data.DepthZone
import com.dreamscoping.pocketlagoon.data.GamePrefs
import com.dreamscoping.pocketlagoon.data.LureItem
import com.dreamscoping.pocketlagoon.data.RodItem
import com.dreamscoping.pocketlagoon.data.SpeciesCatalog
import com.dreamscoping.pocketlagoon.data.TackleCatalog
import com.dreamscoping.pocketlagoon.data.VisualAssetRegistry
import com.dreamscoping.pocketlagoon.data.WaterBody
import com.dreamscoping.pocketlagoon.game.FishSpriteRenderer
import com.dreamscoping.pocketlagoon.game.FishingUiState
import com.dreamscoping.pocketlagoon.ui.theme.MintRipple
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class MenuTackleTab(val label: String) {
    BAITS("Baits"),
    LURES("Lures")
}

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
    modifier: Modifier = Modifier
) {
    val prefs = uiState.prefs
    val discoveredCount = remember(uiState.catches) {
        uiState.catches.map { it.speciesId }.toSet().size
    }
    val totalSpeciesCount = SpeciesCatalog.all.size.coerceAtLeast(1)

    var selectedTackleTab by remember {
        mutableStateOf(
            if (uiState.equippedLure.isConsumable) MenuTackleTab.BAITS else MenuTackleTab.LURES
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF15536B),
                        Color(0xFF12465B),
                        Color(0xFF0D3243)
                    )
                )
            ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Vibrant, Compact Coastal Dock Header
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                Color(0xFF1E6E85),
                                Color(0xFF19586E),
                                Color(0xFF285575)
                            )
                        )
                    )
                    .border(1.5.dp, Color(0x558CF5E8), RoundedCornerShape(22.dp))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Text(
                        text = stringResource(R.string.app_full_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = Color(0xFFFFDF7A),
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center
                    )

                    // Bright, Colorful 3-Pill Status Bar (Coins | Tokens | Vibrations)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusChip(
                            icon = Icons.Rounded.MonetizationOn,
                            iconTint = Color(0xFFFFD55E),
                            label = "${prefs.coins}",
                            bgColor = Color(0x55FFBE3D),
                            borderColor = Color(0x99FFD55E),
                            modifier = Modifier.weight(1f)
                        )
                        StatusChip(
                            icon = Icons.Rounded.EmojiEvents,
                            iconTint = Color(0xFF66FFE0),
                            label = "${prefs.trophyTokens}",
                            bgColor = Color(0x454AF2D0),
                            borderColor = Color(0x9966FFE0),
                            modifier = Modifier.weight(1f)
                        )
                        StatusChip(
                            icon = Icons.Rounded.Vibration,
                            iconTint = if (prefs.vibrationsEnabled) Color(0xFFFFB28A) else Color(0xFFB4CCD4),
                            label = if (prefs.vibrationsEnabled) "Vibe ON" else "Vibe OFF",
                            bgColor = if (prefs.vibrationsEnabled) Color(0x55FF7F54) else Color(0x40102A36),
                            borderColor = if (prefs.vibrationsEnabled) Color(0xBBFF946E) else Color(0x44FFFFFF),
                            onClick = { onToggleVibrations(!prefs.vibrationsEnabled) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Compact Rank Progress Strip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Stars,
                                contentDescription = null,
                                tint = Color(0xFFFFD55E),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Rank ${prefs.anglerRank}",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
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
                            text = "${prefs.xpIntoCurrentRank}/${GamePrefs.XP_PER_RANK}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFE0FAFF),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // Transient status feedback
        item {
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

        // 2. Colorful, Easy-to-Tap 3-Tile Action Bar (Store | Trophies | Crab Trap)
        item {
            val trapReady = uiState.isTrapFull
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                ColorfulDockTile(
                    icon = Icons.Rounded.Storefront,
                    title = "Store",
                    subtitle = "Gear & Bait",
                    gradientColors = listOf(Color(0xFFF39C3D), Color(0xFFD9692C)),
                    borderColor = Color(0xFFFFE09E),
                    onClick = onOpenStore,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
                ColorfulDockTile(
                    icon = Icons.Rounded.EmojiEvents,
                    title = "Trophies",
                    subtitle = "$discoveredCount/$totalSpeciesCount Fish",
                    gradientColors = listOf(Color(0xFF28B59B), Color(0xFF197A82)),
                    borderColor = Color(0xFF98FFEE),
                    onClick = onOpenTrophyRoom,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
                ColorfulDockTile(
                    icon = Icons.Rounded.Inventory2,
                    title = if (trapReady) "Trap Full!" else "Crab Trap",
                    subtitle = if (trapReady) "Tap Collect" else uiState.trapRemainingFormatted,
                    gradientColors = if (trapReady) {
                        listOf(Color(0xFFFF6B57), Color(0xFFD63B3B))
                    } else {
                        listOf(Color(0xFF2F7FB5), Color(0xFF1E568A))
                    },
                    borderColor = if (trapReady) Color(0xFFFFD0C7) else Color(0xFF9EDBFF),
                    onClick = onCollectTrap,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }
        }

        // 3. Streamlined, Colorful Lure & Bait Quick Selector
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF164C60)),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.5.dp, Color(0x4D7BECE0), RoundedCornerShape(20.dp))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    // Header + Baits / Lures Colorful Pill Switch
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Phishing,
                                contentDescription = null,
                                tint = Color(0xFF66FFE0),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Tackle Box",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0x660B2836))
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            MenuTackleTab.entries.forEach { tab ->
                                val active = selectedTackleTab == tab
                                val activeBg = if (tab == MenuTackleTab.BAITS) {
                                    Color(0xFF29B896)
                                } else {
                                    Color(0xFFF09A3E)
                                }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .heightIn(min = 36.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(if (active) activeBg else Color.Transparent)
                                        .clickable { selectedTackleTab = tab }
                                        .padding(horizontal = 14.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (active) Color(0xFF0A1D24) else Color(0xFFD5EFF7),
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        }
                    }

                    // Unlocked Rod Pills (compact 1-tap swap)
                    val unlockedRods = remember(prefs.unlockedRodIds) {
                        TackleCatalog.rods.filter { it.id in prefs.unlockedRodIds }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        items(unlockedRods, key = { it.id }) { rod ->
                            val equipped = rod.id == prefs.equippedRodId
                            Surface(
                                shape = CircleShape,
                                color = if (equipped) Color(0xFFFFCA5C) else Color(0x550C2B3A),
                                modifier = Modifier
                                    .heightIn(min = 36.dp)
                                    .clip(CircleShape)
                                    .border(
                                        width = 1.dp,
                                        color = if (equipped) Color(0xFFFFF1C2) else Color(0x44FFFFFF),
                                        shape = CircleShape
                                    )
                                    .clickable { onBuyOrEquipRod(rod) }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "Rod: ${rod.name}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (equipped) Color(0xFF1E170B) else Color(0xFFE0F6FC),
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                    )
                                }
                            }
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
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Out of Bait! Dig for Worms (+5 Free)", fontWeight = FontWeight.ExtraBold)
                        }
                    }

                    val tackleItems = if (selectedTackleTab == MenuTackleTab.BAITS) {
                        TackleCatalog.naturalBaits
                    } else {
                        TackleCatalog.artificialLures
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        items(tackleItems, key = { it.id }) { item ->
                            val isEquipped = prefs.equippedLureId == item.id
                            val isUsable = prefs.isTackleUsable(item)
                            val qty = prefs.baitCount(item.id)
                            val avail = prefs.lureAvailability(item.id)

                            val badgeText = when {
                                isEquipped -> "ACTIVE"
                                item.isConsumable && qty > 0 -> "x$qty USE"
                                item.isConsumable -> "BUY ${item.costCoins}c"
                                avail.isAvailable -> "EQUIP"
                                avail.isUnlocked -> "FIX ${item.replacementCost}c"
                                else -> "BUY ${item.costCoins}c"
                            }

                            MenuTackleCard(
                                item = item,
                                isEquipped = isEquipped,
                                isUsable = isUsable,
                                badgeText = badgeText,
                                onClick = {
                                    if (isUsable) onEquipTackle(item) else onOpenStore()
                                }
                            )
                        }
                    }
                }
            }
        }

        // 4. BIG Scenic Fishing Locations Section Header + Quick Resume Pill
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Choose a Fishing Spot",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Tap any unlocked location to cast off immediately",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFC2ECF5)
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Surface(
                    shape = CircleShape,
                    color = Color(0xFFFFCA5C),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onStartFishing)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Quick Fish",
                            tint = Color(0xFF1F1606),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "PLAY",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF1F1606),
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // BIG 164dp Colorful Location Cards
        items(WaterBody.entries, key = { it.name }) { spot ->
            val unlocked = prefs.isSpotUnlocked(spot)
            val isSelected = prefs.activeSpot == spot
            val speciesCount = remember(spot) { SpeciesCatalog.forWaterBody(spot).size }

            BigLocationMenuCard(
                spot = spot,
                speciesCount = speciesCount,
                unlocked = unlocked,
                isSelected = isSelected,
                onClick = { onSelectLocationAndFish(spot) }
            )
        }

        item {
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
private fun StatusChip(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    bgColor: Color,
    borderColor: Color,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = iconTint,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ColorfulDockTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    gradientColors: List<Color>,
    borderColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.verticalGradient(gradientColors))
            .border(1.5.dp, borderColor.copy(alpha = 0.78f), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = Color.White,
                modifier = Modifier.size(24.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xF2FFFDF5),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MenuTackleCard(
    item: LureItem,
    isEquipped: Boolean,
    isUsable: Boolean,
    badgeText: String,
    onClick: () -> Unit
) {
    val depthColor = depthColorFor(item.depthZone)
    val cardBg = when {
        isEquipped -> Brush.verticalGradient(listOf(Color(0xFF287D8C), Color(0xFF1A5A6B)))
        isUsable -> Brush.verticalGradient(listOf(Color(0xFF1B5B70), Color(0xFF134254)))
        else -> Brush.verticalGradient(listOf(Color(0xFF143C4C), Color(0xFF0E2C3A)))
    }

    Box(
        modifier = Modifier
            .width(126.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .border(
                width = if (isEquipped) 2.dp else 1.dp,
                color = when {
                    isEquipped -> Color(0xFFFFD66B)
                    isUsable -> Color(0x558CF2E6)
                    else -> Color(0x30FFFFFF)
                },
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onClick)
            .alpha(if (isUsable || isEquipped) 1f else 0.78f)
            .padding(horizontal = 8.dp, vertical = 9.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Image(
                painter = painterResource(VisualAssetRegistry.tackleIconRes(item.id)),
                contentDescription = item.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(40.dp)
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
                text = "T${item.tier} • ${item.depthZone.shortLabel}",
                style = MaterialTheme.typography.labelSmall,
                color = depthColor,
                fontWeight = FontWeight.SemiBold
            )

            Surface(
                shape = CircleShape,
                color = when {
                    isEquipped -> Color(0xFFFFD15C)
                    isUsable -> Color(0xFF2AD1A8)
                    else -> Color(0xFFFF885C)
                }
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF141B1E),
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
private fun BigLocationMenuCard(
    spot: WaterBody,
    speciesCount: Int,
    unlocked: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val context = LocalContext.current.applicationContext
    val layers = remember(spot) { VisualAssetRegistry.biomeLayers(spot) }
    val accent = remember(spot) { biomeAccentFor(spot) }
    val bgBitmap by produceState<ImageBitmap?>(initialValue = null, key1 = layers.backgroundRes) {
        value = withContext(Dispatchers.Default) {
            FishSpriteRenderer.decodeSampledBitmap(
                context.resources, layers.backgroundRes, 540, 320, Bitmap.Config.RGB_565
            )?.asImageBitmap()
        }
    }

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF164A5E)),
        modifier = Modifier
            .fillMaxWidth()
            .height(166.dp)
            .clip(RoundedCornerShape(24.dp))
            .border(
                width = if (isSelected) 2.5.dp else 1.5.dp,
                color = if (unlocked) accent.primary else Color(0x44FFFFFF),
                shape = RoundedCornerShape(24.dp)
            )
            .clickable(onClick = onClick)
            .alpha(if (unlocked) 1f else 0.78f)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Vibrant full-bleed biome scenery art
            val loadedBg = bgBitmap
            if (loadedBg != null) {
                Image(
                    bitmap = loadedBg,
                    contentDescription = spot.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Soft bottom-weighted scenic scrim so sky/sun/water colors stay bright & legible
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0x33081C26),
                                Color(0x8A0A222E),
                                Color(0xD9071A24)
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top Row: Time-of-Day & Species Count colorful pills + Active Badge
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xB8092330)
                        ) {
                            Text(
                                text = spot.timeOfDayLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = accent.primary,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = Color(0xB8092330)
                        ) {
                            Text(
                                text = "$speciesCount Species",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    if (isSelected && unlocked) {
                        Surface(
                            shape = CircleShape,
                            color = accent.badgeBg
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = accent.badgeText,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "SELECTED",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent.badgeText,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }

                // Bottom Row: Large Biome Name + Description + Big Thumb-Friendly Action Pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = spot.displayName,
                            fontSize = 20.sp,
                            lineHeight = 23.sp,
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = spot.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFE4F6FC),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    if (!unlocked) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xD90A1F2B),
                            modifier = Modifier.border(1.dp, Color(0x66FFFFFF), RoundedCornerShape(16.dp))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = "Locked",
                                    tint = Color(0xFFFFD27A),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Rank ${spot.requiredRank}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = accent.badgeBg
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.PlayArrow,
                                    contentDescription = "Go fish",
                                    tint = accent.badgeText,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "GO FISH",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = accent.badgeText,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
