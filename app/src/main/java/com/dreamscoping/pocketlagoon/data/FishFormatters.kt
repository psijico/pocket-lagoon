package com.dreamscoping.pocketlagoon.data

object FishFormatters {
    fun formatWeight(weightOz: Int): String {
        val safeOz = weightOz.coerceAtLeast(1)
        val lbs = safeOz / 16
        val remOz = safeOz % 16
        return when {
            lbs == 0 -> "$remOz oz"
            remOz == 0 -> "$lbs lb"
            else -> "$lbs lb $remOz oz"
        }
    }

    fun formatLength(lengthTenthsIn: Int): String {
        val safe = lengthTenthsIn.coerceAtLeast(1)
        val whole = safe / 10
        val tenths = safe % 10
        return "$whole.$tenths in"
    }

    fun formatLocation(waterBody: WaterBody): String = waterBody.displayName
}

fun formatWeightOz(weightOz: Int): String = FishFormatters.formatWeight(weightOz)

fun formatLengthTenths(lengthTenthsIn: Int): String = FishFormatters.formatLength(lengthTenthsIn)
