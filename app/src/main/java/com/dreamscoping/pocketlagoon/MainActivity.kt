package com.dreamscoping.pocketlagoon

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dreamscoping.pocketlagoon.game.FishingViewModel
import com.dreamscoping.pocketlagoon.ui.PocketLagoonAppScreen
import com.dreamscoping.pocketlagoon.ui.theme.PocketLagoonTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as PocketLagoonApp
        val vmFactory = FishingViewModel.Factory(
            catchRepository = app.catchRepository,
            prefsRepository = app.prefsRepository
        )

        setContent {
            PocketLagoonTheme {
                val fishingViewModel: FishingViewModel = viewModel(factory = vmFactory)
                PocketLagoonAppScreen(viewModel = fishingViewModel)
            }
        }
    }
}
