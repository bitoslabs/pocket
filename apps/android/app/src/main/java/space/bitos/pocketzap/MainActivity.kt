package space.bitos.pocketzap

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import space.bitos.pocketzap.core.rustbridge.AutoSyncCoordinator
import space.bitos.pocketzap.core.ui.PocketZapTheme
import space.bitos.pocketzap.core.ui.ProvidePzLocalization
import space.bitos.pocketzap.core.ui.ProvidePzWindowPosture
import space.bitos.pocketzap.core.ui.PzColors
import space.bitos.pocketzap.core.ui.PzSplashScreen
import space.bitos.pocketzap.core.ui.PzThemeMode
import space.bitos.pocketzap.core.ui.rememberPocketZapThemeController
import space.bitos.pocketzap.feature.auth.AuthScreen

class MainActivity : FragmentActivity() {
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        AutoSyncCoordinator.triggerForegroundSyncIfDue()
        LocalNotificationScheduler.checkAndNotify(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.Theme_PocketZap)
        super.onCreate(savedInstanceState)
        setContent {
            val themeController = rememberPocketZapThemeController()
            val view = LocalView.current
            var splashVisible by remember { mutableStateOf(true) }
            LaunchedEffect(Unit) {
                delay(1600)
                splashVisible = false
            }
            val dark = when (themeController.state.mode) {
                PzThemeMode.System -> isSystemInDarkTheme()
                PzThemeMode.Light -> false
                PzThemeMode.Dark -> true
            }
            val useDarkBars = splashVisible || dark
            SideEffect {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !useDarkBars
                    isAppearanceLightNavigationBars = !useDarkBars
                }
            }
            ProvidePzLocalization {
            PocketZapTheme(controller = themeController) {
            ProvidePzWindowPosture {
                Surface(modifier = Modifier.fillMaxSize(), color = PzColors.bg) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        PocketZapGate()
                        AnimatedVisibility(
                            visible = splashVisible,
                            exit = fadeOut(animationSpec = tween(durationMillis = 300)),
                        ) {
                            PzSplashScreen()
                        }
                    }
                }
            }
            }
            }
        }
    }
}

@Composable
private fun PocketZapGate(session: AppSessionViewModel = viewModel()) {
    if (session.ready) {
        PocketZapRoot(onLoggedOut = session::reset)
    } else {
        AuthScreen(
            onDone = session::markReady,
            viewModelKey = "auth-${session.authEpoch}",
        )
    }
}
