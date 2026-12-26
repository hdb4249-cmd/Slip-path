package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.SlipPathApp
import com.example.ui.viewmodel.SlipPathViewModel
import com.example.ui.viewmodel.SlipPathViewModelFactory

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val app = application as SlipPathApplication
        app.adManager.gatherConsentAndInitialize(this)

        setContent {
            val viewModel: SlipPathViewModel = viewModel(
                factory = SlipPathViewModelFactory(
                    repository = app.repository,
                    soundEngine = app.soundEngine,
                    musicEngine = app.musicEngine
                )
            )
            SlipPathApp(
                viewModel = viewModel,
                adManager = app.adManager,
                activity = this
            )
        }
    }
}
