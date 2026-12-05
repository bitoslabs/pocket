/**
 * AI Tool Executor — runs the local-only PocketZap tools requested by the
 * assistant. Only aggregates and short journal snippets ever leave the device.
 *
 * @module services/ai-tools
 */

import { budgetService } from './budget-service.js';
import { categoryService } from './category-service.js';
import { journalService } from './journal-service.js';
import { zapService } from './zap-service.js';
import { getLanguage } from '../core/i18n.js';
import { amountOf, isExpense, isIncome, toMs } from '../utils/ledger.js';

export const POCKETZAP_TOOL_NAMES = [
    'get_monthly_budget_status',
    'get_spending_by_category',
    'get_zap_summary',
    'search_journal_notes',
    'propose_transaction',
];

const DAY_MS = 24 * 60 * 60 * 1000;

/** Parse a local date (`YYYY-MM-DD`), ISO timestamp, or Date. */
export function parseDate(value, endOfDay = false) {
    if (value instanceof Date) return value.getTime();
    const text = String(value || '').trim();
    if (!text) return null;
    if (/^\d{4}-\d{2}-\d{2}$/.test(text)) {
        const [year, month, day] = text.split('-').map(Number);
        return new Date(year, month - 1, day, endOfDay ? 23 : 0, endOfDay ? 59 : 0, endOfDay ? 59 : 0, endOfDay ? 999 : 0).getTime();
    }
    const parsed = Date.parse(text);
    return Number.isFinite(parsed) ? parsed : null;
}

/** Inclusive date range; defaults to the current month. */
export function resolveRange(from, to) {
    const now = new Date();
    const fallbackStart = new Date(now.getFullYear(), now.getMonth(), 1).getTime();
    const fallbackEnd = new Date(now.getFullYear(), now.getMonth() + 1, 0, 23, 59, 59, 999).getTime();
    const start = parseDate(from) ?? fallbackStart;
    const end = parseDate(to, true) ?? fallbackEnd;
    return start <= end ? { start, end } : { start: end, end: start };
}

/** Inclusive UTC-local month range from `YYYY-MM`. */
export function monthRange(month) {
    const match = /^(\d{4})-(\d{2})$/.exec(String(month || ''));
    const now = new Date();
    const year = match ? Number(match[1]) : now.getFullYear();
    const monthIndex = match ? Number(match[2]) - 1 : now.getMonth();
    return {
        year,
        month: monthIndex,
        start: new Date(year, monthIndex, 1).getTime(),
        end: new Date(year, monthIndex + 1, 0, 23, 59, 59, 999).getTime(),
        label: `${year}-${String(monthIndex + 1).padStart(2, '0')}`,
    };
}

/**
 * Aggregate operating income/expense by category for a date range.
 * @param {Array} transactions
 * @param {number} start
 * @param {number} end
 * @returns {{income:number, expenses:number, net:number, byCategory:Array}}
 */
export function spendingByCategory(transactions, start, end) {
    let income = 0;
    let expenses = 0;
    const byCategory = {};

    for (const tx of transactions || []) {
        const ts = toMs(tx.created_at);
        if (ts < start || ts > end) continue;
        const amount = amountOf(tx);
        if (isIncome(tx)) {
            income += amount;
        } else if (isExpense(tx)) {
            expenses += amount;
            const key = tx.category || 'uncategorized';
            byCategory[key] = (byCategory[key] || 0) + amount;
        }
    }

    return {
        income,
        expenses,
        net: income - expenses,
        byCategory: Object.entries(byCategory)
            .map(([category, amount]) => ({ category, amount }))
            .sort((a, b) => b.amount - a.amount),
    };
}

/**
 * Sum Lightning zap receipts in sats for a date range.
 * @param {Array} transactions
 * @param {number} start
 * @param {number} end
 */
export function zapSummary(transactions, start, end) {
    let receivedSats = 0;
    let sentSats = 0;
    let count = 0;

    for (const tx of transactions || []) {
        if (!isZap(tx)) continue;
        const ts = toMs(tx.created_at);
        if (ts < start || ts > end) continue;
        const amount = amountOf(tx);
        count += 1;
        if (isIncome(tx)) receivedSats += amount;
        else sentSats += amount;
    }

    return { receivedSats, sentSats, netSats: receivedSats - sentSats, count };
}

/** Whether a stored transaction is a Lightning zap receipt. */
export function isZap(tx) {
    return tx?.raw?.kind === 9735 || Boolean(tx?.bolt11) || tx?.type === 'zap';
}

/**
 * Monthly budget status computed from the local budget list and ledger.
 * Only monthly budgets are compared against an arbitrary month.
 */
export function monthlyBudgetStatus(budgets, transactions, month) {
    const range = monthRange(month);
    const rows = [];

    for (const budget of budgets || []) {
        if (!budget?.isActive || budget.period !== 'monthly') continue;
        let spent = 0;
        for (const tx of transactions || []) {
            if (!isExpense(tx) || tx.category !== budget.categoryId) continue;
            const ts = toMs(tx.created_at);
            if (ts >= range.start && ts <= range.end) spent += amountOf(tx);
        }
        const amount = Number(budget.amount) || 0;
        rows.push({
            budgetId: budget.id,
            categoryId: budget.categoryId,
            amount,
            spent,
            remaining: amount - spent,
            percentage: amount > 0 ? (spent / amount) * 100 : 0,
        });
    }

    return { month: range.label, budgets: rows };
}

function categoryName(id) {
    return categoryService.getCategory(id)?.name || id;
}

function snippet(entry, max = 120) {
    const text = String(entry?.text || entry?.title || '').replace(/\s+/g, ' ').trim();
    return text.length > max ? `${text.slice(0, max)}…` : text;
}

export const AI_TOOLS = {
    get_monthly_budget_status({ month } = {}) {
        const range = monthRange(month);
        const current = new Date();
        const isCurrentMonth =
            range.year === current.getFullYear() && range.month === current.getMonth();

        let budgets;
        if (isCurrentMonth) {
            budgets = budgetService.getAllBudgetProgress().map((progress) => ({
                budgetId: progress.budget.id,
                categoryId: progress.budget.categoryId,
                category: categoryName(progress.budget.categoryId),
                period: progress.budget.period,
                amount: progress.budget.amount,
                spent: progress.spent,
                remaining: progress.remaining,
                percentage: progress.percentage,
            }));
        } else {
            const { budgets: rows } = monthlyBudgetStatus(
                budgetService.getBudgets(),
                zapService.getTransactions(),
                range.label
            );
            budgets = rows.map((row) => ({ ...row, category: categoryName(row.categoryId) }));
        }

        return { month: range.label, budgets };
    },

    get_spending_by_category({ from, to } = {}) {
        const { start, end } = resolveRange(from, to);
        const summary = spendingByCategory(zapService.getTransactions(), start, end);
        return {
            from: new Date(start).toISOString(),
            to: new Date(end).toISOString(),
            income: summary.income,
            expenses: summary.expenses,
            net: summary.net,
            byCategory: summary.byCategory.map((row) => ({
                ...row,
                name: categoryName(row.category),
            })),
        };
    },

    get_zap_summary({ from, to } = {}) {
        const { start, end } = resolveRange(from, to);
        return {
            from: new Date(start).toISOString(),
            to: new Date(end).toISOString(),
            ...zapSummary(zapService.getTransactions(), start, end),
        };
    },

    search_journal_notes({ query, limit = 5 } = {}) {
        const q = String(query || '').trim();
        if (!q) return { query: q, notes: [] };
        const max = Math.min(50, Math.max(1, Number(limit) || 5));
        const entries = journalService.getEntries({ search: q, limit: max });
        return {
            query: q,
            notes: entries.map((entry) => ({
                id: entry.id,
                title: entry.title || snippet(entry, 60),
                snippet: snippet(entry),
                createdAt: new Date(toMs(entry.created_at)).toISOString(),
            })),
        };
    },

    propose_transaction({ amount, currency = 'SAT', category = null, note = '', occurredAt = null } = {}) {
        const value = Number(amount);
        if (!Number.isFinite(value) || value <= 0) {
            throw new Error('amount must be a positive number');
        }
        const unit = String(currency || 'SAT').toUpperCase() === 'SATS'
            ? 'SAT'
            : String(currency || 'SAT').toUpperCase();
        if (!['SAT', 'BTC', 'LAK', 'THB', 'USD', 'EUR', 'JPY'].includes(unit)) {
            throw new Error(`Unsupported currency: ${currency}`);
        }
        return {
            type: 'proposal',
            draft: {
                amount: String(amount),
                currency: unit,
                category: category || null,
                note: String(note || '').slice(0, 80),
                occurredAt: occurredAt ? new Date(occurredAt).toISOString() : new Date().toISOString(),
            },
            requiresConfirmation: true,
        };
    },
};

/**
 * Execute a tool call locally.
 * @param {string} name
 * @param {Object|string} args
 * @returns {Object}
 */
export function executeTool(name, args = {}) {
    const handler = AI_TOOLS[name];
    if (!handler) throw new Error(`Unknown tool: ${name}`);
    const parsed = typeof args === 'string' ? parseToolArgs(args) : args || {};
    return handler(parsed);
}

export function parseToolArgs(args) {
    if (!args) return {};
    try {
        return JSON.parse(args);
    } catch {
        return {};
    }
}

/** Prompt context sent once per conversation. */
export function buildContext() {
    return [
        `App: PocketZap (local-first personal finance journal).`,
        `UI language: ${getLanguage()}.`,
        `Today: ${new Date().toISOString()}.`,
        'Never ask for nsec/private keys. Read-only tools; propose_transaction is a draft only.',
        'When the user uploads a bill or receipt image, extract total amount, currency (SAT/LAK/THB/USD/EUR/JPY), merchant/items note, best category id (food, transport, shopping, entertainment, bills, healthcare, education, other), and ISO date (occurredAt), then call propose_transaction so the user can review and approve saving it.',
    ].join('\n');
}

export default { executeTool, POCKETZAP_TOOL_NAMES };
