package space.bitos.pocketzap.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import space.bitos.pocketzap.core.designsystem.PocketZapSpacing
import space.bitos.pocketzap.core.ui.PzCard
import space.bitos.pocketzap.core.ui.PzColors
import space.bitos.pocketzap.core.ui.PzField
import space.bitos.pocketzap.core.ui.PzKeyValueRow
import space.bitos.pocketzap.core.ui.PzPrimaryButton
import space.bitos.pocketzap.core.ui.PzSecondaryButton
import space.bitos.pocketzap.core.ui.PzSectionTitle

@Composable
internal fun SettingsNwcCard(
    state: SettingsUiState,
    viewModel: SettingsViewModel,
) {
    var uriInput by remember { mutableStateOf("") }

    PzCard {
        PzSectionTitle(
            title = "Lightning Wallet (NWC)",
            eyebrow = "NIP-47",
            subtitle = "Auto-log Lightning payments from Alby, Mutiny, Primal, or Zeus",
        )
        if (state.nwcConnected) {
            PzKeyValueRow("Wallet", state.nwcLabel.ifBlank { "Connected" })
            state.nwcBalanceSats?.let { sats ->
                PzKeyValueRow("Balance", "$sats sats")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(PocketZapSpacing.sm.dp)) {
                PzPrimaryButton(
                    text = "Sync wallet",
                    onClick = viewModel::syncNwc,
                    modifier = Modifier.weight(1f),
                )
                PzSecondaryButton(
                    text = "Balance",
                    onClick = viewModel::refreshNwcBalance,
                    modifier = Modifier.weight(1f),
                )
            }
            PzSecondaryButton(
                text = "Disconnect wallet",
                onClick = viewModel::disconnectNwc,
            )
        } else {
            Text(
                "Paste a nostr+walletconnect:// URI. Stored encrypted in Android Keystore.",
                style = MaterialTheme.typography.bodySmall,
                color = PzColors.muted,
            )
            PzField(
                value = uriInput,
                onValueChange = { uriInput = it },
                label = "nostr+walletconnect://...",
            )
            PzPrimaryButton(
                text = "Connect wallet",
                enabled = uriInput.isNotBlank(),
                onClick = {
                    val trimmed = uriInput.trim()
                    uriInput = ""
                    viewModel.connectNwc(trimmed)
                },
            )
        }
    }
}
