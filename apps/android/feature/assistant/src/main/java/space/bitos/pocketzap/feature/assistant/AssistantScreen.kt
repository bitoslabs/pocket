package space.bitos.pocketzap.feature.assistant

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import space.bitos.pocketzap.core.ai.AiTransactionDraft
import space.bitos.pocketzap.core.ui.PzBanner
import space.bitos.pocketzap.core.ui.PzCard
import space.bitos.pocketzap.core.ui.PzColors
import space.bitos.pocketzap.core.ui.PzField
import space.bitos.pocketzap.core.ui.PzPrimaryButton
import space.bitos.pocketzap.core.ui.PzSecondaryButton
import space.bitos.pocketzap.core.ui.formatAmount

private val suggestions = listOf(
    "How are my budgets doing this month?",
    "Where did my money go this month?",
    "How many sats did I zap this month?",
    "What did I write about last week?",
)

@Composable
fun AssistantScreen(
    onBack: () -> Unit = {},
    viewModel: AssistantViewModel = viewModel(),
) {
    val state = viewModel.state
    val listState = rememberLazyListState()
    var draft by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(state.messages.size, state.messages.lastOrNull()?.text) {
        if (state.messages.isNotEmpty()) {
            listState.animateScrollToItem(state.messages.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PzColors.bg)
            .imePadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = PzColors.text2,
                )
            }
            Column(Modifier.weight(1f)) {
                Text("PocketZap assistant", fontWeight = FontWeight.Bold, color = PzColors.text)
                Text(
                    state.balance?.let { "$it credits · private" }
                        ?: "Local data in, private answers out",
                    fontSize = 11.sp,
                    color = PzColors.muted,
                )
            }
            IconButton(onClick = viewModel::newChat) {
                Icon(Icons.Filled.Edit, contentDescription = "New chat", tint = PzColors.text2)
            }
            IconButton(onClick = viewModel::openTopup) {
                Icon(Icons.Filled.Bolt, contentDescription = "Top up AI credits", tint = PzColors.accent)
            }
        }

        state.error?.let {
            PzBanner(message = it, isError = true, modifier = Modifier.padding(horizontal = 16.dp))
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
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PzField(
                    value = draft,
                    onValueChange = { draft = it },
                    label = "Ask about money…",
                    singleLine = false,
                    minLines = 1,
                    modifier = Modifier.weight(1f),
                    enabled = !state.busy,
                )
                if (state.busy) {
                    PzSecondaryButton("Stop", onClick = viewModel::stop)
                } else {
                    PzPrimaryButton(
                        "Send",
                        onClick = {
                            val text = draft
                            draft = ""
                            viewModel.send(text)
                        },
                        enabled = draft.isNotBlank(),
                    )
                }
            }
        }
    }

    if (state.showTopup) {
        TopupDialog(viewModel = viewModel)
    }
}

@Composable
private fun ConnectCard(modifier: Modifier = Modifier) {
    PzCard(modifier = modifier) {
        Text("Connect to use the assistant", fontWeight = FontWeight.Bold, color = PzColors.text)
        Text(
            "Sign in with Nostr first. The assistant authenticates with your key and only receives local aggregates.",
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
        Text("Ask your money anything", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = PzColors.text)
        Spacer(Modifier.height(6.dp))
        Text(
            "The assistant reads local aggregates through tools and never saves a transaction without your confirmation.",
            fontSize = 12.sp,
            color = PzColors.muted,
        )
        Spacer(Modifier.height(16.dp))
        suggestions.forEach { text ->
            TextButton(onClick = { prompt(text) }, modifier = Modifier.fillMaxWidth()) {
                Text(text, Modifier.fillMaxWidth(), color = PzColors.text)
            }
        }
        Spacer(Modifier.height(8.dp))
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
            Text(
                message.text,
                modifier = Modifier
                    .widthIn(max = 300.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(PzColors.accent)
                    .padding(horizontal = 13.dp, vertical = 10.dp),
                color = Color.White,
            )
        }
        AssistantMessage.Role.ASSISTANT -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
            Box(
                modifier = Modifier
                    .widthIn(max = 320.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(PzColors.surface)
                    .border(1.dp, PzColors.borderSoft, RoundedCornerShape(16.dp))
                    .padding(horizontal = 13.dp, vertical = 10.dp),
            ) {
                if (message.text.isEmpty() && message.streaming) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 2.dp)
                        Text("Thinking…", fontSize = 12.sp, color = PzColors.muted)
                    }
                } else {
                    Text(message.text, color = PzColors.text)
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

@Composable
private fun TopupDialog(viewModel: AssistantViewModel) {
    val state = viewModel.state
    AlertDialog(
        onDismissRequest = viewModel::closeTopup,
        title = { Text("Top up AI credits") },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                state.balance?.let { Text("Balance: $it credits", fontWeight = FontWeight.SemiBold) }
                Text("Choose a pack. Credits are added after the Lightning invoice is paid.", fontSize = 12.sp, color = PzColors.muted)
                state.packs.forEach { pack ->
                    PzCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(pack.label, fontWeight = FontWeight.SemiBold, color = PzColors.text)
                                Text("${pack.credits} credits", fontSize = 12.sp, color = PzColors.muted)
                            }
                            Text("${pack.prices["SAT"] ?: "—"} sats", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PzColors.zap)
                        }
                        PzSecondaryButton("Buy with Lightning", onClick = { viewModel.createTopup(pack) })
                    }
                }
                state.invoice?.let {
                    Text(it, fontSize = 10.sp, color = PzColors.text2)
                }
                state.topupStatus?.let {
                    Text(it, fontSize = 12.sp, color = PzColors.text2, fontWeight = FontWeight.SemiBold)
                }
                state.error?.let { Text(it, fontSize = 12.sp, color = PzColors.expense) }
            }
        },
        confirmButton = {
            TextButton(onClick = viewModel::closeTopup) { Text("Done") }
        },
    )
}

private fun toolLabel(name: String?): String = when (name) {
    "get_monthly_budget_status" -> "Checking budgets…"
    "get_spending_by_category" -> "Adding up spending…"
    "get_zap_summary" -> "Counting zaps…"
    "search_journal_notes" -> "Searching private notes…"
    "propose_transaction" -> "Preparing a transaction draft…"
    else -> "Reading local data…"
}
