package space.bitos.pocketzap.feature.assistant

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.delay
import space.bitos.pocketzap.core.ai.AiCreditGift
import space.bitos.pocketzap.core.ai.AiCreditPack
import space.bitos.pocketzap.core.ui.PzColors
import space.bitos.pocketzap.core.ui.PzPrimaryButton
import space.bitos.pocketzap.core.ui.PzSecondaryButton
import space.bitos.pocketzap.core.ui.formatAmount

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AssistantTopupSheet(viewModel: AssistantViewModel) {
    val state = viewModel.state
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    DisposableEffect(lifecycleOwner, state.topupOrderId) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && state.topupOrderId != null) {
                viewModel.recheckTopup()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    ModalBottomSheet(
        onDismissRequest = viewModel::closeTopup,
        sheetState = sheetState,
        containerColor = PzColors.surface,
        contentColor = PzColors.text,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            TopupSheetHeader(
                balance = state.balance?.let(viewModel::formatCredits),
                showingInvoice = state.invoice != null,
                onBack = viewModel::backToPacks,
                onClose = viewModel::closeTopup,
            )

            if (state.invoice != null) {
                TopupInvoiceStep(
                    pack = state.selectedPack,
                    invoice = state.invoice,
                    phase = state.topupPhase,
                    status = state.topupStatus,
                    checking = state.checkingPayment,
                    onOpenWallet = { openLightningWallet(context, state.invoice) },
                    onRecheck = viewModel::recheckTopup,
                    onCopyInvoice = { copyToClipboard(context, state.invoice) },
                    onBackToPacks = viewModel::backToPacks,
                    onDone = viewModel::closeTopup,
                )
            } else {
                TopupPackSelectionStep(
                    packs = state.packs,
                    gifts = state.gifts,
                    giftsLoading = state.giftsLoading,
                    claimingGiftId = state.claimingGiftId,
                    giftNotice = state.giftNotice,
                    loading = state.packsLoading,
                    packsError = state.packsError,
                    creatingPackId = if (state.topupPhase == TopupPhase.CREATING) state.selectedPack?.id else null,
                    error = state.error,
                    onSelectPack = viewModel::createTopup,
                    onClaimGift = viewModel::claimGift,
                    onRetry = viewModel::retryLoadPacks,
                )
            }
        }
    }
}

@Composable
private fun TopupSheetHeader(
    balance: String?,
    showingInvoice: Boolean,
    onBack: () -> Unit,
    onClose: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (showingInvoice) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(PzColors.surface2),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Choose another pack",
                    tint = PzColors.text,
                    modifier = Modifier.size(18.dp),
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(PzColors.zap.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Bolt,
                    contentDescription = null,
                    tint = PzColors.zap,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (showingInvoice) "Pay with Lightning" else "Top up AI credits",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = PzColors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = balance?.let { "Balance: $it credits" } ?: "Lightning credit packs",
                style = MaterialTheme.typography.labelSmall,
                color = PzColors.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        IconButton(
            onClick = onClose,
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(PzColors.surface2),
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Close",
                tint = PzColors.muted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun TopupPackSelectionStep(
    packs: List<AiCreditPack>,
    gifts: List<AiCreditGift>,
    giftsLoading: Boolean,
    claimingGiftId: String?,
    giftNotice: String?,
    loading: Boolean,
    packsError: String?,
    creatingPackId: String?,
    error: String?,
    onSelectPack: (AiCreditPack) -> Unit,
    onClaimGift: (AiCreditGift) -> Unit,
    onRetry: () -> Unit,
) {
    if (giftsLoading && gifts.isEmpty()) {
        Text(
            text = "Checking for gifts…",
            fontSize = 12.sp,
            color = PzColors.muted,
        )
    }

    gifts.forEach { gift ->
        val claiming = claimingGiftId == gift.id
        val shape = RoundedCornerShape(16.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(PzColors.zap.copy(alpha = 0.08f))
                .border(1.dp, PzColors.zap.copy(alpha = 0.35f), shape)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = gift.title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = PzColors.text,
                )
                gift.message?.let { message ->
                    Text(text = message, fontSize = 12.sp, color = PzColors.muted)
                }
                Text(
                    text = "+${formatCreditNumber(gift.amountUnits)} credits",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = PzColors.zap,
                )
            }
            PzPrimaryButton(
                text = if (claiming) "Claiming…" else "Claim",
                enabled = claimingGiftId == null,
                onClick = { onClaimGift(gift) },
            )
        }
    }

    giftNotice?.let { notice ->
        Text(text = notice, fontSize = 12.sp, color = PzColors.zap, fontWeight = FontWeight.Medium)
    }

    Text(
        text = "Choose a pack. Credits are added automatically after the Lightning invoice is paid.",
        fontSize = 13.sp,
        lineHeight = 18.sp,
        color = PzColors.muted,
    )

    error?.let {
        Text(text = it, fontSize = 12.sp, color = PzColors.expense, fontWeight = FontWeight.Medium)
    }

    when {
        loading && packs.isEmpty() -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(26.dp),
                    strokeWidth = 2.5.dp,
                    color = PzColors.accent,
                )
                Text("Loading credit packs…", fontSize = 13.sp, color = PzColors.muted)
            }
        }
        packs.isEmpty() -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(PzColors.surface2)
                    .border(1.dp, PzColors.borderSoft, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = packsError ?: "No credit packs are available right now.",
                    fontSize = 13.sp,
                    color = PzColors.text2,
                    textAlign = TextAlign.Center,
                )
                PzPrimaryButton(text = "Retry", onClick = onRetry, modifier = Modifier.fillMaxWidth())
            }
        }
        else -> {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                packs.forEach { pack ->
                    val isCreating = creatingPackId == pack.id
                    val shape = RoundedCornerShape(16.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .background(PzColors.surface2)
                            .border(
                                width = 1.dp,
                                color = if (isCreating) PzColors.accent else PzColors.borderSoft,
                                shape = shape,
                            )
                            .clickable(enabled = creatingPackId == null) { onSelectPack(pack) }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = pack.label,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = PzColors.text,
                            )
                            Text(
                                text = "${formatCreditNumber(pack.credits)} credits",
                                fontSize = 12.5.sp,
                                color = PzColors.muted,
                            )
                        }

                        if (isCreating) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = PzColors.zap,
                            )
                        } else {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(PzColors.zap.copy(alpha = 0.14f))
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Bolt,
                                    contentDescription = null,
                                    tint = PzColors.zap,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = "${formatCreditNumber(pack.prices["SAT"])} sats",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = PzColors.zap,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    Text(
        text = "Zero-retention by default · pay with any Lightning wallet",
        fontSize = 11.sp,
        color = PzColors.muted,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp),
    )
}

@Composable
private fun TopupInvoiceStep(
    pack: AiCreditPack?,
    invoice: String,
    phase: TopupPhase,
    status: String?,
    checking: Boolean,
    onOpenWallet: () -> Unit,
    onRecheck: () -> Unit,
    onCopyInvoice: () -> Unit,
    onBackToPacks: () -> Unit,
    onDone: () -> Unit,
) {
    var copied by remember(invoice) { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1800)
            copied = false
        }
    }

    pack?.let {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(PzColors.surface2)
                .border(1.dp, PzColors.borderSoft, RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(it.label, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = PzColors.text)
                Text("${formatCreditNumber(it.credits)} credits", fontSize = 12.sp, color = PzColors.muted)
            }
            Text(
                text = "${formatCreditNumber(it.prices["SAT"])} sats",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = PzColors.zap,
            )
        }
    }

    val qrBitmap = remember(invoice) { generateInvoiceQr(invoice) }
    if (qrBitmap != null) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.White)
                    .border(1.dp, PzColors.borderSoft, RoundedCornerShape(18.dp))
                    .padding(12.dp),
            ) {
                Image(
                    bitmap = qrBitmap.asImageBitmap(),
                    contentDescription = "Lightning invoice QR code",
                    modifier = Modifier.size(210.dp),
                )
            }
        }
    }

    TopupStatusPill(phase = phase, status = status)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(PzColors.surface2)
            .border(1.dp, PzColors.borderSoft, RoundedCornerShape(14.dp))
            .clickable {
                onCopyInvoice()
                copied = true
            }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = shortenInvoice(invoice),
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            color = PzColors.text2,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(if (copied) PzColors.income.copy(alpha = 0.14f) else PzColors.surface)
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = if (copied) Icons.Filled.Check else Icons.Filled.ContentCopy,
                contentDescription = "Copy invoice",
                tint = if (copied) PzColors.income else PzColors.accent,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = if (copied) "Copied" else "Copy",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (copied) PzColors.income else PzColors.accent,
            )
        }
    }

    if (phase == TopupPhase.PAID) {
        PzPrimaryButton(
            text = "Done",
            onClick = onDone,
            modifier = Modifier.fillMaxWidth(),
        )
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PzPrimaryButton(
                text = "Open Lightning wallet",
                onClick = onOpenWallet,
                modifier = Modifier.fillMaxWidth(),
            )
            PzSecondaryButton(
                text = if (checking) "Checking payment…" else "I've paid — Check payment",
                enabled = !checking,
                onClick = onRecheck,
                modifier = Modifier.fillMaxWidth(),
            )
            PzSecondaryButton(
                text = "Choose another pack",
                onClick = onBackToPacks,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = "Invoices expire after about 15 minutes. Keep this sheet open to watch confirmation.",
            fontSize = 11.sp,
            color = PzColors.muted,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun TopupStatusPill(phase: TopupPhase, status: String?) {
    val label = status ?: return
    val (bg, fg) = when (phase) {
        TopupPhase.PAID -> PzColors.income.copy(alpha = 0.14f) to PzColors.income
        TopupPhase.EXPIRED, TopupPhase.FAILED -> PzColors.expense.copy(alpha = 0.12f) to PzColors.expense
        else -> PzColors.zap.copy(alpha = 0.12f) to PzColors.zap
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .background(bg)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (phase) {
            TopupPhase.PAID -> Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(16.dp),
            )
            TopupPhase.EXPIRED, TopupPhase.FAILED -> Icon(
                imageVector = Icons.Filled.ErrorOutline,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(16.dp),
            )
            else -> CircularProgressIndicator(
                modifier = Modifier.size(14.dp),
                strokeWidth = 2.dp,
                color = fg,
            )
        }
        Spacer(Modifier.size(8.dp))
        Text(
            text = label,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = fg,
        )
    }
}

private fun formatCreditNumber(raw: String?): String {
    val number = raw?.toDoubleOrNull() ?: return raw ?: "—"
    return formatAmount(number)
}

private fun shortenInvoice(invoice: String): String =
    if (invoice.length > 42) "${invoice.take(22)}…${invoice.takeLast(14)}" else invoice

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText("Lightning invoice", text))
    Toast.makeText(context, "Invoice copied", Toast.LENGTH_SHORT).show()
}

private fun openLightningWallet(context: Context, invoice: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("lightning:$invoice")).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
        .onFailure {
            copyToClipboard(context, invoice)
            Toast.makeText(context, "No Lightning wallet found — invoice copied", Toast.LENGTH_SHORT).show()
        }
}

private fun generateInvoiceQr(invoice: String, sizePx: Int = 512): Bitmap? = runCatching {
    val hints = mapOf(EncodeHintType.MARGIN to 1)
    val matrix = QRCodeWriter().encode(invoice.uppercase(), BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
    val pixels = IntArray(sizePx * sizePx)
    for (y in 0 until sizePx) {
        val offset = y * sizePx
        for (x in 0 until sizePx) {
            pixels[offset + x] = if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE
        }
    }
    Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).apply {
        setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
    }
}.getOrNull()
