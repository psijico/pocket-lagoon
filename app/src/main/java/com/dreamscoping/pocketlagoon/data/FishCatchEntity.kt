package com.dreamscoping.pocketlagoon.data

import androidx.room.Entity
import androidx.room.ColumnInfo
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "fish_catches", indices = [Index("speciesId"), Index("isPinnedToWidget"), Index("isInLocker")])
data class FishCatchEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val speciesId: String,
    val commonName: String,
    val latinName: String = "",
    val variantId: String = "",
    val variantLabel: String = "",
    val weightOz: Int,
    val lengthTenthsIn: Int,
    val rarity: Rarity,
    val waterBody: WaterBody,
    val lureId: String,
    val caughtAtEpochMs: Long,
    val isPinnedToWidget: Boolean = false,
    val isInLocker: Boolean = false,
    val coinValue: Int = 0,
    val xpValue: Int = 0,
    val tokenValue: Int = 0,
    @ColumnInfo(defaultValue = "0") val keepXpValue: Int = 0,
    @ColumnInfo(defaultValue = "'LEGACY'") val disposition: String = "LEGACY",
    /** When this fish was put in the home-screen tank; the newest [CatchDao.MAX_TANK_FISH] stay pinned. */
    @ColumnInfo(defaultValue = "0") val pinnedAtEpochMs: Long = 0L
)
