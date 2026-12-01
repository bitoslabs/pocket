package space.bitos.pocketzap.core.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import space.bitos.pocketzap.core.designsystem.PocketZapRadius
import space.bitos.pocketzap.core.designsystem.PocketZapSpacing
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PzCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = PzColors.surface,
        contentColor = PzColors.text,
        shape = RoundedCornerShape(PocketZapRadius.card.dp),
        border = BorderStroke(1.dp, PzColors.borderSoft),
    ) {
        Column(
            modifier = Modifier.padding(PocketZapSpacing.base.dp),
            verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
            content = content,
        )
    }
}

@Composable
fun PzSectionTitle(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = PzColors.text,
        )
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction) {
                Text(actionLabel, color = PzColors.accent)
            }
        }
    }
}

@Composable
fun PzBanner(message: String, isError: Boolean = false, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = if (isError) PzColors.expense.copy(alpha = 0.15f) else PzColors.accent.copy(alpha = 0.15f),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, if (isError) PzColors.expense else PzColors.accent),
    ) {
        Text(
            text = message,
            color = if (isError) PzColors.expense else PzColors.text,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(PocketZapSpacing.md.dp),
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
fun PzEmpty(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(PocketZapSpacing.xl.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
    ) {
        Icon(icon, contentDescription = null, tint = PzColors.muted, modifier = Modifier.size(36.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, color = PzColors.text)
        Text(
            subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = PzColors.muted,
            textAlign = TextAlign.Center,
        )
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
        shape = MaterialTheme.shapes.medium,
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
        modifier = modifier,
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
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
        modifier = modifier,
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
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
    LinearProgressIndicator(
        progress = { progress.coerceIn(0f, 1f) },
        modifier = modifier.fillMaxWidth().height(8.dp),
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
            shape = MaterialTheme.shapes.medium,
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

fun txTypeColor(type: String): Color = when (type) {
    "income", "investment_return" -> PzColors.income
    "expense" -> PzColors.expense
    "investment" -> PzColors.zap
    else -> PzColors.text2
}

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
