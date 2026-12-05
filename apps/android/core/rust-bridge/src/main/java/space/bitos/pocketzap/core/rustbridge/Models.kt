package space.bitos.pocketzap.core.rustbridge

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// ---- Contract value sets -------------------------------------------------

object TxTypes {
    const val INCOME = "income"
    const val EXPENSE = "expense"
    const val TRANSFER = "transfer"
    const val INVESTMENT = "investment"
    const val INVESTMENT_RETURN = "investment_return"
    const val ADJUSTMENT = "adjustment"

    val all = listOf(INCOME, EXPENSE, TRANSFER, INVESTMENT, INVESTMENT_RETURN, ADJUSTMENT)
}

object AdjustmentDirections {
    const val IN = "in"
    const val OUT = "out"
    val all = listOf(IN, OUT)
}

object BudgetPeriods {
    const val DAILY = "daily"
    const val WEEKLY = "weekly"
    const val MONTHLY = "monthly"
    const val YEARLY = "yearly"
    val all = listOf(DAILY, WEEKLY, MONTHLY, YEARLY)
}

object RecurringFrequencies {
    const val DAILY = "daily"
    const val WEEKLY = "weekly"
    const val MONTHLY = "monthly"
    const val YEARLY = "yearly"
    val all = listOf(DAILY, WEEKLY, MONTHLY, YEARLY)
}

object AssetSubtypes {
    const val STOCK = "stock"
    const val BITCOIN = "bitcoin"
    const val CRYPTO = "crypto"
    const val FUND = "fund"
    const val GOLD = "gold"
    const val BUSINESS = "business"
    const val PROPERTY = "property"
    val all = listOf(STOCK, BITCOIN, CRYPTO, FUND, GOLD, BUSINESS, PROPERTY)
}

object JournalMoods {
    const val GRATEFUL = "grateful"
    const val PEACEFUL = "peaceful"
    const val INSPIRED = "inspired"
    const val ENERGIZED = "energized"
    const val REFLECTIVE = "reflective"
    const val TIRED = "tired"

    // Retained so older local entries keep rendering after the mood set change.
    const val GREAT = "great"
    const val GOOD = "good"
    const val NEUTRAL = "neutral"
    const val STRESSED = "stressed"

    val all = listOf(GRATEFUL, PEACEFUL, INSPIRED, ENERGIZED, REFLECTIVE, TIRED)
    val legacy = listOf(GREAT, GOOD, NEUTRAL, STRESSED)
}

object CategoryTypes {
    const val INCOME = "income"
    const val EXPENSE = "expense"
    const val BOTH = "both"
    val all = listOf(INCOME, EXPENSE, BOTH)
}

// ---- Ledger records ------------------------------------------------------

@Serializable
data class LedgerAccount(
    val id: String = "",
    val owner: String = "",
    val name: String = "",
    val currency: String = "SATS",
    val openingBalance: Double = 0.0,
    val isDefault: Boolean = false,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

@Serializable
data class ProfileMetadata(
    val name: String = "",
    val displayName: String = "",
    val about: String = "",
    val picture: String = "",
    val nip05: String = "",
    val lud16: String = "",
    val lud06: String = "",
    val updatedAt: Long = 0L,
)

@Serializable
data class ProfileRelayResult(
    val url: String = "",
    val ok: Boolean = false,
    val message: String = "",
)

@Serializable
data class ProfilePublishResult(
    val published: Int = 0,
    val total: Int = 0,
    val relays: List<ProfileRelayResult> = emptyList(),
)

@Serializable
data class AccountBalance(
    val accountId: String = "",
    val balance: Double = 0.0,
)

@Serializable
data class InvestmentAsset(
    val id: String = "",
    val owner: String = "",
    val name: String = "",
    val subtype: String = AssetSubtypes.CRYPTO,
    val symbol: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

@Serializable
data class Transaction(
    val id: String = "",
    val owner: String = "",
    @SerialName("type") val type: String = TxTypes.EXPENSE,
    val amount: Double = 0.0,
    val unit: String = "SATS",
    val fiatAmount: Double? = null,
    val fiatCurrency: String? = null,
    val satsAmount: Long? = null,
    val description: String? = null,
    val category: String? = null,
    val direction: String? = null,
    val accountId: String? = null,
    val fromAccountId: String? = null,
    val toAccountId: String? = null,
    val targetAmount: Double? = null,
    val assetId: String? = null,
    val assetQuantity: Double? = null,
    val sender: String? = null,
    val senderPubkey: String? = null,
    val recipient: String? = null,
    val bolt11: String? = null,
    val preimage: String? = null,
    val eventId: String? = null,
    val relay: String? = null,
    val isManual: Boolean = false,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

@Serializable
data class JournalEntry(
    val id: String = "",
    val owner: String = "",
    val title: String = "",
    val text: String = "",
    val tag: String = "personal",
    val tags: List<String> = emptyList(),
    val mood: String? = null,
    val linkedTransaction: String? = null,
    val eventId: String? = null,
    /** Unix seconds, matching Nostr created_at. */
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

@Serializable
data class Category(
    val id: String = "",
    val owner: String = "",
    val name: String = "",
    val icon: String = "",
    val color: String = "",
    @SerialName("type") val type: String = CategoryTypes.EXPENSE,
    val isCustom: Boolean = false,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

@Serializable
data class Budget(
    val id: String = "",
    val owner: String = "",
    val name: String = "",
    val categoryId: String = "",
    val amount: Double = 0.0,
    val currency: String? = null,
    val period: String = BudgetPeriods.MONTHLY,
    val startDate: Long = 0L,
    val endDate: Long? = null,
    val alertThreshold: Double = 0.7,
    val rollover: Boolean = false,
    val isActive: Boolean = true,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

@Serializable
data class BudgetProgress(
    val budgetId: String = "",
    val spent: Double = 0.0,
    val limit: Double = 0.0,
    val remaining: Double = 0.0,
    val percentage: Double = 0.0,
    val health: String = "on_track",
)

@Serializable
data class RecurringRule(
    val id: String = "",
    val owner: String = "",
    val name: String = "",
    val description: String = "",
    val amount: Double = 0.0,
    val unit: String = "SATS",
    val accountId: String? = null,
    @SerialName("type") val type: String = TxTypes.EXPENSE,
    val categoryId: String? = null,
    val frequency: String = RecurringFrequencies.MONTHLY,
    val interval: Int = 1,
    val startDate: Long = 0L,
    val endDate: Long? = null,
    val count: Int? = null,
    val dayOfWeek: Int? = null,
    val dayOfMonth: Int? = null,
    val monthOfYear: Int? = null,
    val isActive: Boolean = true,
    val lastGenerated: Long? = null,
    val nextDue: Long = 0L,
    val generatedCount: Int = 0,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

// ---- Dashboard / reporting ----------------------------------------------

@Serializable
data class PeriodTotals(
    val income: Double = 0.0,
    val expenses: Double = 0.0,
    val invested: Double = 0.0,
    val returned: Double = 0.0,
    val adjustments: Double = 0.0,
    val netCashFlow: Double = 0.0,
)

@Serializable
data class AssetPosition(
    val assetId: String = "",
    val quantity: Double = 0.0,
    val costBasis: Double = 0.0,
    val invested: Double = 0.0,
    val returned: Double = 0.0,
    val investedCost: Double = 0.0,
    val returnedCost: Double = 0.0,
)

@Serializable
data class SyncStatus(
    val online: Boolean = false,
    val authenticated: Boolean = false,
    val status: String = "idle",
    val pending: Int = 0,
    val failed: Int = 0,
    val lastSyncedAt: Long = 0L,
    val error: String = "",
)

@Serializable
data class SavingsGoal(
    val id: String = "",
    val owner: String = "guest",
    val name: String = "",
    val targetAmount: Double = 0.0,
    val currentAmount: Double = 0.0,
    val currency: String = "SATS",
    val deadline: Long? = null,
    val icon: String = "🎯",
    val color: String = "#20C4D8",
    val isCompleted: Boolean = false,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

@Serializable
data class GoalProgress(
    val goalId: String = "",
    val current: Double = 0.0,
    val target: Double = 0.0,
    val remaining: Double = 0.0,
    val percentage: Double = 0.0,
    val completed: Boolean = false,
)

@Serializable
data class NetWorthSnapshot(
    val currency: String = "USD",
    val totalCash: Double = 0.0,
    val totalInvestments: Double = 0.0,
    val totalNetWorth: Double = 0.0,
    val cashByCurrency: Map<String, Double> = emptyMap(),
    val assetPositions: Map<String, AssetPosition> = emptyMap(),
)

@Serializable
data class NwcInfo(
    val walletPubkey: String = "",
    val relays: List<String> = emptyList(),
    val lud16: String? = null,
)

@Serializable
data class NwcBalance(
    val balanceSats: Long = 0L,
)

@Serializable
data class DashboardSnapshot(
    val owner: String = "guest",
    val primaryCashBalance: Double = 0.0,
    val balancesByCurrency: Map<String, Double> = emptyMap(),
    val periodTotals: PeriodTotals = PeriodTotals(),
    val assetPositions: Map<String, AssetPosition> = emptyMap(),
    val sync: SyncStatus = SyncStatus(),
)

@Serializable
data class Stats(
    val totalIncome: Double = 0.0,
    val totalExpenses: Double = 0.0,
    val balance: Double = 0.0,
    val invested: Double = 0.0,
    val returned: Double = 0.0,
    val netCashFlow: Double = 0.0,
    val transactionCount: Int = 0,
    val incomeCount: Int = 0,
    val expenseCount: Int = 0,
)

@Serializable
data class CategorySpending(
    val categoryId: String = "",
    val name: String = "",
    val icon: String = "",
    val color: String = "",
    val amount: Double = 0.0,
    val count: Int = 0,
    val percentage: Double = 0.0,
)

@Serializable
data class CategoryTrend(
    val categoryId: String = "",
    val total: Double = 0.0,
    val average: Double = 0.0,
    val transactionCount: Int = 0,
    val dailyAverage: Double = 0.0,
    val trend: String = "",
    val dailySpending: Map<String, Double> = emptyMap(),
)

@Serializable
data class RecurringStats(
    val total: Int = 0,
    val active: Int = 0,
    val inactive: Int = 0,
    val upcoming30Days: Int = 0,
    val totalGenerated: Int = 0,
    val monthlyTotal: Double = 0.0,
    val yearlyTotal: Double = 0.0,
)

@Serializable
data class SyncedPreferences(
    val id: String = "preferences_default",
    val owner: String = "guest",
    val appLang: String? = null,
    val hideBalances: Boolean? = null,
    val priceCurrency: String? = null,
    val showFiat: Boolean? = null,
    val defaultUnit: String? = null,
    val theme: String? = null,
    val autoLockSeconds: Int? = null,
    val updatedAt: Long = 0L,
)

// ---- Auth / sync / price ------------------------------------------------

@Serializable
data class CoreStatus(
    val owner: String = "guest",
    val authenticated: Boolean = false,
    val relays: List<String> = emptyList(),
    val pending: Int = 0,
)

@Serializable
data class AuthInfo(
    val owner: String = "guest",
    val authenticated: Boolean = false,
    val pubkey: String? = null,
    val npub: String? = null,
)

@Serializable
data class AuthCredentials(
    val pubkey: String = "",
    val npub: String = "",
    val nsec: String? = null,
)

@Serializable
data class RemoteSignerConnect(
    val pubkey: String = "",
    val npub: String = "",
    val session: String = "",
)

@Serializable
data class NostrConnectStart(
    val id: String = "",
    val uri: String = "",
)

@Serializable
data class NostrConnectPoll(
    val status: String = "",
    val pubkey: String? = null,
    val npub: String? = null,
    val session: String? = null,
)

@Serializable
data class RelayStatus(
    val url: String = "",
    val connected: Boolean = false,
    val error: String = "",
)

@Serializable
data class PriceQuote(
    val currency: String = "USD",
    val btcRate: Double = 0.0,
    val btcUsd: Double = 0.0,
    val updatedAtMs: Long = 0L,
)

@Serializable
data class FlushReport(
    val published: Int = 0,
    val failed: Int = 0,
    val pending: Int = 0,
    val lastSyncedAt: Long = 0L,
    val error: String = "",
)

@Serializable
data class PullReport(
    val fetched: Int = 0,
    val merged: Int = 0,
    val error: String = "",
)

@Serializable
data class BackupExport(
    val ciphertext: String = "",
    val exportedAt: Long = 0L,
    val counts: Map<String, Int> = emptyMap(),
)

@Serializable
data class BackupImport(
    val imported: Int = 0,
    val entities: Map<String, Int> = emptyMap(),
)
