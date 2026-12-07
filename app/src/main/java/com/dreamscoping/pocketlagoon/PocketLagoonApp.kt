package com.dreamscoping.pocketlagoon

import android.app.Application
import com.dreamscoping.pocketlagoon.data.AppDatabase
import com.dreamscoping.pocketlagoon.data.CatchRepository
import com.dreamscoping.pocketlagoon.data.GamePrefsRepository
import com.dreamscoping.pocketlagoon.data.SpeciesCatalog

class PocketLagoonApp : Application() {
    lateinit var database: AppDatabase
        private set
    lateinit var catchRepository: CatchRepository
        private set
    lateinit var prefsRepository: GamePrefsRepository
        private set

    override fun onCreate() {
        super.onCreate()
        SpeciesCatalog.ensureLoaded(this)
        database = AppDatabase.getInstance(this)
        catchRepository = CatchRepository(this, database.catchDao())
        prefsRepository = GamePrefsRepository(this)
    }
}
