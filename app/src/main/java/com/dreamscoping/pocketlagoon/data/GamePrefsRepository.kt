package com.dreamscoping.pocketlagoon.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.glance.appwidget.updateAll
import com.dreamscoping.pocketlagoon.widget.TrophyWidget
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import androidx.room.withTransaction
import androidx.datastore.preferences.core.MutablePreferences
import kotlinx.coroutines.CancellationException
import android.util.Log

private val Context.gamePrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "pocket_lagoon_prefs"
)

data class LureAvailability(
    val isUnlocked: Boolean,
    val isAvailable: Boolean
)

data class TrapCollectionResult(
    val coinsAwarded: Int,
    val baitItem: LureItem,
    val baitQuantity: Int
)

data class GamePrefs(
    val coins: Int = DEFAULT_STARTING_COINS,
    val trophyTokens: Int = 0,
    val anglerXp: Int = 0,
    val equippedRodId: String = TackleCatalog.DEFAULT_ROD_ID,
    val equippedLureId: String = TackleCatalog.DEFAULT_LURE_ID,
    val unlockedRodIds: Set<String> = setOf(TackleCatalog.DEFAULT_ROD_ID),
    val unlockedLureIds: Set<String> = emptySet(),
    val brokenLureIds: Set<String> = emptySet(),
    val baitCounts: Map<String, Int> = mapOf(
        TackleCatalog.EMERGENCY_WORM_ID to TackleCatalog.STARTING_WORM_COUNT
    ),
    val unlockedWidgetThemes: Set<WidgetTheme> = setOf(WidgetTheme.LIVE_TANK),
    val activeSpot: WaterBody = WaterBody.FRESHWATER_CANAL,
    val trapLastCollectedMs: Long = 0L,
    val widgetTheme: WidgetTheme = WidgetTheme.LIVE_TANK,
    val vibrationsEnabled: Boolean = true,
    /** Spots unlocked before progression was slowed down; they stay open regardless of rank. */
    val grandfatheredSpots: Set<WaterBody> = emptySet(),
    val soundEnabled: Boolean = true,
    /** Claimed daily rewards as "yyyy-MM-dd#index" / "yyyy-MM-dd#bonus" (see [DailyGoals]). */
    val dailyClaims: Set<String> = emptySet(),
    val masteryClaims: Set<WaterBody> = emptySet(),
    val unlockedCosmetics: Set<Cosmetic> = Cosmetic.entries.filter { it.isFree }.toSet(),
    val equippedBobber: Cosmetic = Cosmetic.BOBBER_CLASSIC,
    val equippedRodSkin: Cosmetic = Cosmetic.ROD_CEDAR,
    val equippedTankDecor: Cosmetic = Cosmetic.TANK_BARE
) {
    fun equipped(slot: CosmeticSlot): Cosmetic = when (slot) {
        CosmeticSlot.BOBBER -> equippedBobber
        CosmeticSlot.ROD -> equippedRodSkin
        CosmeticSlot.TANK -> equippedTankDecor
    }

    val anglerRank: Int
        get() = computeAnglerRank(anglerXp)

    val xpIntoCurrentRank: Int
        get() = anglerXp.coerceAtLeast(0) - xpToReachRank(anglerRank)

    /** XP between the current rank and the next one; grows as the player climbs. */
    val xpForNextRank: Int
        get() = xpToReachRank(anglerRank + 1) - xpToReachRank(anglerRank)

    val rankProgressFraction: Float
        get() = (xpIntoCurrentRank.toFloat() / xpForNextRank.toFloat()).coerceIn(0f, 1f)

    fun isSpotUnlocked(spot: WaterBody): Boolean = spot in grandfatheredSpots || anglerRank >= spot.requiredRank

    fun baitCount(baitId: String): Int = (baitCounts[baitId] ?: 0).coerceAtLeast(0)

    fun totalBaitCount(): Int = baitCounts.values.sumOf { it.coerceAtLeast(0) }

    fun lureAvailability(lureId: String): LureAvailability {
        val unlocked = lureId in unlockedLureIds
        val available = unlocked && lureId !in brokenLureIds
        return LureAvailability(isUnlocked = unlocked, isAvailable = available)
    }

    fun isTackleUsable(tackle: LureItem): Boolean = if (tackle.isConsumable) {
        baitCount(tackle.id) > 0
    } else {
        lureAvailability(tackle.id).isAvailable
    }

    fun hasAnyAvailableArtificialLure(): Boolean =
        TackleCatalog.artificialLures.any { lureAvailability(it.id).isAvailable }

    fun hasAnyUsableTackle(): Boolean = totalBaitCount() > 0 || hasAnyAvailableArtificialLure()

    /** Emergency free worms unlock whenever player has 0 total bait and 0 unbroken artificial lures. */
    fun canDigForFreeWorms(): Boolean = !hasAnyUsableTackle()

    fun findFirstUsableTackleId(): String? {
        TackleCatalog.naturalBaits.firstOrNull { baitCount(it.id) > 0 }?.let { return it.id }
        TackleCatalog.artificialLures.firstOrNull { lureAvailability(it.id).isAvailable }?.let { return it.id }
        return null
    }

    /** Pure helper: returns updated prefs when an artificial lure snaps off. */
    fun withBrokenArtificialLure(lureId: String): GamePrefs {
        val updatedUnlocked = unlockedLureIds + lureId
        val updatedBroken = brokenLureIds + lureId
        val temp = copy(unlockedLureIds = updatedUnlocked, brokenLureIds = updatedBroken)
        val nextEquipped = if (equippedLureId == lureId) {
            temp.findFirstUsableTackleId() ?: equippedLureId
        } else {
            equippedLureId
        }
        return temp.copy(equippedLureId = nextEquipped)
    }

    /** Pure helper: returns updated prefs when collecting the 3-hour passive Crab Trap / Minnow Bucket. */
    fun withTrapCollected(nowMs: Long, bonusCoins: Int = GamePrefsRepository.TRAP_REWARD_COINS): Pair<GamePrefs, TrapCollectionResult> {
        val (baitItem, qty) = TackleCatalog.trapBaitRewardForRank(anglerRank)
        val nextBaits = baitCounts.toMutableMap()
        nextBaits[baitItem.id] = (nextBaits[baitItem.id] ?: 0) + qty
        val updated = copy(
            coins = coins + bonusCoins,
            baitCounts = nextBaits,
            trapLastCollectedMs = nowMs
        )
        val result = TrapCollectionResult(
            coinsAwarded = bonusCoins,
            baitItem = baitItem,
            baitQuantity = qty
        )
        return updated to result
    }

    fun isTrapFull(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (trapLastCollectedMs <= 0L) return true
        return (nowMs - trapLastCollectedMs) >= GamePrefsRepository.TRAP_DURATION_MS
    }

    fun trapRemainingMs(nowMs: Long = System.currentTimeMillis()): Long {
        if (trapLastCollectedMs <= 0L) return 0L
        return (GamePrefsRepository.TRAP_DURATION_MS - (nowMs - trapLastCollectedMs)).coerceAtLeast(0L)
    }

    companion object {
        const val DEFAULT_STARTING_COINS = 60

        /** Rank 1 -> 2 costs this much; each later rank costs [XP_PER_RANK_GROWTH] more than the last. */
        const val BASE_XP_PER_RANK = 200
        const val XP_PER_RANK_GROWTH = 100

        /** Total XP at which [rank] begins. */
        fun xpToReachRank(rank: Int): Int {
            val steps = (rank - 1).coerceAtLeast(0)
            return BASE_XP_PER_RANK * steps + XP_PER_RANK_GROWTH * steps * (steps - 1) / 2
        }

        fun computeAnglerRank(xp: Int): Int {
            val safeXp = xp.coerceAtLeast(0)
            var rank = 1
            while (xpToReachRank(rank + 1) <= safeXp) rank++
            return rank
        }

        /**
         * Spots a player had opened under the pre-1.3 curve (flat 250 XP per rank, spots at ranks
         * 1/3/5/7/9/12). Recorded once so slower progression never re-locks a spot.
         */
        fun legacyUnlockedSpots(xp: Int): Set<WaterBody> {
            val legacyRank = xp.coerceAtLeast(0) / 250 + 1
            val legacyRequiredRank = mapOf(
                WaterBody.FRESHWATER_CANAL to 1, WaterBody.LILY_PADS_SWAMP to 3, WaterBody.DEEP_RIVER_SPRINGS to 5,
                WaterBody.BRACKISH_ESTUARY to 7, WaterBody.GRASS_FLATS to 9, WaterBody.OFFSHORE_REEF_PIER to 12
            )
            return WaterBody.entries.filter { legacyRank >= (legacyRequiredRank[it] ?: Int.MAX_VALUE) }.toSet()
        }
    }
}

class GamePrefsRepository(
    context: Context,
    private val database: AppDatabase = AppDatabase.getInstance(context),
    private val legacyReader: suspend () -> Preferences = { context.applicationContext.gamePrefsDataStore.data.first() },
    private val widgetRefresher: (suspend () -> Unit)? = null
) {
    private val appContext = context.applicationContext

    private val dao = database.catchDao()

    val prefsFlow: Flow<GamePrefs> = flow {
        ensureRoomState()
        ensureSpotGrandfathering()
        emitAll(dao.observeWallet().filterNotNull().map { mapPreferences(PlayerStateCodec.decode(it)) })
    }

    /** Insert-ignore makes concurrent startup/import and crash/retry safe. */
    internal suspend fun ensureRoomState() {
        if (dao.getWallet() != null) return
        val legacy = PlayerStateCodec.encode(legacyReader())
        database.withTransaction { dao.importWallet(legacy) }
    }

    /** One-time snapshot of spots earned under the old XP curve, taken before any new XP lands. */
    internal suspend fun ensureSpotGrandfathering() {
        val wallet = dao.getWallet() ?: return
        if (PlayerStateCodec.decode(wallet)[KEY_GRANDFATHERED_SPOTS] != null) return
        editPrefs { prefs ->
            if (prefs[KEY_GRANDFATHERED_SPOTS] == null) {
                prefs[KEY_GRANDFATHERED_SPOTS] =
                    GamePrefs.legacyUnlockedSpots(prefs[KEY_ANGLER_XP] ?: 0).mapTo(HashSet()) { it.name }
            }
        }
    }

    private suspend fun editPrefs(transform: (MutablePreferences) -> Unit) {
        ensureRoomState()
        database.withTransaction {
            val prefs = PlayerStateCodec.decode(checkNotNull(dao.getWallet()))
            transform(prefs)
            dao.saveWallet(PlayerStateCodec.encode(prefs))
        }
    }

    internal suspend fun refreshWidget() {
        try {
            if (widgetRefresher != null) widgetRefresher.invoke() else TrophyWidget().updateAll(appContext)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w("PocketLagoon", "Widget refresh failed after committed player-state update", error)
        }
    }

    internal fun applySettlement(wallet: PlayerWalletEntity, fish: FishCatchEntity,
                                 disposition: CatchDisposition, baitId: String?): PlayerWalletEntity {
        val prefs = PlayerStateCodec.decode(wallet)
        val current = mapPreferences(prefs)
        val next = SettlementRules.apply(current, fish, disposition, baitId)
        prefs[KEY_COINS] = next.coins
        prefs[KEY_ANGLER_XP] = next.anglerXp
        prefs[KEY_TROPHY_TOKENS] = next.trophyTokens
        prefs[KEY_BAIT_COUNTS] = encodeBaitCounts(next.baitCounts)
        prefs[KEY_EQUIPPED_LURE] = next.equippedLureId
        return PlayerStateCodec.encode(prefs)
    }

    suspend fun getCurrentPrefs(): GamePrefs = prefsFlow.first()

    suspend fun awardKeepAndSellRewards(coinsDelta: Int, xpDelta: Int) {
        editPrefs { prefs ->
            val currentCoins = prefs[KEY_COINS] ?: GamePrefs.DEFAULT_STARTING_COINS
            val currentXp = prefs[KEY_ANGLER_XP] ?: 0
            prefs[KEY_COINS] = (currentCoins + coinsDelta).coerceAtLeast(0)
            prefs[KEY_ANGLER_XP] = (currentXp + xpDelta).coerceAtLeast(0)
        }
    }

    suspend fun awardCatchAndReleaseRewards(tokensDelta: Int, xpDelta: Int) {
        editPrefs { prefs ->
            val currentTokens = prefs[KEY_TROPHY_TOKENS] ?: 0
            val currentXp = prefs[KEY_ANGLER_XP] ?: 0
            prefs[KEY_TROPHY_TOKENS] = (currentTokens + tokensDelta).coerceAtLeast(0)
            prefs[KEY_ANGLER_XP] = (currentXp + xpDelta).coerceAtLeast(0)
        }
    }

    suspend fun equipRod(rodId: String) {
        editPrefs { prefs ->
            val unlocked = (prefs[KEY_UNLOCKED_RODS] ?: setOf(TackleCatalog.DEFAULT_ROD_ID)) +
                TackleCatalog.DEFAULT_ROD_ID
            if (rodId in unlocked) {
                prefs[KEY_EQUIPPED_ROD] = rodId
            }
        }
    }

    suspend fun unlockAndEquipRod(rodId: String, costCoins: Int): Boolean {
        var success = false
        editPrefs { prefs ->
            val currentCoins = prefs[KEY_COINS] ?: GamePrefs.DEFAULT_STARTING_COINS
            val unlocked = (prefs[KEY_UNLOCKED_RODS] ?: setOf(TackleCatalog.DEFAULT_ROD_ID)) +
                TackleCatalog.DEFAULT_ROD_ID
            if (rodId in unlocked) {
                prefs[KEY_EQUIPPED_ROD] = rodId
                success = true
            } else if (currentCoins >= costCoins) {
                prefs[KEY_COINS] = currentCoins - costCoins
                prefs[KEY_UNLOCKED_RODS] = unlocked + rodId
                prefs[KEY_EQUIPPED_ROD] = rodId
                success = true
            }
        }
        return success
    }

    suspend fun equipTackle(tackle: LureItem): Boolean {
        var equipped = false
        editPrefs { prefs ->
            val mapped = mapPreferences(prefs)
            if (mapped.isTackleUsable(tackle)) {
                prefs[KEY_EQUIPPED_LURE] = tackle.id
                equipped = true
            }
        }
        return equipped
    }

    suspend fun buyNaturalBaitPack(bait: LureItem): Boolean {
        if (!bait.isConsumable) return false
        var purchased = false
        editPrefs { prefs ->
            val currentCoins = prefs[KEY_COINS] ?: GamePrefs.DEFAULT_STARTING_COINS
            if (currentCoins >= bait.costCoins) {
                val counts = decodeBaitCounts(prefs[KEY_BAIT_COUNTS]).toMutableMap()
                counts[bait.id] = (counts[bait.id] ?: 0) + bait.packSize
                prefs[KEY_COINS] = currentCoins - bait.costCoins
                prefs[KEY_BAIT_COUNTS] = encodeBaitCounts(counts)
                prefs[KEY_EQUIPPED_LURE] = bait.id
                purchased = true
            }
        }
        return purchased
    }

    suspend fun consumeNaturalBait(baitId: String): String? {
        var switchedToId: String? = null
        editPrefs { prefs ->
            val counts = decodeBaitCounts(prefs[KEY_BAIT_COUNTS]).toMutableMap()
            val prev = (counts[baitId] ?: 0).coerceAtLeast(0)
            if (prev > 0) {
                val next = prev - 1
                counts[baitId] = next
                prefs[KEY_BAIT_COUNTS] = encodeBaitCounts(counts)
                if (next == 0 && (prefs[KEY_EQUIPPED_LURE] ?: TackleCatalog.DEFAULT_LURE_ID) == baitId) {
                    val temp = mapPreferences(prefs).copy(baitCounts = counts)
                    val fallback = temp.findFirstUsableTackleId()
                    if (fallback != null && fallback != baitId) {
                        prefs[KEY_EQUIPPED_LURE] = fallback
                        switchedToId = fallback
                    }
                }
            }
        }
        return switchedToId
    }

    suspend fun digForFreeWorms(): Boolean {
        var granted = false
        editPrefs { prefs ->
            val mapped = mapPreferences(prefs)
            if (mapped.canDigForFreeWorms()) {
                val counts = mapped.baitCounts.toMutableMap()
                counts[TackleCatalog.EMERGENCY_WORM_ID] =
                    (counts[TackleCatalog.EMERGENCY_WORM_ID] ?: 0) + TackleCatalog.EMERGENCY_WORM_GRANT
                prefs[KEY_BAIT_COUNTS] = encodeBaitCounts(counts)
                prefs[KEY_EQUIPPED_LURE] = TackleCatalog.EMERGENCY_WORM_ID
                granted = true
            }
        }
        return granted
    }

    suspend fun unlockAndEquipArtificialLure(lure: LureItem): Boolean {
        if (lure.isConsumable) return false
        var success = false
        editPrefs { prefs ->
            val currentCoins = prefs[KEY_COINS] ?: GamePrefs.DEFAULT_STARTING_COINS
            val unlocked = prefs[KEY_UNLOCKED_LURES] ?: emptySet()
            val broken = prefs[KEY_BROKEN_LURES] ?: emptySet()
            when {
                lure.id in unlocked && lure.id !in broken -> {
                    prefs[KEY_EQUIPPED_LURE] = lure.id
                    success = true
                }

                lure.id !in unlocked && currentCoins >= lure.costCoins -> {
                    prefs[KEY_COINS] = currentCoins - lure.costCoins
                    prefs[KEY_UNLOCKED_LURES] = unlocked + lure.id
                    prefs[KEY_EQUIPPED_LURE] = lure.id
                    success = true
                }
            }
        }
        return success
    }

    suspend fun replaceBrokenLure(lure: LureItem): Boolean {
        if (lure.isConsumable) return false
        var replaced = false
        editPrefs { prefs ->
            val currentCoins = prefs[KEY_COINS] ?: GamePrefs.DEFAULT_STARTING_COINS
            val unlocked = prefs[KEY_UNLOCKED_LURES] ?: emptySet()
            val broken = prefs[KEY_BROKEN_LURES] ?: emptySet()
            if (lure.id in unlocked && lure.id in broken && currentCoins >= lure.replacementCost) {
                prefs[KEY_COINS] = currentCoins - lure.replacementCost
                prefs[KEY_BROKEN_LURES] = broken - lure.id
                prefs[KEY_EQUIPPED_LURE] = lure.id
                replaced = true
            }
        }
        return replaced
    }

    suspend fun markArtificialLureBroken(lureId: String): String? {
        var autoSwitchedTo: String? = null
        editPrefs { prefs ->
            val current = mapPreferences(prefs)
            val updated = current.withBrokenArtificialLure(lureId)
            prefs[KEY_UNLOCKED_LURES] = updated.unlockedLureIds
            prefs[KEY_BROKEN_LURES] = updated.brokenLureIds
            prefs[KEY_EQUIPPED_LURE] = updated.equippedLureId
            if (updated.equippedLureId != lureId) {
                autoSwitchedTo = updated.equippedLureId
            }
        }
        return autoSwitchedTo
    }

    suspend fun setActiveSpot(spot: WaterBody): Boolean {
        var changed = false
        editPrefs { prefs ->
            if (mapPreferences(prefs).isSpotUnlocked(spot)) {
                prefs[KEY_ACTIVE_SPOT] = spot.name
                changed = true
            }
        }
        return changed
    }

    suspend fun unlockOrEquipWidgetTheme(theme: WidgetTheme): Boolean {
        var success = false
        editPrefs { prefs ->
            val unlockedNames = (prefs[KEY_UNLOCKED_WIDGET_THEMES] ?: setOf(WidgetTheme.LIVE_TANK.name)) +
                WidgetTheme.LIVE_TANK.name
            val currentTokens = prefs[KEY_TROPHY_TOKENS] ?: 0
            if (theme.name in unlockedNames) {
                prefs[KEY_WIDGET_THEME] = theme.name
                success = true
            } else if (currentTokens >= theme.tokenCost) {
                prefs[KEY_TROPHY_TOKENS] = currentTokens - theme.tokenCost
                prefs[KEY_UNLOCKED_WIDGET_THEMES] = unlockedNames + theme.name
                prefs[KEY_WIDGET_THEME] = theme.name
                success = true
            }
        }
        if (success) {
            refreshWidget()
        }
        return success
    }

    suspend fun collectPassiveTrap(
        nowMs: Long = System.currentTimeMillis(),
        bonusCoins: Int = TRAP_REWARD_COINS
    ): TrapCollectionResult? {
        var result: TrapCollectionResult? = null
        editPrefs { prefs ->
            val mapped = mapPreferences(prefs)
            if (mapped.isTrapFull(nowMs)) {
                val (updated, reward) = mapped.withTrapCollected(nowMs, bonusCoins)
                prefs[KEY_COINS] = updated.coins
                prefs[KEY_BAIT_COUNTS] = encodeBaitCounts(updated.baitCounts)
                prefs[KEY_TRAP_LAST_COLLECTED_MS] = updated.trapLastCollectedMs
                if (!mapped.isTackleUsable(TackleCatalog.lureById(mapped.equippedLureId))) {
                    prefs[KEY_EQUIPPED_LURE] = reward.baitItem.id
                }
                result = reward
            }
        }
        if (result != null) {
            refreshWidget()
        }
        return result
    }

    internal fun mapPreferences(prefs: Preferences): GamePrefs {
        val anglerXp = (prefs[KEY_ANGLER_XP] ?: 0).coerceAtLeast(0)
        val anglerRank = GamePrefs.computeAnglerRank(anglerXp)

        val grandfatheredSpots = prefs[KEY_GRANDFATHERED_SPOTS].orEmpty()
            .mapNotNull { name -> WaterBody.entries.firstOrNull { it.name == name } }
            .toSet()
        val storedSpot = WaterBody.fromStoredName(prefs[KEY_ACTIVE_SPOT])
        val activeSpot = if (anglerRank >= storedSpot.requiredRank || storedSpot in grandfatheredSpots) {
            storedSpot
        } else {
            WaterBody.FRESHWATER_CANAL
        }

        val unlockedThemes = ((prefs[KEY_UNLOCKED_WIDGET_THEMES] ?: setOf(WidgetTheme.LIVE_TANK.name)) +
            WidgetTheme.LIVE_TANK.name)
            .mapNotNull { runCatching { WidgetTheme.valueOf(it) }.getOrNull() }
            .toSet()
            .ifEmpty { setOf(WidgetTheme.LIVE_TANK) }

        val storedTheme = prefs[KEY_WIDGET_THEME]
            ?.let { runCatching { WidgetTheme.valueOf(it) }.getOrNull() }
            ?: WidgetTheme.LIVE_TANK
        val widgetTheme = if (storedTheme in unlockedThemes) storedTheme else WidgetTheme.LIVE_TANK

        val unlockedRods = (prefs[KEY_UNLOCKED_RODS] ?: setOf(TackleCatalog.DEFAULT_ROD_ID)) +
            TackleCatalog.DEFAULT_ROD_ID
        val artificialIds = TackleCatalog.artificialLures.map { it.id }.toSet()
        val unlockedLures = (prefs[KEY_UNLOCKED_LURES] ?: emptySet()).filter { it in artificialIds }.toSet()
        val brokenLures = (prefs[KEY_BROKEN_LURES] ?: emptySet()).filter { it in unlockedLures }.toSet()

        val baitCounts = decodeBaitCounts(prefs[KEY_BAIT_COUNTS])
        val equippedLure = prefs[KEY_EQUIPPED_LURE] ?: TackleCatalog.DEFAULT_LURE_ID

        return GamePrefs(
            coins = prefs[KEY_COINS] ?: GamePrefs.DEFAULT_STARTING_COINS,
            trophyTokens = (prefs[KEY_TROPHY_TOKENS] ?: 0).coerceAtLeast(0),
            anglerXp = anglerXp,
            equippedRodId = prefs[KEY_EQUIPPED_ROD] ?: TackleCatalog.DEFAULT_ROD_ID,
            equippedLureId = equippedLure,
            unlockedRodIds = unlockedRods,
            unlockedLureIds = unlockedLures,
            brokenLureIds = brokenLures,
            baitCounts = baitCounts,
            unlockedWidgetThemes = unlockedThemes,
            activeSpot = activeSpot,
            trapLastCollectedMs = prefs[KEY_TRAP_LAST_COLLECTED_MS] ?: 0L,
            widgetTheme = widgetTheme,
            vibrationsEnabled = prefs[KEY_VIBRATIONS_ENABLED] ?: true,
            grandfatheredSpots = grandfatheredSpots,
            soundEnabled = prefs[KEY_SOUND_ENABLED] ?: true,
            dailyClaims = prefs[KEY_DAILY_CLAIMS].orEmpty(),
            masteryClaims = prefs[KEY_MASTERY_CLAIMS].orEmpty()
                .mapNotNull { name -> WaterBody.entries.firstOrNull { it.name == name } }
                .toSet(),
            unlockedCosmetics = Cosmetic.entries.filter { it.isFree || it.name in prefs[KEY_UNLOCKED_COSMETICS].orEmpty() }.toSet(),
            equippedBobber = equippedCosmetic(prefs, CosmeticSlot.BOBBER),
            equippedRodSkin = equippedCosmetic(prefs, CosmeticSlot.ROD),
            equippedTankDecor = equippedCosmetic(prefs, CosmeticSlot.TANK)
        )
    }

    /** Falls back to the slot's free item if the stored one isn't owned. */
    private fun equippedCosmetic(prefs: Preferences, slot: CosmeticSlot): Cosmetic {
        val stored = Cosmetic.fromStoredName(prefs[cosmeticKey(slot)], slot)
        val owned = stored.isFree || stored.name in prefs[KEY_UNLOCKED_COSMETICS].orEmpty()
        return if (owned) stored else Cosmetic.defaultFor(slot)
    }

    suspend fun setVibrationsEnabled(enabled: Boolean) {
        editPrefs { prefs ->
            prefs[KEY_VIBRATIONS_ENABLED] = enabled
        }
    }

    suspend fun setSoundEnabled(enabled: Boolean) {
        editPrefs { prefs ->
            prefs[KEY_SOUND_ENABLED] = enabled
        }
    }

    /**
     * Pays a daily-goal or daily-bonus reward once per [claimKey]. Returns false if it was already
     * claimed (double taps, retries), in which case nothing is paid.
     */
    suspend fun claimDailyReward(claimKey: String, coins: Int, tokens: Int, today: java.time.LocalDate): Boolean {
        var paid = false
        editPrefs { prefs ->
            val claims = prefs[KEY_DAILY_CLAIMS].orEmpty()
            if (claimKey !in claims) {
                prefs[KEY_DAILY_CLAIMS] = DailyGoals.pruneClaims(claims + claimKey, today)
                prefs[KEY_COINS] = (prefs[KEY_COINS] ?: GamePrefs.DEFAULT_STARTING_COINS) + coins
                prefs[KEY_TROPHY_TOKENS] = (prefs[KEY_TROPHY_TOKENS] ?: 0) + tokens
                paid = true
            }
        }
        return paid
    }

    /** One-time mastery reward for [spot]; false if already claimed. */
    suspend fun claimSpotMastery(spot: WaterBody, coins: Int, tokens: Int): Boolean {
        var paid = false
        editPrefs { prefs ->
            val claims = prefs[KEY_MASTERY_CLAIMS].orEmpty()
            if (spot.name !in claims) {
                prefs[KEY_MASTERY_CLAIMS] = claims + spot.name
                prefs[KEY_COINS] = (prefs[KEY_COINS] ?: GamePrefs.DEFAULT_STARTING_COINS) + coins
                prefs[KEY_TROPHY_TOKENS] = (prefs[KEY_TROPHY_TOKENS] ?: 0) + tokens
                paid = true
            }
        }
        return paid
    }

    /** Equips an owned cosmetic, or buys it with tokens first. */
    suspend fun unlockOrEquipCosmetic(item: Cosmetic): Boolean {
        var success = false
        editPrefs { prefs ->
            val owned = prefs[KEY_UNLOCKED_COSMETICS].orEmpty()
            val tokens = prefs[KEY_TROPHY_TOKENS] ?: 0
            when {
                item.isFree || item.name in owned -> success = true
                tokens >= item.tokenCost -> {
                    prefs[KEY_TROPHY_TOKENS] = tokens - item.tokenCost
                    prefs[KEY_UNLOCKED_COSMETICS] = owned + item.name
                    success = true
                }
            }
            if (success) prefs[cosmeticKey(item.slot)] = item.name
        }
        if (success && item.slot == CosmeticSlot.TANK) refreshWidget()
        return success
    }

    private fun decodeBaitCounts(raw: Set<String>?): Map<String, Int> {
        if (raw == null) {
            return mapOf(TackleCatalog.EMERGENCY_WORM_ID to TackleCatalog.STARTING_WORM_COUNT)
        }
        val map = LinkedHashMap<String, Int>()
        raw.forEach { entry ->
            val parts = entry.split(":")
            if (parts.size == 2) {
                val count = parts[1].toIntOrNull()?.coerceAtLeast(0) ?: 0
                map[parts[0]] = count
            }
        }
        return map
    }

    private fun encodeBaitCounts(counts: Map<String, Int>): Set<String> =
        counts.entries.map { (id, qty) -> "$id:${qty.coerceAtLeast(0)}" }.toSet()

    companion object {
        const val TRAP_DURATION_MS = 3L * 60L * 60L * 1000L // 3 hours
        const val TRAP_REWARD_COINS = 45

        private val KEY_COINS = intPreferencesKey("coins")
        private val KEY_TROPHY_TOKENS = intPreferencesKey("trophy_tokens")
        private val KEY_ANGLER_XP = intPreferencesKey("angler_xp")
        private val KEY_EQUIPPED_ROD = stringPreferencesKey("equipped_rod_id")
        private val KEY_EQUIPPED_LURE = stringPreferencesKey("equipped_lure_id")
        private val KEY_UNLOCKED_RODS = stringSetPreferencesKey("unlocked_rod_ids")
        private val KEY_UNLOCKED_LURES = stringSetPreferencesKey("unlocked_lure_ids")
        private val KEY_BROKEN_LURES = stringSetPreferencesKey("broken_lure_ids")
        private val KEY_BAIT_COUNTS = stringSetPreferencesKey("bait_counts")
        private val KEY_UNLOCKED_WIDGET_THEMES = stringSetPreferencesKey("unlocked_widget_themes")
        private val KEY_ACTIVE_SPOT = stringPreferencesKey("active_spot")
        private val KEY_TRAP_LAST_COLLECTED_MS = longPreferencesKey("trap_last_collected_ms")
        private val KEY_WIDGET_THEME = stringPreferencesKey("widget_theme")
        private val KEY_VIBRATIONS_ENABLED = booleanPreferencesKey("vibrations_enabled")
        private val KEY_GRANDFATHERED_SPOTS = stringSetPreferencesKey("grandfathered_spots")
        private val KEY_SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        private val KEY_DAILY_CLAIMS = stringSetPreferencesKey("daily_claims")
        private val KEY_MASTERY_CLAIMS = stringSetPreferencesKey("mastery_claims")
        private val KEY_UNLOCKED_COSMETICS = stringSetPreferencesKey("unlocked_cosmetics")
        private val KEY_EQUIPPED_BOBBER = stringPreferencesKey("equipped_bobber")
        private val KEY_EQUIPPED_ROD_SKIN = stringPreferencesKey("equipped_rod_skin")
        private val KEY_EQUIPPED_TANK_DECOR = stringPreferencesKey("equipped_tank_decor")

        private fun cosmeticKey(slot: CosmeticSlot) = when (slot) {
            CosmeticSlot.BOBBER -> KEY_EQUIPPED_BOBBER
            CosmeticSlot.ROD -> KEY_EQUIPPED_ROD_SKIN
            CosmeticSlot.TANK -> KEY_EQUIPPED_TANK_DECOR
        }
    }
}
