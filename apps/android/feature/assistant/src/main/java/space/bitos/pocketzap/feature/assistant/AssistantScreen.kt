package space.bitos.pocketzap.feature.assistant

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.core.content.FileProvider
import java.io.File
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import space.bitos.pocketzap.core.ai.AiTransactionDraft
import space.bitos.pocketzap.core.ai.BuildConfig
import space.bitos.pocketzap.core.designsystem.PocketZapSpacing
import space.bitos.pocketzap.core.ui.LocalPzLocalization
import space.bitos.pocketzap.core.ui.LocalPzWindowPosture
import space.bitos.pocketzap.core.ui.PzBanner
import space.bitos.pocketzap.core.ui.PzCard
import space.bitos.pocketzap.core.ui.PzColors
import space.bitos.pocketzap.core.ui.PzHeaderIconButton
import space.bitos.pocketzap.core.ui.PzPrimaryButton
import space.bitos.pocketzap.core.ui.PzSecondaryButton
import space.bitos.pocketzap.core.ui.formatAmount
import space.bitos.pocketzap.core.ui.pzString

private val suggestionKeys = listOf(
    "ai.suggestBudget",
    "ai.suggestSpending",
    "ai.suggestZaps",
    "ai.suggestJournal",
)

@Composable
fun AssistantScreen(
    onBack: () -> Unit = {},
    viewModel: AssistantViewModel = viewModel(),
) {
    val state = viewModel.state
    val listState = rememberLazyListState()
    var draft by rememberSaveable { mutableStateOf("") }
    var attachment by remember { mutableStateOf<ComposerImage?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var isInputFocused by remember { mutableStateOf(false) }
    val windowPosture = LocalPzWindowPosture.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val imeBottom = WindowInsets.ime.getBottom(density)
    val scope = rememberCoroutineScope()
    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val image = withContext(Dispatchers.IO) { prepareImage(context, uri) }
                if (image != null) {
                    attachment = image
                } else {
                    Toast.makeText(context, "Could not read that image", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (success && uri != null) {
            scope.launch {
                val image = withContext(Dispatchers.IO) { prepareImage(context, uri) }
                if (image != null) {
                    attachment = image
                } else {
                    Toast.makeText(context, "Could not read captured photo", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    val launchCamera: () -> Unit = {
        runCatching {
            val dir = File(context.cacheDir, "camera_captures").apply { mkdirs() }
            val photoFile = File(dir, "receipt_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                photoFile,
            )
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        }.onFailure {
            Toast.makeText(context, "Camera is not available", Toast.LENGTH_SHORT).show()
        }
    }
    val cameraPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCamera()
        } else {
            Toast.makeText(context, "Camera permission is required to take a photo", Toast.LENGTH_SHORT).show()
        }
    }
    val speechLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (spoken.isNotEmpty()) {
                draft = listOf(draft.trim(), spoken).filter { it.isNotEmpty() }.joinToString(" ")
            }
        }
    }
    val localization = LocalPzLocalization.current
    val listeningPrompt = pzString("ai.listening")
    val startSpeech: () -> Unit = {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localization.language.bcp47)
            putExtra(RecognizerIntent.EXTRA_PROMPT, listeningPrompt)
        }
        runCatching { speechLauncher.launch(intent) }
            .onFailure {
                Toast.makeText(context, "Voice input is not available", Toast.LENGTH_SHORT).show()
            }
    }
    val micPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startSpeech()
        } else {
            Toast.makeText(context, "Microphone permission was denied", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(state.messages.size, imeBottom) {
        if (state.messages.isNotEmpty()) {
            listState.animateScrollToItem(state.messages.lastIndex)
        }
    }

    LaunchedEffect(state.messages.lastOrNull()?.text) {
        val last = state.messages.lastOrNull() ?: return@LaunchedEffect
        if (last.streaming) {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            if (lastVisible >= state.messages.lastIndex - 1) {
                listState.scrollToItem(state.messages.lastIndex)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PzColors.bg),
    ) {
        val headerShape = RoundedCornerShape(20.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PocketZapSpacing.lg.dp, vertical = PocketZapSpacing.md.dp)
                .clip(headerShape)
                .background(PzColors.surface)
                .border(1.dp, PzColors.borderSoft, headerShape)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PzHeaderIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                onClick = onBack,
            )
            Column(Modifier.weight(1f)) {
                Text(
                    pzString("ai.chatTitle"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = PzColors.text,
                    maxLines = 1,
                )
                Text(
                    state.balance?.let { "${viewModel.formatCredits(it)} credits · ${pzString("ai.private")}" }
                        ?: pzString("ai.chatSub"),
                    style = MaterialTheme.typography.labelSmall,
                    color = PzColors.muted,
                    maxLines = 1,
                )
            }
            PzHeaderIconButton(
                icon = Icons.Filled.Edit,
                contentDescription = "New chat",
                onClick = {
                    viewModel.newChat()
                    draft = ""
                    attachment = null
                },
            )
            if (!BuildConfig.STORE_BUILD) {
                PzHeaderIconButton(
                    icon = Icons.Filled.Bolt,
                    contentDescription = "Top up AI credits",
                    accentStyle = true,
                    onClick = viewModel::openTopup,
                )
            }
        }

        state.error?.let {
            PzBanner(message = it, isError = true, modifier = Modifier.padding(horizontal = PocketZapSpacing.lg.dp))
            Spacer(Modifier.height(8.dp))
        }

        if (!state.authenticated) {
            ConnectCard(modifier = Modifier.padding(16.dp))
        } else if (state.messages.isEmpty()) {
            EmptyState(
                prompt = { text ->
                    draft = text
                    viewModel.send(text)
                },
                modifier = Modifier.weight(1f),
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(
                    horizontal = PocketZapSpacing.lg.dp,
                    vertical = PocketZapSpacing.sm.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.md.dp),
            ) {
                items(state.messages, key = { it.id }) { message ->
                    MessageRow(
                        message = message,
                        onSave = { viewModel.saveProposal(message) },
                        onDiscard = { viewModel.discardProposal(message) },
                    )
                }
            }
        }

        if (state.authenticated) {
            if (windowPosture.isTabletop) {
                Spacer(Modifier.height(windowPosture.hingeHeightDp.coerceAtLeast(12.dp)))
            }
            val canSend = draft.isNotBlank() || attachment != null
            val composerShape = RoundedCornerShape(22.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PzColors.bg)
                    .navigationBarsPadding()
                    .imePadding(),
            ) {
                HorizontalDivider(color = PzColors.borderSoft)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .clip(composerShape)
                        .background(PzColors.surface)
                        .border(
                            width = if (isInputFocused) 1.5.dp else 1.dp,
                            color = if (isInputFocused) PzColors.accent else PzColors.border,
                            shape = composerShape,
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    attachment?.let { image ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Image(
                                bitmap = image.bitmap.asImageBitmap(),
                                contentDescription = "Attached image",
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(10.dp)),
                                contentScale = ContentScale.Crop,
                            )
                            Text("Photo", fontSize = 12.sp, color = PzColors.text2, modifier = Modifier.weight(1f))
                            IconButton(onClick = { attachment = null }) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = "Remove image",
                                    tint = PzColors.text2,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                    BasicTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        enabled = !state.busy,
                        textStyle = TextStyle(color = PzColors.text, fontSize = 15.sp, lineHeight = 22.sp),
                        cursorBrush = SolidColor(PzColors.accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 24.dp, max = 132.dp)
                            .onFocusChanged { isInputFocused = it.isFocused },
                        decorationBox = { inner ->
                            Box {
                                if (draft.isEmpty()) {
                                    Text(
                                        pzString("ai.placeholder"),
                                        color = PzColors.muted,
                                        fontSize = 15.sp,
                                    )
                                }
                                inner()
                            }
                        },
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        IconButton(
                            onClick = {
                                imagePicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                Icons.Filled.Image,
                                contentDescription = pzString("ai.attachImage"),
                                tint = PzColors.text2,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        IconButton(
                            onClick = {
                                if (context.checkSelfPermission(Manifest.permission.CAMERA) ==
                                    PackageManager.PERMISSION_GRANTED
                                ) {
                                    launchCamera()
                                } else {
                                    cameraPermission.launch(Manifest.permission.CAMERA)
                                }
                            },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                Icons.Filled.PhotoCamera,
                                contentDescription = pzString("ai.takePhoto"),
                                tint = PzColors.text2,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        IconButton(
                            onClick = {
                                if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
                                    PackageManager.PERMISSION_GRANTED
                                ) {
                                    startSpeech()
                                } else {
                                    micPermission.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                Icons.Filled.Mic,
                                contentDescription = "Voice input",
                                tint = PzColors.text2,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        if (state.busy) {
                            IconButton(
                                onClick = viewModel::stop,
                                modifier = Modifier
                                    .size(36.dp)
                                    .background(PzColors.surface2, CircleShape),
                            ) {
                                Icon(
                                    Icons.Filled.Stop,
                                    contentDescription = "Stop",
                                    tint = PzColors.text,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        } else {
                            IconButton(
                                onClick = {
                                    val text = draft
                                    val image = attachment?.dataUrl
                                    draft = ""
                                    attachment = null
                                    viewModel.send(text, image)
                                },
                                enabled = canSend,
                                modifier = Modifier
                                    .size(36.dp)
                                    .background(
                                        if (canSend) PzColors.accent else PzColors.surface2,
                                        CircleShape,
                                    ),
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "Send",
                                    tint = if (canSend) Color.White else PzColors.muted,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (state.showTopup) {
        AssistantTopupSheet(viewModel = viewModel)
    }
}

private data class ComposerImage(val dataUrl: String, val bitmap: Bitmap)

private fun prepareImage(context: android.content.Context, uri: Uri): ComposerImage? {
    return runCatching {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        if (bytes.size > 8 * 1024 * 1024) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1536) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
        val scale = minOf(1f, 1536f / maxOf(decoded.width, decoded.height))
        val bitmap = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                decoded,
                (decoded.width * scale).toInt().coerceAtLeast(1),
                (decoded.height * scale).toInt().coerceAtLeast(1),
                true,
            )
        } else {
            decoded
        }
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 84, out)
        val jpeg = out.toByteArray()
        ComposerImage(
            dataUrl = "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(jpeg),
            bitmap = bitmap,
        )
    }.getOrNull()
}

private fun decodeDataUrl(dataUrl: String): Bitmap? {
    val marker = dataUrl.indexOf("base64,")
    if (marker < 0) return null
    return runCatching {
        val bytes = Base64.getDecoder().decode(dataUrl.substring(marker + 7))
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }.getOrNull()
}

@Composable
private fun ConnectCard(modifier: Modifier = Modifier) {
    PzCard(modifier = modifier) {
        Text(pzString("ai.connectTitle"), fontWeight = FontWeight.Bold, color = PzColors.text)
        Text(
            pzString("ai.connectBody"),
            fontSize = 12.sp,
            color = PzColors.muted,
        )
    }
}

@Composable
private fun EmptyState(prompt: (String) -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(PzColors.accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = PzColors.accent)
        }
        Spacer(Modifier.height(12.dp))
        Text(pzString("ai.emptyTitle"), fontWeight = FontWeight.Bold, fontSize = 20.sp, color = PzColors.text)
        Spacer(Modifier.height(6.dp))
        Text(
            pzString("ai.emptyBody"),
            fontSize = 12.sp,
            color = PzColors.muted,
        )
        Spacer(Modifier.height(18.dp))
        val localizedSuggestions = suggestionKeys.map { pzString(it) }
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            localizedSuggestions.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    pair.forEach { text ->
                        val cardShape = RoundedCornerShape(16.dp)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(cardShape)
                                .background(PzColors.surface)
                                .border(1.dp, PzColors.borderSoft, cardShape)
                                .clickable { prompt(text) }
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(PzColors.accent.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    tint = PzColors.accent,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                            Text(
                                text = text,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = PzColors.text,
                                lineHeight = 18.sp,
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            "Zero-retention by default · aggregates only · no private keys",
            fontSize = 10.sp,
            color = PzColors.muted,
        )
    }
}

@Composable
private fun MessageRow(
    message: AssistantMessage,
    onSave: () -> Unit,
    onDiscard: () -> Unit,
) {
    when (message.role) {
        AssistantMessage.Role.USER -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            val bitmap = remember(message.imageDataUrl) {
                message.imageDataUrl?.let(::decodeDataUrl)
            }
            Column(
                modifier = Modifier
                    .widthIn(max = 300.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(PzColors.accent)
                    .padding(horizontal = 13.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                bitmap?.let {
                    Image(
                        bitmap = it.asImageBitmap(),
                        contentDescription = "Attached image",
                        modifier = Modifier
                            .widthIn(max = 240.dp)
                            .clip(RoundedCornerShape(10.dp)),
                        contentScale = ContentScale.FillWidth,
                    )
                }
                Text(message.text, color = Color.White)
            }
        }
        AssistantMessage.Role.ASSISTANT -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
            val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
            var copied by remember(message.id) { mutableStateOf(false) }
            Column(
                modifier = Modifier
                    .widthIn(max = 320.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(PzColors.surface)
                    .border(1.dp, PzColors.borderSoft, RoundedCornerShape(16.dp))
                    .padding(horizontal = 13.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (message.text.isEmpty() && message.streaming) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 2.dp)
                        Text("Thinking…", fontSize = 12.sp, color = PzColors.muted)
                    }
                } else {
                    AssistantMarkdownText(
                        markdown = message.text,
                        streaming = message.streaming,
                    )
                    if (!message.streaming && message.text.isNotBlank()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            Text(
                                text = if (copied) "Copied ✓" else "Copy",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = if (copied) PzColors.income else PzColors.muted,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        clipboard.setText(androidx.compose.ui.text.AnnotatedString(message.text))
                                        copied = true
                                    }
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }
        }
        AssistantMessage.Role.TOOL -> Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .border(1.dp, PzColors.borderSoft, RoundedCornerShape(50))
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = PzColors.accent, modifier = Modifier.size(12.dp))
            Text(toolLabel(message.toolName), fontSize = 10.sp, color = PzColors.muted, fontWeight = FontWeight.SemiBold)
        }
        AssistantMessage.Role.PROPOSAL -> ProposalCard(message, onSave, onDiscard)
    }
}

@Composable
private fun ProposalCard(message: AssistantMessage, onSave: () -> Unit, onDiscard: () -> Unit) {
    val draft: AiTransactionDraft = message.draft ?: return
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(PzColors.accent.copy(alpha = 0.08f))
            .border(1.dp, PzColors.accent.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Filled.Bolt, contentDescription = null, tint = PzColors.accent, modifier = Modifier.size(14.dp))
            Text("Transaction draft", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = PzColors.accent)
        }
        Text(
            "${formatAmount(draft.amount.toDoubleOrNull() ?: 0.0)} ${draft.currency}",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = PzColors.text,
        )
        draft.category?.takeIf { it.isNotBlank() }?.let {
            Text("Category: $it", fontSize = 12.sp, color = PzColors.text2)
        }
        draft.note?.takeIf { it.isNotBlank() }?.let {
            Text(it, fontSize = 12.sp, color = PzColors.text2)
        }
        if (message.saved) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = PzColors.income, modifier = Modifier.size(15.dp))
                Text("Saved", fontSize = 12.sp, color = PzColors.income, fontWeight = FontWeight.SemiBold)
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PzPrimaryButton("Save as expense", onClick = onSave)
                PzSecondaryButton("Discard", onClick = onDiscard)
            }
        }
    }
}

private fun toolLabel(name: String?): String = when (name) {
    "get_monthly_budget_status" -> "Checking budgets…"
    "get_spending_by_category" -> "Adding up spending…"
    "get_zap_summary" -> "Counting zaps…"
    "search_journal_notes" -> "Searching private notes…"
    "propose_transaction" -> "Preparing a transaction draft…"
    else -> "Reading local data…"
}
