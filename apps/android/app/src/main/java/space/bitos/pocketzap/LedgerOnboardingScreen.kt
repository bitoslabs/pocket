package space.bitos.pocketzap

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import space.bitos.pocketzap.core.rustbridge.LedgerAccount
import space.bitos.pocketzap.core.rustbridge.PocketZapRepository
import space.bitos.pocketzap.core.rustbridge.newRecordId
import space.bitos.pocketzap.core.ui.PzBanner
import space.bitos.pocketzap.core.ui.PzCard
import space.bitos.pocketzap.core.ui.PzColors
import space.bitos.pocketzap.core.ui.PzField
import space.bitos.pocketzap.core.ui.PzFilterChip
import space.bitos.pocketzap.core.ui.PzPrimaryButton
import space.bitos.pocketzap.core.ui.PzSecondaryButton
import space.bitos.pocketzap.feature.settings.SettingsPreferences

internal object OnboardingPrefs {
    private const val PREFS_NAME = "pocketzap.onboarding"

    fun isCompleted(context: Context, owner: String): Boolean {
        val key = "ledger_done_${owner.ifBlank { "guest" }}"
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(key, false)
    }

    fun markCompleted(context: Context, owner: String) {
        val key = "ledger_done_${owner.ifBlank { "guest" }}"
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(key, true)
            .apply()
    }
}

private data class CurrencyTemplate(
    val code: String,
    val badge: String,
    val label: String,
    val defaultName: String,
    val isCrypto: Boolean = false,
)

private data class QuickBundle(
    val id: String,
    val label: String,
    val codes: List<String>,
)

private data class AccountDraft(
    val code: String,
    val badge: String,
    val name: String,
    val openingBalance: String = "",
)

private val currencyTemplates = listOf(
    CurrencyTemplate("SATS", "⚡", "Sats", "Lightning Sats", isCrypto = true),
    CurrencyTemplate("LAK", "🇱🇦", "Lao Kip", "Kip Cash"),
    CurrencyTemplate("THB", "🇹🇭", "Thai Baht", "Baht Cash"),
    CurrencyTemplate("USD", "🇺🇸", "US Dollar", "USD Cash"),
    CurrencyTemplate("BTC", "₿", "Bitcoin", "Bitcoin Vault", isCrypto = true),
    CurrencyTemplate("EUR", "🇪🇺", "Euro", "Euro Cash"),
    CurrencyTemplate("VND", "🇻🇳", "VN Dong", "VND Cash"),
    CurrencyTemplate("JPY", "🇯🇵", "JP Yen", "Yen Cash"),
    CurrencyTemplate("SGD", "🇸🇬", "SG Dollar", "SGD Cash"),
)

private val quickBundles = listOf(
    QuickBundle("sats_lak", "⚡ Sats + 🇱🇦 Kip", listOf("SATS", "LAK")),
    QuickBundle("sats_thb", "⚡ Sats + 🇹🇭 Baht", listOf("SATS", "THB")),
    QuickBundle("sats_usd", "⚡ Sats + 🇺🇸 USD", listOf("SATS", "USD")),
    QuickBundle("sats_only", "⚡ Sats only", listOf("SATS")),
)

@Composable
internal fun LedgerOnboardingOverlay(
    owner: String,
    repository: PocketZapRepository,
    onCompleted: () -> Unit,
    onSkipped: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settingsPrefs = remember(context) { SettingsPreferences.create(context) }

    var step by remember { mutableIntStateOf(0) }
    var selectedCodes by remember { mutableStateOf(listOf("SATS", "LAK")) }
    var drafts by remember {
        mutableStateOf(
            listOf("SATS", "LAK").mapNotNull { code ->
                currencyTemplates.firstOrNull { it.code == code }?.let {
                    AccountDraft(code = it.code, badge = it.badge, name = it.defaultName)
                }
            },
        )
    }
    var defaultCode by remember { mutableStateOf("SATS") }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var createdAccounts by remember { mutableStateOf<List<LedgerAccount>>(emptyList()) }

    fun syncDraftsFromCodes(codes: List<String>) {
        val existingByCode = drafts.associateBy { it.code }
        drafts = codes.mapNotNull { code ->
            existingByCode[code] ?: currencyTemplates.firstOrNull { it.code == code }?.let {
                AccountDraft(code = it.code, badge = it.badge, name = it.defaultName)
            }
        }
        if (defaultCode !in codes) {
            defaultCode = codes.firstOrNull() ?: "SATS"
        }
    }

    fun toggleCode(code: String) {
        val next = if (code in selectedCodes) {
            if (selectedCodes.size <= 1) selectedCodes else selectedCodes - code
        } else {
            selectedCodes + code
        }
        selectedCodes = next
        syncDraftsFromCodes(next)
    }

    fun applyBundle(bundle: QuickBundle) {
        selectedCodes = bundle.codes
        syncDraftsFromCodes(bundle.codes)
    }

    val primaryFiat = remember(selectedCodes) {
        selectedCodes.firstOrNull { code ->
            currencyTemplates.firstOrNull { it.code == code }?.isCrypto == false
        }
    }

    BackHandler(enabled = !saving) {
        when (step) {
            1 -> step = 0
            2 -> {
                OnboardingPrefs.markCompleted(context, owner)
                onCompleted()
            }
            else -> {
                OnboardingPrefs.markCompleted(context, owner)
                onSkipped()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PzColors.bg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        // Top bar: progress pills + Skip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                repeat(3) { idx ->
                    val active = idx <= step
                    val color by animateColorAsState(
                        targetValue = if (active) PzColors.accent else PzColors.surface2,
                        animationSpec = tween(220),
                        label = "onboardingProgress$idx",
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(color),
                    )
                }
            }
            if (step < 2) {
                TextButton(
                    onClick = {
                        OnboardingPrefs.markCompleted(context, owner)
                        onSkipped()
                    },
                    enabled = !saving,
                ) {
                    Text(
                        text = "Skip",
                        color = PzColors.muted,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }

        error?.let { msg ->
            Box(modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
                PzBanner(message = msg, isError = true)
            }
        }

        AnimatedContent(
            targetState = step,
            modifier = Modifier.weight(1f),
            transitionSpec = {
                val dir = if (targetState >= initialState) 1 else -1
                (slideInHorizontally(
                    animationSpec = tween(240, easing = PocketZapMotion.EmphasizedDecelerate),
                ) { (it * 0.22f * dir).toInt() } + fadeIn(tween(220)))
                    .togetherWith(
                        slideOutHorizontally(
                            animationSpec = tween(160, easing = PocketZapMotion.EmphasizedAccelerate),
                        ) { (-it * 0.14f * dir).toInt() } + fadeOut(tween(150)),
                    )
            },
            label = "onboardingStepTransition",
        ) { currentStep ->
            when (currentStep) {
                0 -> StepPickCurrencies(
                    selectedCodes = selectedCodes,
                    onBundle = ::applyBundle,
                    onToggle = ::toggleCode,
                )
                1 -> StepPersonalizeAccounts(
                    drafts = drafts,
                    defaultCode = defaultCode,
                    primaryFiat = primaryFiat,
                    onDefaultChange = { defaultCode = it },
                    onUpdateDraft = { index, updated ->
                        drafts = drafts.toMutableList().apply { this[index] = updated }
                    },
                )
                else -> StepReadySummary(
                    accounts = createdAccounts,
                    primaryFiat = primaryFiat,
                )
            }
        }

        // Bottom CTA footer
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(PzColors.surface)
                .border(1.dp, PzColors.borderSoft)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when (step) {
                0 -> {
                    PzPrimaryButton(
                        text = "Continue (${selectedCodes.size} ${if (selectedCodes.size == 1) "account" else "accounts"})",
                        onClick = {
                            error = null
                            step = 1
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = selectedCodes.isNotEmpty(),
                    )
                }
                1 -> {
                    PzSecondaryButton(
                        text = "Back",
                        onClick = {
                            error = null
                            step = 0
                        },
                        enabled = !saving,
                    )
                    PzPrimaryButton(
                        text = if (saving) "Creating…" else "Create Ledger",
                        onClick = {
                            if (saving) return@PzPrimaryButton
                            saving = true
                            error = null
                            scope.launch {
                                try {
                                    val now = System.currentTimeMillis()
                                    val savedList = mutableListOf<LedgerAccount>()
                                    var defaultId: String? = null
                                    for (draft in drafts) {
                                        val cleanName = draft.name.trim().ifBlank { "${draft.code} Account" }
                                        val opening = draft.openingBalance.trim().replace(",", "").toDoubleOrNull() ?: 0.0
                                        val isDef = draft.code == defaultCode
                                        val saved = repository.upsertAccount(
                                            LedgerAccount(
                                                id = newRecordId("acc"),
                                                name = cleanName,
                                                currency = draft.code,
                                                openingBalance = opening,
                                                isDefault = isDef,
                                                createdAt = now,
                                                updatedAt = now,
                                            ),
                                        )
                                        if (isDef) defaultId = saved.id
                                        savedList += saved
                                    }
                                    defaultId?.let { repository.setDefaultAccount(it) }
                                    primaryFiat?.let { settingsPrefs.priceCurrency = it }
                                    createdAccounts = savedList
                                    OnboardingPrefs.markCompleted(context, owner)
                                    saving = false
                                    step = 2
                                } catch (t: Throwable) {
                                    saving = false
                                    error = t.message ?: "Could not create accounts"
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                        enabled = !saving && drafts.isNotEmpty(),
                    )
                }
                else -> {
                    PzPrimaryButton(
                        text = "Start using PocketZap",
                        onClick = {
                            OnboardingPrefs.markCompleted(context, owner)
                            onCompleted()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun StepPickCurrencies(
    selectedCodes: List<String>,
    onBundle: (QuickBundle) -> Unit,
    onToggle: (String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(PzColors.accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Bolt,
                        contentDescription = null,
                        tint = PzColors.accent,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Set up your ledger",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = PzColors.text,
                )
                Text(
                    text = "Pick the currencies you spend and stack. PocketZap will auto-create your Sats and fiat accounts.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PzColors.text2,
                )
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "QUICK START",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = PzColors.muted,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    quickBundles.forEach { bundle ->
                        val active = selectedCodes.toSet() == bundle.codes.toSet()
                        PzFilterChip(
                            label = bundle.label,
                            selected = active,
                            onClick = { onBundle(bundle) },
                        )
                    }
                }
            }
        }

        item {
            Text(
                text = "CURRENCIES",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = PzColors.muted,
            )
        }

        val rows = currencyTemplates.chunked(2)
        items(rows.size) { rowIndex ->
            val pair = rows[rowIndex]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                pair.forEach { item ->
                    val selected = item.code in selectedCodes
                    CurrencyTile(
                        template = item,
                        selected = selected,
                        onClick = { onToggle(item.code) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (pair.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun CurrencyTile(
    template: CurrencyTemplate,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(16.dp)
    val bg by animateColorAsState(
        targetValue = if (selected) PzColors.accent.copy(alpha = 0.12f) else PzColors.surface,
        animationSpec = tween(180),
        label = "currencyTileBg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) PzColors.accent else PzColors.borderSoft,
        animationSpec = tween(180),
        label = "currencyTileBorder",
    )

    Row(
        modifier = modifier
            .clip(shape)
            .background(bg)
            .border(if (selected) 1.5.dp else 1.dp, borderColor, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(text = template.badge, style = MaterialTheme.typography.titleMedium)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = template.code,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = PzColors.text,
                maxLines = 1,
            )
            Text(
                text = template.label,
                style = MaterialTheme.typography.labelSmall,
                color = PzColors.text2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(if (selected) PzColors.accent else PzColors.surface2),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = "Selected",
                    tint = Color.White,
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }
}

@Composable
private fun StepPersonalizeAccounts(
    drafts: List<AccountDraft>,
    defaultCode: String,
    primaryFiat: String?,
    onDefaultChange: (String) -> Unit,
    onUpdateDraft: (Int, AccountDraft) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Personalize your accounts",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = PzColors.text,
                )
                Text(
                    text = "Choose your default account for + Add. Opening balances are optional — leave blank to start at 0.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PzColors.text2,
                )
            }
        }

        if (primaryFiat != null) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(PzColors.accent.copy(alpha = 0.10f))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Bolt,
                        contentDescription = null,
                        tint = PzColors.accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Home fiat display currency will be set to $primaryFiat automatically.",
                        style = MaterialTheme.typography.labelMedium,
                        color = PzColors.text,
                    )
                }
            }
        }

        itemsIndexed(drafts, key = { _, item -> item.code }) { index, draft ->
            val isDefault = draft.code == defaultCode
            PzCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(text = draft.badge, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = draft.code,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = PzColors.text,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (isDefault) PzColors.accent else PzColors.surface2)
                            .clickable { onDefaultChange(draft.code) }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = if (isDefault) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = null,
                            tint = if (isDefault) Color.White else PzColors.text2,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = if (isDefault) "Default" else "Set default",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isDefault) Color.White else PzColors.text2,
                        )
                    }
                }

                PzField(
                    value = draft.name,
                    onValueChange = { onUpdateDraft(index, draft.copy(name = it)) },
                    label = "Account name",
                    singleLine = true,
                )

                PzField(
                    value = draft.openingBalance,
                    onValueChange = { input ->
                        val cleaned = input.filter { it.isDigit() || it == '.' }
                        onUpdateDraft(index, draft.copy(openingBalance = cleaned))
                    },
                    label = "Opening balance (${draft.code}, optional)",
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun StepReadySummary(
    accounts: List<LedgerAccount>,
    primaryFiat: String?,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(PzColors.income.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = PzColors.income,
                        modifier = Modifier.size(28.dp),
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Your ledger is ready!",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = PzColors.text,
                )
                Text(
                    text = "Your accounts are saved locally and ready for instant tracking.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PzColors.text2,
                )
            }
        }

        item {
            PzCard {
                Text(
                    text = "CREATED ACCOUNTS",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = PzColors.muted,
                )
                accounts.forEach { acc ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(PzColors.surface2)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = acc.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = PzColors.text,
                            )
                            Text(
                                text = "${acc.currency} · Opening ${if (acc.openingBalance == 0.0) "0" else acc.openingBalance}",
                                style = MaterialTheme.typography.labelSmall,
                                color = PzColors.text2,
                            )
                        }
                        if (acc.isDefault) {
                            Text(
                                text = "Default",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = PzColors.accent,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(PzColors.accent.copy(alpha = 0.14f))
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
                if (primaryFiat != null) {
                    Text(
                        text = "Fiat display currency: $primaryFiat",
                        style = MaterialTheme.typography.labelSmall,
                        color = PzColors.muted,
                    )
                }
            }
        }

        item {
            PzCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(PzColors.accent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("+", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        text = "Tap the center + Add button anytime to log a transaction, set a goal, or write an encrypted journal entry.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PzColors.text2,
                    )
                }
            }
        }
    }
}
