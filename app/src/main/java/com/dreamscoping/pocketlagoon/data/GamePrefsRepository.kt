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
    val vibrationsEnabled: Boolean = true
) {
    val anglerRank: Int
        get() = computeAnglerRank(anglerXp)

    val xpIntoCurrentRank: Int
        get() = anglerXp.coerceAtLeast(0) % XP_PER_RANK

    val rankProgressFraction: Float
        get() = (xpIntoCurrentRank.toFloat() / XP_PER_RANK.toFloat()).coerceIn(0f, 1f)

    fun isSpotUnlocked(spot: WaterBody): Boolean = anglerRank >= spot.requiredRank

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
        const val XP_PER_RANK = 250

        fun computeAnglerRank(xp: Int): Int = (xp.coerceAtLeast(0) / XP_PER_RANK) + 1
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
        emitAll(dao.observeWallet().filterNotNull().map { mapPreferences(PlayerStateCodec.decode(it)) })
    }

    /** Insert-ignore makes concurrent startup/import and crash/retry safe. */
    internal suspend fun ensureRoomState() {
        if (dao.getWallet() != null) return
        val legacy = PlayerStateCodec.encode(legacyReader())
        database.withTransaction { dao.importWallet(legacy) }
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
            val rank = GamePrefs.computeAnglerRank(prefs[KEY_ANGLER_XP] ?: 0)
            if (rank >= spot.requiredRank) {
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

        val storedSpot = WaterBody.fromStoredName(prefs[KEY_ACTIVE_SPOT])
        val activeSpot = if (anglerRank >= storedSpot.requiredRank) {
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
            vibrationsEnabled = prefs[KEY_VIBRATIONS_ENABLED] ?: true
        )
    }

    suspend fun setVibrationsEnabled(enabled: Boolean) {
        editPrefs { prefs ->
            prefs[KEY_VIBRATIONS_ENABLED] = enabled
        }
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
    }
}
