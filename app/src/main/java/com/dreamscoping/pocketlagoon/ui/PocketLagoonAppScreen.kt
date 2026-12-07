package com.dreamscoping.pocketlagoon.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Phishing
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.dreamscoping.pocketlagoon.game.FishingViewModel
import com.dreamscoping.pocketlagoon.game.HapticManager
import com.dreamscoping.pocketlagoon.ui.fishing.FishingScreen
import com.dreamscoping.pocketlagoon.ui.menu.HomeMenuScreen
import com.dreamscoping.pocketlagoon.ui.patchnotes.PatchNotesDialog
import com.dreamscoping.pocketlagoon.ui.patchnotes.PatchNotesStore
import com.dreamscoping.pocketlagoon.ui.tackle.TackleShopScreen
import com.dreamscoping.pocketlagoon.ui.trophy.TrophyLogScreen

private enum class AppDestination(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    MENU("menu", "Dock", Icons.Rounded.Home),
    FISH("fish", "Fish", Icons.Rounded.Phishing),
    TACKLE("tackle", "Store", Icons.Rounded.Storefront),
    TROPHY("trophy", "Trophies", Icons.Rounded.EmojiEvents)
}

@Composable
fun PocketLagoonAppScreen(viewModel: FishingViewModel) {
    val navController = rememberNavController()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val context = LocalContext.current
    val hapticManager = remember(context) { HapticManager(context) }

    val patchNotesStore = remember(context) { PatchNotesStore(context) }
    var unseenReleases by remember { mutableStateOf(patchNotesStore.unseenReleases()) }
    if (unseenReleases.isNotEmpty()) {
        PatchNotesDialog(releases = unseenReleases) {
            patchNotesStore.markCurrentSeen()
            unseenReleases = emptyList()
        }
    }

    LaunchedEffect(viewModel, hapticManager) {
        viewModel.hapticEvents.collect { cue ->
            hapticManager.play(cue)
        }
    }

    fun navigateToTab(destination: AppDestination) {
        navController.navigate(destination.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                AppDestination.entries.forEach { destination ->
                    val selected = currentRoute == destination.route
                    NavigationBarItem(
                        selected = selected,
                        onClick = { navigateToTab(destination) },
                        icon = {
                            Icon(
                                imageVector = destination.icon,
                                contentDescription = destination.label
                            )
                        },
                        label = { Text(destination.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = AppDestination.MENU.route,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            composable(AppDestination.MENU.route) {
                HomeMenuScreen(
                    uiState = uiState,
                    onStartFishing = { navigateToTab(AppDestination.FISH) },
                    onSelectLocationAndFish = { spot ->
                        if (uiState.prefs.isSpotUnlocked(spot)) {
                            viewModel.selectWaterSpot(spot)
                            navigateToTab(AppDestination.FISH)
                        } else {
                            viewModel.selectWaterSpot(spot)
                        }
                    },
                    onOpenStore = { navigateToTab(AppDestination.TACKLE) },
                    onOpenTrophyRoom = { navigateToTab(AppDestination.TROPHY) },
                    onEquipTackle = viewModel::equipTackle,
                    onBuyOrEquipRod = viewModel::buyOrEquipRod,
                    onDigForFreeWorms = viewModel::digForFreeWorms,
                    onCollectTrap = viewModel::collectPassiveTrap,
                    onToggleVibrations = viewModel::setVibrationsEnabled
                )
            }

            composable(AppDestination.FISH.route) {
                FishingScreen(
                    uiState = uiState,
                    onCastPressStart = viewModel::onCastPressStart,
                    onCastPressRelease = viewModel::onCastPressRelease,
                    onCastAngleDelta = viewModel::onCastAngleDelta,
                    onWaterDragStart = viewModel::onWaterDragStart,
                    onWaterDragMove = viewModel::onWaterDragMove,
                    onWaterDragDrop = viewModel::onWaterDragDrop,
                    onWaterDragCancel = viewModel::onWaterDragCancel,
                    onCancelWaiting = viewModel::cancelCastOrWaiting,
                    onHookTap = viewModel::onHookTap,
                    onReelHoldChanged = viewModel::onReelHoldChanged,
                    onTogglePinOnKeep = viewModel::onTogglePinOnKeep,
                    onSellCatch = viewModel::sellCatch,
                    onCatchAndRelease = viewModel::catchAndRelease,
                    onKeepInLocker = viewModel::keepInLocker,
                    onCollectTrap = viewModel::collectPassiveTrap,
                    onEquipTackle = viewModel::equipTackle,
                    onOpenMenu = { navigateToTab(AppDestination.MENU) },
                    onOpenTackle = { navigateToTab(AppDestination.TACKLE) }
                )
            }

            composable(AppDestination.TROPHY.route) {
                TrophyLogScreen(
                    prefs = uiState.prefs,
                    catches = uiState.catches,
                    statusMessage = uiState.statusMessage,
                    pendingPinnedLockerClaim = uiState.pendingPinnedLockerClaim,
                    onDisplayOnWidget = viewModel::pinExistingCatch,
                    onCashInFromLocker = viewModel::requestCashInFromLocker,
                    onReleaseFromLocker = viewModel::requestReleaseFromLocker,
                    onConfirmPinnedLockerClaim = viewModel::confirmPinnedLockerClaim,
                    onDismissPinnedLockerClaim = viewModel::dismissPinnedLockerClaim
                )
            }

            composable(AppDestination.TACKLE.route) {
                TackleShopScreen(
                    prefs = uiState.prefs,
                    isTrapFull = uiState.isTrapFull,
                    trapRemainingFormatted = uiState.trapRemainingFormatted,
                    onSelectSpot = viewModel::selectWaterSpot,
                    onUnlockOrEquipWidgetTheme = viewModel::unlockOrEquipWidgetTheme,
                    onBuyOrEquipRod = viewModel::buyOrEquipRod,
                    onEquipTackle = viewModel::equipTackle,
                    onBuyNaturalBaitPack = viewModel::buyNaturalBaitPack,
                    onBuyOrReplaceArtificialLure = viewModel::buyOrReplaceArtificialLure,
                    onDigForFreeWorms = viewModel::digForFreeWorms,
                    onCollectTrap = viewModel::collectPassiveTrap
                )
            }
        }
    }
}
