package com.mks.hackerspaces

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import com.mks.hackerspaces.ui.HackerSpacesApp
import com.mks.hackerspaces.ui.SpaceViewModel
import com.mks.hackerspaces.ui.theme.HackerSpacesTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val viewModel: SpaceViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            HackerSpacesTheme {
                HackerSpacesApp(viewModel)
            }
        }

        // Background refresh for widgets and notifications
        lifecycleScope.launch { SpaceWidgets.schedulePeriodic(applicationContext) }
    }

    override fun onStart() {
        super.onStart()
        viewModel.onForeground()
    }
}
