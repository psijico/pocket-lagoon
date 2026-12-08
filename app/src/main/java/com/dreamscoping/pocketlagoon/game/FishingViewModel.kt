package com.dreamscoping.pocketlagoon.game

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.dreamscoping.pocketlagoon.data.CatchDao
import com.dreamscoping.pocketlagoon.data.CatchDisposition
import com.dreamscoping.pocketlagoon.data.CatchRepository
import com.dreamscoping.pocketlagoon.data.Cosmetic
import com.dreamscoping.pocketlagoon.data.DailyGoals
import com.dreamscoping.pocketlagoon.data.DailyGoalsState
import com.dreamscoping.pocketlagoon.data.FishCatchEntity
import com.dreamscoping.pocketlagoon.data.SpotMastery
import com.dreamscoping.pocketlagoon.data.GamePrefs
import com.dreamscoping.pocketlagoon.data.GamePrefsRepository
import com.dreamscoping.pocketlagoon.data.LureItem
import com.dreamscoping.pocketlagoon.data.RodItem
import com.dreamscoping.pocketlagoon.data.TackleCatalog
import com.dreamscoping.pocketlagoon.data.WaterBody
import com.dreamscoping.pocketlagoon.data.WeightedSpawnEngine
import com.dreamscoping.pocketlagoon.data.WidgetTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.UUID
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
    /** Gear/spot snapshot of the cast in progress; non-null from WAITING_FOR_BITE through CAUGHT_MODAL. */
    val castSession: CastSession? = null,
    /** True from the first Sell/Release/Keep tap until the catch is saved; the modal buttons must be disabled. */
    val isResolvingCatch: Boolean = false,
    val pinOnKeepChecked: Boolean = false,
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

    /** The tackle actually in the water: the cast's snapshot when fishing, otherwise what's equipped. */
    val activeTackle: LureItem
        get() = castSession?.lure ?: equippedLure

    val equippedTackleUsable: Boolean
        get() = prefs.isTackleUsable(equippedLure)
}

/**
 * @param nanoClock monotonic clock used to measure simulation steps; tests running on virtual time
 *   should pass `{ testScheduler.currentTime * 1_000_000 }`.
 */
class FishingViewModel(
    private val catchRepository: CatchRepository,
    private val prefsRepository: GamePrefsRepository,
    private val nanoClock: () -> Long = System::nanoTime,
    private val random: Random = Random.Default
) : ViewModel() {

    private val _uiState = MutableStateFlow(FishingUiState())
    val uiState: StateFlow<FishingUiState> = _uiState.asStateFlow()

    /** Game feedback moments; the UI turns each into a vibration and/or a sound per the player's settings. */
    private val _feedbackEvents = MutableSharedFlow<HapticCue>(extraBufferCapacity = 24)
    val feedbackEvents: SharedFlow<HapticCue> = _feedbackEvents.asSharedFlow()

    // Paused until the Fish screen reports it is visible; see setFishingScreenActive.
    private val screenActive = MutableStateFlow(false)

    private var phaseJob: Job? = null
    private var statusClearJob: Job? = null
    private var lastSpawnedSpot: WaterBody? = null

    /**
     * Measures bounded, pause-aware simulation steps. Time spent while the Fish screen is inactive
     * is skipped rather than caught up, and a single step never exceeds [MAX_STEP_SEC].
     */
    private inner class StepClock(private val tickMs: Long) {
        private var lastNanos = nanoClock()

        suspend fun next(): Float {
            delay(tickMs)
            if (!screenActive.value) {
                screenActive.first { it }
                lastNanos = nanoClock()
                return 0f
            }
            val now = nanoClock()
            val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, MAX_STEP_SEC)
            lastNanos = now
            return dt
        }
    }

    private fun emitHaptic(cue: HapticCue) {
        _feedbackEvents.tryEmit(cue)
    }

    fun setVibrationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepository.setVibrationsEnabled(enabled)
            emitHaptic(HapticCue.UI_TAP)
            postStatusMessage(if (enabled) "Vibrations ON" else "Vibrations OFF")
        }
    }

    fun setSoundEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepository.setSoundEnabled(enabled)
            emitHaptic(HapticCue.UI_TAP)
            postStatusMessage(if (enabled) "Sound ON" else "Sound OFF")
        }
    }

    fun dailyGoalsState(today: LocalDate = DailyGoals.today()): DailyGoalsState {
        val state = _uiState.value
        return DailyGoals.state(today, state.catches, state.prefs.dailyClaims)
    }

    fun claimDailyGoal(index: Int) {
        val today = DailyGoals.today()
        val status = dailyGoalsState(today).goals.getOrNull(index) ?: return
        if (!status.canClaim) return
        viewModelScope.launch {
            if (prefsRepository.claimDailyReward(DailyGoals.goalClaimKey(today, index), status.goal.rewardCoins, 0, today)) {
                emitHaptic(HapticCue.CATCH_SUCCESS)
                postStatusMessage("Goal done! +${status.goal.rewardCoins}c")
            }
        }
    }

    fun claimDailyBonus() {
        val today = DailyGoals.today()
        val state = dailyGoalsState(today)
        if (!state.canClaimBonus) return
        val tokens = state.bonusTokens
        viewModelScope.launch {
            if (prefsRepository.claimDailyReward(DailyGoals.bonusClaimKey(today), 0, tokens, today)) {
                emitHaptic(HapticCue.CATCH_SUCCESS)
                postStatusMessage("All goals done! +$tokens Trophy Token${if (tokens == 1) "" else "s"}")
            }
        }
    }

    fun claimSpotMastery(spot: WaterBody) {
        val state = _uiState.value
        val mastery = SpotMastery.status(spot, state.catches, state.prefs.masteryClaims)
        if (!mastery.canClaim) return
        viewModelScope.launch {
            if (prefsRepository.claimSpotMastery(spot, mastery.rewardCoins, mastery.rewardTokens)) {
                emitHaptic(HapticCue.CATCH_SUCCESS)
                postStatusMessage("${spot.displayName} mastered! +${mastery.rewardCoins}c, +${mastery.rewardTokens} Tokens")
            }
        }
    }

    fun unlockOrEquipCosmetic(item: Cosmetic) {
        val prefs = _uiState.value.prefs
        val owned = item in prefs.unlockedCosmetics
        viewModelScope.launch {
            val ok = prefsRepository.unlockOrEquipCosmetic(item)
            when {
                ok && owned -> {
                    emitHaptic(HapticCue.UI_TAP)
                    postStatusMessage("Now using ${item.displayName}")
                }
                ok -> {
                    emitHaptic(HapticCue.CATCH_SUCCESS)
                    postStatusMessage("Unlocked ${item.displayName}!")
                }
                else -> postStatusMessage("Need ${item.tokenCost - prefs.trophyTokens} more Trophy Tokens")
            }
        }
    }

    /**
     * Call with `true` only while the Fish screen is visible and started. While inactive the shadow AI,
     * bite window and reel fight are frozen, the reel hold is released, and casting/dragging is cancelled.
     */
    fun setFishingScreenActive(active: Boolean) {
        if (screenActive.value == active) return
        screenActive.value = active
        if (active) return

        val state = _uiState.value
        if (state.phase == FishingPhase.CASTING) {
            phaseJob?.cancel()
            _uiState.update { it.copy(phase = FishingPhase.IDLE, castPower = 0f, castAngle = 0f) }
        }
        if (state.isDraggingBobber) {
            onWaterDragCancel()
        }
        if (state.isReelingHeld) {
            _uiState.update { it.copy(isReelingHeld = false) }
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
                        desiredCount = 5,
                        random = random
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

        // Underwater ActiveShadow patrol & inspect-and-nibble AI loop (~30 FPS, paused off-screen)
        viewModelScope.launch {
            val clock = StepClock(SHADOW_TICK_MS)
            while (isActive) {
                val dt = clock.next()
                if (dt <= 0f) continue
                val state = _uiState.value
                val decayedNibble = (state.nibbleDipIntensity - dt * 2.4f).coerceAtLeast(0f)

                if (state.phase == FishingPhase.IDLE ||
                    state.phase == FishingPhase.CASTING ||
                    state.phase == FishingPhase.WAITING_FOR_BITE
                ) {
                    val isWaiting = state.phase == FishingPhase.WAITING_FOR_BITE
                    val tackle = state.activeTackle
                    val tick = WaterScene.tickShadows(
                        shadows = state.activeShadows,
                        dtSec = dt,
                        isCastWaiting = isWaiting,
                        bobberXNorm = state.bobberXNorm,
                        bobberYNorm = state.bobberYNorm,
                        equippedTackle = tackle,
                        random = random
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

    private fun newCastSession(state: FishingUiState, castPower: Float, isButtonCast: Boolean) = CastSession(
        id = UUID.randomUUID().toString(),
        lure = state.equippedLure,
        rod = state.equippedRod,
        spot = state.prefs.activeSpot,
        castPower = castPower,
        isSkillCast = isButtonCast && castPower in FishingEngine.SWEET_SPOT
    )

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
            val clock = StepClock(CAST_TICK_MS)
            var elapsedSec = 0f
            while (isActive && _uiState.value.phase == FishingPhase.CASTING) {
                elapsedSec += clock.next()
                val wave = (sin(elapsedSec * 1000.0 / 365.0 - Math.PI / 2.0) + 1.0) / 2.0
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
        val session = newCastSession(current, current.castPower, isButtonCast = false)

        emitHaptic(HapticCue.CAST_RELEASE)
        _uiState.update {
            it.copy(
                phase = FishingPhase.WAITING_FOR_BITE,
                castSession = session,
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
        val session = newCastSession(current, power, isButtonCast = true)
        val landing = FishingEngine.computeCastLanding(
            depthZone = session.lure.depthZone,
            castPower = power,
            castAngle = current.castAngle
        )

        emitHaptic(HapticCue.CAST_RELEASE)
        _uiState.update {
            it.copy(
                phase = FishingPhase.WAITING_FOR_BITE,
                castSession = session,
                bobberXNorm = landing.xNorm,
                bobberYNorm = landing.yNorm,
                biteWindowProgress = 1f,
                nibbleDipIntensity = 0f
            )
        }
    }

    /** The cast button's gesture was torn down mid-hold: drop the charge instead of casting. */
    fun onCastPressCancelled() {
        if (_uiState.value.phase == FishingPhase.CASTING) cancelCastOrWaiting()
    }

    fun cancelCastOrWaiting() {
        val state = _uiState.value
        val phase = state.phase
        if (phase != FishingPhase.CASTING && phase != FishingPhase.WAITING_FOR_BITE) return
        phaseJob?.cancel()

        val session = state.castSession

        _uiState.update {
            it.copy(
                phase = FishingPhase.IDLE,
                castPower = 0f,
                castAngle = 0f,
                isDraggingBobber = false,
                activeFish = null,
                engagedShadowId = null,
                castSession = null,
                activeShadows = WaterScene.resetAllToPatrolling(it.activeShadows)
            )
        }

        // Rare cover snag check when retrieving an artificial lure
        if (phase == FishingPhase.WAITING_FOR_BITE && session != null &&
            WeightedSpawnEngine.rollCoverSnag(session.lure, session.spot, random)
        ) {
            handleArtificialLureBreakOff(session.lure, "Snagged in cover! Line snapped")
        }
    }

    private fun startBiteWindow(shadow: ActiveShadow) {
        phaseJob?.cancel()
        val state = _uiState.value
        val session = state.castSession ?: newCastSession(state, state.castPower, isButtonCast = false)
        // Re-settle discovery/PB against the catches recorded since this shadow spawned.
        val settled = FishingEngine.settleForCast(shadow.hookedFish, session, state.catches)
        val pinByDefault = state.catches.none { it.isPinnedToWidget } ||
            settled.isFirstDiscovery ||
            settled.isNewPersonalBest

        emitHaptic(HapticCue.FISH_BITE)
        _uiState.update {
            it.copy(
                phase = FishingPhase.BITING,
                castSession = session,
                activeFish = settled,
                engagedShadowId = shadow.id,
                biteWindowProgress = 1f,
                pinOnKeepChecked = pinByDefault
            )
        }

        phaseJob = viewModelScope.launch {
            val totalSec = FishingEngine.biteWindowMs(session) / 1000f
            val clock = StepClock(BITE_TICK_MS)
            var elapsedSec = 0f
            while (isActive && elapsedSec < totalSec && _uiState.value.phase == FishingPhase.BITING) {
                elapsedSec += clock.next()
                val remaining = (1f - elapsedSec / totalSec).coerceIn(0f, 1f)
                _uiState.update { it.copy(biteWindowProgress = remaining) }
            }
            if (_uiState.value.phase == FishingPhase.BITING) {
                handleMissedStrike()
            }
        }
    }

    private fun handleMissedStrike() {
        val state = _uiState.value
        val tackle = state.activeTackle
        val spot = state.castSession?.spot ?: state.prefs.activeSpot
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
        } else if (WeightedSpawnEngine.rollCoverSnag(tackle, spot, random)) {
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
        startReelingMiniGame(current.activeFish, current.castSession?.rod ?: current.equippedRod)
    }

    fun onReelHoldChanged(held: Boolean) {
        if (_uiState.value.phase != FishingPhase.REELING) return
        _uiState.update { it.copy(isReelingHeld = held && screenActive.value) }
    }

    fun onTogglePinOnKeep(checked: Boolean) {
        _uiState.update { it.copy(pinOnKeepChecked = checked) }
    }

    private fun startReelingMiniGame(fish: HookedFish, rod: RodItem) {
        // Computed once from the cast's rod: swapping rods mid-fight can't change this fight.
        val profile = FishingEngine.computeReelingProfile(fish, rod)
        _uiState.update {
            it.copy(
                phase = FishingPhase.REELING,
                lineTension = profile.startingTension,
                catchProgress = profile.startingProgress,
                isFishSurging = false,
                isReelingHeld = false
            )
        }

        phaseJob = viewModelScope.launch {
            val clock = StepClock(REEL_TICK_MS)
            var surgeTimerSec = profile.initialCalmMinSec +
                random.nextFloat() * (profile.initialCalmMaxSec - profile.initialCalmMinSec)
            var surging = false
            var reelTickAccumSec = 0f
            var warningAccumSec = 0f

            while (isActive && _uiState.value.phase == FishingPhase.REELING) {
                val dt = clock.next()
                if (dt <= 0f) continue
                val current = _uiState.value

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
                        val tackle = current.activeTackle
                        replaceShadowAndReset(current.engagedShadowId)
                        if (tackle.isConsumable) {
                            prefsRepository.consumeNaturalBait(tackle.id)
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
        val tackle = state.activeTackle
        replaceShadowAndReset(state.engagedShadowId)

        if (tackle.isConsumable) {
            viewModelScope.launch {
                prefsRepository.consumeNaturalBait(tackle.id)
            }
            postStatusMessage("Line snapped! Ease off when the fish surges.")
        } else if (WeightedSpawnEngine.rollTensionBreakOff(tackle, random)) {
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
                    preferredDepthZone = removedZone,
                    random = random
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
                castSession = null,
                isResolvingCatch = false,
                activeShadows = WaterScene.resetAllToPatrolling(replenished)
            )
        }
    }

    /** Action 1 on CAUGHT_MODAL: Sell immediately for Coins (+ base catch XP). */
    fun sellCatch() = resolveCatch(CatchDisposition.SOLD)

    /** Action 2 on CAUGHT_MODAL: Release immediately for bonus XP & Trophy Tokens. */
    fun catchAndRelease() = resolveCatch(CatchDisposition.RELEASED)

    /** Action 3 on CAUGHT_MODAL: Stash in PB Locker with stored values, no payout yet. */
    fun keepInLocker() = resolveCatch(CatchDisposition.LOCKER)

    private fun resolveCatch(disposition: CatchDisposition) {
        val state = _uiState.value
        if (state.phase != FishingPhase.CAUGHT_MODAL || state.isResolvingCatch) return
        val fish = state.activeFish ?: return
        val session = state.castSession ?: return
        val shouldPin = state.pinOnKeepChecked
        val shadowId = state.engagedShadowId
        val xpBefore = state.prefs.anglerXp

        // Lock synchronously so a second tap in the same frame is ignored.
        _uiState.update { it.copy(isResolvingCatch = true) }

        viewModelScope.launch {
            // One atomic transaction: catch row + pin + wallet payout + bait debit + ledger entry.
            // The cast id makes a retry after a lost result a no-op instead of a second payout.
            val committed = try {
                catchRepository.settleCatch(
                    operationId = session.id,
                    entity = fish.toEntity(
                        caughtAtEpochMs = System.currentTimeMillis(),
                        isPinned = shouldPin,
                        isInLocker = disposition == CatchDisposition.LOCKER
                    ),
                    disposition = disposition,
                    baitId = session.lure.id.takeIf { session.lure.isConsumable }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isResolvingCatch = false) }
                postStatusMessage("Couldn't save your ${fish.species.commonName} — try again.")
                return@launch
            }
            replaceShadowAndReset(shadowId)
            postStatusMessage(
                if (committed) {
                    catchResolvedMessage(fish, disposition, shouldPin, xpBefore)
                } else {
                    "${fish.species.commonName} was already saved."
                }
            )
        }
    }

    private fun catchResolvedMessage(
        fish: HookedFish,
        disposition: CatchDisposition,
        pinned: Boolean,
        xpBefore: Int
    ): String = when (disposition) {
        CatchDisposition.SOLD -> {
            val pinSuffix = if (pinned) " & displayed in Tank" else ""
            val rankSuffix = buildRankUpSuffix(
                GamePrefs.computeAnglerRank(xpBefore),
                GamePrefs.computeAnglerRank(xpBefore + fish.keepXp)
            )
            "Sold ${fish.species.commonName}$pinSuffix! +${fish.sellCoins}c, +${fish.keepXp} XP$rankSuffix"
        }

        CatchDisposition.RELEASED -> {
            val tokenPart = if (fish.releaseTrophyTokens > 0) {
                ", +${fish.releaseTrophyTokens} Trophy Token${if (fish.releaseTrophyTokens == 1) "" else "s"}"
            } else {
                ""
            }
            val pinSuffix = if (pinned) " & pinned to Home Tank" else ""
            val rankSuffix = buildRankUpSuffix(
                GamePrefs.computeAnglerRank(xpBefore),
                GamePrefs.computeAnglerRank(xpBefore + fish.releaseXp)
            )
            "Released ${fish.species.commonName}$pinSuffix! +${fish.releaseXp} XP$tokenPart$rankSuffix"
        }

        CatchDisposition.LOCKER, CatchDisposition.LEGACY -> {
            val pinSuffix = if (pinned) " & displayed in Tank" else ""
            "Stashed ${fish.species.commonName} in PB Locker$pinSuffix (claim Coins or XP/Tokens anytime!)"
        }
    }

    fun requestCashInFromLocker(catchEntity: FishCatchEntity) =
        requestLockerClaim(catchEntity, LockerClaimMode.CASH_IN_COINS)

    fun requestReleaseFromLocker(catchEntity: FishCatchEntity) =
        requestLockerClaim(catchEntity, LockerClaimMode.RELEASE_XP_TOKENS)

    private fun requestLockerClaim(catchEntity: FishCatchEntity, mode: LockerClaimMode) {
        if (!catchEntity.isInLocker) return
        val othersInTank = _uiState.value.catches.count { it.isPinnedToWidget && it.id != catchEntity.id }
        if (catchEntity.isPinnedToWidget && othersInTank > 0) {
            // Other fish stay in the tank, so this one can simply swim out
            executeLockerClaim(catchEntity, mode, replacementPinCatchId = null, resolvePin = true)
        } else if (catchEntity.isPinnedToWidget) {
            _uiState.update {
                it.copy(pendingPinnedLockerClaim = PendingPinnedLockerClaim(targetCatch = catchEntity, mode = mode))
            }
        } else {
            executeLockerClaim(catchEntity, mode, replacementPinCatchId = null, resolvePin = false)
        }
    }

    fun confirmPinnedLockerClaim(replacementPinCatchId: Long?) {
        val pending = _uiState.value.pendingPinnedLockerClaim ?: return
        _uiState.update { it.copy(pendingPinnedLockerClaim = null) }
        executeLockerClaim(pending.targetCatch, pending.mode, replacementPinCatchId, resolvePin = true)
    }

    fun dismissPinnedLockerClaim() {
        _uiState.update { it.copy(pendingPinnedLockerClaim = null) }
    }

    private fun executeLockerClaim(
        target: FishCatchEntity,
        mode: LockerClaimMode,
        replacementPinCatchId: Long?,
        resolvePin: Boolean
    ) {
        val xpBefore = _uiState.value.prefs.anglerXp
        val disposition = when (mode) {
            LockerClaimMode.CASH_IN_COINS -> CatchDisposition.SOLD
            LockerClaimMode.RELEASE_XP_TOKENS -> CatchDisposition.RELEASED
        }

        viewModelScope.launch {
            // The repository claims and pays in one transaction and only reports true for the call
            // that actually cleared the locker flag, so repeat taps can't pay twice.
            val won = try {
                catchRepository.claimFromLocker(
                    catchId = target.id,
                    disposition = disposition,
                    replacementPinId = replacementPinCatchId,
                    resolvePin = resolvePin
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                postStatusMessage("Couldn't claim ${target.commonName} from the Locker — try again.")
                return@launch
            }
            if (!won) {
                postStatusMessage("${target.commonName} was already claimed from the Locker.")
                return@launch
            }
            val widgetNote = when {
                !resolvePin -> ""
                replacementPinCatchId != null -> " • Tank updated"
                else -> " • Tank pin cleared"
            }
            postStatusMessage(lockerClaimMessage(target, mode, xpBefore) + widgetNote)
        }
    }

    private fun lockerClaimMessage(target: FishCatchEntity, mode: LockerClaimMode, xpBefore: Int): String =
        when (mode) {
            LockerClaimMode.CASH_IN_COINS -> {
                val xpPart = if (target.keepXpValue > 0) ", +${target.keepXpValue} XP" else ""
                val rankSuffix = buildRankUpSuffix(
                    GamePrefs.computeAnglerRank(xpBefore),
                    GamePrefs.computeAnglerRank(xpBefore + target.keepXpValue)
                )
                "Cashed in ${target.commonName} from Locker! +${target.coinValue}c$xpPart$rankSuffix"
            }

            LockerClaimMode.RELEASE_XP_TOKENS -> {
                val tokenPart = if (target.tokenValue > 0) {
                    ", +${target.tokenValue} Trophy Token${if (target.tokenValue == 1) "" else "s"}"
                } else {
                    ""
                }
                val rankSuffix = buildRankUpSuffix(
                    GamePrefs.computeAnglerRank(xpBefore),
                    GamePrefs.computeAnglerRank(xpBefore + target.xpValue)
                )
                "Released ${target.commonName} from Locker! +${target.xpValue} XP$tokenPart$rankSuffix"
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

    /** Adds a catch to the home-screen tank, or takes it out if it's already swimming there. */
    fun pinExistingCatch(catchId: Long, fishName: String) {
        val catches = _uiState.value.catches
        val alreadyPinned = catches.any { it.id == catchId && it.isPinnedToWidget }
        val tankFull = catches.count { it.isPinnedToWidget } >= CatchDao.MAX_TANK_FISH
        viewModelScope.launch {
            if (alreadyPinned) {
                catchRepository.unpinCatchFromWidget(catchId)
                postStatusMessage("$fishName left your tank")
            } else {
                catchRepository.pinCatchToWidget(catchId)
                emitHaptic(HapticCue.UI_TAP)
                postStatusMessage(
                    if (tankFull) "$fishName joined your tank; your oldest tank fish swam out" else "$fishName joined your home-screen tank!"
                )
            }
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
                    engagedShadowId = null,
                    castSession = null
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

    private companion object {
        const val SHADOW_TICK_MS = 33L
        const val CAST_TICK_MS = 16L
        const val BITE_TICK_MS = 25L
        const val REEL_TICK_MS = 33L
        const val MAX_STEP_SEC = 0.05f
    }
}
