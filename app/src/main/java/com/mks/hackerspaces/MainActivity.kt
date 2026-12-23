package com.mks.hackerspaces

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import com.mks.hackerspaces.data.AppData
import com.mks.hackerspaces.ui.HackerSpacesApp
import com.mks.hackerspaces.ui.SpaceViewModel
import com.mks.hackerspaces.ui.theme.HackerSpacesTheme
import kotlinx.coroutines.flow.first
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

    /** A widget or notification was tapped. */
    private fun openRequestedSpace(intent: Intent) {
        val url = intent.getStringExtra(SpaceWidgets.EXTRA_SPACE_URL) ?: return
        lifecycleScope.launch {
            val data = AppData.get(applicationContext)
            // The activity is exported: only spaces the app already knows are queried
            if (url in data.repository.spaces.first() || url in data.settings.followed()) viewModel.selectSpace(url)
        }
    }
}
