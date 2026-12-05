package space.bitos.pocketzap.core.ai

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import space.bitos.pocketzap.core.rustbridge.PocketZapRepository

/** Local-only tool executor for the PocketZap assistant. */
class AiTools(private val repository: PocketZapRepository) {
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }

    fun context(): String = buildString {
        appendLine("App: PocketZap (local-first personal finance journal).")
        appendLine("Today: ${Instant.now()}.")
        appendLine("Never ask for nsec/private keys. Tools are read-only; propose_transaction is a draft.")
        append("When the user uploads a bill or receipt image, extract total amount, currency (SATS/LAK/THB/USD/EUR/JPY), merchant/items note, best category id (food, transport, shopping, entertainment, bills, healthcare, education, other), and ISO date (occurredAt), then call propose_transaction so the user can approve saving it.")
    }

    suspend fun execute(name: String, arguments: String): AiToolOutcome {
        val args = parse(arguments)
        return when (name) {
            "get_monthly_budget_status" -> AiToolOutcome(budgetStatus(args))
            "get_spending_by_category" -> AiToolOutcome(spending(args))
            "get_zap_summary" -> AiToolOutcome(zaps(args))
            "search_journal_notes" -> AiToolOutcome(journal(args))
            "propose_transaction" -> {
                val draft = proposal(args)
                AiToolOutcome(
                    content = buildJsonObject {
                        put("type", "proposal")
                        put("requiresConfirmation", true)
                        put("draft", buildJsonObject {
                            put("amount", draft.amount)
                            put("currency", draft.currency)
                            put("category", draft.category ?: "")
                            put("note", draft.note ?: "")
                            put("occurredAt", draft.occurredAt ?: "")
                        })
                    }.toString(),
                    proposal = draft,
                )
            }
            else -> AiToolOutcome(buildJsonObject { put("error", "Unknown tool: $name") }.toString())
        }
    }

    private suspend fun budgetStatus(args: JsonObject): String {
        val monthText = args["month"]?.jsonPrimitive?.contentOrNull
        val yearMonth = monthText?.let { runCatching { YearMonth.parse(it) }.getOrNull() }
            ?: YearMonth.now()
        val budgets = repository.budgets().filter { it.isActive && it.period == "monthly" }
        val progress = repository.allBudgetProgress().associateBy { it.budgetId }
        val categories = repository.categories().associateBy { it.id }
        return buildJsonObject {
            put("month", yearMonth.toString())
            putJsonArray("budgets") {
                budgets.forEach { budget ->
                    val item = progress[budget.id]
                    add(buildJsonObject {
                        put("budgetId", budget.id)
                        put("categoryId", budget.categoryId)
                        put("category", categories[budget.categoryId]?.name ?: budget.name)
                        put("period", budget.period)
                        put("amount", budget.amount)
                        put("spent", item?.spent ?: 0.0)
                        put("remaining", item?.remaining ?: budget.amount)
                        put("percentage", item?.percentage ?: 0.0)
                    })
                }
            }
        }.toString()
    }

    private suspend fun spending(args: JsonObject): String {
        val range = dateRange(
            args["from"]?.jsonPrimitive?.contentOrNull,
            args["to"]?.jsonPrimitive?.contentOrNull,
        )
        var income = 0.0
        var expenses = 0.0
        val byCategory = mutableMapOf<String, Double>()
        repository.transactions().forEach { tx ->
            if (tx.createdAt !in range) return@forEach
            if (tx.type == "income") {
                income += tx.amount
            } else if (tx.type == "expense") {
                expenses += tx.amount
                byCategory[tx.category ?: "uncategorized"] =
                    (byCategory[tx.category ?: "uncategorized"] ?: 0.0) + tx.amount
            }
        }
        val categories = repository.categories().associateBy { it.id }
        return buildJsonObject {
            put("from", range.first)
            put("to", range.last)
            put("income", income)
            put("expenses", expenses)
            put("net", income - expenses)
            putJsonArray("byCategory") {
                byCategory.entries.sortedByDescending { it.value }.forEach { (id, amount) ->
                    add(buildJsonObject {
                        put("category", id)
                        put("name", categories[id]?.name ?: id)
                        put("amount", amount)
                    })
                }
            }
        }.toString()
    }

    private suspend fun zaps(args: JsonObject): String {
        val range = dateRange(
            args["from"]?.jsonPrimitive?.contentOrNull,
            args["to"]?.jsonPrimitive?.contentOrNull,
        )
        var received = 0.0
        var sent = 0.0
        var count = 0
        repository.transactions().forEach { tx ->
            if (tx.createdAt !in range) return@forEach
            if (tx.bolt11.isNullOrBlank() && tx.type != "zap") return@forEach
            count += 1
            if (tx.type == "income") received += tx.amount else sent += tx.amount
        }
        return buildJsonObject {
            put("from", range.first)
            put("to", range.last)
            put("receivedSats", received)
            put("sentSats", sent)
            put("netSats", received - sent)
            put("count", count)
        }.toString()
    }

    private suspend fun journal(args: JsonObject): String {
        val query = args["query"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (query.isEmpty()) {
            return buildJsonObject {
                put("query", query)
                put("notes", JsonArray(emptyList()))
            }.toString()
        }
        val limit = (args["limit"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 5).coerceIn(1, 50)
        val notes = repository.journal(search = query, limit = limit).map { entry ->
            buildJsonObject {
                put("id", entry.id)
                put("title", entry.title.ifBlank { snippet(entry.text, 60) })
                put("snippet", snippet(entry.text, 140))
                put("createdAt", entry.createdAt)
            }
        }
        return buildJsonObject {
            put("query", query)
            put("notes", JsonArray(notes))
        }.toString()
    }

    private fun proposal(args: JsonObject): AiTransactionDraft {
        val raw = args["amount"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val amount = raw.toDoubleOrNull()
        require(amount != null && amount > 0) { "amount must be a positive number" }
        val currency = (args["currency"]?.jsonPrimitive?.contentOrNull ?: "SATS")
            .uppercase()
        require(currency in setOf("SAT", "SATS", "BTC", "LAK", "THB", "USD", "EUR", "JPY")) {
            "Unsupported currency: $currency"
        }
        return AiTransactionDraft(
            amount = raw,
            currency = if (currency == "SAT") "SATS" else currency,
            category = args["category"]?.jsonPrimitive?.contentOrNull,
            note = args["note"]?.jsonPrimitive?.contentOrNull?.take(80),
            occurredAt = args["occurredAt"]?.jsonPrimitive?.contentOrNull,
        )
    }

    private fun parse(arguments: String): JsonObject =
        runCatching { json.parseToJsonElement(arguments) as JsonObject }.getOrNull() ?: JsonObject(emptyMap())

    private fun dateRange(from: String?, to: String?): LongRange {
        val zone = ZoneId.systemDefault()
        val now = LocalDate.now(zone)
        val defaultStart = now.withDayOfMonth(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val defaultEnd = now.plusMonths(1).withDayOfMonth(1).atStartOfDay(zone)
            .toInstant().toEpochMilli() - 1
        val start = parseDate(from, zone, endOfDay = false) ?: defaultStart
        val end = parseDate(to, zone, endOfDay = true) ?: defaultEnd
        return if (start <= end) start..end else end..start
    }

    private fun parseDate(value: String?, zone: ZoneId, endOfDay: Boolean): Long? {
        if (value.isNullOrBlank()) return null
        return runCatching {
            if (value.length == 10) {
                val day = LocalDate.parse(value)
                (if (endOfDay) day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
                else day.atStartOfDay(zone).toInstant().toEpochMilli())
            } else {
                Instant.parse(value).toEpochMilli()
            }
        }.getOrNull()
    }

    private fun snippet(text: String, max: Int): String {
        val cleaned = text.replace('\n', ' ').trim()
        return if (cleaned.length > max) "${cleaned.take(max)}…" else cleaned
    }
}
