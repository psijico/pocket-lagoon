package com.dreamscoping.pocketlagoon.data

import androidx.room.TypeConverter

class RoomConverters {
    @TypeConverter
    fun fromRarity(value: Rarity): String = value.name

    @TypeConverter
    fun toRarity(value: String): Rarity =
        runCatching { Rarity.valueOf(value) }.getOrDefault(Rarity.COMMON)

    @TypeConverter
    fun fromWaterBody(value: WaterBody): String = value.name

    @TypeConverter
    fun toWaterBody(value: String): WaterBody = WaterBody.fromStoredName(value)
}
