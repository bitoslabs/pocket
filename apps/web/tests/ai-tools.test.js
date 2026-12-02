import test from 'node:test';
import assert from 'node:assert/strict';

import {
  executeTool,
  isZap,
  monthRange,
  monthlyBudgetStatus,
  parseDate,
  resolveRange,
  spendingByCategory,
  zapSummary,
} from '../js/services/ai-tools.js';

const at = (year, month, day) => new Date(year, month - 1, day, 12, 0, 0).getTime();

test('parseDate handles local dates, end-of-day and ISO timestamps', () => {
  const start = parseDate('2026-03-05');
  const end = parseDate('2026-03-05', true);

  assert.equal(new Date(start).getDate(), 5);
  assert.equal(new Date(start).getHours(), 0);
  assert.equal(new Date(end).getHours(), 23);
  assert.equal(parseDate('not-a-date'), null);
  assert.equal(parseDate('2026-03-05T12:00:00Z'), Date.parse('2026-03-05T12:00:00Z'));
});

test('resolveRange defaults to the current month and orders reversed bounds', () => {
  const now = new Date();
  const fallback = resolveRange();
  assert.equal(new Date(fallback.start).getMonth(), now.getMonth());
  assert.equal(new Date(fallback.start).getDate(), 1);

  const reversed = resolveRange('2026-03-31', '2026-03-01');
  assert.ok(reversed.start < reversed.end);
});

test('monthRange returns an inclusive local month', () => {
  const range = monthRange('2026-02');
  assert.equal(range.label, '2026-02');
  assert.equal(new Date(range.start).getDate(), 1);
  assert.equal(new Date(range.end).getDate(), 28);
});

test('spendingByCategory aggregates only operating income and expenses', () => {
  const transactions = [
    { type: 'income', amount: 1000, category: 'salary', created_at: at(2026, 3, 2) },
    { type: 'expense', amount: 300, category: 'food', created_at: at(2026, 3, 3) },
    { type: 'expense', amount: 200, category: 'food', created_at: at(2026, 3, 4) },
    { type: 'investment', amount: 999, category: 'investments', created_at: at(2026, 3, 5) },
    { type: 'expense', amount: 50, category: 'food', created_at: at(2026, 4, 1) },
  ];
  const range = monthRange('2026-03');
  const summary = spendingByCategory(transactions, range.start, range.end);

  assert.equal(summary.income, 1000);
  assert.equal(summary.expenses, 500);
  assert.equal(summary.net, 500);
  assert.deepEqual(summary.byCategory, [{ category: 'food', amount: 500 }]);
});

test('zapSummary counts zap receipts and separates in/out', () => {
  assert.equal(isZap({ raw: { kind: 9735 } }), true);
  assert.equal(isZap({ bolt11: 'lnbc1' }), true);
  assert.equal(isZap({ type: 'expense' }), false);

  const transactions = [
    { type: 'income', amount: 210, raw: { kind: 9735 }, created_at: at(2026, 3, 2) },
    { type: 'income', amount: 90, bolt11: 'lnbc1', created_at: at(2026, 3, 3) },
    { type: 'expense', amount: 40, bolt11: 'lnbc2', created_at: at(2026, 3, 4) },
    { type: 'income', amount: 500, created_at: at(2026, 3, 5) },
  ];
  const range = monthRange('2026-03');
  assert.deepEqual(zapSummary(transactions, range.start, range.end), {
    receivedSats: 300,
    sentSats: 40,
    netSats: 260,
    count: 3,
  });
});

test('monthlyBudgetStatus compares monthly budgets to a requested month', () => {
  const budgets = [
    { id: 'b1', categoryId: 'food', amount: 1000, period: 'monthly', isActive: true },
    { id: 'b2', categoryId: 'transport', amount: 500, period: 'weekly', isActive: true },
    { id: 'b3', categoryId: 'fun', amount: 500, period: 'monthly', isActive: false },
  ];
  const transactions = [
    { type: 'expense', amount: 250, category: 'food', created_at: at(2026, 3, 5) },
    { type: 'expense', amount: 100, category: 'food', created_at: at(2026, 4, 1) },
  ];

  const status = monthlyBudgetStatus(budgets, transactions, '2026-03');
  assert.equal(status.month, '2026-03');
  assert.equal(status.budgets.length, 1);
  assert.equal(status.budgets[0].spent, 250);
  assert.equal(status.budgets[0].remaining, 750);
  assert.equal(status.budgets[0].percentage, 25);
});

test('executeTool rejects unknown tools', () => {
  assert.throws(() => executeTool('delete_everything', {}), /Unknown tool/);
});
