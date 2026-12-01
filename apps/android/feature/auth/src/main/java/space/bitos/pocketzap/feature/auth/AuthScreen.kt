package space.bitos.pocketzap.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import space.bitos.pocketzap.core.designsystem.PocketZapSpacing
import space.bitos.pocketzap.core.security.BiometricGate
import space.bitos.pocketzap.core.ui.PzBanner
import space.bitos.pocketzap.core.ui.PzCard
import space.bitos.pocketzap.core.ui.PzColors
import space.bitos.pocketzap.core.ui.PzField
import space.bitos.pocketzap.core.ui.PzLoading
import space.bitos.pocketzap.core.ui.PzPrimaryButton
import space.bitos.pocketzap.core.ui.PzSecondaryButton
import space.bitos.pocketzap.core.ui.PzSplashScreen

@Composable
fun AuthScreen(
    onDone: () -> Unit,
    viewModel: AuthViewModel = viewModel(),
) {
    val state = viewModel.state
    if (state.booting) {
        PzSplashScreen()
        return
    }
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val gate = remember(context) { BiometricGate.from(context) }
    var nsecInput by remember { mutableStateOf("") }
    val generatedNsec = state.generatedNsec

    Box(
        modifier = Modifier.fillMaxSize().padding(PocketZapSpacing.base.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.md.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(PocketZapSpacing.xxl.dp))
            Text(
                "PocketZap",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = PzColors.text,
            )
            Text(
                "Sovereign ledger and private journal",
                style = MaterialTheme.typography.bodyMedium,
                color = PzColors.muted,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(PocketZapSpacing.sm.dp))

            if (!state.coreAvailable) {
                PzBanner(
                    message = "Rust core not bundled. Login needs libpocketzap_ffi.so in " +
                        "core/rust-bridge/src/main/jniLibs/<abi>/.",
                    isError = true,
                )
            }
            if (!state.encryptedStorageAvailable) {
                PzBanner(
                    message = "Encrypted storage unavailable. The nsec will only live in memory " +
                        "for this session.",
                    isError = true,
                )
            }
            state.error?.let { message ->
                PzBanner(message = message, isError = true)
            }

            when {
                state.booting -> PzLoading()

                generatedNsec != null -> {
                    val nsec = generatedNsec
                    PzCard {
                        Text(
                            "Your new secret key",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = PzColors.text,
                        )
                        Text(
                            "This nsec is shown once. It is stored in the Android Keystore vault, " +
                                "but you should keep an offline backup. Anyone with it controls this identity.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PzColors.zap,
                        )
                        Text(
                            nsec,
                            style = MaterialTheme.typography.bodyMedium,
                            color = PzColors.text,
                        )
                        PzSecondaryButton(
                            text = "Copy nsec",
                            onClick = { clipboard.setText(AnnotatedString(nsec)) },
                        )
                        PzPrimaryButton(
                            text = "I saved it — continue",
                            onClick = {
                                viewModel.dismissGeneratedNsec()
                                onDone()
                            },
                        )
                    }
                }

                state.hasStoredKey && state.restored -> {
                    PzCard {
                        Text(
                            "Welcome back",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = PzColors.text,
                        )
                        Text(
                            "Unlock with biometrics or device credential to open your local ledger.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PzColors.text2,
                        )
                        state.npub?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = PzColors.muted)
                        }
                        PzPrimaryButton(
                            text = "Unlock with biometrics",
                            onClick = {
                                gate.authenticate(
                                    title = "Unlock PocketZap",
                                    subtitle = "Authenticate to open your vault",
                                    onSuccess = onDone,
                                    onFailure = viewModel::setError,
                                )
                            },
                        )
                        PzSecondaryButton(text = "Continue as guest", onClick = onDone)
                    }
                }

                state.authenticated -> {
                    PzCard {
                        Text(
                            "Identity ready",
                            style = MaterialTheme.typography.titleMedium,
                            color = PzColors.text,
                        )
                        state.npub?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = PzColors.muted)
                        }
                        PzPrimaryButton(text = "Continue", onClick = onDone)
                    }
                }

                else -> {
                    PzCard {
                        Text(
                            "Sign in",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = PzColors.text,
                        )
                        Text(
                            "Import your Nostr secret key or generate a fresh identity. The nsec " +
                                "is stored only in the Android Keystore vault.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PzColors.text2,
                        )
                        PzField(
                            value = nsecInput,
                            onValueChange = { nsecInput = it },
                            label = "nsec (or hex secret key)",
                            visualTransformation = PasswordVisualTransformation(),
                        )
                        PzPrimaryButton(
                            text = "Import identity",
                            onClick = {
                                viewModel.importNsec(nsecInput)
                                nsecInput = ""
                            },
                        )
                        PzSecondaryButton(
                            text = "Generate new identity",
                            onClick = viewModel::generateAccount,
                        )
                        if (state.hasStoredKey) {
                            PzSecondaryButton(
                                text = "Retry stored key",
                                onClick = viewModel::bootstrap,
                            )
                        }
                    }
                    PzSecondaryButton(text = "Continue as guest", onClick = onDone)
                }
            }
            Spacer(Modifier.height(PocketZapSpacing.xl.dp))
        }
    }
}
