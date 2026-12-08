package com.dreamscoping.pocketlagoon.data

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

/** Daily goals, spot mastery and token-shop purchases pay exactly once and persist. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [28])
class RewardsRepositoryTest {
    private lateinit var database: AppDatabase
    private lateinit var prefs: GamePrefsRepository
    private val today = LocalDate.of(2026, 12, 8)

    @Before fun setup() {
        val asset = listOf(File("src/main/assets/species_catalog.json"), File("app/src/main/assets/species_catalog.json"))
            .first { it.exists() }
        asset.inputStream().use { SpeciesCatalog.loadFromStream(it) }
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        prefs = GamePrefsRepository(context, database, widgetRefresher = {})
        runBlocking {
            database.catchDao().importWallet(PlayerStateCodec.encode(mutablePreferencesOf(
                intPreferencesKey("coins") to 100, intPreferencesKey("trophy_tokens") to 6
            )))
        }
    }

    @After fun cleanup() = database.close()

    @Test fun dailyRewardPaysOncePerKey() = runBlocking {
        val key = DailyGoals.goalClaimKey(today, 0)
        assertTrue(prefs.claimDailyReward(key, coins = 40, tokens = 0, today = today))
        assertFalse(prefs.claimDailyReward(key, coins = 40, tokens = 0, today = today))
        assertTrue(prefs.claimDailyReward(DailyGoals.bonusClaimKey(today), coins = 0, tokens = 2, today = today))
        val state = prefs.getCurrentPrefs()
        assertEquals(140, state.coins)
        assertEquals(8, state.trophyTokens)
        assertEquals(setOf(key, DailyGoals.bonusClaimKey(today)), state.dailyClaims)
    }

    @Test fun masteryPaysOncePerSpot() = runBlocking {
        assertTrue(prefs.claimSpotMastery(WaterBody.LILY_PADS_SWAMP, coins = 250, tokens = 2))
        assertFalse(prefs.claimSpotMastery(WaterBody.LILY_PADS_SWAMP, coins = 250, tokens = 2))
        val state = prefs.getCurrentPrefs()
        assertEquals(350, state.coins)
        assertEquals(setOf(WaterBody.LILY_PADS_SWAMP), state.masteryClaims)
    }

    @Test fun cosmeticsCostTokensOnceThenEquipFreely() = runBlocking {
        assertFalse("8 tokens needed, 6 owned", prefs.unlockOrEquipCosmetic(Cosmetic.BOBBER_GOLD))
        assertTrue(prefs.unlockOrEquipCosmetic(Cosmetic.BOBBER_NEON))
        var state = prefs.getCurrentPrefs()
        assertEquals(1, state.trophyTokens)
        assertEquals(Cosmetic.BOBBER_NEON, state.equippedBobber)

        assertTrue(prefs.unlockOrEquipCosmetic(Cosmetic.BOBBER_CLASSIC))
        assertTrue("owned items re-equip without paying", prefs.unlockOrEquipCosmetic(Cosmetic.BOBBER_NEON))
        state = prefs.getCurrentPrefs()
        assertEquals(1, state.trophyTokens)
        assertEquals(Cosmetic.BOBBER_NEON, state.equippedBobber)
        assertEquals(Cosmetic.ROD_CEDAR, state.equippedRodSkin)
        assertTrue(Cosmetic.BOBBER_NEON in state.unlockedCosmetics)
    }

    @Test fun tankHoldsTheThreeNewestPinsAndUnpinsIndividually() = runBlocking {
        val dao = database.catchDao()
        val ids = (1..4).map {
            dao.insertCatch(FishCatchEntity(
                speciesId = "bluegill", commonName = "Bluegill", weightOz = it, lengthTenthsIn = 1, rarity = Rarity.COMMON,
                waterBody = WaterBody.FRESHWATER_CANAL, lureId = "bobber_worm", caughtAtEpochMs = 0L
            ))
        }
        ids.forEachIndexed { n, id -> dao.setPinnedFlag(id, pinnedAt = 1000L + n); dao.trimPinned() }
        assertEquals(ids.drop(1).reversed(), dao.getPinnedCatches().map { it.id })
        assertEquals(ids.last(), dao.getPinnedCatch()?.id)

        // Re-pinning an old fish brings it to the front and pushes out the oldest
        dao.pinCatchToWidget(ids.first())
        assertEquals(ids.first(), dao.getPinnedCatch()?.id)
        assertEquals(3, dao.getPinnedCatches().size)
        assertFalse(ids[1] in dao.getPinnedCatches().map { it.id })

        dao.unpinCatch(ids.first())
        assertEquals(listOf(ids[3], ids[2]), dao.getPinnedCatches().map { it.id })
    }

    @Test fun masteryNeedsEverySpeciesCaughtAtThatSpot() {
        val spot = WaterBody.FRESHWATER_CANAL
        val native = SpeciesCatalog.forWaterBody(spot)
        fun catchOf(speciesId: String, at: WaterBody) = FishCatchEntity(
            speciesId = speciesId, commonName = speciesId, weightOz = 1, lengthTenthsIn = 1, rarity = Rarity.COMMON,
            waterBody = at, lureId = "bobber_worm", caughtAtEpochMs = 0L
        )
        val allButOne = native.drop(1).map { catchOf(it.id, spot) } + catchOf(native.first().id, WaterBody.LILY_PADS_SWAMP)
        assertFalse(SpotMastery.status(spot, allButOne, emptySet()).isMastered)
        val all = allButOne + catchOf(native.first().id, spot)
        val status = SpotMastery.status(spot, all, emptySet())
        assertTrue(status.isMastered && status.canClaim)
        assertFalse(SpotMastery.status(spot, all, setOf(spot)).canClaim)
    }
}
