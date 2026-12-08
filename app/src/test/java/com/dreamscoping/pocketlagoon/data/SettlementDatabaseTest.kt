package com.dreamscoping.pocketlagoon.data

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [28])
class SettlementDatabaseTest {
    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var dao: CatchDao
    private lateinit var repository: CatchRepository
    private val fish = FishCatchEntity(speciesId = "bluegill", commonName = "Bluegill", weightOz = 6,
        lengthTenthsIn = 60, rarity = Rarity.COMMON, waterBody = WaterBody.FRESHWATER_CANAL,
        lureId = "bobber_worm", caughtAtEpochMs = 1L, coinValue = 20, keepXpValue = 70,
        xpValue = 105, tokenValue = 2)

    @Before fun setup() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        dao = database.catchDao()
        dao.importWallet(PlayerStateCodec.encode(mutablePreferencesOf(
            intPreferencesKey("coins") to 100, intPreferencesKey("angler_xp") to 0,
            stringSetPreferencesKey("bait_counts") to setOf("bobber_worm:5"))))
        repository = CatchRepository(context, dao, database, widgetRefresher = {})
    }

    @After fun close() { database.close() }

    @Test fun concurrentMixedCaughtActionsHaveOneWinnerAndOneBaitDebit() = runBlocking {
        val winners = listOf(CatchDisposition.SOLD, CatchDisposition.RELEASED, CatchDisposition.LOCKER)
            .map { action -> async(Dispatchers.Default) { repository.settleCatch("cast-1", fish, action, "bobber_worm") } }
            .awaitAll()
        assertEquals(1, winners.count { it })
        val records = dao.observeAllCatches().first()
        assertEquals(1, records.size)
        val prefs = GamePrefsRepository(context, database).getCurrentPrefs()
        assertEquals(4, prefs.baitCount("bobber_worm"))
        when (CatchDisposition.valueOf(records.single().disposition)) {
            CatchDisposition.SOLD -> { assertEquals(120, prefs.coins); assertEquals(70, prefs.anglerXp) }
            CatchDisposition.RELEASED -> { assertEquals(100, prefs.coins); assertEquals(105, prefs.anglerXp) }
            CatchDisposition.LOCKER -> { assertEquals(100, prefs.coins); assertEquals(0, prefs.anglerXp) }
            else -> fail("Unexpected disposition")
        }
        assertNotNull(dao.getSettlement("catch:cast-1"))
    }

    @Test fun pinnedLockerClaimPaysOnceAndResolvesPinOnlyForWinner() = runBlocking {
        val replacement = dao.insertCatch(fish)
        assertTrue(repository.settleCatch("stashed", fish.copy(isPinnedToWidget = true), CatchDisposition.LOCKER))
        val stashed = dao.observeAllCatches().first().single { it.isInLocker }
        assertFalse(repository.claimFromLocker(stashed.id, CatchDisposition.SOLD))
        val results = (1..8).map { async(Dispatchers.Default) {
            repository.claimFromLocker(stashed.id, CatchDisposition.SOLD, replacement, resolvePin = true)
        } }.awaitAll()
        assertEquals(1, results.count { it })
        val prefs = GamePrefsRepository(context, database).getCurrentPrefs()
        assertEquals(120, prefs.coins); assertEquals(70, prefs.anglerXp)
        assertEquals(replacement, dao.getPinnedCatch()?.id)
        assertFalse(repository.claimFromLocker(stashed.id, CatchDisposition.RELEASED, null, true))
        assertEquals(replacement, dao.getPinnedCatch()?.id)
        assertEquals("SOLD", dao.getCatch(stashed.id)?.disposition)
    }

    @Test fun conditionalLockerUpdateReturnsExactlyOneRow() = runBlocking {
        val id = dao.insertCatch(fish.copy(isInLocker = true, disposition = "LOCKER"))
        assertEquals(1, dao.clearLockerFlag(id, "RELEASED"))
        assertEquals(0, dao.clearLockerFlag(id, "SOLD"))
        assertEquals(0, dao.clearLockerFlag(-1))
        assertEquals("RELEASED", dao.getCatch(id)?.disposition)
    }

    @Test fun ledgerWriteFailureRollsBackFishWalletBaitAndPinAndAllowsRetry() = runBlocking {
        val previousPin = dao.insertCatch(fish.copy(isPinnedToWidget = true))
        val before = dao.getWallet()
        database.openHelper.writableDatabase.execSQL("CREATE TRIGGER reject_settlement BEFORE INSERT ON settlement_ledger BEGIN SELECT RAISE(ABORT, 'injected ledger failure'); END")
        try {
            repository.settleCatch("retry", fish.copy(isPinnedToWidget = true), CatchDisposition.SOLD, "bobber_worm")
            fail("Expected failed write")
        } catch (error: android.database.sqlite.SQLiteException) {
            assertTrue(error.message.orEmpty().contains("injected ledger failure"))
        }
        assertEquals(before, dao.getWallet())
        assertEquals(1, dao.observeAllCatches().first().size)
        assertEquals(previousPin, dao.getPinnedCatch()?.id)
        assertNull(dao.getSettlement("catch:retry"))
        database.openHelper.writableDatabase.execSQL("DROP TRIGGER reject_settlement")
        assertTrue(repository.settleCatch("retry", fish.copy(isPinnedToWidget = true), CatchDisposition.SOLD, "bobber_worm"))
        assertFalse(repository.settleCatch("retry", fish, CatchDisposition.RELEASED, "bobber_worm"))
    }

    @Test fun lockerPayoutFailureRollsBackClaimAndPin() = runBlocking {
        val id = dao.insertCatch(fish.copy(isInLocker = true, isPinnedToWidget = true))
        database.openHelper.writableDatabase.execSQL("CREATE TRIGGER reject_claim BEFORE INSERT ON settlement_ledger BEGIN SELECT RAISE(ABORT, 'claim failure'); END")
        try { repository.claimFromLocker(id, CatchDisposition.SOLD, null, true); fail("Expected failure") }
        catch (_: android.database.sqlite.SQLiteException) { }
        assertTrue(dao.getCatch(id)!!.isInLocker)
        assertEquals(id, dao.getPinnedCatch()?.id)
        assertEquals(100, dao.getWallet()!!.coins)
        database.openHelper.writableDatabase.execSQL("DROP TRIGGER reject_claim")
        assertTrue(repository.claimFromLocker(id, CatchDisposition.RELEASED, null, true))
        assertEquals(105, dao.getWallet()!!.anglerXp)
    }

    @Test fun postCommitWidgetFailureDoesNotFailOrDuplicateSettlement() = runBlocking {
        val withFailedWidget = CatchRepository(context, dao, database, widgetRefresher = { error("launcher unavailable") })
        assertTrue(withFailedWidget.settleCatch("widget", fish, CatchDisposition.SOLD))
        assertFalse(withFailedWidget.settleCatch("widget", fish, CatchDisposition.SOLD))
        assertEquals(120, dao.getWallet()!!.coins)
    }

    @Test fun importIsDurableAndDoesNotOverwriteRewardsWithStaleDataStore() = runBlocking {
        withContext(Dispatchers.IO) { database.clearAllTables() }
        val reads = AtomicInteger()
        val legacy = mutablePreferencesOf(intPreferencesKey("coins") to 321,
            intPreferencesKey("angler_xp") to 450,
            stringPreferencesKey("equipped_rod_id") to "coastal_trophy",
            stringSetPreferencesKey("unlocked_rod_ids") to setOf("cane_pole", "coastal_trophy"),
            stringSetPreferencesKey("bait_counts") to setOf("bobber_worm:7"),
            booleanPreferencesKey("vibrations_enabled") to false,
            longPreferencesKey("trap_last_collected_ms") to 987654321L)
        val prefs = GamePrefsRepository(context, database, legacyReader = { reads.incrementAndGet(); legacy }, widgetRefresher = {})
        coroutineScope { (1..8).map { async(Dispatchers.Default) { prefs.ensureRoomState() } }.awaitAll() }
        assertEquals(321, prefs.getCurrentPrefs().coins)
        prefs.awardKeepAndSellRewards(20, 70)
        val restarted = GamePrefsRepository(context, database, legacyReader = { error("Import must not re-run") })
        val result = restarted.getCurrentPrefs()
        assertEquals(341, result.coins); assertEquals(520, result.anglerXp)
        assertEquals(7, result.baitCount("bobber_worm")); assertFalse(result.vibrationsEnabled)
        assertEquals("coastal_trophy", result.equippedRodId)
        assertEquals(987654321L, result.trapLastCollectedMs)
        assertTrue(reads.get() >= 1)
    }

    @Test fun purchaseAndSettlementShareAuthoritativeWallet() = runBlocking {
        val prefs = GamePrefsRepository(context, database, widgetRefresher = {})
        assertTrue(repository.settleCatch("funds", fish, CatchDisposition.SOLD))
        val bait = TackleCatalog.lureById("bobber_worm")
        assertTrue(prefs.buyNaturalBaitPack(bait))
        assertEquals(120 - bait.costCoins, prefs.getCurrentPrefs().coins)
        assertEquals(5 + bait.packSize, prefs.getCurrentPrefs().baitCount(bait.id))
    }

    @Test fun alreadyDebitedBaitStillAllowsIdempotentCatchSettlement() = runBlocking {
        val prefs = GamePrefsRepository(context, database)
        repeat(5) { prefs.consumeNaturalBait("bobber_worm") }
        assertTrue(repository.settleCatch("last-bait", fish, CatchDisposition.SOLD, "bobber_worm"))
        assertFalse(repository.settleCatch("last-bait", fish, CatchDisposition.RELEASED, "bobber_worm"))
        assertEquals(120, prefs.getCurrentPrefs().coins)
        assertEquals(0, prefs.getCurrentPrefs().baitCount("bobber_worm"))
        assertEquals(1, dao.observeAllCatches().first().size)
    }
}
