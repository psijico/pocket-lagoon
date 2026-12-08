package com.dreamscoping.pocketlagoon.data

import android.content.Context
import androidx.glance.appwidget.updateAll
import com.dreamscoping.pocketlagoon.widget.TrophyWidget
import kotlinx.coroutines.flow.Flow
import androidx.room.withTransaction
import kotlinx.coroutines.CancellationException
import android.util.Log

class CatchRepository(
    context: Context,
    private val catchDao: CatchDao,
    private val database: AppDatabase = AppDatabase.getInstance(context),
    private val widgetRefresher: (suspend () -> Unit)? = null
) {
    private val appContext = context.applicationContext
    private val prefsRepository = GamePrefsRepository(context, database)

    /** operationId is stable for a caught fish, even when the user retries with another action. */
    suspend fun settleCatch(
        operationId: String,
        entity: FishCatchEntity,
        disposition: CatchDisposition,
        baitId: String? = null
    ): Boolean {
        require(operationId.isNotBlank())
        require(disposition != CatchDisposition.LEGACY)
        require(entity.id == 0L) { "A new catch must not overwrite an existing row" }
        prefsRepository.ensureRoomState()
        val committed = database.withTransaction {
            val key = "catch:$operationId"
            if (catchDao.getSettlement(key) != null) return@withTransaction false
            val wallet = checkNotNull(catchDao.getWallet())
            val nextWallet = prefsRepository.applySettlement(wallet, entity, disposition, baitId)
            val id = catchDao.insertCatch(entity.copy(isPinnedToWidget = false,
                isInLocker = disposition == CatchDisposition.LOCKER, disposition = disposition.name))
            if (entity.isPinnedToWidget) catchDao.pinCatchToWidget(id)
            catchDao.saveWallet(nextWallet)
            catchDao.insertSettlement(SettlementLedgerEntity(key, id, disposition.name, System.currentTimeMillis()))
            true
        }
        if (committed) refreshWidget()
        return committed
    }

    suspend fun claimFromLocker(
        catchId: Long,
        disposition: CatchDisposition,
        replacementPinId: Long? = null,
        resolvePin: Boolean = false
    ): Boolean {
        require(disposition == CatchDisposition.SOLD || disposition == CatchDisposition.RELEASED)
        prefsRepository.ensureRoomState()
        val committed = database.withTransaction {
            val fish = catchDao.getCatch(catchId) ?: return@withTransaction false
            if (!fish.isInLocker) return@withTransaction false
            if (fish.isPinnedToWidget && !resolvePin) return@withTransaction false
            if (resolvePin && replacementPinId != null) {
                require(replacementPinId != catchId && catchDao.getCatch(replacementPinId) != null) {
                    "Invalid replacement pin"
                }
            }
            if (catchDao.clearLockerFlag(catchId, disposition.name) != 1) return@withTransaction false
            // Only this fish leaves the tank; a stale unpinned request never touches other pins.
            if (resolvePin && fish.isPinnedToWidget) {
                catchDao.unpinCatch(catchId)
                if (replacementPinId != null) catchDao.pinCatchToWidget(replacementPinId)
            }
            catchDao.saveWallet(prefsRepository.applySettlement(checkNotNull(catchDao.getWallet()), fish, disposition, null))
            catchDao.insertSettlement(SettlementLedgerEntity("locker:$catchId", catchId, disposition.name, System.currentTimeMillis()))
            true
        }
        if (committed) refreshWidget()
        return committed
    }

    private suspend fun refreshWidget() {
        try {
            if (widgetRefresher != null) widgetRefresher.invoke() else TrophyWidget().updateAll(appContext)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w("PocketLagoon", "Widget refresh failed after committed catch update", error)
        }
    }

    fun observeAllCatches(): Flow<List<FishCatchEntity>> = catchDao.observeAllCatches()

    fun observePinnedCatch(): Flow<FishCatchEntity?> = catchDao.observePinnedCatch()

    suspend fun countBySpecies(speciesId: String): Int = catchDao.countBySpecies(speciesId)

    suspend fun getBestWeightOzForSpecies(speciesId: String): Int? =
        catchDao.getBestWeightOzForSpecies(speciesId)

    suspend fun recordCatch(entity: FishCatchEntity): Long = catchDao.insertCatch(entity)

    suspend fun pinCatchToWidget(catchId: Long) {
        catchDao.pinCatchToWidget(catchId)
        refreshWidget()
    }

    suspend fun unpinCatchFromWidget(catchId: Long) {
        catchDao.unpinCatch(catchId)
        refreshWidget()
    }

    suspend fun recordAndPinCatch(entity: FishCatchEntity): Long {
        val insertedId = catchDao.insertCatch(entity.copy(isPinnedToWidget = false))
        catchDao.pinCatchToWidget(insertedId)
        refreshWidget()
        return insertedId
    }

    suspend fun clearLockerFlag(catchId: Long) {
        catchDao.clearLockerFlag(catchId)
    }

    suspend fun clearLockerAndResolvePin(catchId: Long, replacementPinId: Long?) {
        catchDao.clearLockerAndResolvePin(catchId, replacementPinId)
        refreshWidget()
    }
}
