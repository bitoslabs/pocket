package space.bitos.pocketzap.core.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import space.bitos.pocketzap.core.designsystem.PocketZapSpacing
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PzCard(
    modifier: Modifier = Modifier,
    contentSpacing: Dp? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = PzShapes.card
    val compact = LocalPocketZapCompact.current
    val spacing = contentSpacing ?: if (compact) 6.dp else PocketZapSpacing.sm.dp
    CompositionLocalProvider(LocalContentColor provides PzColors.text) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .clip(shape)
                .background(PzGradients.card)
                .border(1.dp, PzColors.borderSoft, shape)
                .padding(if (compact) 12.dp else PocketZapSpacing.lg.dp),
            verticalArrangement = Arrangement.spacedBy(spacing),
            content = content,
        )
    }
}

@Composable
fun PzProfileAvatar(
    name: String,
    pictureUrl: String?,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    statusColor: Color? = null,
) {
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(
                            PzColors.accent.copy(alpha = 0.24f),
                            PzColors.accent.copy(alpha = 0.10f),
                        ),
                    ),
                )
                .border(1.25.dp, PzColors.accent.copy(alpha = 0.45f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Person,
                contentDescription = name.ifBlank { "Profile" },
                tint = PzColors.accent,
                modifier = Modifier.size((size.value * 0.54f).dp),
            )
            if (!pictureUrl.isNullOrBlank()) {
                AsyncImage(
                    model = pictureUrl,
                    contentDescription = "Profile picture",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        if (statusColor != null) {
            val dotSize = (size.value * 0.28f).coerceAtLeast(8f).dp
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(dotSize)
                    .clip(CircleShape)
                    .background(statusColor)
                    .border(1.5.dp, PzColors.bg, CircleShape),
            )
        }
    }
}

/** Accent gradient hero surface for the primary balance. */
@Composable
fun PzHeroCard(
    modifier: Modifier = Modifier,
    watermark: ImageVector? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = PzShapes.hero
    val compact = LocalPocketZapCompact.current
    CompositionLocalProvider(LocalContentColor provides Color.White) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .clip(shape)
                .background(PzGradients.hero)
                .border(1.dp, Color.White.copy(alpha = 0.16f), shape),
        ) {
            if (watermark != null) {
                Icon(
                    imageVector = watermark,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.10f),
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 12.dp)
                        .size(104.dp),
                )
            }
            Column(
                modifier = Modifier.padding(if (compact) 16.dp else PocketZapSpacing.lg.dp),
                verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else PocketZapSpacing.sm.dp),
                content = content,
            )
        }
    }
}

@Composable
fun PzIconChip(
    icon: ImageVector,
    tint: Color,
    size: Int = 34,
) {
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(RoundedCornerShape((size * 0.32f).dp))
            .background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size((size * 0.44f).dp),
        )
    }
}

@Composable
fun PzAssistantButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onClick, modifier = modifier) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(PzColors.accent.copy(alpha = 0.12f), CircleShape)
                .border(1.dp, PzColors.accent.copy(alpha = 0.28f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.AutoAwesome,
                contentDescription = "AI assistant",
                tint = PzColors.accent,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** Compact top-header profile icon button that directly opens Profile & Settings. */
@Composable
fun PzProfileHeaderButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    authenticated: Boolean = false,
) {
    val context = LocalContext.current
    val snapshot = remember(context) { ProfilePreferences.create(context).snapshot() }
    val displayName = snapshot.name.ifBlank { if (authenticated) "Nostr" else "Profile" }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .semantics { contentDescription = "Profile and settings" }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        PzProfileAvatar(
            name = displayName,
            pictureUrl = snapshot.picture,
            size = size,
            statusColor = if (authenticated) PzColors.income else PzColors.accent,
        )
    }
}

/** Uniform 36dp circular action button for top pill headers. */
@Composable
fun PzHeaderIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    accentStyle: Boolean = false,
) {
    val bg = when {
        accentStyle -> PzColors.accent.copy(alpha = 0.12f)
        active -> PzColors.accent.copy(alpha = 0.14f)
        else -> PzColors.surface2.copy(alpha = 0.72f)
    }
    val tint = if (active || accentStyle) PzColors.accent else PzColors.text2
    Box(
        modifier = modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(bg)
            .then(
                if (accentStyle) {
                    Modifier.border(1.dp, PzColors.accent.copy(alpha = 0.25f), CircleShape)
                } else {
                    Modifier
                },
            )
            .semantics { this.contentDescription = contentDescription }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(18.dp),
        )
    }
}

/** Unified top-of-page pill header shared across Home, Ledger, Goals, and Journal. */
@Composable
fun PzPageHeader(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    subtitleContent: (@Composable () -> Unit)? = null,
    useGradientIcon: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(PzColors.surface)
            .border(1.dp, PzColors.borderSoft, shape)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(11.dp))
                .then(
                    if (useGradientIcon) {
                        Modifier.background(PzGradients.accent)
                    } else {
                        Modifier.background(PzColors.accent.copy(alpha = 0.14f))
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (useGradientIcon) Color.White else PzColors.accent,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = PzColors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitleContent != null) {
                subtitleContent()
            } else if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = PzColors.muted,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            content = actions,
        )
    }
}

/** Brand-consistent PocketZap filter chip using PzColors.accent instead of Material purple. */
@Composable
fun PzFilterChip(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        label = {
            Text(
                text = label,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = PzColors.surface2,
            labelColor = PzColors.text2,
            selectedContainerColor = PzColors.accent,
            selectedLabelColor = Color.White,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = PzColors.borderSoft,
            selectedBorderColor = PzColors.accent,
        ),
    )
}

/** Brand-styled confirmation dialog replacing raw Material AlertDialog. */
@Composable
fun PzConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
    cancelLabel: String = "Cancel",
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        containerColor = PzColors.surface,
        titleContentColor = PzColors.text,
        textContentColor = PzColors.text2,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = PzColors.text,
            )
        },
        text = {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = PzColors.text2,
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = confirmLabel,
                    fontWeight = FontWeight.Bold,
                    color = if (destructive) PzColors.expense else PzColors.accent,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = cancelLabel,
                    color = PzColors.muted,
                )
            }
        },
    )
}

@Composable
fun PzStatTile(
    title: String,
    value: String,
    tint: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    val shape = PzShapes.tile
    val compact = LocalPocketZapCompact.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(PzColors.surface2.copy(alpha = 0.65f))
            .border(1.dp, tint.copy(alpha = 0.18f), shape)
            .padding(if (compact) PocketZapSpacing.sm.dp else PocketZapSpacing.md.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
    ) {
        PzIconChip(icon = icon, tint = tint, size = 32)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                letterSpacing = 0.7.sp,
                color = PzColors.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun PzQuickAction(
    title: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = PzShapes.control
    Row(
        modifier = modifier
            .clip(shape)
            .background(tint.copy(alpha = 0.12f))
            .border(1.dp, tint.copy(alpha = 0.30f), shape)
            .clickable(onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(
                vertical = if (LocalPocketZapCompact.current) PocketZapSpacing.sm.dp else PocketZapSpacing.md.dp,
                horizontal = PocketZapSpacing.sm.dp,
            ),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun PzSectionTitle(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    eyebrow: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (eyebrow != null) {
            Text(
                text = eyebrow.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.9.sp,
                color = PzColors.accent,
            )
            Spacer(Modifier.height(3.dp))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = PzColors.text,
                )
                if (subtitle != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = PzColors.muted,
                    )
                }
            }
            if (actionLabel != null && onAction != null) {
                TextButton(onClick = onAction) {
                    Text(actionLabel, color = PzColors.accent)
                }
            }
        }
    }
}

@Composable
fun PzBanner(message: String, isError: Boolean = false, modifier: Modifier = Modifier) {
    val tint = if (isError) PzColors.expense else PzColors.accent
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(PzShapes.control)
            .background(tint.copy(alpha = 0.12f))
            .border(1.dp, tint.copy(alpha = 0.32f), PzShapes.control)
            .padding(if (LocalPocketZapCompact.current) PocketZapSpacing.sm.dp else PocketZapSpacing.md.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
    ) {
        Icon(
            imageVector = if (isError) Icons.Filled.Warning else Icons.Filled.Info,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = message,
            color = if (isError) PzColors.expense else PzColors.text,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
fun PzLoading(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(PocketZapSpacing.xl.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator(modifier = Modifier.size(28.dp), color = PzColors.accent)
    }
}

@Composable
fun PzSplashScreen(
    modifier: Modifier = Modifier,
    message: String? = null,
    tagline: String = "Powered by BitOS and Nostr · Bitcoin Lightning",
) {
    Box(
        modifier = modifier.fillMaxSize().background(PzColors.bg),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = PocketZapSpacing.xl.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.lg.dp),
        ) {
            Image(
                painter = painterResource(R.drawable.pz_splash_logo),
                contentDescription = "PocketZap",
                modifier = Modifier.size(112.dp),
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.xs.dp),
            ) {
                Text(
                    "PocketZap",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = PzColors.text,
                )
                Text(
                    "Sovereign ledger & private journal",
                    style = MaterialTheme.typography.bodySmall,
                    color = PzColors.text2,
                    textAlign = TextAlign.Center,
                )
                Text(
                    tagline,
                    style = MaterialTheme.typography.labelSmall,
                    color = PzColors.muted,
                    textAlign = TextAlign.Center,
                )
            }
            LinearProgressIndicator(
                modifier = Modifier.width(132.dp),
                color = PzColors.accent,
                trackColor = PzColors.surface3,
            )
            if (message != null) {
                Text(
                    message,
                    style = MaterialTheme.typography.bodySmall,
                    color = PzColors.muted,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
fun PzEmpty(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val compact = LocalPocketZapCompact.current
    Column(
        modifier = modifier.fillMaxWidth().padding(if (compact) PocketZapSpacing.lg.dp else PocketZapSpacing.xl.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
    ) {
        PzIconChip(icon = icon, tint = PzColors.muted, size = if (compact) 38 else 44)
        Text(title, style = MaterialTheme.typography.titleSmall, color = PzColors.text)
        Text(
            subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = PzColors.muted,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            PzPrimaryButton(text = actionLabel, onClick = onAction)
        }
    }
}

@Composable
fun PzField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minLines: Int = 1,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    enabled: Boolean = true,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        modifier = modifier.fillMaxWidth(),
        singleLine = singleLine,
        minLines = minLines,
        enabled = enabled,
        keyboardOptions = keyboardOptions,
        visualTransformation = visualTransformation,
        trailingIcon = trailingIcon,
        textStyle = MaterialTheme.typography.bodyMedium,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = PzColors.text,
            unfocusedTextColor = PzColors.text,
            focusedLabelColor = PzColors.accent,
            unfocusedLabelColor = PzColors.muted,
            cursorColor = PzColors.accent,
            focusedBorderColor = PzColors.accent,
            unfocusedBorderColor = PzColors.border,
            focusedContainerColor = PzColors.surface2,
            unfocusedContainerColor = PzColors.surface2,
        ),
        shape = PzShapes.control,
    )
}

@Composable
fun PzPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        modifier = modifier.height(if (LocalPocketZapCompact.current) 44.dp else 48.dp),
        enabled = enabled,
        shape = PzShapes.control,
        colors = ButtonDefaults.buttonColors(containerColor = PzColors.accent),
    ) {
        Text(text, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun PzSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.height(if (LocalPocketZapCompact.current) 44.dp else 48.dp),
        enabled = enabled,
        shape = PzShapes.control,
        border = BorderStroke(1.dp, PzColors.border),
    ) {
        Text(text, color = PzColors.text)
    }
}

@Composable
fun PzProgressBar(
    progress: Float,
    color: Color = PzColors.accent,
    modifier: Modifier = Modifier,
) {
    val animated by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 350),
        label = "progress",
    )
    LinearProgressIndicator(
        progress = { animated },
        modifier = modifier
            .fillMaxWidth()
            .height(if (LocalPocketZapCompact.current) 6.dp else 8.dp)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(
                    animated,
                    0f..1f,
                )
            },
        color = color,
        trackColor = PzColors.surface3,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PzDropdown(
    label: String,
    options: List<Pair<String, String>>,
    selectedId: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = options.firstOrNull { it.first == selectedId }?.second ?: ""
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = modifier.fillMaxWidth(),
    ) {
        OutlinedTextField(
            value = selectedLabel,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.fillMaxWidth().menuAnchor(),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = PzColors.text,
                unfocusedTextColor = PzColors.text,
                focusedLabelColor = PzColors.accent,
                unfocusedLabelColor = PzColors.muted,
                focusedBorderColor = PzColors.accent,
                unfocusedBorderColor = PzColors.border,
                focusedContainerColor = PzColors.surface2,
                unfocusedContainerColor = PzColors.surface2,
            ),
            shape = PzShapes.control,
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (id, text) ->
                DropdownMenuItem(
                    text = { Text(text, color = PzColors.text) },
                    onClick = {
                        onSelect(id)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
fun PzKeyValueRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = PzColors.text,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = PzColors.muted)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = valueColor, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun PzDivider(modifier: Modifier = Modifier) {
    Spacer(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(PzColors.borderSoft),
    )
}

fun formatAmount(value: Double, currency: String? = null): String {
    val formatter = NumberFormat.getNumberInstance(Locale.US)
    val whole = kotlin.math.abs(value) >= 1000.0 || currency == "SATS" || currency == "LAK"
    formatter.maximumFractionDigits = if (whole) 0 else 2
    formatter.minimumFractionDigits = 0
    return formatter.format(value)
}

fun formatSignedAmount(value: Double, currency: String? = null): String {
    val prefix = if (value > 0) "+" else if (value < 0) "-" else ""
    return prefix + formatAmount(kotlin.math.abs(value), currency)
}

fun formatDate(ms: Long): String {
    if (ms <= 0) return "-"
    return SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(ms))
}

fun formatDateTime(ms: Long): String {
    if (ms <= 0) return "-"
    return SimpleDateFormat("MMM d, yyyy HH:mm", Locale.getDefault()).format(Date(ms))
}

fun formatJournalDate(seconds: Long): String {
    if (seconds <= 0) return "-"
    return SimpleDateFormat("MMM d, yyyy HH:mm", Locale.getDefault()).format(Date(seconds * 1000))
}

fun txTypeLabel(type: String): String = when (type) {
    "income" -> "Income"
    "expense" -> "Expense"
    "transfer" -> "Transfer"
    "investment" -> "Investment"
    "investment_return" -> "Investment return"
    "adjustment" -> "Adjustment"
    else -> type.replace('_', ' ').replaceFirstChar { it.uppercase() }
}

@Composable
fun txTypeColor(type: String): Color = when (type) {
    "income", "investment_return" -> PzColors.income
    "expense" -> PzColors.expense
    "investment" -> PzColors.zap
    else -> PzColors.text2
}

@Composable
fun budgetHealthColor(health: String): Color = when (health) {
    "danger" -> PzColors.expense
    "warning" -> PzColors.zap
    "over_budget" -> PzColors.expense
    else -> PzColors.income
}

fun budgetHealthLabel(health: String): String = when (health) {
    "on_track" -> "On track"
    "warning" -> "Warning"
    "danger" -> "Danger"
    "over_budget" -> "Over budget"
    else -> health.replace('_', ' ').replaceFirstChar { it.uppercase() }
}
