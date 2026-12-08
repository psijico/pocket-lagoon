package com.dreamscoping.pocketlagoon.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [FishCatchEntity::class, PlayerWalletEntity::class, SettlementLedgerEntity::class],
    version = 6,
    exportSchema = true
)
@TypeConverters(RoomConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun catchDao(): CatchDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE fish_catches ADD COLUMN isInLocker INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE fish_catches ADD COLUMN coinValue INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE fish_catches ADD COLUMN xpValue INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE fish_catches ADD COLUMN tokenValue INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE fish_catches ADD COLUMN variantId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE fish_catches ADD COLUMN variantLabel TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE fish_catches ADD COLUMN latinName TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE fish_catches ADD COLUMN keepXpValue INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE fish_catches ADD COLUMN disposition TEXT NOT NULL DEFAULT 'LEGACY'")
                // releaseXp was round(keepXp * 1.5); nearest inverse recovers the integer grant.
                db.execSQL("UPDATE fish_catches SET keepXpValue = CAST((xpValue * 2.0 / 3.0) + 0.5 AS INTEGER), disposition = CASE WHEN isInLocker = 1 THEN 'LOCKER' ELSE 'LEGACY' END")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_fish_catches_speciesId ON fish_catches(speciesId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_fish_catches_isPinnedToWidget ON fish_catches(isPinnedToWidget)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_fish_catches_isInLocker ON fish_catches(isInLocker)")
                db.execSQL("CREATE TABLE IF NOT EXISTS player_wallet (id INTEGER NOT NULL, coins INTEGER NOT NULL, anglerXp INTEGER NOT NULL, trophyTokens INTEGER NOT NULL, preferencesJson TEXT NOT NULL, PRIMARY KEY(id))")
                db.execSQL("CREATE TABLE IF NOT EXISTS settlement_ledger (operationId TEXT NOT NULL, catchId INTEGER NOT NULL, disposition TEXT NOT NULL, createdAtEpochMs INTEGER NOT NULL, PRIMARY KEY(operationId))")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_settlement_ledger_catchId ON settlement_ledger(catchId)")
            }
        }

        /** The tank holds several fish now; pin time decides which ones stay when it's full. */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE fish_catches ADD COLUMN pinnedAtEpochMs INTEGER NOT NULL DEFAULT 0")
            }
        }

        val ALL_MIGRATIONS = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "pocket_lagoon.db"
                )
                    .addMigrations(*ALL_MIGRATIONS)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
