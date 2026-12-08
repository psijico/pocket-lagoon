package com.dreamscoping.pocketlagoon.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface CatchDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCatch(entity: FishCatchEntity): Long

    @Query("SELECT * FROM fish_catches ORDER BY caughtAtEpochMs DESC")
    fun observeAllCatches(): Flow<List<FishCatchEntity>>

    /** The most recently pinned tank fish. */
    @Query("SELECT * FROM fish_catches WHERE isPinnedToWidget = 1 ORDER BY pinnedAtEpochMs DESC, id DESC LIMIT 1")
    fun observePinnedCatch(): Flow<FishCatchEntity?>

    @Query("SELECT * FROM fish_catches WHERE isPinnedToWidget = 1 ORDER BY pinnedAtEpochMs DESC, id DESC LIMIT 1")
    suspend fun getPinnedCatch(): FishCatchEntity?

    /** Everything in the tank, newest pin first. */
    @Query("SELECT * FROM fish_catches WHERE isPinnedToWidget = 1 ORDER BY pinnedAtEpochMs DESC, id DESC LIMIT :limit")
    suspend fun getPinnedCatches(limit: Int = MAX_TANK_FISH): List<FishCatchEntity>

    @Query("SELECT COUNT(*) FROM fish_catches WHERE speciesId = :speciesId")
    suspend fun countBySpecies(speciesId: String): Int

    @Query("SELECT MAX(weightOz) FROM fish_catches WHERE speciesId = :speciesId")
    suspend fun getBestWeightOzForSpecies(speciesId: String): Int?

    @Query("UPDATE fish_catches SET isPinnedToWidget = 0 WHERE isPinnedToWidget = 1")
    suspend fun clearAllPinnedFlags()

    @Query("UPDATE fish_catches SET isPinnedToWidget = 1, pinnedAtEpochMs = :pinnedAt WHERE id = :catchId")
    suspend fun setPinnedFlag(catchId: Long, pinnedAt: Long = System.currentTimeMillis())

    @Query("UPDATE fish_catches SET isPinnedToWidget = 0 WHERE id = :catchId")
    suspend fun unpinCatch(catchId: Long)

    /** Lets the oldest pins swim out once the tank is over capacity. */
    @Query(
        "UPDATE fish_catches SET isPinnedToWidget = 0 WHERE isPinnedToWidget = 1 AND id NOT IN " +
            "(SELECT id FROM fish_catches WHERE isPinnedToWidget = 1 ORDER BY pinnedAtEpochMs DESC, id DESC LIMIT :keep)"
    )
    suspend fun trimPinned(keep: Int = MAX_TANK_FISH)

    @Query("SELECT * FROM fish_catches WHERE id = :catchId")
    suspend fun getCatch(catchId: Long): FishCatchEntity?

    @Query("UPDATE fish_catches SET isInLocker = 0, disposition = :disposition WHERE id = :catchId AND isInLocker = 1")
    suspend fun clearLockerFlag(catchId: Long, disposition: String = "LEGACY"): Int

    @Query("SELECT * FROM player_wallet WHERE id = 1")
    suspend fun getWallet(): PlayerWalletEntity?

    @Query("SELECT * FROM player_wallet WHERE id = 1")
    fun observeWallet(): Flow<PlayerWalletEntity?>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun importWallet(wallet: PlayerWalletEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveWallet(wallet: PlayerWalletEntity)

    @Query("SELECT * FROM settlement_ledger WHERE operationId = :operationId")
    suspend fun getSettlement(operationId: String): SettlementLedgerEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSettlement(entry: SettlementLedgerEntity)

    /** Adds the catch to the tank (as its newest fish); the oldest leaves if that makes more than [MAX_TANK_FISH]. */
    @Transaction
    suspend fun pinCatchToWidget(catchId: Long) {
        if (getCatch(catchId) == null) return
        setPinnedFlag(catchId)
        trimPinned()
    }

    @Transaction
    suspend fun clearLockerAndResolvePin(catchId: Long, replacementPinId: Long?): Int {
        val changed = clearLockerFlag(catchId)
        if (changed == 0) return 0
        unpinCatch(catchId)
        if (replacementPinId != null) {
            pinCatchToWidget(replacementPinId)
        }
        return changed
    }

    companion object {
        const val MAX_TANK_FISH = 3
    }
}
