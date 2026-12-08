package com.dreamscoping.pocketlagoon

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import androidx.glance.action.ActionParameters
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dreamscoping.pocketlagoon.game.FishingViewModel
import com.dreamscoping.pocketlagoon.ui.PocketLagoonAppScreen
import com.dreamscoping.pocketlagoon.ui.theme.PocketLagoonTheme

class MainActivity : ComponentActivity() {

    /** A catch to show in the Trophy Room, set when the home-screen tank is tapped. */
    private val openCatchRequest = mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) openCatchRequest.value = intent.openCatchId()

        val app = application as PocketLagoonApp
        val vmFactory = FishingViewModel.Factory(
            catchRepository = app.catchRepository,
            prefsRepository = app.prefsRepository
        )

        setContent {
            PocketLagoonTheme {
                val fishingViewModel: FishingViewModel = viewModel(factory = vmFactory)
                PocketLagoonAppScreen(
                    viewModel = fishingViewModel,
                    openCatchId = openCatchRequest.value,
                    onOpenCatchHandled = { openCatchRequest.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.openCatchId()?.let { openCatchRequest.value = it }
    }

    private fun Intent.openCatchId(): Long? =
        getLongExtra(OpenCatchKey.name, -1L).takeIf { it > 0L }

    companion object {
        val OpenCatchKey = ActionParameters.Key<Long>("open_catch_id")
    }
}
