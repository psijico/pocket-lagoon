package com.dreamscoping.pocketlagoon.game

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.dreamscoping.pocketlagoon.data.CatchRepository
import com.dreamscoping.pocketlagoon.data.FishCatchEntity
import com.dreamscoping.pocketlagoon.data.GamePrefs
import com.dreamscoping.pocketlagoon.data.GamePrefsRepository
import com.dreamscoping.pocketlagoon.data.LureItem
import com.dreamscoping.pocketlagoon.data.RodItem
import com.dreamscoping.pocketlagoon.data.TackleCatalog
import com.dreamscoping.pocketlagoon.data.WaterBody
import com.dreamscoping.pocketlagoon.data.WeightedSpawnEngine
import com.dreamscoping.pocketlagoon.data.WidgetTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sin
import kotlin.random.Random

enum class FishingPhase {
    IDLE,
    CASTING,
    WAITING_FOR_BITE,
    BITING,
    REELING,
    CAUGHT_MODAL
}

enum class LockerClaimMode {
    CASH_IN_COINS,
    RELEASE_XP_TOKENS
}

data class PendingPinnedLockerClaim(
    val targetCatch: FishCatchEntity,
    val mode: LockerClaimMode
)

data class FishingUiState(
    val phase: FishingPhase = FishingPhase.IDLE,
    val castPower: Float = 0f,
    val castAngle: Float = 0f,
    val isDraggingBobber: Boolean = false,
    val dragTargetXNorm: Float = 0.5f,
    val dragTargetYNorm: Float = 0.45f,
    val bobberXNorm: Float = 0.5f,
    val bobberYNorm: Float = 0.5f,
    val nibbleDipIntensity: Float = 0f,
    val activeShadows: List<ActiveShadow> = emptyList(),
    val engagedShadowId: Long? = null,
    val biteWindowProgress: Float = 1f,
    val lineTension: Float = 0f,
    val catchProgress: Float = 0f,
    val isFishSurging: Boolean = false,
    val isReelingHeld: Boolean = false,
    val activeFish: HookedFish? = null,
    val pinOnKeepChecked: Boolean = true,
    val pendingPinnedLockerClaim: PendingPinnedLockerClaim? = null,
    val statusMessage: String? = null,
    val prefs: GamePrefs = GamePrefs(),
    val catches: List<FishCatchEntity> = emptyList(),
    val nowMs: Long = System.currentTimeMillis()
) {
    val isTrapFull: Boolean
        get() = prefs.isTrapFull(nowMs)

    val trapRemainingFormatted: String
        get() {
            val remainingMs = prefs.trapRemainingMs(nowMs)
            if (remainingMs <= 0L) return "TRAP FULL!"
            val totalMinutes = ((remainingMs + 59_999L) / 60_000L).toInt()
            val hours = totalMinutes / 60
            val minutes = totalMinutes % 60
            return if (hours > 0) "${hours}h ${minutes}m" else "${minutes}m"
        }

    val equippedRod: RodItem
        get() = TackleCatalog.rodById(prefs.equippedRodId)

    val equippedLure: LureItem
        get() = TackleCatalog.lureById(prefs.equippedLureId)

    val equippedTackleUsable: Boolean
        get() = prefs.isTackleUsable(equippedLure)
}

class FishingViewModel(
    private val catchRepository: CatchRepository,
    private val prefsRepository: GamePrefsRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(FishingUiState())
    val uiState: StateFlow<FishingUiState> = _uiState.asStateFlow()

    private val _hapticEvents = MutableSharedFlow<HapticCue>(extraBufferCapacity = 24)
    val hapticEvents: SharedFlow<HapticCue> = _hapticEvents.asSharedFlow()

    private var phaseJob: Job? = null
    private var statusClearJob: Job? = null
    private var lastSpawnedSpot: WaterBody? = null

    private fun emitHaptic(cue: HapticCue) {
        if (_uiState.value.prefs.vibrationsEnabled) {
            _hapticEvents.tryEmit(cue)
        }
    }

    fun setVibrationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepository.setVibrationsEnabled(enabled)
            if (enabled) {
                _hapticEvents.tryEmit(HapticCue.UI_TAP)
            }
            postStatusMessage(if (enabled) "Vibrations ON" else "Vibrations OFF")
        }
    }

    init {
        viewModelScope.launch {
            combine(
                prefsRepository.prefsFlow,
                catchRepository.observeAllCatches()
            ) { prefs, catches ->
                prefs to catches
            }.collect { (prefs, catches) ->
                val needsSpawn = _uiState.value.activeShadows.isEmpty() || lastSpawnedSpot != prefs.activeSpot
                val nextShadows = if (needsSpawn) {
                    lastSpawnedSpot = prefs.activeSpot
                    WaterScene.spawnBiomeShadows(
                        biome = prefs.activeSpot,
                        rod = TackleCatalog.rodById(prefs.equippedRodId),
                        lure = TackleCatalog.lureById(prefs.equippedLureId),
                        existingCatches = catches,
                        desiredCount = 5
                    )
                } else {
                    _uiState.value.activeShadows
                }
                _uiState.update { state ->
                    state.copy(
                        prefs = prefs,
                        catches = catches,
                        activeShadows = nextShadows,
                        nowMs = System.currentTimeMillis()
                    )
                }
            }
        }

        // Underwater ActiveShadow patrol & inspect-and-nibble AI loop (~30 FPS)
        viewModelScope.launch {
            val tickMs = 33L
            val dt = tickMs / 1000f
            while (isActive) {
                delay(tickMs)
                val state = _uiState.value
                val decayedNibble = (state.nibbleDipIntensity - dt * 2.4f).coerceAtLeast(0f)

                if (state.phase == FishingPhase.IDLE ||
                    state.phase == FishingPhase.CASTING ||
                    state.phase == FishingPhase.WAITING_FOR_BITE
                ) {
                    val isWaiting = state.phase == FishingPhase.WAITING_FOR_BITE
                    val tick = WaterScene.tickShadows(
                        shadows = state.activeShadows,
                        dtSec = dt,
                        isCastWaiting = isWaiting,
                        bobberXNorm = state.bobberXNorm,
                        bobberYNorm = state.bobberYNorm,
                        equippedTackle = state.equippedLure
                    )

                    val nextNibble = if (tick.nibblePulseEvent) 1f else decayedNibble
                    _uiState.update {
                        it.copy(
                            activeShadows = tick.shadows,
                            nibbleDipIntensity = nextNibble
                        )
                    }

                    if (tick.nibblePulseEvent && isWaiting && tick.bitingShadow == null) {
                        emitHaptic(HapticCue.FISH_NIBBLE)
                    }

                    if (tick.rejectedShadow != null && isWaiting) {
                        val tackle = state.equippedLure
                        val hint = if (tackle.isConsumable) {
                            "A shadow inspected your ${tackle.name} and swam away — try higher-tier bait!"
                        } else {
                            "Low-tier bycatch ignored your ${tackle.name}!"
                        }
                        postStatusMessage(hint)
                    }

                    if (tick.bitingShadow != null && isWaiting) {
                        startBiteWindow(tick.bitingShadow)
                    }
                } else if (decayedNibble != state.nibbleDipIntensity) {
                    _uiState.update { it.copy(nibbleDipIntensity = decayedNibble) }
                }
            }
        }

        // Keep passive Crab Trap / Minnow Bucket countdown fresh every 15 seconds while open
        viewModelScope.launch {
            while (isActive) {
                delay(15_000L)
                _uiState.update { it.copy(nowMs = System.currentTimeMillis()) }
            }
        }
    }

    fun onCastPressStart() {
        val state = _uiState.value
        if (state.phase != FishingPhase.IDLE) return

        // Ensure player has usable bait/lure before casting
        if (!state.equippedTackleUsable) {
            val fallbackId = state.prefs.findFirstUsableTackleId()
            if (fallbackId != null) {
                val fallback = TackleCatalog.lureById(fallbackId)
                viewModelScope.launch {
                    prefsRepository.equipTackle(fallback)
                }
                postStatusMessage("Switched to ${fallback.name} — hold again to cast!")
            } else {
                postStatusMessage("Out of tackle! Open Shop to buy bait or Dig for Worms (+5 Free).")
            }
            return
        }

        phaseJob?.cancel()
        _uiState.update {
            it.copy(
                phase = FishingPhase.CASTING,
                castPower = 0.08f,
                statusMessage = null
            )
        }
        phaseJob = viewModelScope.launch {
            var elapsedMs = 0L
            val tickMs = 16L
            while (isActive && _uiState.value.phase == FishingPhase.CASTING) {
                delay(tickMs)
                elapsedMs += tickMs
                val wave = (sin(elapsedMs / 365.0 - Math.PI / 2.0) + 1.0) / 2.0
                _uiState.update { it.copy(castPower = wave.toFloat().coerceIn(0.05f, 1.0f)) }
            }
        }
    }

    fun onCastAngleChanged(angle: Float) {
        val phase = _uiState.value.phase
        if (phase != FishingPhase.IDLE && phase != FishingPhase.CASTING) return
        _uiState.update { it.copy(castAngle = angle.coerceIn(-1f, 1f)) }
    }

    fun onCastAngleDelta(delta: Float) {
        val phase = _uiState.value.phase
        if (phase != FishingPhase.IDLE && phase != FishingPhase.CASTING) return
        _uiState.update { it.copy(castAngle = (it.castAngle + delta).coerceIn(-1f, 1f)) }
    }

    /** Direct drag-and-drop bobber placement anywhere on the water (including far casts). */
    fun onWaterDragStart(xNorm: Float, yNorm: Float) {
        val state = _uiState.value
        if (state.phase != FishingPhase.IDLE) return

        if (!state.equippedTackleUsable) {
            val fallbackId = state.prefs.findFirstUsableTackleId()
            if (fallbackId != null) {
                val fallback = TackleCatalog.lureById(fallbackId)
                viewModelScope.launch {
                    prefsRepository.equipTackle(fallback)
                }
                postStatusMessage("Switched to ${fallback.name} — drag on water to cast!")
            } else {
                postStatusMessage("Out of tackle! Open Store to buy bait or Dig for Worms (+5 Free).")
            }
            return
        }

        val cx = xNorm.coerceIn(0.08f, 0.92f)
        val cy = yNorm.coerceIn(FishingEngine.WATER_MIN_Y_NORM, FishingEngine.WATER_MAX_Y_NORM)
        val derivedAngle = ((cx - 0.50f) / 0.40f).coerceIn(-1f, 1f)
        val derivedPower = ((0.84f - cy) / 0.74f).coerceIn(0.05f, 1.0f)

        emitHaptic(HapticCue.UI_TAP)
        _uiState.update {
            it.copy(
                isDraggingBobber = true,
                dragTargetXNorm = cx,
                dragTargetYNorm = cy,
                castAngle = derivedAngle,
                castPower = derivedPower,
                statusMessage = null
            )
        }
    }

    fun onWaterDragMove(xNorm: Float, yNorm: Float) {
        val state = _uiState.value
        if (state.phase != FishingPhase.IDLE || !state.isDraggingBobber) return
        val cx = xNorm.coerceIn(0.08f, 0.92f)
        val cy = yNorm.coerceIn(FishingEngine.WATER_MIN_Y_NORM, FishingEngine.WATER_MAX_Y_NORM)
        val derivedAngle = ((cx - 0.50f) / 0.40f).coerceIn(-1f, 1f)
        val derivedPower = ((0.84f - cy) / 0.74f).coerceIn(0.05f, 1.0f)

        _uiState.update {
            it.copy(
                dragTargetXNorm = cx,
                dragTargetYNorm = cy,
                castAngle = derivedAngle,
                castPower = derivedPower
            )
        }
    }

    fun onWaterDragDrop() {
        val current = _uiState.value
        if (current.phase != FishingPhase.IDLE || !current.isDraggingBobber) return
        phaseJob?.cancel()

        val dropX = current.dragTargetXNorm.coerceIn(0.08f, 0.92f)
        val dropY = current.dragTargetYNorm.coerceIn(FishingEngine.WATER_MIN_Y_NORM, FishingEngine.WATER_MAX_Y_NORM)

        emitHaptic(HapticCue.CAST_RELEASE)
        _uiState.update {
            it.copy(
                phase = FishingPhase.WAITING_FOR_BITE,
                isDraggingBobber = false,
                bobberXNorm = dropX,
                bobberYNorm = dropY,
                biteWindowProgress = 1f,
                nibbleDipIntensity = 0f
            )
        }
    }

    fun onWaterDragCancel() {
        if (!_uiState.value.isDraggingBobber) return
        _uiState.update {
            it.copy(
                isDraggingBobber = false,
                castPower = 0f
            )
        }
    }

    fun onCastPressRelease() {
        val current = _uiState.value
        if (current.phase != FishingPhase.CASTING) return
        phaseJob?.cancel()

        val power = current.castPower.coerceIn(0.1f, 1.0f)
        val landing = FishingEngine.computeCastLanding(
            depthZone = current.equippedLure.depthZone,
            castPower = power,
            castAngle = current.castAngle
        )

        emitHaptic(HapticCue.CAST_RELEASE)
        _uiState.update {
            it.copy(
                phase = FishingPhase.WAITING_FOR_BITE,
                bobberXNorm = landing.xNorm,
                bobberYNorm = landing.yNorm,
                biteWindowProgress = 1f,
                nibbleDipIntensity = 0f
            )
        }
    }

    fun cancelCastOrWaiting() {
        val state = _uiState.value
        val phase = state.phase
        if (phase != FishingPhase.CASTING && phase != FishingPhase.WAITING_FOR_BITE) return
        phaseJob?.cancel()

        val wasWaiting = phase == FishingPhase.WAITING_FOR_BITE
        val tackle = state.equippedLure
        val spot = state.prefs.activeSpot

        _uiState.update {
            it.copy(
                phase = FishingPhase.IDLE,
                castPower = 0f,
                castAngle = 0f,
                isDraggingBobber = false,
                activeFish = null,
                engagedShadowId = null,
                activeShadows = WaterScene.resetAllToPatrolling(it.activeShadows)
            )
        }

        // Rare cover snag check when retrieving an artificial lure
        if (wasWaiting && WeightedSpawnEngine.rollCoverSnag(tackle, spot)) {
            handleArtificialLureBreakOff(tackle, "Snagged in cover! Line snapped")
        }
    }

    private fun startBiteWindow(shadow: ActiveShadow) {
        phaseJob?.cancel()
        emitHaptic(HapticCue.FISH_BITE)
        _uiState.update {
            it.copy(
                phase = FishingPhase.BITING,
                activeFish = shadow.hookedFish,
                engagedShadowId = shadow.id,
                biteWindowProgress = 1f,
                pinOnKeepChecked = true
            )
        }

        phaseJob = viewModelScope.launch {
            val totalWindowMs = 1950L
            val tickMs = 25L
            var elapsed = 0L
            while (isActive && elapsed < totalWindowMs && _uiState.value.phase == FishingPhase.BITING) {
                delay(tickMs)
                elapsed += tickMs
                val remaining = (1f - elapsed.toFloat() / totalWindowMs).coerceIn(0f, 1f)
                _uiState.update { it.copy(biteWindowProgress = remaining) }
            }
            if (_uiState.value.phase == FishingPhase.BITING) {
                handleMissedStrike()
            }
        }
    }

    private fun handleMissedStrike() {
        val state = _uiState.value
        val tackle = state.equippedLure
        val spot = state.prefs.activeSpot
        val missedId = state.engagedShadowId

        emitHaptic(HapticCue.LINE_SNAP_OR_MISS)
        replaceShadowAndReset(missedId)

        if (tackle.isConsumable) {
            viewModelScope.launch {
                val switchedTo = prefsRepository.consumeNaturalBait(tackle.id)
                val suffix = if (switchedTo != null) {
                    " Switched to ${TackleCatalog.lureById(switchedTo).name}."
                } else {
                    ""
                }
                postStatusMessage("Missed the strike! Used 1 ${tackle.name}.$suffix")
            }
        } else if (WeightedSpawnEngine.rollCoverSnag(tackle, spot)) {
            handleArtificialLureBreakOff(tackle, "Snagged on missed strike! Line snapped")
        } else {
            postStatusMessage("It nibbled and slipped away! Cast again.")
        }
    }

    fun onHookTap() {
        val current = _uiState.value
        if (current.phase != FishingPhase.BITING || current.activeFish == null) return
        phaseJob?.cancel()
        emitHaptic(HapticCue.HOOK_SET)
        startReelingMiniGame(current.activeFish)
    }

    fun onReelHoldChanged(held: Boolean) {
        if (_uiState.value.phase != FishingPhase.REELING) return
        _uiState.update { it.copy(isReelingHeld = held) }
    }

    fun onTogglePinOnKeep(checked: Boolean) {
        _uiState.update { it.copy(pinOnKeepChecked = checked) }
    }

    private fun startReelingMiniGame(fish: HookedFish) {
        val initialProfile = FishingEngine.computeReelingProfile(fish, _uiState.value.equippedRod)
        _uiState.update {
            it.copy(
                phase = FishingPhase.REELING,
                lineTension = initialProfile.startingTension,
                catchProgress = initialProfile.startingProgress,
                isFishSurging = false,
                isReelingHeld = false
            )
        }

        phaseJob = viewModelScope.launch {
            val tickMs = 33L
            val dt = tickMs / 1000f
            var surgeTimerSec = initialProfile.initialCalmMinSec +
                Random.nextFloat() * (initialProfile.initialCalmMaxSec - initialProfile.initialCalmMinSec)
            var surging = false
            var reelTickAccumSec = 0f
            var warningAccumSec = 0f

            while (isActive && _uiState.value.phase == FishingPhase.REELING) {
                delay(tickMs)
                val current = _uiState.value
                val profile = FishingEngine.computeReelingProfile(fish, current.equippedRod)

                surgeTimerSec -= dt
                if (surgeTimerSec <= 0f) {
                    surging = !surging
                    if (surging) {
                        emitHaptic(HapticCue.FISH_SURGE)
                    }
                    surgeTimerSec = if (surging) {
                        profile.surgeDurationSec
                    } else {
                        profile.calmDurationSec
                    }
                }

                val tensionRisePerSec = if (surging) {
                    profile.surgeTensionRisePerSec
                } else {
                    profile.steadyTensionRisePerSec
                }
                val tensionDropPerSec = if (surging) {
                    profile.surgeTensionDropPerSec
                } else {
                    profile.calmTensionDropPerSec
                }

                val nextTension = if (current.isReelingHeld) {
                    current.lineTension + tensionRisePerSec * dt
                } else {
                    current.lineTension - tensionDropPerSec * dt
                }.coerceIn(0f, 1f)

                val pullBackPerSec = if (surging) {
                    profile.surgePullBackPerSec
                } else {
                    profile.calmPullBackPerSec
                }

                val nextProgress = if (current.isReelingHeld) {
                    val surgePenalty = if (surging) profile.surgeProgressPenalty else 1.0f
                    current.catchProgress + profile.reelGainPerSec * surgePenalty * dt
                } else {
                    current.catchProgress - pullBackPerSec * dt
                }.coerceIn(0f, 1f)

                if (current.isReelingHeld) {
                    if (nextTension > 0.78f) {
                        warningAccumSec += dt
                        if (warningAccumSec >= 0.24f) {
                            warningAccumSec = 0f
                            emitHaptic(HapticCue.TENSION_WARNING)
                        }
                    } else {
                        warningAccumSec = 0f
                        reelTickAccumSec += dt
                        if (reelTickAccumSec >= 0.165f) {
                            reelTickAccumSec = 0f
                            emitHaptic(HapticCue.REEL_TICK)
                        }
                    }
                } else {
                    reelTickAccumSec = 0f
                    warningAccumSec = 0f
                }

                when {
                    nextTension >= 1.0f -> {
                        emitHaptic(HapticCue.LINE_SNAP_OR_MISS)
                        handleTensionSnap(current)
                        return@launch
                    }

                    nextProgress >= 1.0f -> {
                        emitHaptic(HapticCue.CATCH_SUCCESS)
                        _uiState.update {
                            it.copy(
                                phase = FishingPhase.CAUGHT_MODAL,
                                lineTension = nextTension,
                                catchProgress = 1.0f,
                                isFishSurging = false,
                                isReelingHeld = false
                            )
                        }
                        return@launch
                    }

                    nextProgress <= 0.0f -> {
                        emitHaptic(HapticCue.LINE_SNAP_OR_MISS)
                        replaceShadowAndReset(current.engagedShadowId)
                        if (current.equippedLure.isConsumable) {
                            prefsRepository.consumeNaturalBait(current.equippedLure.id)
                        }
                        postStatusMessage("The fish shook the hook loose!")
                        return@launch
                    }

                    else -> {
                        _uiState.update {
                            it.copy(
                                lineTension = nextTension,
                                catchProgress = nextProgress,
                                isFishSurging = surging
                            )
                        }
                    }
                }
            }
        }
    }

    private fun handleTensionSnap(state: FishingUiState) {
        val tackle = state.equippedLure
        replaceShadowAndReset(state.engagedShadowId)

        if (tackle.isConsumable) {
            viewModelScope.launch {
                prefsRepository.consumeNaturalBait(tackle.id)
            }
            postStatusMessage("Line snapped! Ease off when the fish surges.")
        } else if (WeightedSpawnEngine.rollTensionBreakOff(tackle)) {
            handleArtificialLureBreakOff(tackle, "Line snapped under tension")
        } else {
            postStatusMessage("Line snapped! Your ${tackle.name} held on — ease off on surges.")
        }
    }

    private fun handleArtificialLureBreakOff(lure: LureItem, reasonPrefix: String) {
        viewModelScope.launch {
            val switchedId = prefsRepository.markArtificialLureBroken(lure.id)
            val switchNote = if (switchedId != null) {
                " Auto-switched to ${TackleCatalog.lureById(switchedId).name}."
            } else {
                ""
            }
            postStatusMessage(
                "$reasonPrefix — ${lure.name} broke off! Replace 50% off (${lure.replacementCost}c) in Shop.$switchNote"
            )
        }
    }

    private fun replaceShadowAndReset(removedShadowId: Long?) {
        _uiState.update { state ->
            val remaining = if (removedShadowId != null) {
                state.activeShadows.filterNot { it.id == removedShadowId }
            } else {
                state.activeShadows
            }
            val removedZone = state.activeShadows.firstOrNull { it.id == removedShadowId }?.depthZone
            val replenished = if (remaining.size < 5) {
                remaining + WaterScene.spawnSingleShadow(
                    biome = state.prefs.activeSpot,
                    rod = state.equippedRod,
                    lure = state.equippedLure,
                    existingCatches = state.catches,
                    preferredDepthZone = removedZone
                )
            } else {
                remaining
            }
            state.copy(
                phase = FishingPhase.IDLE,
                castPower = 0f,
                castAngle = 0f,
                isDraggingBobber = false,
                lineTension = 0f,
                catchProgress = 0f,
                isFishSurging = false,
                isReelingHeld = false,
                activeFish = null,
                engagedShadowId = null,
                activeShadows = WaterScene.resetAllToPatrolling(replenished)
            )
        }
    }

    private suspend fun consumeBaitIfApplicable(tackle: LureItem) {
        if (tackle.isConsumable) {
            prefsRepository.consumeNaturalBait(tackle.id)
        }
    }

    /** Action 1 on CAUGHT_MODAL: Sell immediately for Coins (+ base catch XP). */
    fun sellCatch() {
        val state = _uiState.value
        val fish = state.activeFish ?: return
        val shouldPin = state.pinOnKeepChecked
        val tackleUsed = state.equippedLure
        val shadowId = state.engagedShadowId
        val oldRank = state.prefs.anglerRank
        val newRank = GamePrefs.computeAnglerRank(state.prefs.anglerXp + fish.keepXp)

        viewModelScope.launch {
            val entity = fish.toEntity(
                caughtAtEpochMs = System.currentTimeMillis(),
                isPinned = shouldPin,
                isInLocker = false
            )
            if (shouldPin) {
                catchRepository.recordAndPinCatch(entity)
            } else {
                catchRepository.recordCatch(entity)
            }
            prefsRepository.awardKeepAndSellRewards(
                coinsDelta = fish.sellCoins,
                xpDelta = fish.keepXp
            )
            consumeBaitIfApplicable(tackleUsed)
            replaceShadowAndReset(shadowId)

            val pinSuffix = if (shouldPin) " & displayed in Tank" else ""
            val rankSuffix = buildRankUpSuffix(oldRank, newRank)
            postStatusMessage("Sold ${fish.species.commonName}$pinSuffix! +${fish.sellCoins}c, +${fish.keepXp} XP$rankSuffix")
        }
    }

    /** Action 2 on CAUGHT_MODAL: Release immediately for bonus XP & Trophy Tokens. */
    fun catchAndRelease() {
        val state = _uiState.value
        val fish = state.activeFish ?: return
        val shouldPin = state.pinOnKeepChecked
        val tackleUsed = state.equippedLure
        val shadowId = state.engagedShadowId
        val oldRank = state.prefs.anglerRank
        val newRank = GamePrefs.computeAnglerRank(state.prefs.anglerXp + fish.releaseXp)

        viewModelScope.launch {
            val entity = fish.toEntity(
                caughtAtEpochMs = System.currentTimeMillis(),
                isPinned = shouldPin,
                isInLocker = false
            )
            if (shouldPin) {
                catchRepository.recordAndPinCatch(entity)
            } else {
                catchRepository.recordCatch(entity)
            }
            prefsRepository.awardCatchAndReleaseRewards(
                tokensDelta = fish.releaseTrophyTokens,
                xpDelta = fish.releaseXp
            )
            consumeBaitIfApplicable(tackleUsed)
            replaceShadowAndReset(shadowId)

            val tokenPart = if (fish.releaseTrophyTokens > 0) {
                ", +${fish.releaseTrophyTokens} Trophy Token${if (fish.releaseTrophyTokens == 1) "" else "s"}"
            } else {
                ""
            }
            val pinSuffix = if (shouldPin) " & pinned to Home Tank" else ""
            val rankSuffix = buildRankUpSuffix(oldRank, newRank)
            postStatusMessage("Released ${fish.species.commonName}$pinSuffix! +${fish.releaseXp} XP$tokenPart$rankSuffix")
        }
    }

    /** Action 3 on CAUGHT_MODAL: Stash in PB Locker with stored values, no payout yet. */
    fun keepInLocker() {
        val state = _uiState.value
        val fish = state.activeFish ?: return
        val shouldPin = state.pinOnKeepChecked
        val tackleUsed = state.equippedLure
        val shadowId = state.engagedShadowId

        viewModelScope.launch {
            val entity = fish.toEntity(
                caughtAtEpochMs = System.currentTimeMillis(),
                isPinned = shouldPin,
                isInLocker = true
            )
            if (shouldPin) {
                catchRepository.recordAndPinCatch(entity)
            } else {
                catchRepository.recordCatch(entity)
            }
            consumeBaitIfApplicable(tackleUsed)
            replaceShadowAndReset(shadowId)

            val pinSuffix = if (shouldPin) " & displayed in Tank" else ""
            postStatusMessage(
                "Stashed ${fish.species.commonName} in PB Locker$pinSuffix (claim Coins or XP/Tokens anytime!)"
            )
        }
    }

    fun requestCashInFromLocker(catchEntity: FishCatchEntity) {
        if (!catchEntity.isInLocker) return
        if (catchEntity.isPinnedToWidget) {
            _uiState.update {
                it.copy(
                    pendingPinnedLockerClaim = PendingPinnedLockerClaim(
                        targetCatch = catchEntity,
                        mode = LockerClaimMode.CASH_IN_COINS
                    )
                )
            }
        } else {
            executeUnpinnedLockerClaim(catchEntity, LockerClaimMode.CASH_IN_COINS)
        }
    }

    fun requestReleaseFromLocker(catchEntity: FishCatchEntity) {
        if (!catchEntity.isInLocker) return
        if (catchEntity.isPinnedToWidget) {
            _uiState.update {
                it.copy(
                    pendingPinnedLockerClaim = PendingPinnedLockerClaim(
                        targetCatch = catchEntity,
                        mode = LockerClaimMode.RELEASE_XP_TOKENS
                    )
                )
            }
        } else {
            executeUnpinnedLockerClaim(catchEntity, LockerClaimMode.RELEASE_XP_TOKENS)
        }
    }

    fun confirmPinnedLockerClaim(replacementPinCatchId: Long?) {
        val pending = _uiState.value.pendingPinnedLockerClaim ?: return
        val target = pending.targetCatch
        val mode = pending.mode
        val oldRank = _uiState.value.prefs.anglerRank

        viewModelScope.launch {
            catchRepository.clearLockerAndResolvePin(
                catchId = target.id,
                replacementPinId = replacementPinCatchId
            )
            awardLockerPayout(
                target,
                mode,
                oldRank,
                widgetNote = if (replacementPinCatchId != null) " • Tank updated" else " • Tank pin cleared"
            )
            _uiState.update { it.copy(pendingPinnedLockerClaim = null) }
        }
    }

    fun dismissPinnedLockerClaim() {
        _uiState.update { it.copy(pendingPinnedLockerClaim = null) }
    }

    private fun executeUnpinnedLockerClaim(target: FishCatchEntity, mode: LockerClaimMode) {
        val oldRank = _uiState.value.prefs.anglerRank
        viewModelScope.launch {
            catchRepository.clearLockerFlag(target.id)
            awardLockerPayout(target, mode, oldRank, widgetNote = "")
        }
    }

    private suspend fun awardLockerPayout(
        target: FishCatchEntity,
        mode: LockerClaimMode,
        oldRank: Int,
        widgetNote: String
    ) {
        when (mode) {
            LockerClaimMode.CASH_IN_COINS -> {
                prefsRepository.awardKeepAndSellRewards(
                    coinsDelta = target.coinValue,
                    xpDelta = 0
                )
                postStatusMessage("Cashed in ${target.commonName} from Locker! +${target.coinValue}c$widgetNote")
            }

            LockerClaimMode.RELEASE_XP_TOKENS -> {
                val newRank = GamePrefs.computeAnglerRank(_uiState.value.prefs.anglerXp + target.xpValue)
                prefsRepository.awardCatchAndReleaseRewards(
                    tokensDelta = target.tokenValue,
                    xpDelta = target.xpValue
                )
                val tokenPart = if (target.tokenValue > 0) {
                    ", +${target.tokenValue} Trophy Token${if (target.tokenValue == 1) "" else "s"}"
                } else {
                    ""
                }
                val rankSuffix = buildRankUpSuffix(oldRank, newRank)
                postStatusMessage(
                    "Released ${target.commonName} from Locker! +${target.xpValue} XP$tokenPart$rankSuffix$widgetNote"
                )
            }
        }
    }

    private fun buildRankUpSuffix(oldRank: Int, newRank: Int): String {
        if (newRank <= oldRank) return ""
        val unlockedSpot = WaterBody.entries.firstOrNull { it.requiredRank in (oldRank + 1)..newRank }
        return if (unlockedSpot != null) {
            " • Rank $newRank! Unlocked ${unlockedSpot.displayName}!"
        } else {
            " • Rank Up to Rank $newRank!"
        }
    }

    fun pinExistingCatch(catchId: Long, fishName: String) {
        viewModelScope.launch {
            catchRepository.pinCatchToWidget(catchId)
            postStatusMessage("Now displaying $fishName in your Pocket Lagoon Tank!")
        }
    }

    fun selectWaterSpot(spot: WaterBody) {
        val prefs = _uiState.value.prefs
        if (!prefs.isSpotUnlocked(spot)) {
            postStatusMessage("Reach Angler Rank ${spot.requiredRank} to unlock ${spot.displayName}!")
            return
        }
        if (prefs.activeSpot == spot) return
        if (_uiState.value.phase != FishingPhase.CAUGHT_MODAL) {
            phaseJob?.cancel()
            _uiState.update {
                it.copy(
                    phase = FishingPhase.IDLE,
                    castPower = 0f,
                    castAngle = 0f,
                    isDraggingBobber = false,
                    lineTension = 0f,
                    catchProgress = 0f,
                    isFishSurging = false,
                    isReelingHeld = false,
                    activeFish = null,
                    engagedShadowId = null
                )
            }
        }
        viewModelScope.launch {
            if (prefsRepository.setActiveSpot(spot)) {
                emitHaptic(HapticCue.UI_TAP)
                postStatusMessage("Moved to ${spot.displayName}")
            }
        }
    }

    fun buyOrEquipRod(rod: RodItem) {
        val prefs = _uiState.value.prefs
        viewModelScope.launch {
            if (rod.id in prefs.unlockedRodIds) {
                prefsRepository.equipRod(rod.id)
                emitHaptic(HapticCue.UI_TAP)
                postStatusMessage("Equipped ${rod.name}")
            } else {
                val purchased = prefsRepository.unlockAndEquipRod(rod.id, rod.costCoins)
                if (purchased) {
                    emitHaptic(HapticCue.CATCH_SUCCESS)
                    postStatusMessage("Upgraded to ${rod.name} (+${rod.rodLuckLevel} Luck)!")
                } else {
                    postStatusMessage("Need ${rod.costCoins - prefs.coins} more coins for ${rod.name}")
                }
            }
        }
    }

    fun equipTackle(tackle: LureItem) {
        viewModelScope.launch {
            if (prefsRepository.equipTackle(tackle)) {
                emitHaptic(HapticCue.UI_TAP)
                postStatusMessage("Equipped ${tackle.name} (${tackle.depthZone.displayName})")
            }
        }
    }

    fun buyNaturalBaitPack(bait: LureItem) {
        val prefs = _uiState.value.prefs
        viewModelScope.launch {
            if (prefsRepository.buyNaturalBaitPack(bait)) {
                emitHaptic(HapticCue.UI_TAP)
                postStatusMessage("Bought +${bait.packSize} ${bait.name}!")
            } else {
                postStatusMessage("Need ${bait.costCoins - prefs.coins} more coins for ${bait.name}")
            }
        }
    }

    fun buyOrReplaceArtificialLure(lure: LureItem) {
        val prefs = _uiState.value.prefs
        val availability = prefs.lureAvailability(lure.id)
        viewModelScope.launch {
            when {
                availability.isUnlocked && availability.isAvailable -> {
                    prefsRepository.equipTackle(lure)
                    emitHaptic(HapticCue.UI_TAP)
                    postStatusMessage("Equipped ${lure.name} (${lure.depthZone.displayName})")
                }

                availability.isUnlocked && !availability.isAvailable -> {
                    if (prefsRepository.replaceBrokenLure(lure)) {
                        emitHaptic(HapticCue.UI_TAP)
                        postStatusMessage("Replaced ${lure.name} at 50% off (-${lure.replacementCost}c)!")
                    } else {
                        postStatusMessage("Need ${lure.replacementCost - prefs.coins} more coins to replace ${lure.name}")
                    }
                }

                else -> {
                    if (prefsRepository.unlockAndEquipArtificialLure(lure)) {
                        emitHaptic(HapticCue.CATCH_SUCCESS)
                        postStatusMessage("Unlocked & equipped ${lure.name}!")
                    } else {
                        postStatusMessage("Need ${lure.costCoins - prefs.coins} more coins for ${lure.name}")
                    }
                }
            }
        }
    }

    fun digForFreeWorms() {
        viewModelScope.launch {
            if (prefsRepository.digForFreeWorms()) {
                emitHaptic(HapticCue.UI_TAP)
                postStatusMessage("Dug up +${TackleCatalog.EMERGENCY_WORM_GRANT} Free Red Wiggler Worms!")
            }
        }
    }

    fun unlockOrEquipWidgetTheme(theme: WidgetTheme) {
        val prefs = _uiState.value.prefs
        val alreadyUnlocked = theme in prefs.unlockedWidgetThemes
        viewModelScope.launch {
            val ok = prefsRepository.unlockOrEquipWidgetTheme(theme)
            when {
                ok && alreadyUnlocked -> postStatusMessage("Widget theme switched to ${theme.displayName}")
                ok -> postStatusMessage("Unlocked & equipped ${theme.displayName} widget theme!")
                else -> postStatusMessage(
                    "Need ${theme.tokenCost - prefs.trophyTokens} more Trophy Tokens (Release Uncommon+ fish!)"
                )
            }
        }
    }

    fun collectPassiveTrap() {
        viewModelScope.launch {
            val reward = prefsRepository.collectPassiveTrap(
                nowMs = System.currentTimeMillis(),
                bonusCoins = GamePrefsRepository.TRAP_REWARD_COINS
            )
            if (reward != null) {
                emitHaptic(HapticCue.CATCH_SUCCESS)
                postStatusMessage(
                    "Crab Trap collected! +${reward.coinsAwarded}c & +${reward.baitQuantity} ${reward.baitItem.name}"
                )
            } else {
                postStatusMessage("Crab Trap filling (${_uiState.value.trapRemainingFormatted} left)")
            }
        }
    }

    private fun postStatusMessage(message: String) {
        statusClearJob?.cancel()
        _uiState.update { it.copy(statusMessage = message) }
        statusClearJob = viewModelScope.launch {
            delay(3600L)
            _uiState.update { current ->
                if (current.statusMessage == message) current.copy(statusMessage = null) else current
            }
        }
    }

    class Factory(
        private val catchRepository: CatchRepository,
        private val prefsRepository: GamePrefsRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return FishingViewModel(catchRepository, prefsRepository) as T
        }
    }
}
