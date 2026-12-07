package com.dreamscoping.pocketlagoon.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Opens real historical SQLite layouts through Room, which validates the complete v5 schema. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [28])
class DatabaseMigrationTest {
    @Test fun allSupportedVersionsMigrateWithoutLosingCatchesOrPins() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        for (version in 1..4) {
            val name = "migration-$version.db"
            context.deleteDatabase(name)
            val columns = mutableListOf("id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL",
                "speciesId TEXT NOT NULL", "commonName TEXT NOT NULL", "weightOz INTEGER NOT NULL",
                "lengthTenthsIn INTEGER NOT NULL", "rarity TEXT NOT NULL", "waterBody TEXT NOT NULL",
                "lureId TEXT NOT NULL", "caughtAtEpochMs INTEGER NOT NULL", "isPinnedToWidget INTEGER NOT NULL")
            if (version >= 2) columns += listOf("isInLocker INTEGER NOT NULL DEFAULT 0",
                "coinValue INTEGER NOT NULL DEFAULT 0", "xpValue INTEGER NOT NULL DEFAULT 0", "tokenValue INTEGER NOT NULL DEFAULT 0")
            if (version >= 3) columns += listOf("variantId TEXT NOT NULL DEFAULT ''", "variantLabel TEXT NOT NULL DEFAULT ''")
            if (version >= 4) columns += "latinName TEXT NOT NULL DEFAULT ''"
            context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { old ->
                old.execSQL("CREATE TABLE fish_catches (${columns.joinToString()})")
                old.execSQL("INSERT INTO fish_catches (id,speciesId,commonName,weightOz,lengthTenthsIn,rarity,waterBody,lureId,caughtAtEpochMs,isPinnedToWidget) VALUES (7,'bluegill','Bluegill',6,60,'COMMON','FRESHWATER_CANAL','bobber_worm',12345,1)")
                if (version >= 2) old.execSQL("UPDATE fish_catches SET isInLocker=1,coinValue=20,xpValue=105,tokenValue=2")
                if (version >= 3) old.execSQL("UPDATE fish_catches SET variantId='blue',variantLabel='Blue'")
                if (version >= 4) old.execSQL("UPDATE fish_catches SET latinName='Lepomis macrochirus'")
                old.version = version
            }
            val db = Room.databaseBuilder(context, AppDatabase::class.java, name)
                .addMigrations(*AppDatabase.ALL_MIGRATIONS).build()
            try {
                val migrated = checkNotNull(db.catchDao().getCatch(7))
                assertEquals(6, migrated.weightOz)
                assertEquals(12345L, migrated.caughtAtEpochMs)
                assertTrue(migrated.isPinnedToWidget)
                assertEquals(version >= 2, migrated.isInLocker)
                assertEquals(if (version >= 2) 70 else 0, migrated.keepXpValue)
                assertEquals(if (version >= 2) "LOCKER" else "LEGACY", migrated.disposition)
                assertEquals(if (version >= 3) "blue" else "", migrated.variantId)
                assertEquals(if (version >= 4) "Lepomis macrochirus" else "", migrated.latinName)
                // Migration leaves the wallet absent until the idempotent legacy preference import.
                assertNull(db.catchDao().getWallet())
                assertNull(db.catchDao().getSettlement("locker:7"))
            } finally { db.close(); context.deleteDatabase(name) }
        }
    }
}
