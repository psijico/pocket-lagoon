package com.dreamscoping.pocketlagoon.data

import android.content.Context
import androidx.glance.appwidget.updateAll
import com.dreamscoping.pocketlagoon.widget.TrophyWidget
import kotlinx.coroutines.flow.Flow

class CatchRepository(
    context: Context,
    private val catchDao: CatchDao
) {
    private val appContext = context.applicationContext

    fun observeAllCatches(): Flow<List<FishCatchEntity>> = catchDao.observeAllCatches()

    fun observePinnedCatch(): Flow<FishCatchEntity?> = catchDao.observePinnedCatch()

    suspend fun countBySpecies(speciesId: String): Int = catchDao.countBySpecies(speciesId)

    suspend fun getBestWeightOzForSpecies(speciesId: String): Int? =
        catchDao.getBestWeightOzForSpecies(speciesId)

    suspend fun recordCatch(entity: FishCatchEntity): Long = catchDao.insertCatch(entity)

    suspend fun pinCatchToWidget(catchId: Long) {
        catchDao.pinCatchToWidget(catchId)
        TrophyWidget().updateAll(appContext)
    }

    suspend fun recordAndPinCatch(entity: FishCatchEntity): Long {
        val insertedId = catchDao.insertCatch(entity.copy(isPinnedToWidget = false))
        catchDao.pinCatchToWidget(insertedId)
        TrophyWidget().updateAll(appContext)
        return insertedId
    }

    suspend fun clearLockerFlag(catchId: Long) {
        catchDao.clearLockerFlag(catchId)
    }

    suspend fun clearLockerAndResolvePin(catchId: Long, replacementPinId: Long?) {
        catchDao.clearLockerAndResolvePin(catchId, replacementPinId)
        TrophyWidget().updateAll(appContext)
    }
}
