package com.dreamscoping.pocketlagoon.data

enum class CosmeticSlot(val label: String, val blurb: String) {
    BOBBER("Bobbers", "The float on your line"),
    ROD("Rod finishes", "How your rod looks on the dock"),
    TANK("Tank decor", "Scenery behind the fish in your home-screen tank")
}

/** Token-shop looks. The first item in each slot is free and always owned. */
enum class Cosmetic(
    val slot: CosmeticSlot,
    val displayName: String,
    val tokenCost: Int,
    /** Bobber cap / rod body / decor main colour (ARGB). */
    val primary: Long,
    /** Bobber base / rod wrap / decor accent colour (ARGB). */
    val secondary: Long
) {
    BOBBER_CLASSIC(CosmeticSlot.BOBBER, "Classic", 0, 0xFFE65336, 0xFFFFF8EE),
    BOBBER_SUNSET(CosmeticSlot.BOBBER, "Sunset", 2, 0xFFFF8A3D, 0xFFFFD166),
    BOBBER_MINT(CosmeticSlot.BOBBER, "Mint", 3, 0xFF2FD6A5, 0xFFE9FFF7),
    BOBBER_NEON(CosmeticSlot.BOBBER, "Neon", 5, 0xFFFF4FD8, 0xFF5CF2FF),
    BOBBER_GOLD(CosmeticSlot.BOBBER, "Gold Leaf", 8, 0xFFFFC93C, 0xFFFFF4D6),

    ROD_CEDAR(CosmeticSlot.ROD, "Cedar", 0, 0xFFC48B52, 0xFF2B1B12),
    ROD_BAMBOO(CosmeticSlot.ROD, "Bamboo", 3, 0xFFDCC37A, 0xFF5B4A1E),
    ROD_CARBON(CosmeticSlot.ROD, "Carbon", 5, 0xFF4A5866, 0xFF0E1216),
    ROD_GOLD(CosmeticSlot.ROD, "Gilded", 8, 0xFFFFD166, 0xFF6B4A12),

    TANK_BARE(CosmeticSlot.TANK, "Bare tank", 0, 0x00000000, 0x00000000),
    TANK_SEAGRASS(CosmeticSlot.TANK, "Seagrass", 3, 0xFF3FA66B, 0xFF1F6E45),
    TANK_CORAL(CosmeticSlot.TANK, "Coral garden", 5, 0xFFFF7A6B, 0xFFFFB347),
    TANK_TREASURE(CosmeticSlot.TANK, "Treasure chest", 8, 0xFFB7793A, 0xFFFFD166);

    val isFree: Boolean get() = tokenCost == 0

    companion object {
        fun defaultFor(slot: CosmeticSlot): Cosmetic = entries.first { it.slot == slot && it.isFree }

        fun inSlot(slot: CosmeticSlot): List<Cosmetic> = entries.filter { it.slot == slot }

        fun fromStoredName(name: String?, slot: CosmeticSlot): Cosmetic =
            entries.firstOrNull { it.name == name && it.slot == slot } ?: defaultFor(slot)
    }
}
