package com.dreamscoping.pocketlagoon.data

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.dreamscoping.pocketlagoon.game.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.random.Random

/** Public gameplay drives, virtual Main/time and real Room repositories; no private state injection. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [28])
class FishingViewModelRegressionTest {
    private val scheduler = TestCoroutineScheduler()
    private val main = StandardTestDispatcher(scheduler)
    private lateinit var database: AppDatabase
    private lateinit var prefs: GamePrefsRepository
    private lateinit var repository: CatchRepository
    private var model: FishingViewModel? = null
    private var clockOffsetNanos = 0L

    @Before fun setup() {
        Dispatchers.setMain(main)
        val asset = listOf(File("src/main/assets/species_catalog.json"), File("app/src/main/assets/species_catalog.json"))
            .first { it.exists() }
        asset.inputStream().use { SpeciesCatalog.loadFromStream(it) }
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries().build()
        prefs = GamePrefsRepository(context, database, widgetRefresher = {})
        repository = CatchRepository(context, database.catchDao(), database, widgetRefresher = {})
    }

    @After fun cleanup() {
        val job = model?.viewModelScope?.coroutineContext?.get(Job)
        job?.cancel()
        val deadline = System.nanoTime() + 5_000_000_000L
        while (job != null && !job.isCompleted && System.nanoTime() < deadline) {
            scheduler.runCurrent()
            Thread.sleep(1)
        }
        database.close()
        Dispatchers.resetMain()
    }

    // runBlocking handles real Room workers; virtual time advances only at explicit tick calls.
    // runTest's automatic time advancement would race the live database with the gameplay timers.
    private fun vmTest(block: suspend TestScope.() -> Unit) = runBlocking {
        try { block(TestScope(main)) }
        finally { model?.viewModelScope?.cancel(); scheduler.runCurrent() }
    }

    private fun TestScope.awaitRoom(description: String, condition: () -> Boolean) {
        val deadline = System.nanoTime() + 5_000_000_000L
        do {
            runCurrent()
            if (condition()) return
            Thread.sleep(1)
        } while (System.nanoTime() < deadline)
        fail("Room did not finish: $description")
    }

    private suspend fun TestScope.game(
        spot: WaterBody = WaterBody.FRESHWATER_CANAL,
        lureId: String = "bobber_worm",
        seed: Int = 5
    ): FishingViewModel {
        database.catchDao().importWallet(PlayerStateCodec.encode(mutablePreferencesOf(
            intPreferencesKey("coins") to 1000, intPreferencesKey("angler_xp") to 10000,
            stringPreferencesKey("active_spot") to spot.name,
            stringPreferencesKey("equipped_lure_id") to lureId,
            stringSetPreferencesKey("unlocked_rod_ids") to TackleCatalog.rods.map { it.id }.toSet(),
            stringSetPreferencesKey("unlocked_lure_ids") to TackleCatalog.artificialLures.map { it.id }.toSet(),
            stringSetPreferencesKey("bait_counts") to setOf("bobber_worm:10", "live_minnows:10", "rigged_ballyhoo:10")
        )))
        return FishingViewModel(repository, prefs, nanoClock = { scheduler.currentTime * 1_000_000L + clockOffsetNanos },
            random = Random(seed)).also {
            model = it
            awaitRoom("initial Room flows") { it.uiState.value.activeShadows.size == 5 }
            assertEquals("Initial Room flows must load before gameplay", 5, it.uiState.value.activeShadows.size)
            assertEquals(spot, it.uiState.value.prefs.activeSpot)
        }
    }

    private fun TestScope.tick(ms: Long) { advanceTimeBy(ms); runCurrent() }

    private fun TestScope.until(timeoutMs: Long, description: String, condition: () -> Boolean) {
        val end = scheduler.currentTime + timeoutMs
        while (!condition() && scheduler.currentTime < end) { tick(25); Thread.sleep(1) }
        assertTrue("Timed out: $description; state=${model?.uiState?.value?.phase}", condition())
    }

    private fun TestScope.bite(vm: FishingViewModel, target: ActiveShadow = vm.uiState.value.activeShadows.minBy { it.hookedFish.weightOz }) {
        vm.setFishingScreenActive(true)
        vm.onWaterDragStart(target.xNorm, target.yNorm)
        vm.onWaterDragDrop()
        assertEquals(FishingPhase.WAITING_FOR_BITE, vm.uiState.value.phase)
        until(15000, "selected visible fish bites") { vm.uiState.value.phase == FishingPhase.BITING }
        assertEquals(target.id, vm.uiState.value.engagedShadowId)
    }

    private fun TestScope.land(vm: FishingViewModel): Long {
        vm.onHookTap()
        runCurrent()
        val start = scheduler.currentTime
        until(120000, "controlled fight lands") {
            val state = vm.uiState.value
            if (state.phase == FishingPhase.REELING) {
                vm.onReelHoldChanged(state.lineTension < if (state.isFishSurging) 0.25f else 0.65f)
            }
            state.phase != FishingPhase.REELING
        }
        assertEquals(FishingPhase.CAUGHT_MODAL, vm.uiState.value.phase)
        return scheduler.currentTime - start
    }

    private fun seedFor(spot: WaterBody, lureId: String, predicate: (ActiveShadow) -> Boolean): Int =
        (1..500).first { seed ->
            WaterScene.spawnBiomeShadows(spot, TackleCatalog.rodById("cane_pole"),
                TackleCatalog.lureById(lureId), emptyList(), random = Random(seed)).any(predicate)
        }

    @Test fun leavingScreenPausesShadowsAndCancelsChargingAndDragging() = vmTest {
        val vm = game()
        vm.setFishingScreenActive(false)
        val shadows = vm.uiState.value.activeShadows
        tick(60000)
        assertEquals(shadows, vm.uiState.value.activeShadows)
        vm.setFishingScreenActive(true); tick(100)
        assertNotEquals(shadows, vm.uiState.value.activeShadows)
        vm.onCastPressStart(); tick(300)
        assertEquals(FishingPhase.CASTING, vm.uiState.value.phase)
        vm.setFishingScreenActive(false); tick(1000)
        assertEquals(FishingPhase.IDLE, vm.uiState.value.phase)
        assertEquals(0f, vm.uiState.value.castPower, 0f)
        vm.setFishingScreenActive(true)
        vm.onWaterDragStart(0.6f, 0.5f)
        assertTrue(vm.uiState.value.isDraggingBobber)
        vm.setFishingScreenActive(false)
        assertFalse(vm.uiState.value.isDraggingBobber)
    }

    @Test fun cancelledCastGestureDropsChargeButNeverCancelsALandedCast() = vmTest {
        val vm = game()
        val baitBefore = vm.uiState.value.prefs
        vm.onCastPressStart(); tick(300)
        vm.onCastPressCancelled()
        assertEquals(FishingPhase.IDLE, vm.uiState.value.phase)
        assertEquals(0f, vm.uiState.value.castPower, 0f)
        assertEquals(baitBefore, vm.uiState.value.prefs)
        vm.onCastPressStart(); tick(300)
        vm.onCastPressRelease()
        assertEquals(FishingPhase.WAITING_FOR_BITE, vm.uiState.value.phase)
        vm.onCastPressCancelled()
        assertEquals(FishingPhase.WAITING_FOR_BITE, vm.uiState.value.phase)
    }

    @Test fun biteAndReelPauseWithoutCatchUpAndHeldReelIsReleased() = vmTest {
        val vm = game(); bite(vm)
        tick(100)
        val biteProgress = vm.uiState.value.biteWindowProgress
        vm.setFishingScreenActive(false); tick(60000)
        assertEquals(FishingPhase.BITING, vm.uiState.value.phase)
        assertEquals(biteProgress, vm.uiState.value.biteWindowProgress, 0f)
        vm.setFishingScreenActive(true); tick(100)
        assertTrue(vm.uiState.value.biteWindowProgress < biteProgress)
        vm.onHookTap(); runCurrent(); vm.onReelHoldChanged(true); tick(100)
        vm.setFishingScreenActive(false)
        assertFalse(vm.uiState.value.isReelingHeld)
        val paused = vm.uiState.value
        tick(3600000)
        assertEquals(FishingPhase.REELING, vm.uiState.value.phase)
        assertEquals(paused.catchProgress, vm.uiState.value.catchProgress, 0f)
        assertEquals(paused.lineTension, vm.uiState.value.lineTension, 0f)
        vm.onReelHoldChanged(true)
        assertFalse(vm.uiState.value.isReelingHeld)
        vm.setFishingScreenActive(true); tick(50)
        assertEquals(FishingPhase.REELING, vm.uiState.value.phase)
        assertTrue(paused.catchProgress - vm.uiState.value.catchProgress in 0f..0.01f)
    }

    @Test fun storeGearChangesDoNotAlterSessionRodPhysicsOrBaitCharge() = vmTest {
        val vm = game(); bite(vm)
        val session = vm.uiState.value.castSession!!
        val fish = vm.uiState.value.activeFish!!
        vm.onHookTap(); runCurrent()
        vm.buyOrEquipRod(TackleCatalog.rodById("coastal_trophy"))
        vm.buyNaturalBaitPack(TackleCatalog.lureById("live_minnows")); runCurrent()
        awaitRoom("gear changes") { vm.uiState.value.equippedRod.id == "coastal_trophy" && vm.uiState.value.equippedLure.id == "live_minnows" }
        assertEquals("coastal_trophy", vm.uiState.value.equippedRod.id)
        assertEquals("live_minnows", vm.uiState.value.equippedLure.id)
        assertEquals(session, vm.uiState.value.castSession)
        assertEquals("bobber_worm", vm.uiState.value.activeTackle.id)
        val before = vm.uiState.value.catchProgress
        vm.onReelHoldChanged(true); tick(33)
        val expected = FishingEngine.computeReelingProfile(fish, session.rod).reelGainPerSec * 0.033f
        assertEquals(expected, vm.uiState.value.catchProgress - before, 0.00001f)
        // Public land helper is intentionally not used after already hooking.
        until(120000, "existing fight lands after gear swap") {
            val s = vm.uiState.value
            vm.onReelHoldChanged(s.lineTension < if (s.isFishSurging) 0.25f else 0.65f)
            s.phase != FishingPhase.REELING
        }
        assertEquals(FishingPhase.CAUGHT_MODAL, vm.uiState.value.phase)
        val minnows = prefs.getCurrentPrefs().baitCount("live_minnows")
        vm.sellCatch(); runCurrent()
        awaitRoom("sale completes") { vm.uiState.value.phase == FishingPhase.IDLE }
        assertEquals(9, prefs.getCurrentPrefs().baitCount("bobber_worm"))
        assertEquals(minnows, prefs.getCurrentPrefs().baitCount("live_minnows"))
        assertEquals("bobber_worm", repository.observeAllCatches().first().single().lureId)
    }

    @Test fun mixedCaughtTapsSaveOneFishAndDebitOneBait() = vmTest {
        val vm = game(); bite(vm); land(vm)
        val fish = vm.uiState.value.activeFish!!
        val before = prefs.getCurrentPrefs()
        vm.sellCatch()
        assertTrue(vm.uiState.value.isResolvingCatch)
        vm.catchAndRelease(); vm.keepInLocker(); vm.sellCatch(); runCurrent()
        awaitRoom("single sale completes") { vm.uiState.value.phase == FishingPhase.IDLE }
        val catches = repository.observeAllCatches().first()
        assertEquals(1, catches.size); assertEquals("SOLD", catches.single().disposition)
        val after = prefs.getCurrentPrefs()
        assertEquals(before.coins + fish.sellCoins, after.coins)
        assertEquals(before.anglerXp + fish.keepXp, after.anglerXp)
        assertEquals(before.trophyTokens, after.trophyTokens)
        assertEquals(before.baitCount("bobber_worm") - 1, after.baitCount("bobber_worm"))
    }

    @Test fun failedSaveUnlocksModalAndRetryKeepsSameOperationAndPaysOnce() = vmTest {
        val vm = game(); bite(vm); land(vm)
        val session = vm.uiState.value.castSession!!
        val fish = vm.uiState.value.activeFish!!
        val before = prefs.getCurrentPrefs()
        database.openHelper.writableDatabase.execSQL("CREATE TRIGGER vm_failure BEFORE INSERT ON settlement_ledger BEGIN SELECT RAISE(ABORT, 'test save failure'); END")
        vm.sellCatch(); runCurrent()
        awaitRoom("save error unlocks retry") { !vm.uiState.value.isResolvingCatch }
        assertEquals(FishingPhase.CAUGHT_MODAL, vm.uiState.value.phase)
        assertEquals(session.id, vm.uiState.value.castSession!!.id)
        assertEquals(before.coins, prefs.getCurrentPrefs().coins)
        assertTrue(repository.observeAllCatches().first().isEmpty())
        database.openHelper.writableDatabase.execSQL("DROP TRIGGER vm_failure")
        vm.catchAndRelease(); vm.sellCatch(); runCurrent()
        awaitRoom("release retry succeeds") { vm.uiState.value.phase == FishingPhase.IDLE }
        assertEquals(1, repository.observeAllCatches().first().size)
        assertEquals(before.anglerXp + fish.releaseXp, prefs.getCurrentPrefs().anglerXp)
        assertEquals(before.coins, prefs.getCurrentPrefs().coins)
    }

    @Test fun repeatedPinnedLockerConfirmationPaysStoredSellXpOnce() = vmTest {
        val vm = game(); bite(vm); land(vm)
        vm.onTogglePinOnKeep(true); vm.keepInLocker(); runCurrent()
        awaitRoom("stash completes") { vm.uiState.value.phase == FishingPhase.IDLE }
        val stored = repository.observeAllCatches().first().single()
        assertTrue(stored.isInLocker); assertTrue(stored.isPinnedToWidget)
        val before = prefs.getCurrentPrefs()
        vm.requestCashInFromLocker(stored)
        vm.confirmPinnedLockerClaim(null); vm.confirmPinnedLockerClaim(null); runCurrent()
        awaitRoom("locker payout observed") { vm.uiState.value.prefs.coins > before.coins }
        assertEquals(before.coins + stored.coinValue, prefs.getCurrentPrefs().coins)
        assertEquals(before.anglerXp + stored.keepXpValue, prefs.getCurrentPrefs().anglerXp)
        assertFalse(repository.observeAllCatches().first().single().isInLocker)
    }

    @Test fun missedStrikeAfterStoreAutoEquipConsumesOriginalBait() = vmTest {
        val vm = game(); bite(vm)
        vm.buyNaturalBaitPack(TackleCatalog.lureById("live_minnows")); runCurrent()
        awaitRoom("bait purchase") { vm.uiState.value.equippedLure.id == "live_minnows" }
        val minnows = prefs.getCurrentPrefs().baitCount("live_minnows")
        tick(2500)
        awaitRoom("missed-strike bait charge") { vm.uiState.value.prefs.baitCount("bobber_worm") == 9 }
        assertEquals(FishingPhase.IDLE, vm.uiState.value.phase)
        assertEquals(9, prefs.getCurrentPrefs().baitCount("bobber_worm"))
        assertEquals(minnows, prefs.getCurrentPrefs().baitCount("live_minnows"))
        assertTrue(repository.observeAllCatches().first().isEmpty())
    }

    @Test fun heavyFishCanBeLandedByReleasingDuringSurges() = vmTest {
        // Independent deterministic runs retain the exact visible fish selected before casting.
        val seed = seedFor(WaterBody.OFFSHORE_REEF_PIER, "rigged_ballyhoo") { it.hookedFish.weightOz >= 640 }
        val vm = game(WaterBody.OFFSHORE_REEF_PIER, "rigged_ballyhoo", seed)
        val target = vm.uiState.value.activeShadows.first { it.hookedFish.weightOz >= 640 }
        bite(vm, target)
        val duration = land(vm)
        assertTrue("A heavyweight fight should last multiple surges ($duration ms)", duration >= 6000)
        assertTrue(vm.uiState.value.lineTension < 1f)
        assertEquals(1f, vm.uiState.value.catchProgress, 0f)
    }

    @Test fun smallBluegillLandsBrisklyInActualFightLoop() = vmTest {
        val seed = seedFor(WaterBody.FRESHWATER_CANAL, "bobber_worm") {
            it.hookedFish.species.id == "bluegill" && it.hookedFish.weightOz <= 8
        }
        val vm = game(seed = seed)
        val target = vm.uiState.value.activeShadows.first {
            it.hookedFish.species.id == "bluegill" && it.hookedFish.weightOz <= 8
        }
        bite(vm, target)
        val duration = land(vm)
        assertTrue("Small bluegill should finish briskly ($duration ms)", duration <= 5000)
    }

    @Test fun continuousReelingSnapsHeavyFightAndConsumesOneBait() = vmTest {
        val seed = seedFor(WaterBody.OFFSHORE_REEF_PIER, "rigged_ballyhoo") { it.hookedFish.weightOz >= 640 }
        val vm = game(WaterBody.OFFSHORE_REEF_PIER, "rigged_ballyhoo", seed)
        bite(vm, vm.uiState.value.activeShadows.first { it.hookedFish.weightOz >= 640 })
        vm.onHookTap(); runCurrent(); vm.onReelHoldChanged(true)
        until(15000, "continuous pressure snaps the line") { vm.uiState.value.phase == FishingPhase.IDLE }
        awaitRoom("snap bait debit") { vm.uiState.value.prefs.baitCount("rigged_ballyhoo") == 9 }
        assertTrue(repository.observeAllCatches().first().isEmpty())
        assertFalse(vm.uiState.value.isReelingHeld)
        tick(1000)
        assertEquals(9, prefs.getCurrentPrefs().baitCount("rigged_ballyhoo"))
    }

    @Test fun neverReelingLetsFishEscapeAndConsumesOneBait() = vmTest {
        val vm = game(); bite(vm)
        vm.onHookTap(); runCurrent()
        until(60000, "unattended active fight escapes") { vm.uiState.value.phase == FishingPhase.IDLE }
        awaitRoom("escape bait debit") { vm.uiState.value.prefs.baitCount("bobber_worm") == 9 }
        assertTrue(repository.observeAllCatches().first().isEmpty())
        assertEquals(9, prefs.getCurrentPrefs().baitCount("bobber_worm"))
    }

    @Test fun schedulerStallCannotApplyAnUnboundedFightStep() = vmTest {
        val vm = game(); bite(vm); vm.onHookTap(); runCurrent()
        vm.onReelHoldChanged(true)
        val before = vm.uiState.value
        clockOffsetNanos += 1000_000_000_000L
        tick(33)
        assertEquals(FishingPhase.REELING, vm.uiState.value.phase)
        assertTrue(vm.uiState.value.catchProgress - before.catchProgress in 0f..0.05f)
        assertTrue(vm.uiState.value.lineTension - before.lineTension in 0f..0.05f)
    }
}
