package com.dreamscoping.pocketlagoon.ui.tackle

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Phishing
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import com.dreamscoping.pocketlagoon.data.Cosmetic
import com.dreamscoping.pocketlagoon.data.CosmeticSlot
import androidx.compose.ui.unit.dp
import com.dreamscoping.pocketlagoon.data.DepthZone
import com.dreamscoping.pocketlagoon.data.GamePrefs
import com.dreamscoping.pocketlagoon.data.GamePrefsRepository
import com.dreamscoping.pocketlagoon.data.LureItem
import com.dreamscoping.pocketlagoon.data.Rarity
import com.dreamscoping.pocketlagoon.data.RodItem
import com.dreamscoping.pocketlagoon.data.TackleAdvisor
import com.dreamscoping.pocketlagoon.data.TackleCatalog
import com.dreamscoping.pocketlagoon.data.VisualAssetRegistry
import com.dreamscoping.pocketlagoon.data.WaterBody
import com.dreamscoping.pocketlagoon.data.WidgetTheme
import com.dreamscoping.pocketlagoon.ui.fishing.BestBaitHint
import com.dreamscoping.pocketlagoon.ui.theme.CoralBobber
import com.dreamscoping.pocketlagoon.ui.theme.MintRipple
import com.dreamscoping.pocketlagoon.ui.theme.SunsetGold
import java.util.Locale

private enum class StoreCategory(
    val label: String,
    val icon: ImageVector,
    val accent: Color,
    val summary: String
) {
    BAITS(
        label = "Baits",
        icon = Icons.Rounded.ShoppingBag,
        accent = Color(0xFF47E6B6),
        summary = "Used up one per cast • Higher tiers hook rarer fish • Bites come faster than lures"
    ),
    LURES(
        label = "Lures",
        icon = Icons.Rounded.Phishing,
        accent = Color(0xFFFFB74D),
        summary = "Reusable • Tier 3–4 lures skip small fish • Snagged lures are 50% off to fix"
    ),
    RODS(
        label = "Rods",
        icon = Icons.Rounded.Tune,
        accent = Color(0xFF56D8FF),
        summary = "Upgraded rods boost Rare/Trophy luck, line tolerance & reel speed"
    ),
    THEMES(
        label = "Style",
        icon = Icons.Rounded.Palette,
        accent = Color(0xFFFF8A65),
        summary = "Tank themes, bobbers, rod finishes & tank decor • Paid with Trophy Tokens from releasing Uncommon+ fish and daily goals"
    )
}

/** Which rarities a natural bait can hook, in player words. */
private fun baitReachLabel(tier: Int): String {
    val reach = Rarity.entries.filter { it.tier <= tier }
    return when (reach.size) {
        0, 1 -> "Common fish only"
        Rarity.entries.size -> "Hooks every rarity"
        else -> "Hooks ${reach.first().label}–${reach.last().label}"
    }
}

private fun storeDepthColor(zone: DepthZone): Color = when (zone) {
    DepthZone.SURFACE -> Color(0xFF5CE1FF)
    DepthZone.MID_COLUMN -> Color(0xFF5EF2C3)
    DepthZone.BOTTOM -> Color(0xFFFFC866)
}

@Composable
fun TackleShopScreen(
    prefs: GamePrefs,
    isTrapFull: Boolean,
    statusMessage: String?,
    onUnlockOrEquipWidgetTheme: (WidgetTheme) -> Unit,
    onUnlockOrEquipCosmetic: (Cosmetic) -> Unit,
    onBuyOrEquipRod: (RodItem) -> Unit,
    onEquipTackle: (LureItem) -> Unit,
    onBuyNaturalBaitPack: (LureItem) -> Unit,
    onBuyOrReplaceArtificialLure: (LureItem) -> Unit,
    onDigForFreeWorms: () -> Unit,
    onCollectTrap: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedCategory by remember { mutableStateOf(StoreCategory.BAITS) }
    var selectedDepthFilter by remember { mutableStateOf<DepthZone?>(null) }

    val (trapBait, trapQty) = TackleCatalog.trapBaitRewardForRank(prefs.anglerRank)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF15536B), Color(0xFF114155), Color(0xFF0C2D3D))
                )
            )
    ) {
        // Sticky Colorful Store Header + Category Tabs
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0x660B2836))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Tackle Store",
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color(0xFFFFDF7A),
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Rank ${prefs.anglerRank} • Your gear is listed first",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFC5ECF5)
                    )
                }

                // Bright Wallet Pills
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0x55FFBE3D),
                        modifier = Modifier.border(1.dp, Color(0x99FFD55E), CircleShape)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MonetizationOn,
                                contentDescription = "Coins",
                                tint = Color(0xFFFFD55E),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "${prefs.coins}",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = Color(0x454AF2D0),
                        modifier = Modifier.border(1.dp, Color(0x9966FFE0), CircleShape)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.EmojiEvents,
                                contentDescription = "Tokens",
                                tint = Color(0xFF66FFE0),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "${prefs.trophyTokens}",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }

            // 4 Symmetrical Category Selector Tabs (Baits | Lures | Rods | Themes)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0x8809212D))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                StoreCategory.entries.forEach { cat ->
                    val active = selectedCategory == cat
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (active) cat.accent else Color.Transparent)
                            .clickable {
                                selectedCategory = cat
                                selectedDepthFilter = null
                            }
                            .padding(vertical = 7.dp)
                    ) {
                        Icon(
                            imageVector = cat.icon,
                            contentDescription = cat.label,
                            tint = if (active) Color(0xFF0E1D24) else Color(0xFFCDEAF2),
                            modifier = Modifier.size(17.dp)
                        )
                        Text(
                            text = cat.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (active) Color(0xFF0E1D24) else Color(0xFFCDEAF2),
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                    }
                }
            }

            // Optional Depth Filter Chips for Baits & Lures
            if (selectedCategory == StoreCategory.BAITS || selectedCategory == StoreCategory.LURES) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    val options: List<Pair<DepthZone?, String>> = listOf(
                        null to "All Depths",
                        DepthZone.SURFACE to "Topwater",
                        DepthZone.MID_COLUMN to "Mid",
                        DepthZone.BOTTOM to "Deep"
                    )
                    options.forEach { (zone, label) ->
                        val active = selectedDepthFilter == zone
                        Surface(
                            shape = CircleShape,
                            color = if (active) Color(0xFF287D8C) else Color(0x550C2B3A),
                            modifier = Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .border(
                                    width = 1.dp,
                                    color = if (active) Color(0xFF8CF5E8) else Color(0x33FFFFFF),
                                    shape = CircleShape
                                )
                                .clickable { selectedDepthFilter = zone }
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) Color.White else Color(0xFFC0E0EA),
                                fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                modifier = Modifier.padding(vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        // Result of the last purchase / equip / trap collection, pinned under the header so it's
        // visible however far the list is scrolled
        AnimatedVisibility(visible = statusMessage != null, enter = fadeIn(), exit = fadeOut()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF1F697D),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, top = 10.dp)
                    .border(1.dp, Color(0x8878F7E6), RoundedCornerShape(14.dp))
            ) {
                Text(
                    text = statusMessage.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        // Scrollable Category Contents
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Contextual emergency free-worms banner (only if out of tackle)
            if (prefs.canDigForFreeWorms()) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF1A5E56)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.5.dp, MintRipple, RoundedCornerShape(16.dp))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Out of Bait & Lures?",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = "Dig 5 free Red Wiggler Worms along the bank.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFD6FAF0)
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = onDigForFreeWorms,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MintRipple,
                                    contentColor = Color(0xFF0A241E)
                                )
                            ) {
                                Text("Dig +5 Free", fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                }
            }

            // Contextual Crab Trap banner ONLY when ready to collect
            if (isTrapFull) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF632B20)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.5.dp, CoralBobber, RoundedCornerShape(16.dp))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Inventory2,
                                contentDescription = null,
                                tint = Color(0xFFFFC1B4),
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Crab Trap Full!",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = "+${GamePrefsRepository.TRAP_REWARD_COINS}c & +$trapQty ${trapBait.name}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFFFDBD2)
                                )
                            }
                            Button(
                                onClick = onCollectTrap,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CoralBobber,
                                    contentColor = Color.White
                                )
                            ) {
                                Text("Collect", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Category summary helper pill
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0x550B2532),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = selectedCategory.summary,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFD5F2FA),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }

            if (selectedCategory == StoreCategory.BAITS || selectedCategory == StoreCategory.LURES) {
                item(key = "best-here") {
                    val best = remember(prefs.activeSpot) { TackleAdvisor.bestTackleFor(prefs.activeSpot) }
                    if (best.isNotEmpty()) {
                        BestBaitHint(spotName = prefs.activeSpot.displayName, best = best)
                    }
                }
            }

            when (selectedCategory) {
                StoreCategory.BAITS -> {
                    // What you have on the line and in the box comes first
                    val baits = TackleAdvisor.organize(
                        TackleCatalog.naturalBaits.filter { selectedDepthFilter == null || it.depthZone == selectedDepthFilter },
                        prefs
                    )

                    items(baits, key = { it.id }) { bait ->
                        val ownedCount = prefs.baitCount(bait.id)
                        val equipped = prefs.equippedLureId == bait.id && ownedCount > 0
                        NaturalBaitCard(
                            bait = bait,
                            ownedCount = ownedCount,
                            equipped = equipped,
                            canAfford = prefs.coins >= bait.costCoins,
                            onEquip = { onEquipTackle(bait) },
                            onBuyPack = { onBuyNaturalBaitPack(bait) }
                        )
                    }
                }

                StoreCategory.LURES -> {
                    val lures = TackleAdvisor.organize(
                        TackleCatalog.artificialLures.filter { selectedDepthFilter == null || it.depthZone == selectedDepthFilter },
                        prefs
                    )

                    items(lures, key = { it.id }) { lure ->
                        val availability = prefs.lureAvailability(lure.id)
                        val equipped = prefs.equippedLureId == lure.id && availability.isAvailable
                        ArtificialLureCard(
                            lure = lure,
                            isUnlocked = availability.isUnlocked,
                            isAvailable = availability.isAvailable,
                            equipped = equipped,
                            coins = prefs.coins,
                            onAction = { onBuyOrReplaceArtificialLure(lure) }
                        )
                    }
                }

                StoreCategory.RODS -> {
                    val rods = TackleCatalog.rods.sortedWith(
                        compareByDescending<RodItem> { it.id == prefs.equippedRodId }.thenBy { it.tier }
                    )
                    items(rods, key = { it.id }) { rod ->
                        val unlocked = rod.id in prefs.unlockedRodIds
                        val equipped = prefs.equippedRodId == rod.id
                        RodStoreCard(
                            rod = rod,
                            unlocked = unlocked,
                            equipped = equipped,
                            canAfford = prefs.coins >= rod.costCoins,
                            onClick = { onBuyOrEquipRod(rod) }
                        )
                    }
                }

                StoreCategory.THEMES -> {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                WidgetThemeCard(
                                    theme = WidgetTheme.LIVE_TANK,
                                    unlocked = WidgetTheme.LIVE_TANK in prefs.unlockedWidgetThemes,
                                    selected = prefs.widgetTheme == WidgetTheme.LIVE_TANK,
                                    canAfford = prefs.trophyTokens >= WidgetTheme.LIVE_TANK.tokenCost,
                                    gradientColors = listOf(Color(0xFF1E748A), Color(0xFF0A2B3C)),
                                    borderColor = Color(0xFF74D3E8),
                                    onClick = { onUnlockOrEquipWidgetTheme(WidgetTheme.LIVE_TANK) },
                                    modifier = Modifier.weight(1f)
                                )
                                WidgetThemeCard(
                                    theme = WidgetTheme.WOOD_PLAQUE,
                                    unlocked = WidgetTheme.WOOD_PLAQUE in prefs.unlockedWidgetThemes,
                                    selected = prefs.widgetTheme == WidgetTheme.WOOD_PLAQUE,
                                    canAfford = prefs.trophyTokens >= WidgetTheme.WOOD_PLAQUE.tokenCost,
                                    gradientColors = listOf(Color(0xFF734224), Color(0xFF3D2212)),
                                    borderColor = Color(0xFFD4A359),
                                    onClick = { onUnlockOrEquipWidgetTheme(WidgetTheme.WOOD_PLAQUE) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                WidgetThemeCard(
                                    theme = WidgetTheme.REEF_TANK,
                                    unlocked = WidgetTheme.REEF_TANK in prefs.unlockedWidgetThemes,
                                    selected = prefs.widgetTheme == WidgetTheme.REEF_TANK,
                                    canAfford = prefs.trophyTokens >= WidgetTheme.REEF_TANK.tokenCost,
                                    gradientColors = listOf(Color(0xFF1EA8A8), Color(0xFF0A3D4D)),
                                    borderColor = Color(0xFFFF8E72),
                                    onClick = { onUnlockOrEquipWidgetTheme(WidgetTheme.REEF_TANK) },
                                    modifier = Modifier.weight(1f)
                                )
                                WidgetThemeCard(
                                    theme = WidgetTheme.NIGHT_GLOW,
                                    unlocked = WidgetTheme.NIGHT_GLOW in prefs.unlockedWidgetThemes,
                                    selected = prefs.widgetTheme == WidgetTheme.NIGHT_GLOW,
                                    canAfford = prefs.trophyTokens >= WidgetTheme.NIGHT_GLOW.tokenCost,
                                    gradientColors = listOf(Color(0xFF14183D), Color(0xFF07091A)),
                                    borderColor = Color(0xFF49F2D9),
                                    onClick = { onUnlockOrEquipWidgetTheme(WidgetTheme.NIGHT_GLOW) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                    CosmeticSlot.entries.forEach { slot ->
                        item(key = "cosmetic_${slot.name}") {
                            CosmeticSlotSection(
                                slot = slot,
                                prefs = prefs,
                                onSelect = onUnlockOrEquipCosmetic
                            )
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun NaturalBaitCard(
    bait: LureItem,
    ownedCount: Int,
    equipped: Boolean,
    canAfford: Boolean,
    onEquip: () -> Unit,
    onBuyPack: () -> Unit
) {
    val depthColor = storeDepthColor(bait.depthZone)
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF164C60)),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (equipped) 2.dp else 1.dp,
                color = if (equipped) SunsetGold else Color(0x38FFFFFF),
                shape = RoundedCornerShape(18.dp)
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    painter = painterResource(id = VisualAssetRegistry.tackleIconRes(bait.id)),
                    contentDescription = bait.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x550A222E))
                        .padding(4.dp)
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = bait.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(shape = CircleShape, color = Color(0x6609222E)) {
                            Text(
                                text = "T${bait.tier}",
                                style = MaterialTheme.typography.labelSmall,
                                color = SunsetGold,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                        Surface(shape = CircleShape, color = Color(0x6609222E)) {
                            Text(
                                text = bait.depthZone.shortLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = depthColor,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = "Owned: $ownedCount • ${baitReachLabel(bait.tier)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFCDEAF2)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                when {
                    equipped -> Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFFFD15C)
                    ) {
                        Text(
                            text = "EQUIPPED",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF1E170B),
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }

                    ownedCount > 0 -> OutlinedButton(
                        onClick = onEquip,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text("Equip", color = MintRipple, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                Button(
                    onClick = onBuyPack,
                    enabled = canAfford,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SunsetGold,
                        contentColor = Color(0xFF1E170B)
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Text("Buy +${bait.packSize} • ${bait.costCoins}c", fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

@Composable
private fun ArtificialLureCard(
    lure: LureItem,
    isUnlocked: Boolean,
    isAvailable: Boolean,
    equipped: Boolean,
    coins: Int,
    onAction: () -> Unit
) {
    val isSnagged = isUnlocked && !isAvailable
    val depthColor = storeDepthColor(lure.depthZone)
    val filterLabel = when {
        lure.tier >= 4 -> "Rare & Trophy only"
        lure.tier == 3 -> "Skips Common"
        else -> "All tiers"
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSnagged) Color(0xFF4F2422) else Color(0xFF164C60)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (equipped || isSnagged) 2.dp else 1.dp,
                color = when {
                    equipped -> SunsetGold
                    isSnagged -> CoralBobber
                    else -> Color(0x38FFFFFF)
                },
                shape = RoundedCornerShape(18.dp)
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(id = VisualAssetRegistry.tackleIconRes(lure.id)),
                contentDescription = lure.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0x550A222E))
                    .padding(4.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = lure.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(shape = CircleShape, color = Color(0x6609222E)) {
                        Text(
                            text = "T${lure.tier}",
                            style = MaterialTheme.typography.labelSmall,
                            color = SunsetGold,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = "${lure.depthZone.shortLabel} • $filterLabel • 1.75x target boost",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isSnagged) Color(0xFFFFC1B4) else depthColor
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            when {
                equipped -> Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFFFD15C)
                ) {
                    Text(
                        text = "EQUIPPED",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF1E170B),
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }

                isSnagged -> Button(
                    onClick = onAction,
                    enabled = coins >= lure.replacementCost,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CoralBobber,
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("${lure.replacementCost}c", fontWeight = FontWeight.ExtraBold)
                }

                isAvailable -> Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MintRipple,
                        contentColor = Color(0xFF0A241E)
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text("Equip", fontWeight = FontWeight.ExtraBold)
                }

                else -> Button(
                    onClick = onAction,
                    enabled = coins >= lure.costCoins,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SunsetGold,
                        contentColor = Color(0xFF1E170B)
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text("${lure.costCoins}c", fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

@Composable
private fun RodStoreCard(
    rod: RodItem,
    unlocked: Boolean,
    equipped: Boolean,
    canAfford: Boolean,
    onClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF164C60)),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (equipped) 2.dp else 1.dp,
                color = if (equipped) SunsetGold else Color(0x38FFFFFF),
                shape = RoundedCornerShape(18.dp)
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(shape = CircleShape, color = Color(0x6609222E)) {
                        Text(
                            text = "T${rod.tier}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF56D8FF),
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = rod.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Text(
                    text = String.format(
                        Locale.US,
                        "Luck +%d  •  Line x%.2f  •  Reel x%.2f",
                        rod.rodLuckLevel,
                        rod.tensionToleranceMultiplier,
                        rod.reelSpeedMultiplier
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MintRipple,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            when {
                equipped -> Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFFFD15C)
                ) {
                    Text(
                        text = "EQUIPPED",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF1E170B),
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }

                unlocked -> Button(
                    onClick = onClick,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MintRipple,
                        contentColor = Color(0xFF0A241E)
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text("Equip", fontWeight = FontWeight.ExtraBold)
                }

                else -> Button(
                    onClick = onClick,
                    enabled = canAfford,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SunsetGold,
                        contentColor = Color(0xFF1E170B)
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text("${rod.costCoins}c", fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

/** One row of swatches per cosmetic slot; tap to buy (tokens) or equip. */
@Composable
private fun CosmeticSlotSection(
    slot: CosmeticSlot,
    prefs: GamePrefs,
    onSelect: (Cosmetic) -> Unit
) {
    val equipped = prefs.equipped(slot)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
        Text(
            text = slot.label,
            style = MaterialTheme.typography.titleSmall,
            color = Color.White,
            fontWeight = FontWeight.ExtraBold
        )
        Text(
            text = slot.blurb,
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFFB9D4DC)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Cosmetic.inSlot(slot).forEach { item ->
                val owned = item in prefs.unlockedCosmetics
                val selected = item == equipped
                val canAfford = prefs.trophyTokens >= item.tokenCost
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0x55102A36))
                        .border(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) SunsetGold else Color(0x33FFFFFF),
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable(onClick = { onSelect(item) })
                        .padding(vertical = 8.dp, horizontal = 4.dp)
                ) {
                    CosmeticSwatch(item)
                    Text(
                        text = item.displayName,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            selected -> "In use"
                            owned -> "Use"
                            else -> "${item.tokenCost} T"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            selected -> SunsetGold
                            owned -> MintRipple
                            canAfford -> MintRipple
                            else -> Color(0xFF8FA9B3)
                        },
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }
}

/** A small preview: half-and-half bobber, striped rod, or decor colour dots. */
@Composable
private fun CosmeticSwatch(item: Cosmetic) {
    val primary = Color(item.primary)
    val secondary = Color(item.secondary)
    Canvas(modifier = Modifier.size(34.dp)) {
        val c = center
        val r = size.minDimension * 0.42f
        when (item.slot) {
            CosmeticSlot.BOBBER -> {
                drawArc(primary, 180f, 180f, true, topLeft = Offset(c.x - r, c.y - r), size = Size(r * 2, r * 2))
                drawArc(secondary, 0f, 180f, true, topLeft = Offset(c.x - r, c.y - r), size = Size(r * 2, r * 2))
            }
            CosmeticSlot.ROD -> {
                drawLine(secondary, Offset(c.x - r, c.y + r), Offset(c.x + r, c.y - r), strokeWidth = r * 0.55f, cap = StrokeCap.Round)
                drawLine(primary, Offset(c.x - r, c.y + r), Offset(c.x + r, c.y - r), strokeWidth = r * 0.32f, cap = StrokeCap.Round)
            }
            CosmeticSlot.TANK -> {
                drawCircle(Color(0xFF1E5D72), radius = r)
                if (!item.isFree) {
                    drawCircle(primary, radius = r * 0.42f, center = Offset(c.x - r * 0.3f, c.y + r * 0.25f))
                    drawCircle(secondary, radius = r * 0.3f, center = Offset(c.x + r * 0.35f, c.y + r * 0.35f))
                }
            }
        }
    }
}

@Composable
private fun WidgetThemeCard(
    theme: WidgetTheme,
    unlocked: Boolean,
    selected: Boolean,
    canAfford: Boolean,
    gradientColors: List<Color>,
    borderColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.verticalGradient(gradientColors))
            .border(
                width = if (selected) 2.5.dp else 1.2.dp,
                color = if (selected) SunsetGold else borderColor.copy(alpha = 0.75f),
                shape = RoundedCornerShape(18.dp)
            )
            .clickable(onClick = onClick)
            .padding(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = theme.displayName,
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold
                )
                when {
                    selected -> Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Equipped theme",
                        tint = SunsetGold,
                        modifier = Modifier.size(18.dp)
                    )

                    !unlocked -> Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Locked theme",
                        tint = if (canAfford) MintRipple else Color(0xAAFFFFFF),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Text(
                text = theme.subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFE7EEF0),
                minLines = 2,
                maxLines = 2
            )

            Surface(
                shape = CircleShape,
                color = when {
                    selected -> SunsetGold
                    unlocked -> Color(0x880E2A36)
                    canAfford -> MintRipple
                    else -> Color(0x88101820)
                }
            ) {
                Text(
                    text = when {
                        selected -> "EQUIPPED"
                        unlocked -> "Tap to Equip"
                        else -> "${theme.tokenCost} Tokens"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = when {
                        selected || (!unlocked && canAfford) -> Color(0xFF121C20)
                        unlocked -> Color.White
                        else -> Color(0xFFB3C4CC)
                    },
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }
    }
}
