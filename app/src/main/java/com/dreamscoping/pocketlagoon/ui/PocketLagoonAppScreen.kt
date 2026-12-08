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
import androidx.lifecycle.compose.LifecycleResumeEffect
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
import com.dreamscoping.pocketlagoon.ui.tutorial.FishingTutorial
import com.dreamscoping.pocketlagoon.ui.tutorial.TutorialProgress
import com.dreamscoping.pocketlagoon.ui.tutorial.TutorialStore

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

    // Guided first catch: follows the real fishing phases until the first catch is resolved
    val tutorialStore = remember(context) { TutorialStore(context) }
    var tutorial by remember {
        mutableStateOf(
            if (tutorialStore.isCompleted) null else TutorialProgress(FishingTutorial.stepFor(uiState.phase))
        )
    }
    var lastPhase by remember { mutableStateOf(uiState.phase) }
    LaunchedEffect(uiState.phase) {
        val from = lastPhase
        lastPhase = uiState.phase
        val current = tutorial ?: return@LaunchedEffect
        val next = FishingTutorial.advance(current, from, uiState.phase)
        if (next.finished) {
            tutorialStore.markCompleted()
            tutorial = null
        } else {
            tutorial = next
        }
    }
    val finishTutorial = {
        tutorialStore.markCompleted()
        tutorial = null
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
                    onToggleVibrations = viewModel::setVibrationsEnabled,
                    onReplayTutorial = {
                        tutorialStore.reset()
                        tutorial = TutorialProgress(FishingTutorial.stepFor(uiState.phase))
                        navigateToTab(AppDestination.FISH)
                    }
                )
            }

            composable(AppDestination.FISH.route) {
                // The water simulation only runs while this tab is on screen and the app is resumed
                LifecycleResumeEffect(viewModel) {
                    viewModel.setFishingScreenActive(true)
                    onPauseOrDispose { viewModel.setFishingScreenActive(false) }
                }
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
                    onOpenTackle = { navigateToTab(AppDestination.TACKLE) },
                    tutorial = tutorial,
                    onSkipTutorial = finishTutorial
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
