package space.bitos.pocketzap.feature.settings

import android.content.ClipData
import android.content.ClipDescription
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SpaceDashboard
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.TextFormat
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.util.Locale
import space.bitos.pocketzap.core.designsystem.PocketZapSpacing
import space.bitos.pocketzap.core.rustbridge.AssetPosition
import space.bitos.pocketzap.core.rustbridge.AssetSubtypes
import space.bitos.pocketzap.core.rustbridge.Category
import space.bitos.pocketzap.core.rustbridge.InvestmentAsset
import space.bitos.pocketzap.core.rustbridge.LedgerAccount
import space.bitos.pocketzap.core.rustbridge.newRecordId
import space.bitos.pocketzap.core.security.BiometricGate
import space.bitos.pocketzap.core.ui.LocalPocketZapPalette
import space.bitos.pocketzap.core.ui.LocalPocketZapThemeController
import space.bitos.pocketzap.core.ui.LocalPzLocalization
import space.bitos.pocketzap.core.ui.PzLanguage
import space.bitos.pocketzap.core.ui.pzString
import space.bitos.pocketzap.core.ui.PzAccentPreset
import space.bitos.pocketzap.core.ui.PzAccents
import space.bitos.pocketzap.core.ui.PzAssistantButton
import space.bitos.pocketzap.core.ui.PzBanner
import space.bitos.pocketzap.core.ui.PzCard
import space.bitos.pocketzap.core.ui.PzColors
import space.bitos.pocketzap.core.ui.PzConfirmDialog
import space.bitos.pocketzap.core.ui.PzDivider
import space.bitos.pocketzap.core.ui.PzDropdown
import space.bitos.pocketzap.core.ui.PzEmpty
import space.bitos.pocketzap.core.ui.PzField
import space.bitos.pocketzap.core.ui.PzFilterChip
import space.bitos.pocketzap.core.ui.PzFontStyle
import space.bitos.pocketzap.core.ui.PzIconChip
import space.bitos.pocketzap.core.ui.PzKeyValueRow
import space.bitos.pocketzap.core.ui.PzLoading
import space.bitos.pocketzap.core.ui.PzPrimaryButton
import space.bitos.pocketzap.core.ui.PzProfileAvatar
import space.bitos.pocketzap.core.ui.PzSecondaryButton
import space.bitos.pocketzap.core.ui.PzSectionTitle
import space.bitos.pocketzap.core.ui.PzTextSize
import space.bitos.pocketzap.core.ui.PzThemeMode
import space.bitos.pocketzap.core.ui.formatAmount
import space.bitos.pocketzap.core.ui.formatDateTime


@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AppearanceSection() {
    val controller = LocalPocketZapThemeController.current ?: return
    val state = controller.state
    var showCustomPicker by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.lg.dp)) {
        SettingsGroup(pzString("profile.appearance")) {
            PzThemeMode.entries.forEachIndexed { index, mode ->
                ThemeModeRow(
                    icon = when (mode) {
                        PzThemeMode.System -> Icons.Filled.PhoneAndroid
                        PzThemeMode.Light -> Icons.Filled.LightMode
                        PzThemeMode.Dark -> Icons.Filled.DarkMode
                    },
                    title = mode.label,
                    subtitle = when (mode) {
                        PzThemeMode.System -> "Follow system setting"
                        PzThemeMode.Light -> "Always light theme"
                        PzThemeMode.Dark -> "Always dark theme"
                    },
                    selected = state.mode == mode,
                    onClick = { controller.setMode(mode) },
                )
                if (index < PzThemeMode.entries.lastIndex) PzDivider()
            }
        }

        SettingsGroup(pzString("profile.accentColor")) {
            val selectedName = PzAccents.presets.firstOrNull {
                it.hex.equals(state.accentHex, ignoreCase = true)
            }?.name
            val accentPreview = runCatching {
                Color(android.graphics.Color.parseColor(state.accentHex))
            }.getOrDefault(PzColors.accent)

            Column(
                modifier = Modifier.padding(vertical = PocketZapSpacing.xs.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Accent color",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = PzColors.text,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        "${selectedName ?: "Custom"} · ${state.accentHex.uppercase()}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = PzColors.accent,
                        maxLines = 1,
                    )
                }

                Text(
                    "Used for buttons, selected tabs, switches, and highlights.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PzColors.muted,
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PzAccents.presets.forEach { preset ->
                        AccentSwatch(
                            preset = preset,
                            selected = state.accentHex.equals(preset.hex, ignoreCase = true),
                            onClick = { controller.setAccent(preset.hex) },
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(PzColors.surface2)
                        .border(1.dp, PzColors.borderSoft, RoundedCornerShape(12.dp))
                        .clickable { showCustomPicker = true }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(accentPreview)
                            .border(1.dp, Color.Black.copy(alpha = 0.12f), CircleShape),
                    )
                    Spacer(Modifier.width(PocketZapSpacing.sm.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Custom color",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = PzColors.text,
                        )
                        Text(
                            state.accentHex.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = PzColors.muted,
                        )
                    }
                    Icon(
                        Icons.Filled.Palette,
                        contentDescription = null,
                        tint = PzColors.accent,
                        modifier = Modifier.size(18.dp),
                    )
                }

                TextButton(
                    onClick = {
                        controller.setMode(PzThemeMode.Light)
                        controller.setAccent(PzAccents.DEFAULT_HEX)
                        controller.setFont(PzFontStyle.System)
                        controller.setTextSize(PzTextSize.Default)
                        controller.setCompact(false)
                    },
                ) {
                    Text("Reset to reference", color = PzColors.accent)
                }
            }
        }

        SettingsGroup("Display") {
            SettingsControlRow(
                icon = Icons.Filled.FormatSize,
                title = "Font Size",
                subtitle = "Adjust text size across the app",
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(PzColors.surface2)
                        .border(1.dp, PzColors.borderSoft, RoundedCornerShape(10.dp)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PzTextSize.entries.forEach { size ->
                        val selected = state.textSize == size
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(9.dp))
                                .background(
                                    if (selected) PzColors.accent.copy(alpha = 0.16f) else Color.Transparent,
                                )
                                .clickable { controller.setTextSize(size) }
                                .heightIn(min = 44.dp)
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                size.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) PzColors.accent else PzColors.text2,
                            )
                        }
                    }
                }
            }
            PzDivider()
            SettingsControlRow(
                icon = Icons.Filled.SpaceDashboard,
                title = "Compact Mode",
                subtitle = "Reduce spacing for denser screens.",
            ) {
                Switch(
                    checked = state.compact,
                    onCheckedChange = controller::setCompact,
                    colors = SwitchDefaults.colors(checkedTrackColor = PzColors.accent),
                )
            }
            PzDivider()
            Column(
                modifier = Modifier.padding(vertical = PocketZapSpacing.sm.dp + 2.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconChip(Icons.Filled.TextFormat)
                    Spacer(Modifier.width(PocketZapSpacing.md.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Typeface",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = PzColors.text,
                        )
                        Text(
                            "System, Chanthavong, Serif, Mono, Playful",
                            style = MaterialTheme.typography.labelSmall,
                            color = PzColors.muted,
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PzFontStyle.entries.chunked(3).forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            row.forEach { font ->
                                AppearanceChoice(
                                    text = font.label,
                                    selected = state.font == font,
                                    modifier = Modifier.weight(1f),
                                ) { controller.setFont(font) }
                            }
                            repeat(3 - row.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCustomPicker) {
        CustomAccentSheet(
            initialHex = state.accentHex,
            onDismiss = { showCustomPicker = false },
            onApply = { hex ->
                controller.setAccent(hex)
                showCustomPicker = false
            },
        )
    }
}

@Composable
private fun ThemeModeRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = PocketZapSpacing.sm.dp + 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconChip(icon)
        Spacer(Modifier.width(PocketZapSpacing.md.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = PzColors.text,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = PzColors.muted,
            )
        }
        RadioButton(
            selected = selected,
            onClick = onClick,
            colors = RadioButtonDefaults.colors(
                selectedColor = PzColors.accent,
                unselectedColor = PzColors.muted,
            ),
        )
    }
}

@Composable
private fun SettingsControlRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    control: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = PocketZapSpacing.sm.dp + 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconChip(icon)
        Spacer(Modifier.width(PocketZapSpacing.md.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = PzColors.text,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = PzColors.muted,
            )
        }
        Spacer(Modifier.width(PocketZapSpacing.sm.dp))
        control()
    }
}

@Composable
private fun IconChip(icon: ImageVector) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(PzColors.accent.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = PzColors.accent, modifier = Modifier.size(19.dp))
    }
}

@Composable
private fun AccentSwatch(
    preset: PzAccentPreset,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val color = runCatching {
        Color(android.graphics.Color.parseColor(preset.hex))
    }.getOrDefault(PzColors.accent)
    val checkColor = if (color.luminance() > 0.45f) {
        Color.Black.copy(alpha = 0.78f)
    } else {
        Color.White
    }

    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .semantics { contentDescription = "${preset.name} accent" },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(color)
                .border(1.dp, Color.Black.copy(alpha = 0.12f), CircleShape),
        )
        if (selected) {
            Icon(
                Icons.Filled.Check,
                contentDescription = null,
                tint = checkColor,
                modifier = Modifier.size(18.dp),
            )
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .border(2.dp, PzColors.text, CircleShape),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomAccentSheet(
    initialHex: String,
    onDismiss: () -> Unit,
    onApply: (String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val initialColor = remember(initialHex) {
        parseAccentColor(initialHex) ?: Color(0xFF22D3EE)
    }
    val initialHsv = remember(initialColor) {
        FloatArray(3).also { android.graphics.Color.colorToHSV(initialColor.toArgb(), it) }
    }
    var hue by remember(initialHex) { mutableStateOf(initialHsv[0]) }
    var saturation by remember(initialHex) { mutableStateOf(initialHsv[1]) }
    var brightness by remember(initialHex) { mutableStateOf(initialHsv[2]) }
    var hexInput by remember(initialHex) { mutableStateOf(initialHex.uppercase()) }

    val selectedColor = Color.hsv(hue, saturation, brightness)
    val onColor = if (selectedColor.luminance() > 0.45f) {
        Color.Black.copy(alpha = 0.78f)
    } else {
        Color.White
    }
    val contrast = whiteContrast(selectedColor)
    val hexIsValid = parseAccentColor(hexInput) != null

    fun syncFromHex(raw: String) {
        val parsed = parseAccentColor(raw) ?: return
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(parsed.toArgb(), hsv)
        hue = hsv[0]
        saturation = hsv[1]
        brightness = hsv[2]
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = { BottomSheetDefaults.DragHandle() },
        containerColor = PzColors.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = PocketZapSpacing.lg.dp)
                .padding(bottom = PocketZapSpacing.xl.dp),
            verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.lg.dp),
        ) {
            Text(
                "Custom accent",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = PzColors.text,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.md.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(selectedColor)
                        .border(1.dp, Color.Black.copy(alpha = 0.12f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = null,
                        tint = onColor,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        colorToHex(selectedColor),
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        color = PzColors.text,
                    )
                    Text(
                        "Accent preview",
                        style = MaterialTheme.typography.labelSmall,
                        color = PzColors.muted,
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "Zap",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = onColor,
                            modifier = Modifier
                                .background(selectedColor, RoundedCornerShape(50))
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                        )
                        Text(
                            "Selected",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = selectedColor,
                            modifier = Modifier
                                .background(selectedColor.copy(alpha = 0.14f), RoundedCornerShape(50))
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            }

            SaturationValueBox(
                hue = hue,
                saturation = saturation,
                brightness = brightness,
                onPick = { nextSaturation, nextBrightness ->
                    saturation = nextSaturation
                    brightness = nextBrightness
                    hexInput = colorToHex(Color.hsv(hue, nextSaturation, nextBrightness))
                },
            )

            HueBar(
                hue = hue,
                onPick = { nextHue ->
                    hue = nextHue
                    hexInput = colorToHex(Color.hsv(nextHue, saturation, brightness))
                },
            )

            PzField(
                value = hexInput,
                onValueChange = { raw ->
                    hexInput = raw
                    syncFromHex(raw)
                },
                label = "Hex color",
            )

            if (!hexIsValid) {
                Text(
                    "Enter a hex color like #22D3EE.",
                    style = MaterialTheme.typography.labelSmall,
                    color = PzColors.expense,
                )
            }

            if (contrast < 3f) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(PzColors.expense.copy(alpha = 0.08f))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        "White text on this accent is low contrast (${String.format(Locale.US, "%.1f", contrast)}:1).",
                        style = MaterialTheme.typography.labelSmall,
                        color = PzColors.expense,
                    )
                    TextButton(
                        onClick = {
                            darkenForContrast(colorToHex(selectedColor))?.let { deeper ->
                                hexInput = deeper
                                syncFromHex(deeper)
                            }
                        },
                        contentPadding = PaddingValues(0.dp),
                    ) {
                        Text(
                            "Use a deeper shade",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = PzColors.accent,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
            ) {
                PzSecondaryButton(
                    text = "Cancel",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
                PzPrimaryButton(
                    text = "Apply",
                    onClick = {
                        onApply(colorToHex(selectedColor))
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f),
                    enabled = hexIsValid,
                )
            }
        }
    }
}

@Composable
private fun SaturationValueBox(
    hue: Float,
    saturation: Float,
    brightness: Float,
    onPick: (Float, Float) -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(170.dp)
            .clip(RoundedCornerShape(14.dp))
            .pointerInput(Unit) {
                fun update(position: Offset) {
                    val width = size.width.toFloat()
                    val height = size.height.toFloat()
                    if (width <= 0f || height <= 0f) return
                    onPick(
                        (position.x / width).coerceIn(0f, 1f),
                        1f - (position.y / height).coerceIn(0f, 1f),
                    )
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    update(down.position)
                    down.consume()
                    do {
                        val event = awaitPointerEvent()
                        event.changes.forEach { change ->
                            if (change.pressed) {
                                update(change.position)
                                change.consume()
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Brush.horizontalGradient(listOf(Color.White, Color.hsv(hue, 1f, 1f))))
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))

            val x = saturation.coerceIn(0f, 1f) * size.width
            val y = (1f - brightness.coerceIn(0f, 1f)) * size.height
            val center = Offset(x, y)
            drawCircle(
                color = Color.White,
                radius = 9.dp.toPx(),
                center = center,
                style = Stroke(width = 2.dp.toPx()),
            )
            drawCircle(
                color = Color.Black.copy(alpha = 0.35f),
                radius = 10.dp.toPx(),
                center = center,
                style = Stroke(width = 1.dp.toPx()),
            )
        }
    }
}

@Composable
private fun HueBar(
    hue: Float,
    onPick: (Float) -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)
            .clip(RoundedCornerShape(14.dp))
            .pointerInput(Unit) {
                fun update(position: Offset) {
                    if (size.width <= 0) return
                    onPick((position.x / size.width.toFloat()).coerceIn(0f, 1f) * 360f)
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    update(down.position)
                    down.consume()
                    do {
                        val event = awaitPointerEvent()
                        event.changes.forEach { change ->
                            if (change.pressed) {
                                update(change.position)
                                change.consume()
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(
                Brush.horizontalGradient(
                    listOf(
                        Color.Red,
                        Color.Yellow,
                        Color.Green,
                        Color.Cyan,
                        Color.Blue,
                        Color.Magenta,
                        Color.Red,
                    ),
                ),
            )
            val x = (hue / 360f).coerceIn(0f, 1f) * size.width
            val center = Offset(x, size.height / 2f)
            drawCircle(
                color = Color.White,
                radius = 8.dp.toPx(),
                center = center,
                style = Stroke(width = 2.dp.toPx()),
            )
            drawCircle(
                color = Color.Black.copy(alpha = 0.35f),
                radius = 9.dp.toPx(),
                center = center,
                style = Stroke(width = 1.dp.toPx()),
            )
        }
    }
}

private fun colorToHex(color: Color): String =
    String.format(Locale.US, "#%06X", 0xFFFFFF and color.toArgb())

private fun parseAccentColor(raw: String): Color? {
    var value = raw.trim().removePrefix("#")
    if (value.length == 3) value = value.map { "$it$it" }.joinToString("")
    if (value.length != 6) return null
    return runCatching { Color(android.graphics.Color.parseColor("#$value")) }.getOrNull()
}

private fun whiteContrast(color: Color): Float =
    1.05f / (color.luminance() + 0.05f)

private fun darkenForContrast(hex: String): String? {
    var color = runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrNull() ?: return null
    var steps = 0
    while (whiteContrast(color) < 3f && steps < 12) {
        color = lerp(color, Color.Black, 0.15f)
        steps++
    }
    return colorToHex(color)
}


@Composable
internal fun AppearanceChoice(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (selected) PzColors.accent.copy(alpha = 0.14f) else PzColors.surface2)
            .border(
                width = 1.dp,
                color = if (selected) PzColors.accent.copy(alpha = 0.45f) else PzColors.borderSoft,
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) PzColors.accent else PzColors.text2,
        )
    }
}

