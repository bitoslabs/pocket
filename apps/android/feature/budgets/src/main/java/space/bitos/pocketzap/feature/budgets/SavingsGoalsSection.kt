package space.bitos.pocketzap.feature.budgets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import space.bitos.pocketzap.core.designsystem.PocketZapSpacing
import space.bitos.pocketzap.core.rustbridge.GoalProgress
import space.bitos.pocketzap.core.rustbridge.SavingsGoal
import space.bitos.pocketzap.core.rustbridge.newRecordId
import space.bitos.pocketzap.core.ui.PzCard
import space.bitos.pocketzap.core.ui.PzColors
import space.bitos.pocketzap.core.ui.PzDropdown
import space.bitos.pocketzap.core.ui.PzField
import space.bitos.pocketzap.core.ui.PzPrimaryButton
import space.bitos.pocketzap.core.ui.PzProgressBar
import space.bitos.pocketzap.core.ui.PzSecondaryButton
import space.bitos.pocketzap.core.ui.formatAmount

@Composable
internal fun SavingsGoalCard(
    goal: SavingsGoal,
    progress: GoalProgress?,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val pct = ((progress?.percentage ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f)
    val completed = progress?.completed ?: goal.isCompleted
    val barColor = if (completed) PzColors.income else PzColors.accent

    PzCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp),
                modifier = Modifier.weight(1f),
            ) {
                Text(goal.icon.ifBlank { "🎯" }, style = MaterialTheme.typography.titleMedium)
                Column {
                    Text(
                        goal.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = PzColors.text,
                    )
                    Text(
                        "${formatAmount(goal.currentAmount)} / ${formatAmount(goal.targetAmount)} ${goal.currency}",
                        style = MaterialTheme.typography.bodySmall,
                        color = PzColors.muted,
                    )
                }
            }
            Text(
                if (completed) "Done" else "${(pct * 100).toInt()}%",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = barColor,
            )
            IconButton(onClick = onEdit) {
                Icon(Icons.Filled.Edit, contentDescription = "Edit", tint = PzColors.accent)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = PzColors.expense)
            }
        }
        PzProgressBar(progress = pct, color = barColor)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SavingsGoalEditorSheet(
    initial: SavingsGoal?,
    onDismiss: () -> Unit,
    onSave: (SavingsGoal) -> Unit,
) {
    var name by remember(initial?.id) { mutableStateOf(initial?.name ?: "") }
    var targetText by remember(initial?.id) { mutableStateOf(initial?.targetAmount?.toString() ?: "") }
    var currentText by remember(initial?.id) { mutableStateOf(initial?.currentAmount?.toString() ?: "0") }
    var currency by remember(initial?.id) { mutableStateOf(initial?.currency ?: "SATS") }
    var icon by remember(initial?.id) { mutableStateOf(initial?.icon ?: "🎯") }

    val currencies = listOf("SATS", "BTC", "LAK", "THB", "USD", "EUR", "JPY").map { it to it }
    val target = targetText.toDoubleOrNull() ?: 0.0
    val current = (currentText.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
    val canSave = name.isNotBlank() && target > 0.0
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = PzColors.surface,
        contentColor = PzColors.text,
        scrimColor = Color.Black.copy(alpha = 0.45f),
        dragHandle = { BottomSheetDefaults.DragHandle(color = PzColors.border) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = PocketZapSpacing.lg.dp)
                .padding(bottom = PocketZapSpacing.xl.dp)
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(PocketZapSpacing.md.dp),
        ) {
            Text(
                text = if (initial == null) "New savings goal" else "Edit savings goal",
                style = MaterialTheme.typography.titleLarge,
                color = PzColors.text,
            )
            PzField(
                value = name,
                onValueChange = { name = it },
                label = "Goal name",
            )
            PzField(
                value = targetText,
                onValueChange = { targetText = it },
                label = "Target amount",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            PzField(
                value = currentText,
                onValueChange = { currentText = it },
                label = "Saved so far",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            PzDropdown(
                label = "Currency",
                options = currencies,
                selectedId = currency,
                onSelect = { currency = it },
            )
            PzField(
                value = icon,
                onValueChange = { icon = it },
                label = "Icon",
            )
            Row(horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp)) {
                PzSecondaryButton(
                    text = "Cancel",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
                PzPrimaryButton(
                    text = "Save",
                    enabled = canSave,
                    onClick = {
                        val now = System.currentTimeMillis()
                        onSave(
                            SavingsGoal(
                                id = initial?.id ?: newRecordId("goal"),
                                owner = initial?.owner ?: "",
                                name = name.trim(),
                                targetAmount = target,
                                currentAmount = current,
                                currency = currency,
                                icon = icon.ifBlank { "🎯" },
                                isCompleted = current >= target,
                                createdAt = initial?.createdAt ?: now,
                                updatedAt = now,
                            ),
                        )
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
