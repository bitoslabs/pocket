package space.bitos.pocketzap

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel

/**
 * Activity-scoped session flag. It survives configuration changes but not a
 * process restart, so a fresh process always passes through the auth gate.
 */
class AppSessionViewModel : ViewModel() {
    var ready by mutableStateOf(false)
        private set

    fun markReady() {
        ready = true
    }

    fun reset() {
        ready = false
    }
}
