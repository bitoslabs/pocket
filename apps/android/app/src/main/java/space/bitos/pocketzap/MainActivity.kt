package space.bitos.pocketzap

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import space.bitos.pocketzap.core.ui.PocketZapTheme
import space.bitos.pocketzap.core.ui.PzColors
import space.bitos.pocketzap.core.ui.PzThemeMode
import space.bitos.pocketzap.core.ui.rememberPocketZapThemeController
import space.bitos.pocketzap.feature.auth.AuthScreen

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.Theme_PocketZap)
        super.onCreate(savedInstanceState)
        setContent {
            val themeController = rememberPocketZapThemeController()
            val view = LocalView.current
            val dark = when (themeController.state.mode) {
                PzThemeMode.System -> isSystemInDarkTheme()
                PzThemeMode.Light -> false
                PzThemeMode.Dark -> true
            }
            SideEffect {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            PocketZapTheme(controller = themeController) {
                Surface(modifier = Modifier.fillMaxSize(), color = PzColors.bg) {
                    PocketZapGate()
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
