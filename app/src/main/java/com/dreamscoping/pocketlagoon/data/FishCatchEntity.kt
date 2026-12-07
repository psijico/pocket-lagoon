package com.dreamscoping.pocketlagoon.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "fish_catches")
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
    val tokenValue: Int = 0
)
