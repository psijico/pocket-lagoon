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

    @Query("SELECT * FROM fish_catches WHERE isPinnedToWidget = 1 LIMIT 1")
    fun observePinnedCatch(): Flow<FishCatchEntity?>

    @Query("SELECT * FROM fish_catches WHERE isPinnedToWidget = 1 LIMIT 1")
    suspend fun getPinnedCatch(): FishCatchEntity?

    @Query("SELECT COUNT(*) FROM fish_catches WHERE speciesId = :speciesId")
    suspend fun countBySpecies(speciesId: String): Int

    @Query("SELECT MAX(weightOz) FROM fish_catches WHERE speciesId = :speciesId")
    suspend fun getBestWeightOzForSpecies(speciesId: String): Int?

    @Query("UPDATE fish_catches SET isPinnedToWidget = 0 WHERE isPinnedToWidget = 1")
    suspend fun clearAllPinnedFlags()

    @Query("UPDATE fish_catches SET isPinnedToWidget = 1 WHERE id = :catchId")
    suspend fun setPinnedFlag(catchId: Long)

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

    @Transaction
    suspend fun pinCatchToWidget(catchId: Long) {
        if (getCatch(catchId) == null) return
        clearAllPinnedFlags()
        setPinnedFlag(catchId)
    }

    @Transaction
    suspend fun clearLockerAndResolvePin(catchId: Long, replacementPinId: Long?): Int {
        val changed = clearLockerFlag(catchId)
        if (changed == 0) return 0
        clearAllPinnedFlags()
        if (replacementPinId != null) {
            setPinnedFlag(replacementPinId)
        }
        return changed
    }
}
