package site.fysh.redrocket.ui

import android.content.Context
import android.content.Intent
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
import site.fysh.redrocket.ui.look3.Look3App
import site.fysh.redrocket.ui.look3.Look3Theme
import site.fysh.redrocket.ui.theme.EmergencyAppTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var isSendingAsked by mutableStateOf(false)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        isSendingAsked = intent.action == ACTION_OPEN_SENDING
    }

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
        if (savedInstanceState == null) isSendingAsked = intent.action == ACTION_OPEN_SENDING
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
            // The status and navigation bar icons follow the theme chosen in the app, not the phone's.
            // The new look then sets its own clock colour per page.
            LaunchedEffect(darkTheme, uiState.classicLook) {
                val clear = android.graphics.Color.TRANSPARENT
                val bars = if (darkTheme) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear)
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            // Classic has no page for it, and a later change of look must not open it
            LaunchedEffect(uiState.classicLook, uiState.isInitializing, isSendingAsked) {
                if (uiState.classicLook && !uiState.isInitializing) isSendingAsked = false
            }
            if (!uiState.classicLook && !uiState.isInitializing) {
                Look3Theme(darkTheme) { Look3App(viewModel, isSendingAsked, onSendingOpened = { isSendingAsked = false }) }
            } else EmergencyAppTheme(darkTheme = darkTheme, trueDark = trueDark) {
                val stage = when {
                    uiState.isInitializing -> Stage.LOADING
                    !uiState.hasAgreed -> Stage.AGREE
                    uiState.isFirstLaunch -> Stage.FIRST_LAUNCH
                    else -> Stage.MAIN
                }
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Crossfade(stage, label = "stage") {
                        when (it) {
                            // Hold on a blank surface until DataStore emits the first value.
                            // Prevents the main screen flashing before the first-launch screen appears.
                            Stage.LOADING -> Unit
                            Stage.AGREE -> AgreePage(viewModel::agree)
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

private const val ACTION_OPEN_SENDING = "site.fysh.redrocket.OPEN_SENDING"

/** Opens the app like its icon does; the new look goes on to the sending dashboard. */
internal fun openSendingIntent(context: Context) = Intent(context, MainActivity::class.java)
    .setAction(ACTION_OPEN_SENDING).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)

private enum class Stage { LOADING, AGREE, FIRST_LAUNCH, MAIN }
