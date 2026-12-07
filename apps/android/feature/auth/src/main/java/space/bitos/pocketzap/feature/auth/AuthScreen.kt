package space.bitos.pocketzap.feature.auth

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.delay
import space.bitos.pocketzap.core.designsystem.PocketZapSpacing
import space.bitos.pocketzap.core.security.BiometricGate
import space.bitos.pocketzap.core.ui.PzBanner
import space.bitos.pocketzap.core.ui.PzBrandMark
import space.bitos.pocketzap.core.ui.PzCard
import space.bitos.pocketzap.core.ui.PzColors
import space.bitos.pocketzap.core.ui.PzField
import space.bitos.pocketzap.core.ui.PzPrimaryButton
import space.bitos.pocketzap.core.ui.PzSecondaryButton
import space.bitos.pocketzap.core.ui.PzSplashScreen
import space.bitos.pocketzap.core.ui.pzString

private val authContentWidth = 480.dp

@Composable
fun AuthScreen(
    onDone: () -> Unit,
    viewModelKey: String = "auth",
    viewModel: AuthViewModel = viewModel(key = viewModelKey),
) {
    val state = viewModel.state
    if (state.booting) {
        PzSplashScreen()
        return
    }

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val gate = remember(context) { BiometricGate.from(context) }
    val deviceAuthReady = remember(gate) {
        gate.availability() == BiometricGate.Availability.READY
    }
    var nsecInput by remember { mutableStateOf("") }
    var showSignIn by rememberSaveable { mutableStateOf(false) }
    var revealSecret by rememberSaveable { mutableStateOf(false) }
    var confirmGenerate by remember { mutableStateOf(false) }
    var confirmForget by remember { mutableStateOf(false) }
    var showRemoteSigner by rememberSaveable { mutableStateOf(false) }
    var remoteInput by rememberSaveable { mutableStateOf("") }
    var remoteBusy by remember { mutableStateOf(false) }
    var qrError by remember { mutableStateOf<String?>(null) }
    val qrId = state.qrId
    val qrUri = state.qrUri
    val qrStatus = state.qrStatus
    val generatedNsec = state.generatedNsec
    val locked = state.hasStoredKey && state.requireUnlock && !state.authenticated

    LaunchedEffect(state.restored) {
        if (state.restored && state.authenticated && !state.requireUnlock) onDone()
    }

    LaunchedEffect(qrId) {
        val id = qrId ?: return@LaunchedEffect
        while (true) {
            val status = viewModel.pollNostrConnect(id)
            when (status) {
                "connected" -> {
                    showRemoteSigner = false
                    onDone()
                    break
                }
                "expired", "missing", "error" -> {
                    break
                }
                else -> delay(250)
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().imePadding(),
        contentPadding = PaddingValues(
            horizontal = PocketZapSpacing.xl.dp,
            vertical = PocketZapSpacing.xl.dp,
        ),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            BrandHeader()
            Spacer(Modifier.height(PocketZapSpacing.xl.dp))
        }

        state.error?.let { message ->
            item {
                Box(Modifier.fillMaxWidth().widthIn(max = authContentWidth)) {
                    PzBanner(message = message, isError = true)
                }
                Spacer(Modifier.height(PocketZapSpacing.sm.dp))
            }
        }
        if (!state.coreAvailable) {
            item {
                Box(Modifier.fillMaxWidth().widthIn(max = authContentWidth)) {
                    PzBanner(
                        message = "Rust core is not bundled, so sign-in is unavailable. Reinstall " +
                            "the app or use guest mode.",
                        isError = true,
                    )
                }
                Spacer(Modifier.height(PocketZapSpacing.sm.dp))
            }
        }
        if (!state.encryptedStorageAvailable) {
            item {
                Box(Modifier.fillMaxWidth().widthIn(max = authContentWidth)) {
                    PzBanner(
                        message = "Encrypted storage is unavailable. Your key can only live in " +
                            "memory for this session.",
                        isError = true,
                    )
                }
                Spacer(Modifier.height(PocketZapSpacing.sm.dp))
            }
        }

        item {
            Box(Modifier.fillMaxWidth().widthIn(max = authContentWidth)) {
                when {
                    generatedNsec != null -> GeneratedKeyCard(
                        nsec = generatedNsec,
                        onCopy = { clipboard.setText(AnnotatedString(generatedNsec)) },
                        onContinue = {
                            viewModel.dismissGeneratedNsec()
                            onDone()
                        },
                        onBackToSignIn = {
                            viewModel.forgetStoredKey()
                            showSignIn = true
                        },
                    )

                    locked && !showSignIn -> LockedCard(
                        remoteSession = state.hasRemoteSession,
                        deviceAuthReady = deviceAuthReady,
                        onUnlock = {
                            gate.authenticate(
                                title = "Unlock PocketZap",
                                subtitle = "Authenticate to load your signing key",
                                allowFallback = false,
                                onSuccess = { viewModel.unlockStoredKey(onDone) },
                                onFailure = viewModel::setError,
                            )
                        },
                        onUseSecret = {
                            viewModel.clearError()
                            showSignIn = true
                        },
                        onGuest = { viewModel.continueAsGuest(onDone) },
                    )

                    state.authenticated -> IdentityReadyCard(
                        npub = state.npub,
                        onContinue = onDone,
                        onSwitchAccount = {
                            viewModel.forgetStoredKey()
                            showSignIn = true
                        },
                    )

                    else -> SignInCard(
                        hasStoredKey = state.hasStoredKey,
                        locked = locked,
                        nsecInput = nsecInput,
                        revealSecret = revealSecret,
                        onNsecInput = {
                            nsecInput = it
                            if (state.error != null) viewModel.clearError()
                        },
                        onToggleReveal = { revealSecret = !revealSecret },
                        onImport = {
                            viewModel.importNsec(nsecInput) {
                                nsecInput = ""
                                revealSecret = false
                                onDone()
                            }
                        },
                        onGenerate = {
                            if (state.hasStoredKey) {
                                confirmGenerate = true
                            } else {
                                viewModel.generateAccount()
                            }
                        },
                        onBackToUnlock = {
                            viewModel.clearError()
                            showSignIn = false
                        },
                        onForget = { confirmForget = true },
                        onGuest = { viewModel.continueAsGuest(onDone) },
                        onRemoteSigner = { showRemoteSigner = true },
                        hasRemoteSession = state.hasRemoteSession,
                        onReconnectRemote = {
                            if (state.requireUnlock) {
                                gate.authenticate(
                                    title = "Reconnect remote signer",
                                    subtitle = "Authenticate to restore your signer session",
                                    allowFallback = false,
                                    onSuccess = { viewModel.unlockStoredKey(onDone) },
                                    onFailure = viewModel::setError,
                                )
                            } else {
                                viewModel.unlockStoredKey(onDone)
                            }
                        },
                    )
                }
            }
            Spacer(Modifier.height(PocketZapSpacing.lg.dp))
        }

        item {
            Text(
                "PocketZap is non-custodial.\nYour keys and ledger stay on this device.",
                style = MaterialTheme.typography.labelSmall,
                color = PzColors.muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = authContentWidth),
            )
        }
    }

    if (showRemoteSigner) {
        AlertDialog(
            onDismissRequest = {
                if (!remoteBusy) {
                    viewModel.cancelNostrConnect()
                    showRemoteSigner = false
                }
            },
            title = { Text("Connect remote signer") },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 460.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
                ) {
                    Text(
                        "Use a bunker:// URL or NIP-05 address. Your private key stays in " +
                            "your signer app; PocketZap only receives signatures.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PzColors.text2,
                    )
                    PzField(
                        value = remoteInput,
                        onValueChange = { remoteInput = it },
                        label = "bunker://… or name@domain",
                        enabled = !remoteBusy,
                    )
                    if (remoteBusy) {
                        Text(
                            "Waiting for your signer app to approve the connection…",
                            style = MaterialTheme.typography.labelSmall,
                            color = PzColors.accent,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(PzColors.borderSoft),
                    )
                    Text(
                        "Or scan with a signer app",
                        style = MaterialTheme.typography.labelSmall,
                        color = PzColors.muted,
                    )
                    if (qrUri == null) {
                        TextButton(
                            onClick = {
                                qrError = null
                                viewModel.startNostrConnect()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !remoteBusy,
                        ) {
                            Text("Show QR code", color = PzColors.accent)
                        }
                    } else {
                        val bitmap = remember(qrUri) { qrBitmap(qrUri) }
                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = "Nostr Connect QR code",
                                modifier = Modifier
                                    .size(210.dp)
                                    .align(Alignment.CenterHorizontally)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.White)
                                    .padding(8.dp),
                            )
                        }
                        Text(
                            when (qrStatus) {
                                "connected" -> "Connected. Finishing…"
                                "expired" -> "QR code expired. Try again."
                                else -> "Scan with Amber, nsec.app or another NIP-46 signer."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (qrStatus == "expired") PzColors.expense else PzColors.muted,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        PzPrimaryButton(
                            text = pzString("login.openWithApp"),
                            onClick = {
                                qrError = null
                                try {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(qrUri))
                                    context.startActivity(intent)
                                } catch (_: ActivityNotFoundException) {
                                    qrError = "No Nostr signer app found on this device. Scan the QR code or copy the URI instead."
                                } catch (t: Throwable) {
                                    qrError = t.message ?: "Could not open signer app."
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        TextButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(qrUri))
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Copy connection URI", color = PzColors.text2)
                        }
                    }
                    qrError?.let { message ->
                        Text(
                            message,
                            style = MaterialTheme.typography.labelSmall,
                            color = PzColors.expense,
                        )
                    }
                    state.error?.let { message ->
                        Text(
                            message,
                            style = MaterialTheme.typography.labelSmall,
                            color = PzColors.expense,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = remoteInput.isNotBlank() && !remoteBusy,
                    onClick = {
                        viewModel.cancelNostrConnect()
                        remoteBusy = true
                        viewModel.connectRemoteSigner(remoteInput) { connected ->
                            remoteBusy = false
                            if (connected) {
                                showRemoteSigner = false
                                remoteInput = ""
                                onDone()
                            }
                        }
                    },
                ) {
                    Text(if (remoteBusy) "Connecting…" else "Connect")
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !remoteBusy,
                    onClick = {
                        viewModel.cancelNostrConnect()
                        showRemoteSigner = false
                    },
                ) {
                    Text("Cancel")
                }
            },
        )
    }

    if (confirmGenerate) {
        AlertDialog(
            onDismissRequest = { confirmGenerate = false },
            title = { Text("Replace stored identity?") },
            text = {
                Text(
                    "Generating a new key overwrites the nsec stored on this device. If you have " +
                        "not backed up the current key, you will lose access to this identity.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmGenerate = false
                    viewModel.generateAccount()
                }) {
                    Text("Generate new key", color = PzColors.expense)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmGenerate = false }) { Text("Cancel") }
            },
        )
    }

    if (confirmForget) {
        AlertDialog(
            onDismissRequest = { confirmForget = false },
            title = { Text("Forget stored key?") },
            text = {
                Text(
                    "This permanently removes the nsec from this device. Without a backup, this " +
                        "identity cannot be recovered. Your local ledger records stay on the device.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmForget = false
                    viewModel.forgetStoredKey()
                    showSignIn = true
                }) {
                    Text("Remove key", color = PzColors.expense)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmForget = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun BrandHeader() {
    Row(
        modifier = Modifier.fillMaxWidth().widthIn(max = authContentWidth),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PzBrandMark(
            modifier = Modifier.size(width = 40.dp, height = 30.dp),
            accent = PzColors.accent,
            outlineColor = PzColors.text,
            wingColor = PzColors.surface2,
        )
        Spacer(Modifier.width(10.dp))
        Text(
            "PocketZap",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = PzColors.text,
        )
        Spacer(Modifier.weight(1f))
        Text(
            "PRIVATE FINANCE",
            style = MaterialTheme.typography.labelSmall,
            color = PzColors.muted,
        )
    }
}

@Composable
private fun CardHeader(
    icon: ImageVector,
    title: String,
    subtitle: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(PzColors.accent.copy(alpha = 0.12f))
                .border(1.dp, PzColors.accent.copy(alpha = 0.28f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = PzColors.accent,
                modifier = Modifier.size(22.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = PzColors.text,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = PzColors.text2,
            )
        }
    }
}

@Composable
private fun StoredKeyPill(text: String = "Stored securely on this device") {
    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(PzColors.income.copy(alpha = 0.10f))
            .border(1.dp, PzColors.income.copy(alpha = 0.24f), shape)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier.size(6.dp).clip(CircleShape).background(PzColors.income),
        )
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            color = PzColors.income,
        )
    }
}

@Composable
private fun LockedCard(
    remoteSession: Boolean,
    deviceAuthReady: Boolean,
    onUnlock: () -> Unit,
    onUseSecret: () -> Unit,
    onGuest: () -> Unit,
) {
    PzCard(modifier = Modifier.fillMaxWidth()) {
        CardHeader(
            icon = Icons.Filled.Lock,
            title = pzString("lock.unlockTitle"),
            subtitle = pzString("lock.unlockSub"),
        )
        StoredKeyPill(
            text = if (remoteSession) "Remote signer session stored" else "Stored securely on this device",
        )
        if (deviceAuthReady) {
            PzPrimaryButton(
                text = "Unlock PocketZap",
                onClick = onUnlock,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                "Use your fingerprint, face or device PIN.",
                style = MaterialTheme.typography.labelSmall,
                color = PzColors.muted,
            )
        } else {
            Text(
                "Device authentication is unavailable. Use your secret key backup to continue.",
                style = MaterialTheme.typography.bodySmall,
                color = PzColors.zap,
            )
            PzPrimaryButton(
                text = "Use secret key",
                onClick = onUseSecret,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        PzSecondaryButton(
            text = "Continue as guest",
            onClick = onGuest,
            modifier = Modifier.fillMaxWidth(),
        )
        if (deviceAuthReady) {
            TextButton(onClick = onUseSecret, modifier = Modifier.fillMaxWidth()) {
                Text("Use a different secret key", color = PzColors.text2)
            }
        }
    }
}

@Composable
private fun SignInCard(
    hasStoredKey: Boolean,
    locked: Boolean,
    nsecInput: String,
    revealSecret: Boolean,
    onNsecInput: (String) -> Unit,
    onToggleReveal: () -> Unit,
    onImport: () -> Unit,
    onGenerate: () -> Unit,
    onBackToUnlock: () -> Unit,
    onForget: () -> Unit,
    onGuest: () -> Unit,
    onRemoteSigner: () -> Unit,
    hasRemoteSession: Boolean,
    onReconnectRemote: () -> Unit,
) {
    PzCard(modifier = Modifier.fillMaxWidth()) {
        CardHeader(
            icon = Icons.Filled.Key,
            title = if (hasStoredKey) "Use another key" else pzString("login.title"),
            subtitle = pzString("common.tagline"),
        )
        Text(
            "Paste your nsec to restore your identity. PocketZap never sends it to a server.",
            style = MaterialTheme.typography.bodySmall,
            color = PzColors.text2,
        )
        if (hasStoredKey) {
            Text(
                "Importing replaces the key already stored here. Back up the current nsec first.",
                style = MaterialTheme.typography.labelSmall,
                color = PzColors.zap,
            )
        }
        Spacer(Modifier.height(2.dp))
        PzField(
            value = nsecInput,
            onValueChange = onNsecInput,
            label = "nsec or hex secret key",
            visualTransformation = if (revealSecret) {
                VisualTransformation.None
            } else {
                PasswordVisualTransformation()
            },
            trailingIcon = {
                IconButton(onClick = onToggleReveal) {
                    Icon(
                        imageVector = if (revealSecret) {
                            Icons.Filled.VisibilityOff
                        } else {
                            Icons.Filled.Visibility
                        },
                        contentDescription = if (revealSecret) "Hide key" else "Show key",
                        tint = PzColors.muted,
                    )
                }
            },
        )
        PzPrimaryButton(
            text = pzString("login.login"),
            enabled = nsecInput.isNotBlank(),
            onClick = onImport,
            modifier = Modifier.fillMaxWidth(),
        )
        PzSecondaryButton(
            text = pzString("login.generate"),
            onClick = onGenerate,
            modifier = Modifier.fillMaxWidth(),
        )
        if (hasRemoteSession) {
            PzSecondaryButton(
                text = "Reconnect stored signer",
                onClick = onReconnectRemote,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        TextButton(onClick = onRemoteSigner, modifier = Modifier.fillMaxWidth()) {
            Text(pzString("login.remote"), color = PzColors.accent)
        }
        if (locked && hasStoredKey) {
            TextButton(onClick = onBackToUnlock, modifier = Modifier.fillMaxWidth()) {
                Text("Back to unlock", color = PzColors.text2)
            }
        }
        if (hasStoredKey) {
            TextButton(onClick = onForget, modifier = Modifier.fillMaxWidth()) {
                Text("Forget stored key", color = PzColors.expense)
            }
        }
        TextButton(onClick = onGuest, modifier = Modifier.fillMaxWidth()) {
            Text("Continue as guest", color = PzColors.muted)
        }
    }
}

@Composable
private fun GeneratedKeyCard(
    nsec: String,
    onCopy: () -> Unit,
    onContinue: () -> Unit,
    onBackToSignIn: () -> Unit,
) {
    var revealed by rememberSaveable(nsec) { mutableStateOf(false) }
    var copied by remember(nsec) { mutableStateOf(false) }
    PzCard(modifier = Modifier.fillMaxWidth()) {
        CardHeader(
            icon = Icons.Filled.Shield,
            title = "Save your key",
            subtitle = "This nsec is shown only once. Store it offline.",
        )
        Text(
            "Anyone with this key controls your identity. PocketZap cannot recover it for you.",
            style = MaterialTheme.typography.bodySmall,
            color = PzColors.zap,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(PzColors.surface2)
                .padding(12.dp),
        ) {
            Text(
                if (revealed) nsec else "••••••••••••••••••••••••",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = PzColors.text,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = { revealed = !revealed }) {
                Icon(
                    if (revealed) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(if (revealed) "Hide" else "Reveal")
            }
        }
        PzSecondaryButton(
            text = if (copied) "Copied nsec ✓" else "Copy nsec",
            onClick = {
                onCopy()
                copied = true
            },
            modifier = Modifier.fillMaxWidth(),
        )
        PzPrimaryButton(
            text = "I saved it — continue",
            onClick = onContinue,
            modifier = Modifier.fillMaxWidth(),
        )
        TextButton(onClick = onBackToSignIn, modifier = Modifier.fillMaxWidth()) {
            Text("Back to sign in (nsec / other options)", color = PzColors.text2)
        }
    }
}

@Composable
private fun IdentityReadyCard(
    npub: String?,
    onContinue: () -> Unit,
    onSwitchAccount: () -> Unit,
) {
    PzCard(modifier = Modifier.fillMaxWidth()) {
        CardHeader(
            icon = Icons.Filled.Key,
            title = "Identity ready",
            subtitle = "Your encrypted key is loaded.",
        )
        npub?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = PzColors.muted,
            )
        }
        PzPrimaryButton(
            text = "Continue",
            onClick = onContinue,
            modifier = Modifier.fillMaxWidth(),
        )
        TextButton(onClick = onSwitchAccount, modifier = Modifier.fillMaxWidth()) {
            Text("Sign in with another nsec / options", color = PzColors.text2)
        }
    }
}


private fun qrBitmap(text: String, size: Int = 480): Bitmap? = runCatching {
    val hints = mapOf(
        EncodeHintType.MARGIN to 1,
        EncodeHintType.CHARACTER_SET to "UTF-8",
    )
    val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, hints)
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val black = 0xFF000000.toInt()
    val white = 0xFFFFFFFF.toInt()
    for (x in 0 until size) {
        for (y in 0 until size) {
            bitmap.setPixel(x, y, if (matrix[x, y]) black else white)
        }
    }
    bitmap
}.getOrNull()
