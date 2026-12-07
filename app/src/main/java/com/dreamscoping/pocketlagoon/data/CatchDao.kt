package com.dreamscoping.pocketlagoon.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface CatchDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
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

    @Query("UPDATE fish_catches SET isInLocker = 0 WHERE id = :catchId")
    suspend fun clearLockerFlag(catchId: Long)

    @Transaction
    suspend fun pinCatchToWidget(catchId: Long) {
        clearAllPinnedFlags()
        setPinnedFlag(catchId)
    }

    @Transaction
    suspend fun clearLockerAndResolvePin(catchId: Long, replacementPinId: Long?) {
        clearLockerFlag(catchId)
        clearAllPinnedFlags()
        if (replacementPinId != null) {
            setPinnedFlag(replacementPinId)
        }
    }
}
