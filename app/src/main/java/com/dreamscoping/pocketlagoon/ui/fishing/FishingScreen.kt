package com.dreamscoping.pocketlagoon.ui.fishing

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Phishing
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Water
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.dreamscoping.pocketlagoon.data.FishFormatters
import com.dreamscoping.pocketlagoon.data.LureItem
import com.dreamscoping.pocketlagoon.data.TackleCatalog
import com.dreamscoping.pocketlagoon.data.VisualAssetRegistry
import com.dreamscoping.pocketlagoon.game.FishingEngine
import com.dreamscoping.pocketlagoon.game.FishingPhase
import com.dreamscoping.pocketlagoon.game.FishingUiState
import com.dreamscoping.pocketlagoon.game.HookedFish
import com.dreamscoping.pocketlagoon.game.SpriteSizeBucket
import com.dreamscoping.pocketlagoon.ui.render.FishMorphArtwork
import com.dreamscoping.pocketlagoon.ui.theme.CoralBobber
import com.dreamscoping.pocketlagoon.ui.theme.MintRipple
import com.dreamscoping.pocketlagoon.ui.theme.SunsetGold
import com.dreamscoping.pocketlagoon.ui.theme.rarityColor
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun FishingScreen(
    uiState: FishingUiState,
    onCastPressStart: () -> Unit,
    onCastPressRelease: () -> Unit,
    onCastAngleDelta: (Float) -> Unit,
    onWaterDragStart: (Float, Float) -> Unit,
    onWaterDragMove: (Float, Float) -> Unit,
    onWaterDragDrop: () -> Unit,
    onWaterDragCancel: () -> Unit,
    onCancelWaiting: () -> Unit,
    onHookTap: () -> Unit,
    onReelHoldChanged: (Boolean) -> Unit,
    onTogglePinOnKeep: (Boolean) -> Unit,
    onSellCatch: () -> Unit,
    onCatchAndRelease: () -> Unit,
    onKeepInLocker: () -> Unit,
    onCollectTrap: () -> Unit,
    onEquipTackle: (LureItem) -> Unit,
    onOpenMenu: () -> Unit,
    onOpenTackle: () -> Unit,
    isResolvingCatch: Boolean = false,
    onScreenActiveChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showQuickTacklePicker by remember { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnScreenActiveChanged by rememberUpdatedState(onScreenActiveChanged)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> currentOnScreenActiveChanged(true)
                Lifecycle.Event.ON_STOP -> currentOnScreenActiveChanged(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            currentOnScreenActiveChanged(true)
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            currentOnScreenActiveChanged(false)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Layered 2.5D water/shoreline Canvas + active underwater silhouettes + 2D sprites
        WaterSceneCanvas(
            waterBody = uiState.prefs.activeSpot,
            phase = uiState.phase,
            activeShadows = uiState.activeShadows,
            targetDepthZone = uiState.equippedLure.depthZone,
            castPower = uiState.castPower,
            castAngle = uiState.castAngle,
            isDraggingBobber = uiState.isDraggingBobber,
            dragTargetXNorm = uiState.dragTargetXNorm,
            dragTargetYNorm = uiState.dragTargetYNorm,
            bobberXNorm = uiState.bobberXNorm,
            bobberYNorm = uiState.bobberYNorm,
            nibbleDipIntensity = uiState.nibbleDipIntensity,
            catchProgress = uiState.catchProgress,
            lineTension = uiState.lineTension,
            isFishSurging = uiState.isFishSurging,
            engagedShadowId = uiState.engagedShadowId,
            onWaterDragStart = onWaterDragStart,
            onWaterDragMove = onWaterDragMove,
            onWaterDragDrop = onWaterDragDrop,
            onWaterDragCancel = onWaterDragCancel,
            modifier = Modifier.fillMaxSize()
        )

        // Minimal, Uncluttered Symmetrical Top Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left Pill: Active Spot (tap to change location on Dock when IDLE)
                val canSwitchSpot = uiState.phase == FishingPhase.IDLE
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xC20D2836),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(18.dp))
                        .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(18.dp))
                        .clickable(enabled = canSwitchSpot, role = Role.Button, onClick = onOpenMenu)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Water,
                            contentDescription = null,
                            tint = MintRipple,
                            modifier = Modifier.size(17.dp)
                        )
                        Text(
                            text = uiState.prefs.activeSpot.displayName,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (canSwitchSpot) {
                            Icon(
                                imageVector = Icons.Rounded.ExpandMore,
                                contentDescription = "Change fishing location",
                                tint = Color(0xFFA7CBD6),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                // Right Pill: Coins, Tokens & Rank
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xC20D2836),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(18.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MonetizationOn,
                                contentDescription = "Coins",
                                tint = SunsetGold,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "${uiState.prefs.coins}",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.EmojiEvents,
                                contentDescription = "Tokens",
                                tint = MintRipple,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "${uiState.prefs.trophyTokens}",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "R${uiState.prefs.anglerRank}",
                            style = MaterialTheme.typography.labelSmall,
                            color = SunsetGold,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            // Only show Crab Trap pill on the fishing screen when it is actually FULL!
            if (uiState.isTrapFull) {
                Surface(
                    shape = CircleShape,
                    color = CoralBobber,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .clip(CircleShape)
                        .clickable(onClick = onCollectTrap)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Inventory2,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "TRAP FULL! Tap to Collect",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            // Transient status feedback pill
            AnimatedVisibility(
                visible = uiState.statusMessage != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xEB143644),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = uiState.statusMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFF6F9FA),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
        }

        // Bottom Phase-Adaptive Controls
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color(0xCC0A1D26))
                    )
                )
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            when (uiState.phase) {
                FishingPhase.IDLE, FishingPhase.CASTING -> {
                    CastControlHud(
                        uiState = uiState,
                        isCharging = uiState.phase == FishingPhase.CASTING,
                        isDraggingBobber = uiState.isDraggingBobber,
                        dragTargetYNorm = uiState.dragTargetYNorm,
                        castPower = uiState.castPower,
                        castAngle = uiState.castAngle,
                        onAngleDelta = onCastAngleDelta,
                        onEquipTackle = onEquipTackle,
                        onOpenTacklePicker = { showQuickTacklePicker = true },
                        onPressStart = onCastPressStart,
                        onPressRelease = onCastPressRelease
                    )
                }

                FishingPhase.WAITING_FOR_BITE -> {
                    WaitingHud(onCancel = onCancelWaiting)
                }

                FishingPhase.BITING -> {
                    BitingHookHud(
                        remainingProgress = uiState.biteWindowProgress,
                        onHookTap = onHookTap
                    )
                }

                FishingPhase.REELING -> {
                    ReelingMiniGameHud(
                        tension = uiState.lineTension,
                        catchProgress = uiState.catchProgress,
                        isSurging = uiState.isFishSurging,
                        isHolding = uiState.isReelingHeld,
                        onHoldChanged = onReelHoldChanged
                    )
                }

                FishingPhase.CAUGHT_MODAL -> Unit
            }
        }

        if (uiState.phase == FishingPhase.CAUGHT_MODAL && uiState.activeFish != null) {
            CaughtFishModal(
                fish = uiState.activeFish,
                pinOnKeepChecked = uiState.pinOnKeepChecked,
                isResolving = isResolvingCatch,
                onTogglePinOnKeep = onTogglePinOnKeep,
                onSellCatch = onSellCatch,
                onCatchAndRelease = onCatchAndRelease,
                onKeepInLocker = onKeepInLocker
            )
        }

        if (showQuickTacklePicker) {
            QuickTacklePickerDialog(
                uiState = uiState,
                onEquipTackle = { item ->
                    onEquipTackle(item)
                    showQuickTacklePicker = false
                },
                onOpenLocations = {
                    showQuickTacklePicker = false
                    onOpenMenu()
                },
                onOpenStore = {
                    showQuickTacklePicker = false
                    onOpenTackle()
                },
                onDismiss = { showQuickTacklePicker = false }
            )
        }
    }
}

@Composable
private fun CastControlHud(
    uiState: FishingUiState,
    isCharging: Boolean,
    isDraggingBobber: Boolean,
    dragTargetYNorm: Float,
    castPower: Float,
    castAngle: Float,
    onAngleDelta: (Float) -> Unit,
    onEquipTackle: (LureItem) -> Unit,
    onOpenTacklePicker: () -> Unit,
    onPressStart: () -> Unit,
    onPressRelease: () -> Unit
) {
    val prefs = uiState.prefs
    val angleDeg = (castAngle.coerceIn(-1f, 1f) * 45f).roundToInt()
    val angleLabel = when {
        abs(angleDeg) <= 2 -> "CENTER (0°)"
        angleDeg < 0 -> "${abs(angleDeg)}° LEFT"
        else -> "${angleDeg}° RIGHT"
    }

    // Show owned baits & available lures first for instant 1-tap switching on the water
    val quickTackleList = remember(prefs.baitCounts, prefs.unlockedLureIds, prefs.brokenLureIds, prefs.equippedLureId) {
        val usable = TackleCatalog.lures.filter { prefs.isTackleUsable(it) }
        if (usable.isNotEmpty()) usable else listOf(uiState.equippedLure)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        when {
            isCharging -> {
                // Only show Aim + Power gauges while actively charging a cast
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xD90E2A36))
                        .border(1.dp, Color(0x44FFFFFF), RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "◄ 45°",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF9AC2D1)
                        )
                        Text(
                            text = "AIM: $angleLabel",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (abs(angleDeg) <= 2) MintRipple else SunsetGold,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "45° ►",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF9AC2D1)
                        )
                    }

                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(14.dp)
                            .clip(RoundedCornerShape(7.dp))
                    ) {
                        val trackH = size.height
                        val centerX = size.width * 0.5f
                        val clamped = castAngle.coerceIn(-1f, 1f)
                        val thumbX = (centerX + clamped * (size.width * 0.46f)).coerceIn(8f, size.width - 8f)

                        drawRoundRect(
                            color = Color(0xFF1B404F),
                            size = size,
                            cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                        )
                        val fillLeft = minOf(centerX, thumbX)
                        val fillWidth = abs(thumbX - centerX).coerceAtLeast(2f)
                        drawRoundRect(
                            color = SunsetGold.copy(alpha = 0.88f),
                            topLeft = Offset(fillLeft, 2f),
                            size = Size(fillWidth, trackH - 4f),
                            cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                        )
                        drawLine(
                            color = Color(0xAAFFFFFF),
                            start = Offset(centerX, 2f),
                            end = Offset(centerX, trackH - 2f),
                            strokeWidth = 2f,
                            cap = StrokeCap.Round
                        )
                        drawCircle(
                            color = Color(0xFFFFF8E8),
                            radius = trackH * 0.46f,
                            center = Offset(thumbX, trackH * 0.5f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "CAST POWER",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFFD6EEF5)
                        )
                        Text(
                            text = if (castPower in 0.65f..0.95f) "SWEET SPOT!" else "${(castPower * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (castPower in 0.65f..0.95f) SunsetGold else MintRipple,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(14.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF1F4757))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(castPower.coerceIn(0f, 1f))
                                .fillMaxHeight()
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(MintRipple, SunsetGold, CoralBobber)
                                    )
                                )
                        )
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val x1 = size.width * 0.65f
                            val x2 = size.width * 0.95f
                            drawLine(
                                color = Color(0xCCFFFFFF),
                                start = Offset(x1, 0f),
                                end = Offset(x1, size.height),
                                strokeWidth = 2f
                            )
                            drawLine(
                                color = Color(0xCCFFFFFF),
                                start = Offset(x2, 0f),
                                end = Offset(x2, size.height),
                                strokeWidth = 2f
                            )
                        }
                    }
                }
            }

            isDraggingBobber -> {
                val distFt = FishingEngine.computeCastDistanceFeet(dragTargetYNorm)
                val dropZone = FishingEngine.depthZoneForYNorm(dragTargetYNorm)
                val lureZone = uiState.equippedLure.depthZone
                val isDepthMismatch = dropZone != lureZone
                val pillBorder = if (isDepthMismatch) CoralBobber else SunsetGold
                val pillTextColor = if (isDepthMismatch) Color(0xFFFFC5B3) else SunsetGold
                val pillLabel = if (isDepthMismatch) {
                    "Drop • $distFt ft (${dropZone.shortLabel} — Lure: ${lureZone.shortLabel})"
                } else {
                    "Drop Bobber • $distFt ft (${dropZone.displayName})"
                }
                Surface(
                    shape = CircleShape,
                    color = if (isDepthMismatch) Color(0xEB3B1816) else Color(0xE00E2A36),
                    modifier = Modifier.border(1.5.dp, pillBorder, CircleShape)
                ) {
                    Text(
                        text = pillLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = pillTextColor,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp)
                    )
                }
            }

            else -> {
                // Clean, Uncluttered 1-Tap Bait & Lure Bar right above Cast button
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(quickTackleList, key = { it.id }) { item ->
                        val equipped = prefs.equippedLureId == item.id
                        val countLabel = if (item.isConsumable) {
                            "x${prefs.baitCount(item.id)}"
                        } else {
                            "T${item.tier}"
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (equipped) Color(0xE61F5E6E) else Color(0xC20D2836),
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .border(
                                    width = if (equipped) 2.dp else 1.dp,
                                    color = if (equipped) SunsetGold else Color(0x38FFFFFF),
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable { onEquipTackle(item) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Image(
                                    painter = painterResource(VisualAssetRegistry.tackleIconRes(item.id)),
                                    contentDescription = item.name,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.size(26.dp)
                                )
                                Column {
                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        fontWeight = if (equipped) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = "$countLabel • ${item.depthZone.shortLabel}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (equipped) SunsetGold else MintRipple,
                                        fontSize = 10.sp
                                    )
                                }
                            }
                        }
                    }

                    // Compact "More / Store" pill at the end of the quick bar
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xCC164154),
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .border(1.dp, Color(0x55FFFFFF), RoundedCornerShape(14.dp))
                                .clickable(onClick = onOpenTacklePicker)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = "All Baits & Lures",
                                    tint = SunsetGold,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "All",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                Text(
                    text = "Drag water to drop bobber anywhere, or hold Cast",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFCDEAF2),
                    textAlign = TextAlign.Center
                )
            }
        }

        val currentOnPressStart by rememberUpdatedState(onPressStart)
        val currentOnAngleDelta by rememberUpdatedState(onAngleDelta)
        val currentOnPressRelease by rememberUpdatedState(onPressRelease)

        // Centered Hold-and-Slide Cast Button
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(if (isCharging) SunsetGold else Color(0xFFE8A84E))
                .border(2.dp, Color(0xFFFFF3D4), RoundedCornerShape(28.dp))
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        currentOnPressStart()
                        var lastX = down.position.x
                        val dragSpanPx = (size.width * 0.42f).coerceAtLeast(120f)
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    change.consume()
                                    break
                                }
                                val dx = change.position.x - lastX
                                if (dx != 0f) {
                                    lastX = change.position.x
                                    currentOnAngleDelta(dx / dragSpanPx)
                                }
                                change.consume()
                            }
                            currentOnPressRelease()
                        } finally {
                            // Ensures gesture cancellation never leaves charging stuck
                        }
                    }
                }
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Phishing,
                    contentDescription = null,
                    tint = Color(0xFF1E170B)
                )
                Text(
                    text = if (isCharging) "SLIDE TO AIM • RELEASE" else "HOLD & SLIDE TO CAST",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF1E170B)
                )
            }
        }
    }
}

@Composable
private fun WaitingHud(onCancel: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0xCC0F2E3B)
        ) {
            Text(
                text = "Bobber drifting... watch the ripples for a bite",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFE4F7FA),
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
            )
        }
        OutlinedButton(
            onClick = onCancel,
            shape = RoundedCornerShape(22.dp)
        ) {
            Text("Reel Back", color = Color(0xFFD2EAF2))
        }
    }
}

@Composable
private fun BitingHookHud(
    remainingProgress: Float,
    onHookTap: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        LinearProgressIndicator(
            progress = { remainingProgress.coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth(0.75f)
                .height(8.dp)
                .clip(RoundedCornerShape(6.dp)),
            color = SunsetGold,
            trackColor = Color(0x66FFFFFF)
        )

        Button(
            onClick = onHookTap,
            colors = ButtonDefaults.buttonColors(
                containerColor = CoralBobber,
                contentColor = Color.White
            ),
            shape = RoundedCornerShape(32.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(66.dp)
        ) {
            Text(
                text = "BITE!  TAP TO HOOK!",
                fontSize = 19.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}

@Composable
private fun ReelingMiniGameHud(
    tension: Float,
    catchProgress: Float,
    isSurging: Boolean,
    isHolding: Boolean,
    onHoldChanged: (Boolean) -> Unit
) {
    val tensionColor = when {
        tension > 0.78f -> Color(0xFFFF5A47)
        tension > 0.55f -> SunsetGold
        else -> MintRipple
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xD90E2936))
                .border(
                    width = if (isSurging) 2.dp else 1.dp,
                    color = if (isSurging) Color(0xFFFF6B57) else Color(0x44FFFFFF),
                    shape = RoundedCornerShape(18.dp)
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "LINE TENSION",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFFD6EEF5)
                )
                Text(
                    text = when {
                        tension > 0.80f -> "DANGER! RELEASE!"
                        isSurging -> "FISH SURGING — EASE OFF"
                        else -> "STEADY — REEL IN"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isSurging || tension > 0.80f) Color(0xFFFF7D6B) else MintRipple
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF1F4554))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(tension.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .background(tensionColor)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "REEL PROGRESS",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFA7CBD6)
                )
                Text(
                    text = "${(catchProgress * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = SunsetGold,
                    fontWeight = FontWeight.Bold
                )
            }

            LinearProgressIndicator(
                progress = { catchProgress.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(6.dp)),
                color = SunsetGold,
                trackColor = Color(0xFF1F4554)
            )
        }

        val currentOnHoldChanged by rememberUpdatedState(onHoldChanged)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(RoundedCornerShape(32.dp))
                .background(
                    when {
                        isHolding && tension > 0.78f -> Color(0xFFE0533C)
                        isHolding -> MintRipple
                        else -> Color(0xFF287382)
                    }
                )
                .border(2.dp, Color(0xCCFFFFFF), RoundedCornerShape(32.dp))
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        currentOnHoldChanged(true)
                        try {
                            waitForUpOrCancellation()
                        } finally {
                            currentOnHoldChanged(false)
                        }
                    }
                }
        ) {
            Text(
                text = if (isHolding) "REELING IN... (RELEASE TO COOL)" else "HOLD TO REEL",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = if (isHolding && tension <= 0.78f) Color(0xFF0A241E) else Color.White
            )
        }
    }
}

@Composable
private fun CaughtFishModal(
    fish: HookedFish,
    pinOnKeepChecked: Boolean,
    isResolving: Boolean,
    onTogglePinOnKeep: (Boolean) -> Unit,
    onSellCatch: () -> Unit,
    onCatchAndRelease: () -> Unit,
    onKeepInLocker: () -> Unit
) {
    var fieldGuideExpanded by remember(fish.species.id) { mutableStateOf(false) }
    var actionSubmitted by remember(fish) { mutableStateOf(false) }
    val actionsEnabled = !isResolving && !actionSubmitted

    Dialog(
        onDismissRequest = { /* Player chooses Sell, Release, or Keep in Locker */ },
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
    ) {
        Card(
            shape = RoundedCornerShape(26.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF133342)),
            modifier = Modifier
                .fillMaxWidth()
                .border(2.dp, rarityColor(fish.rarity), RoundedCornerShape(26.dp))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                // Rarity + 2x XP Discovery/PB badges
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(shape = CircleShape, color = rarityColor(fish.rarity)) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = Color(0xFF141B1F),
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = fish.rarity.label.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF141B1F),
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }

                    if (fish.isFirstDiscovery) {
                        Surface(shape = CircleShape, color = MintRipple) {
                            Text(
                                text = "NEW SPECIES • 2x XP",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF09241D),
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    } else if (fish.isNewPersonalBest) {
                        Surface(shape = CircleShape, color = SunsetGold) {
                            Text(
                                text = "NEW RECORD • 2x XP",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF1E170B),
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                // Morph-accurate artwork stage
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(108.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            Brush.radialGradient(
                                colors = listOf(Color(0xFF235D73), Color(0xFF0E2936))
                            )
                        )
                ) {
                    FishMorphArtwork(
                        species = fish.species,
                        variant = fish.variant,
                        contentDescription = "${fish.species.commonName} (${fish.variant.label})",
                        sizeBucket = SpriteSizeBucket.HERO,
                        modifier = Modifier
                            .fillMaxWidth(0.80f)
                            .height(92.dp)
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = fish.species.commonName,
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = fish.species.latinName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontStyle = FontStyle.Italic,
                        color = Color(0xFF9AC2D1),
                        textAlign = TextAlign.Center
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = Color(0xFF1B4B5C)
                ) {
                    Text(
                        text = "Morph: ${fish.variant.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MintRipple,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }

                Text(
                    text = fish.variant.bioNote,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFBBD7E0),
                    textAlign = TextAlign.Center
                )

                // Structured Weight / Length / Location Caught Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF0D2430))
                        .padding(vertical = 9.dp, horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    StatColumn(label = "WEIGHT", value = FishFormatters.formatWeight(fish.weightOz))
                    StatColumn(label = "LENGTH", value = FishFormatters.formatLength(fish.lengthTenthsIn))
                    StatColumn(
                        label = "LOCATION",
                        value = FishFormatters.formatLocation(fish.waterBody),
                        modifier = Modifier.weight(1.25f, fill = false)
                    )
                }

                // Collapsible Field Guide Description box
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF0E2936))
                        .clickable { fieldGuideExpanded = !fieldGuideExpanded }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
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
                                imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                                contentDescription = null,
                                tint = SunsetGold,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Field Guide",
                                style = MaterialTheme.typography.labelMedium,
                                color = SunsetGold
                            )
                        }
                        Icon(
                            imageVector = if (fieldGuideExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (fieldGuideExpanded) "Collapse description" else "Expand description",
                            tint = Color(0xFFBBD7E0),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = fish.species.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFD6E9F0),
                        maxLines = if (fieldGuideExpanded) Int.MAX_VALUE else 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // One-tap Display on Home Screen Widget toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF184253))
                        .clickable(
                            enabled = actionsEnabled,
                            role = Role.Switch
                        ) { onTogglePinOnKeep(!pinOnKeepChecked) }
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = null,
                            tint = SunsetGold,
                            modifier = Modifier.size(17.dp)
                        )
                        Text(
                            text = "Pin to Home Tank",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                    }
                    Switch(
                        checked = pinOnKeepChecked,
                        enabled = actionsEnabled,
                        onCheckedChange = onTogglePinOnKeep,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF1E170B),
                            checkedTrackColor = SunsetGold
                        )
                    )
                }

                // Action 1: Sell (Coins)
                Button(
                    onClick = {
                        if (actionsEnabled) {
                            actionSubmitted = true
                            onSellCatch()
                        }
                    },
                    enabled = actionsEnabled,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SunsetGold,
                        contentColor = Color(0xFF1E170B)
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text(
                        text = "Sell (Coins)  •  +${fish.sellCoins}c, +${fish.keepXp} XP",
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                // Action 2: Release (+XP / +Trophy Tokens)
                val releaseLabel = if (fish.releaseTrophyTokens > 0) {
                    "Release  •  +${fish.releaseXp} XP, +${fish.releaseTrophyTokens} Token${if (fish.releaseTrophyTokens == 1) "" else "s"}"
                } else {
                    "Release  •  +${fish.releaseXp} Bonus XP"
                }
                OutlinedButton(
                    onClick = {
                        if (actionsEnabled) {
                            actionSubmitted = true
                            onCatchAndRelease()
                        }
                    },
                    enabled = actionsEnabled,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                ) {
                    Text(
                        text = releaseLabel,
                        color = MintRipple,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }

                // Action 3: Keep in Locker (transparent deferred payout preview)
                val lockerSubtext = if (fish.releaseTrophyTokens > 0) {
                    "Later: Cash In ${fish.sellCoins}c or Release +${fish.releaseXp} XP / +${fish.releaseTrophyTokens}T"
                } else {
                    "Later: Cash In ${fish.sellCoins}c or Release +${fish.releaseXp} XP"
                }
                Button(
                    onClick = {
                        if (actionsEnabled) {
                            actionSubmitted = true
                            onKeepInLocker()
                        }
                    },
                    enabled = actionsEnabled,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF215568),
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Inventory2,
                        contentDescription = null,
                        tint = SunsetGold,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.Start) {
                        Text(
                            text = "Keep in Locker",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = lockerSubtext,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFCDEAF2),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatColumn(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFF8FB4C2)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun QuickTacklePickerDialog(
    uiState: FishingUiState,
    onEquipTackle: (LureItem) -> Unit,
    onOpenLocations: () -> Unit,
    onOpenStore: () -> Unit,
    onDismiss: () -> Unit
) {
    val prefs = uiState.prefs
    var showBaits by remember { mutableStateOf(uiState.equippedLure.isConsumable) }
    val items = if (showBaits) TackleCatalog.naturalBaits else TackleCatalog.artificialLures

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF12303E)),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, Color(0x44FFFFFF), RoundedCornerShape(24.dp))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Quick Lure & Bait Switcher",
                    style = MaterialTheme.typography.titleMedium,
                    color = SunsetGold,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF0A202A))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(true to "Natural Baits", false to "Artificial Lures").forEach { (isBaitTab, label) ->
                        val active = showBaits == isBaitTab
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) Color(0xFF1F5466) else Color.Transparent)
                                .clickable { showBaits = isBaitTab }
                                .padding(vertical = 8.dp)
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) Color.White else Color(0xFF8FB0BC),
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(250.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    items.forEach { item ->
                        val equipped = prefs.equippedLureId == item.id
                        val usable = prefs.isTackleUsable(item)
                        val qty = prefs.baitCount(item.id)
                        val avail = prefs.lureAvailability(item.id)
                        val statusLabel = when {
                            equipped -> "Equipped"
                            item.isConsumable && qty > 0 -> "x$qty"
                            item.isConsumable -> "Out • Store"
                            avail.isAvailable -> "Ready"
                            avail.isUnlocked -> "Snagged"
                            else -> "Store"
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (equipped) Color(0xFF1D525E) else Color(0xFF0C2430),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .border(
                                    width = if (equipped) 1.5.dp else 1.dp,
                                    color = if (equipped) SunsetGold else Color(0x28FFFFFF),
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable {
                                    if (usable) onEquipTackle(item) else onOpenStore()
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Image(
                                    painter = painterResource(VisualAssetRegistry.tackleIconRes(item.id)),
                                    contentDescription = item.name,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.size(34.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Tier ${item.tier} • ${item.depthZone.displayName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MintRipple
                                    )
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = when {
                                        equipped -> SunsetGold
                                        usable -> Color(0xFF1F5D63)
                                        else -> Color(0xFF283A44)
                                    }
                                ) {
                                    Text(
                                        text = statusLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (equipped) Color(0xFF1E170B) else Color.White,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenLocations,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Locations", color = Color.White, maxLines = 1)
                    }
                    Button(
                        onClick = onOpenStore,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SunsetGold,
                            contentColor = Color(0xFF1E170B)
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Open Store", fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
        }
    }
}
