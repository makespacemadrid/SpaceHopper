package com.mks.hackerspaces

import android.content.Intent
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
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        // Reading the settings takes a moment: stay on the splash rather than draw a blank window
        splash.setKeepOnScreenCondition { viewModel.sourceChoice.value == null }
        enableEdgeToEdge()
        setContent {
            HackerSpacesTheme {
                HackerSpacesApp(viewModel)
            }
        }

        // Widgets and notifications follow what happens in the app
        lifecycleScope.launch { SpaceWidgets.followApp(applicationContext) }
        if (savedInstanceState == null) openRequestedSpace(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openRequestedSpace(intent)
    }

    override fun onStart() {
        super.onStart()
        viewModel.onForeground()
        lifecycleScope.launch { SpaceWidgets.refreshWidgetsIfOld(applicationContext) }
    }

    private fun openRequestedSpace(intent: Intent) {
        intent.getStringExtra(SpaceWidgets.EXTRA_SPACE_URL)?.let(viewModel::openRequestedSpace)
    }
}
