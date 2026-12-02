package space.bitos.pocketzap.core.security

import android.content.Context
import android.content.ContextWrapper
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/**
 * BiometricPrompt gate with an explicit fallback. When the device has no
 * enrolled biometric/credential the caller is allowed through so the app stays
 * usable on emulators and hardware without biometrics.
 */
class BiometricGate private constructor(
    private val activity: FragmentActivity?,
) {
    enum class Availability { READY, NO_HARDWARE, NOT_ENROLLED, UNSUPPORTED }

    fun availability(): Availability {
        val host = activity ?: return Availability.NO_HARDWARE
        return try {
            when (
                BiometricManager.from(host)
                    .canAuthenticate(ALLOWED_AUTHENTICATORS)
            ) {
                BiometricManager.BIOMETRIC_SUCCESS -> Availability.READY
                BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE,
                BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> Availability.NO_HARDWARE
                BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> Availability.NOT_ENROLLED
                else -> Availability.UNSUPPORTED
            }
        } catch (_: Throwable) {
            Availability.UNSUPPORTED
        }
    }

    fun authenticate(
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onFailure: (String) -> Unit = {},
        allowFallback: Boolean = true,
    ) {
        val host = activity
        if (host == null || availability() != Availability.READY) {
            if (allowFallback) {
                onSuccess()
            } else {
                onFailure("Device authentication is unavailable. Use your secret key instead.")
            }
            return
        }
        val executor = ContextCompat.getMainExecutor(host)
        val prompt = BiometricPrompt(
            host,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                        errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                        errorCode == BiometricPrompt.ERROR_CANCELED
                    ) {
                        onFailure(errString.toString())
                    } else {
                        onFailure(errString.toString())
                    }
                }

                override fun onAuthenticationFailed() {
                    onFailure("Biometric not recognised")
                }
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(ALLOWED_AUTHENTICATORS)
            .build()
        try {
            prompt.authenticate(info)
        } catch (t: Throwable) {
            if (allowFallback) {
                onSuccess()
            } else {
                onFailure("Device authentication could not start. Use your secret key instead.")
            }
        }
    }

    companion object {
        private const val ALLOWED_AUTHENTICATORS =
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL

        fun from(context: Context): BiometricGate =
            BiometricGate(context.findFragmentActivity())
    }
}

fun Context.findFragmentActivity(): FragmentActivity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is FragmentActivity) return current
        current = current.baseContext
    }
    return current as? FragmentActivity
}
