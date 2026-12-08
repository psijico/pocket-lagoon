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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Phishing
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Stars
import androidx.compose.material.icons.rounded.TipsAndUpdates
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dreamscoping.pocketlagoon.data.DailyGoals
import com.dreamscoping.pocketlagoon.data.DailyGoalsState
import com.dreamscoping.pocketlagoon.data.GamePrefs
import com.dreamscoping.pocketlagoon.data.GoalKind
import com.dreamscoping.pocketlagoon.data.GoalStatus
import com.dreamscoping.pocketlagoon.data.LureItem
import com.dreamscoping.pocketlagoon.data.SpeciesCatalog
import com.dreamscoping.pocketlagoon.data.SpotMastery
import com.dreamscoping.pocketlagoon.data.SpotMasteryStatus
import com.dreamscoping.pocketlagoon.data.TackleAdvisor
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
    WaterBody.FRESHWATER_CANAL -> BiomeAccent(Color(0xFFFFC95C), Color(0xFFFFCA5C), Color(0xFF241604))
    WaterBody.LILY_PADS_SWAMP -> BiomeAccent(Color(0xFF52E5A8), Color(0xFF52E5A8), Color(0xFF07291B))
    WaterBody.DEEP_RIVER_SPRINGS -> BiomeAccent(Color(0xFF56E2FF), Color(0xFF56E2FF), Color(0xFF062530))
    WaterBody.BRACKISH_ESTUARY -> BiomeAccent(Color(0xFFFF8E63), Color(0xFFFF8E63), Color(0xFF2B1005))
    WaterBody.GRASS_FLATS -> BiomeAccent(Color(0xFF47F0DC), Color(0xFF47F0DC), Color(0xFF062925))
    WaterBody.OFFSHORE_REEF_PIER -> BiomeAccent(Color(0xFF6AB2FF), Color(0xFF6AB2FF), Color(0xFF071D36))
}

private val GoldCoin = Color(0xFFFFD55E)
private val TokenMint = Color(0xFF66FFE0)
private val SkyBlue = Color(0xFF9EDBFF)
private val ClaimGold = Color(0xFFFFC94D)
private val InkDark = Color(0xFF1E170B)

/** Spot art is a tall scene with the horizon ~30% down; wide cards crop around it, not the plain water mid-frame. */
private val HorizonCrop = BiasAlignment(horizontalBias = 0f, verticalBias = -0.5f)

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

/**
 * The Dock: rank and wallet, one big Cast off card, today's goals, a swipeable row of spots,
 * and two small shortcuts. Tackle lives in the Store and the in-game bait picker.
 */
@Composable
fun HomeMenuScreen(
    uiState: FishingUiState,
    onStartFishing: () -> Unit,
    onSelectLocationAndFish: (WaterBody) -> Unit,
    onOpenStore: () -> Unit,
    onOpenTrophyRoom: () -> Unit,
    onDigForFreeWorms: () -> Unit,
    onCollectTrap: () -> Unit,
    onToggleVibrations: (Boolean) -> Unit,
    onToggleSound: (Boolean) -> Unit,
    onClaimDailyGoal: (Int) -> Unit,
    onClaimDailyBonus: () -> Unit,
    onClaimMastery: (WaterBody) -> Unit,
    onReplayTutorial: () -> Unit,
    modifier: Modifier = Modifier
) {
    val prefs = uiState.prefs
    val discoveredCount = remember(uiState.catches) {
        uiState.catches.mapTo(HashSet()) { it.speciesId }.size
    }
    val today = DailyGoals.today()
    val goals = remember(today, uiState.catches, prefs.dailyClaims) {
        DailyGoals.state(today, uiState.catches, prefs.dailyClaims)
    }
    val mastery = remember(uiState.catches, prefs.masteryClaims) {
        SpotMastery.all(uiState.catches, prefs.masteryClaims)
    }
    val bestHere = remember(prefs.activeSpot) { TackleAdvisor.bestTackleFor(prefs.activeSpot, limit = 2) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF16576F), Color(0xFF123F58), Color(0xFF0E2B45))
                )
            ),
        contentPadding = PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "header") {
            DockHeader(
                prefs = prefs,
                discoveredCount = discoveredCount,
                totalSpeciesCount = SpeciesCatalog.all.size.coerceAtLeast(1),
                onOpenStore = onOpenStore,
                onOpenTrophyRoom = onOpenTrophyRoom,
                onToggleVibrations = onToggleVibrations,
                onToggleSound = onToggleSound,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }

        item(key = "status") {
            AnimatedVisibility(
                visible = uiState.statusMessage != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.padding(horizontal = 16.dp)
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

        item(key = "cast-off") {
            CastOffCard(
                spot = prefs.activeSpot,
                lure = uiState.equippedLure,
                baitCount = prefs.baitCount(uiState.equippedLure.id),
                bestHere = bestHere,
                canDigForWorms = prefs.canDigForFreeWorms(),
                onStartFishing = onStartFishing,
                onDigForFreeWorms = onDigForFreeWorms,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }

        item(key = "goals") {
            DailyGoalsCard(
                state = goals,
                onClaimGoal = onClaimDailyGoal,
                onClaimBonus = onClaimDailyBonus,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }

        item(key = "spots-header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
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
                    text = "${WaterBody.entries.count { prefs.isSpotUnlocked(it) }}/${WaterBody.entries.size} open · swipe",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFFC2ECF5)
                )
            }
        }

        item(key = "spots") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(WaterBody.entries, key = { it.name }) { spot ->
                    SpotCard(
                        spot = spot,
                        mastery = mastery.getValue(spot),
                        unlocked = prefs.isSpotUnlocked(spot),
                        isSelected = prefs.activeSpot == spot,
                        onClick = { onSelectLocationAndFish(spot) },
                        onClaimMastery = { onClaimMastery(spot) }
                    )
                }
            }
        }

        item(key = "shortcuts") {
            val trapReady = uiState.isTrapFull
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ShortcutTile(
                    icon = Icons.Rounded.Inventory2,
                    title = if (trapReady) "Trap full!" else "Crab Trap",
                    subtitle = if (trapReady) "Tap to collect" else "Ready in ${uiState.trapRemainingFormatted}",
                    gradientColors = if (trapReady) {
                        listOf(Color(0xFFFF8A4C), Color(0xFFE0483B))
                    } else {
                        listOf(Color(0xFF3A86C8), Color(0xFF2A5A9E))
                    },
                    onClick = onCollectTrap,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
                ShortcutTile(
                    icon = Icons.Rounded.School,
                    title = "How to play",
                    subtitle = "Replay the tutorial",
                    gradientColors = listOf(Color(0xFF2CC49E), Color(0xFF1A8582)),
                    onClick = onReplayTutorial,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }
        }
    }
}

@Composable
private fun DockHeader(
    prefs: GamePrefs,
    discoveredCount: Int,
    totalSpeciesCount: Int,
    onOpenStore: () -> Unit,
    onOpenTrophyRoom: () -> Unit,
    onToggleVibrations: (Boolean) -> Unit,
    onToggleSound: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF2A8C9E), Color(0xFF2B6C9C), Color(0xFF4B4F9C))
                )
            )
            .padding(start = 14.dp, end = 4.dp, top = 2.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Pocket Lagoon",
                style = MaterialTheme.typography.titleLarge,
                color = Color(0xFFFFE27A),
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { onToggleSound(!prefs.soundEnabled) }) {
                Icon(
                    imageVector = if (prefs.soundEnabled) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                    contentDescription = if (prefs.soundEnabled) "Turn sound off" else "Turn sound on",
                    tint = if (prefs.soundEnabled) Color(0xFFB8F5FF) else Color(0x80D0E0E6)
                )
            }
            IconButton(onClick = { onToggleVibrations(!prefs.vibrationsEnabled) }) {
                Icon(
                    imageVector = Icons.Rounded.Vibration,
                    contentDescription = if (prefs.vibrationsEnabled) "Turn vibrations off" else "Turn vibrations on",
                    tint = if (prefs.vibrationsEnabled) Color(0xFFFFC2A0) else Color(0x80D0E0E6)
                )
            }
        }

        Row(
            modifier = Modifier.padding(end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Color(0xFFFFE27A), Color(0xFFFFA94D))))
            ) {
                Text(
                    text = "${prefs.anglerRank}",
                    color = InkDark,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row {
                    Text(
                        text = "Angler rank",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${prefs.xpIntoCurrentRank}/${prefs.xpForNextRank} XP",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFE0FAFF),
                        fontWeight = FontWeight.SemiBold
                    )
                }
                SolidBar(
                    progress = prefs.rankProgressFraction,
                    color = Color(0xFF7CFFE1),
                    trackColor = Color(0x5509222E),
                    height = 8.dp,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Row(
            modifier = Modifier.padding(end = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatChip(Icons.Rounded.MonetizationOn, GoldCoin, "${prefs.coins}", "Coins, open Store", onOpenStore, Modifier.weight(1f))
            StatChip(Icons.Rounded.EmojiEvents, TokenMint, "${prefs.trophyTokens}", "Trophy tokens, open Store", onOpenStore, Modifier.weight(1f))
            StatChip(
                Icons.Rounded.Phishing, SkyBlue, "$discoveredCount/$totalSpeciesCount",
                "Species discovered, open Trophies", onOpenTrophyRoom, Modifier.weight(1f)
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
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0x4D0A1E2E))
            .border(1.dp, iconTint.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(imageVector = icon, contentDescription = description, tint = iconTint, modifier = Modifier.size(16.dp))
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
private fun CastOffCard(
    spot: WaterBody,
    lure: LureItem,
    baitCount: Int,
    bestHere: List<LureItem>,
    canDigForWorms: Boolean,
    onStartFishing: () -> Unit,
    onDigForFreeWorms: () -> Unit,
    modifier: Modifier = Modifier
) {
    val art = rememberBiomeArt(spot)
    val accent = remember(spot) { biomeAccentFor(spot) }
    val baitLine = if (lure.isConsumable) "${lure.name} x$baitCount" else lure.name

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(186.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xFF164A5E))
            .border(2.dp, accent.primary, RoundedCornerShape(24.dp))
    ) {
        if (art != null) {
            Image(
                bitmap = art,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = HorizonCrop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0x11081C26), Color(0x88081C26), Color(0xE6071A24))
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
                    text = spot.timeOfDayLabel.uppercase(),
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
                    text = "On your line: $baitLine",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFE4F6FC),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (bestHere.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.TipsAndUpdates,
                            contentDescription = null,
                            tint = Color(0xFFFFD27A),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = " Best here: ${bestHere.joinToString(" · ") { it.name }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFFFE3AE),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            if (canDigForWorms) {
                Button(
                    onClick = onDigForFreeWorms,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MintRipple, contentColor = Color(0xFF07241D)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Text("Out of bait! Dig for 5 free worms", fontWeight = FontWeight.ExtraBold)
                }
            } else {
                Button(
                    onClick = onStartFishing,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = accent.badgeBg, contentColor = accent.badgeText),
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
}

@Composable
private fun DailyGoalsCard(
    state: DailyGoalsState,
    onClaimGoal: (Int) -> Unit,
    onClaimBonus: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF6A3FA0), Color(0xFF3D4FA8), Color(0xFF1F6F96))))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Today's goals",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.weight(1f)
            )
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0x40000000))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.LocalFireDepartment,
                    contentDescription = null,
                    tint = if (state.streakDays > 0) Color(0xFFFF9A4D) else Color(0x88FFFFFF),
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (state.streakDays > 0) " ${state.streakDays}-day streak" else " Start a streak",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        state.goals.forEach { goal ->
            GoalRow(status = goal, onClaim = { onClaimGoal(goal.goal.index) })
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0x33000000))
                .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.EmojiEvents,
                contentDescription = null,
                tint = TokenMint,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = when {
                    state.bonusClaimed -> "  Bonus collected. See you tomorrow!"
                    else -> "  Finish all 3: +${state.bonusTokens} Trophy Token${if (state.bonusTokens == 1) "" else "s"}"
                },
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            if (state.canClaimBonus) {
                ClaimButton(onClick = onClaimBonus)
            } else {
                Spacer(modifier = Modifier.height(36.dp))
            }
        }
    }
}

@Composable
private fun GoalRow(status: GoalStatus, onClaim: () -> Unit) {
    val (icon, tint) = when (status.goal.kind) {
        GoalKind.CATCH_ANY -> Icons.Rounded.Phishing to Color(0xFF7CE7FF)
        GoalKind.CATCH_ON_DEPTH -> Icons.Rounded.Waves to Color(0xFF7CFFC4)
        GoalKind.CATCH_UNCOMMON_PLUS -> Icons.Rounded.AutoAwesome to Color(0xFFFFD27A)
        GoalKind.RELEASE -> Icons.Rounded.VolunteerActivism to Color(0xFFFFA3C7)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.22f))
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(19.dp))
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = status.goal.title,
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                SolidBar(
                    progress = status.progress / status.goal.target.toFloat(),
                    color = tint,
                    trackColor = Color(0x33FFFFFF),
                    height = 6.dp,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "  ${status.progress}/${status.goal.target} · ${status.goal.rewardCoins}c",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFE6E9FF)
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        when {
            status.claimed -> Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = "Claimed",
                tint = MintRipple,
                modifier = Modifier
                    .padding(horizontal = 14.dp)
                    .size(24.dp)
            )
            status.canClaim -> ClaimButton(onClick = onClaim)
            else -> Spacer(modifier = Modifier.width(52.dp))
        }
    }
}

/** A plain rounded progress bar (Material's newer one draws a gap and an end dot). */
@Composable
private fun SolidBar(
    progress: Float,
    color: Color,
    trackColor: Color,
    height: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(height)
            .clip(CircleShape)
            .background(trackColor)
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .clip(CircleShape)
                .background(color)
        )
    }
}

@Composable
private fun ClaimButton(onClick: () -> Unit) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = ClaimGold, contentColor = InkDark),
        contentPadding = PaddingValues(horizontal = 12.dp),
        modifier = Modifier.height(36.dp)
    ) {
        Text("Claim", fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun ShortcutTile(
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
            .background(Brush.linearGradient(gradientColors))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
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
private fun SpotCard(
    spot: WaterBody,
    mastery: SpotMasteryStatus,
    unlocked: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onClaimMastery: () -> Unit
) {
    val art = rememberBiomeArt(spot)
    val accent = remember(spot) { biomeAccentFor(spot) }
    val borderColor = when {
        mastery.isMastered && unlocked -> Color(0xFFFFD24D)
        unlocked -> accent.primary.copy(alpha = if (isSelected) 1f else 0.6f)
        else -> Color(0x44FFFFFF)
    }

    Box(
        modifier = Modifier
            .width(196.dp)
            .height(150.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF164A5E))
            .border(width = if (isSelected || mastery.isMastered) 2.5.dp else 1.dp, color = borderColor, shape = RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
    ) {
        if (art != null) {
            Image(
                bitmap = art,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = HorizonCrop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(if (unlocked) 1f else 0.4f)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0x00081C26), Color(0x99081C26), Color(0xE6071A24))))
        )
        // Top-right state badge
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    when {
                        !unlocked -> Color(0xD90A1F2B)
                        isSelected -> accent.badgeBg
                        else -> Color(0xB30A1F2B)
                    }
                )
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = when {
                    !unlocked -> Icons.Rounded.Lock
                    isSelected -> Icons.Rounded.CheckCircle
                    else -> Icons.Rounded.PlayArrow
                },
                contentDescription = null,
                tint = if (isSelected && unlocked) accent.badgeText else Color.White,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = when {
                    !unlocked -> " Rank ${spot.requiredRank}"
                    isSelected -> " Here"
                    else -> " Fish"
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (isSelected && unlocked) accent.badgeText else Color.White,
                fontWeight = FontWeight.ExtraBold
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = spot.displayName,
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (mastery.canClaim && unlocked) {
                Button(
                    onClick = onClaimMastery,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ClaimGold, contentColor = InkDark),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(32.dp)
                ) {
                    Text(
                        text = "Mastered! +${mastery.rewardCoins}c +${mastery.rewardTokens}T",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Stars,
                        contentDescription = null,
                        tint = if (mastery.isMastered) Color(0xFFFFD24D) else accent.primary,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = if (mastery.isMastered) " Mastered" else " ${mastery.caughtSpecies}/${mastery.totalSpecies} species",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (mastery.isMastered) Color(0xFFFFE08A) else Color(0xFFE4F6FC),
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(end = 6.dp)
                    )
                    SolidBar(
                        progress = if (mastery.totalSpecies == 0) 0f else mastery.caughtSpecies / mastery.totalSpecies.toFloat(),
                        color = if (mastery.isMastered) Color(0xFFFFD24D) else accent.primary,
                        trackColor = Color(0x33FFFFFF),
                        height = 5.dp,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
