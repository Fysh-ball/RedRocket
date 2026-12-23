package site.fysh.redrocket.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.compose.ui.Modifier
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.animation.Crossfade
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import site.fysh.redrocket.EmergencyApp
import site.fysh.redrocket.ui.theme.EmergencyAppTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    /** Android always allows the sending service to start while the app is on screen. */
    override fun onResume() {
        super.onResume()
        val app = application as EmergencyApp
        app.appScope.launch { app.resumeUnsent() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Install the SplashScreen before super.onCreate so the system holds the
        // splash window until the first composition is ready. This gives a clean
        // Red Rocket → main UI transition instead of a brief black/white flash.
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            val app = context.applicationContext as EmergencyApp

            val viewModel: MainViewModel = viewModel(
                factory = MainViewModelFactory(app)
            )
            val uiState by viewModel.uiState.collectAsState()

            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (uiState.theme) {
                AppTheme.NIGHT  -> true
                AppTheme.LIGHT  -> false
                AppTheme.SYSTEM -> systemDark
                AppTheme.GRAY   -> true  // always dark
            }
            val trueDark = uiState.theme == AppTheme.NIGHT
            // The status and navigation bar icons follow the theme chosen in the app, not the phone's
            LaunchedEffect(darkTheme) {
                val clear = android.graphics.Color.TRANSPARENT
                val bars = if (darkTheme) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear)
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            EmergencyAppTheme(darkTheme = darkTheme, trueDark = trueDark) {
                val stage = when {
                    uiState.isInitializing -> Stage.LOADING
                    uiState.isFirstLaunch -> Stage.FIRST_LAUNCH
                    else -> Stage.MAIN
                }
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Crossfade(stage, label = "stage") {
                        when (it) {
                            // Hold on a blank surface until DataStore emits the first value.
                            // Prevents the main screen flashing before the first-launch screen appears.
                            Stage.LOADING -> Unit
                            // During setup, nothing fires automatically - all actions are user-initiated.
                            Stage.FIRST_LAUNCH -> FirstLaunchScreen(viewModel)
                            // Permissions are requested up-front by FirstLaunchScreen during setup. If the user
                            // later revokes them, the status line in MainScreen says so and opens the fix.
                            Stage.MAIN -> MainScreen(viewModel)
                        }
                    }
                }
            }
        }
    }
}

private enum class Stage { LOADING, FIRST_LAUNCH, MAIN }
