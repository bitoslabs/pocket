package space.bitos.pocketzap

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import space.bitos.pocketzap.core.ui.PocketZapTheme
import space.bitos.pocketzap.core.ui.PzColors
import space.bitos.pocketzap.feature.auth.AuthScreen

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.Theme_PocketZap)
        super.onCreate(savedInstanceState)
        setContent {
            PocketZapTheme {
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
        AuthScreen(onDone = session::markReady)
    }
}
