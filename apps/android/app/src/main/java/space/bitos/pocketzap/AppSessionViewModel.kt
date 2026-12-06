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

    /** Bumped on logout so a fresh AuthViewModel re-reads the cleared vault. */
    var authEpoch by mutableStateOf(0)
        private set

    fun markReady() {
        ready = true
    }

    fun reset() {
        ready = false
        authEpoch += 1
    }
}
