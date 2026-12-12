/**
 * Home Page (Today) - greeting, balance, today's entry, budgets, activity
 *
 * VanJS view: `template()` returns DOM nodes built with `van.tags`, so text is
 * escaped automatically and no `hydrateIcons` pass is needed.
 *
 * @module pages/dashboard
 */

import { Component } from '../core/component.js';
import { store } from '../core/state.js';
import { t, locale } from '../core/i18n.js';
import { budgetService } from '../services/budget-service.js';
import { categoryService } from '../services/category-service.js';
import { storageService } from '../services/storage-service.js';
import { routeTo } from '../router.js';
import { Icons } from '../utils/icons.js';
import {
  MOODS,
  allTimeBalance,
  cashBalance,
  categoryMeta,
  dayLabel,
  fiatLabel,
  fmtSats,
  fmtFull,
  greeting,
  moodById,
  moodLabel,
  monthTotals,
  toBTC,
  toMs,
} from '../utils/ui.js';
import { txRow } from '../components/tx-row.js';
import { localBanner } from '../components/local-banner.js';
import { openComposer } from '../components/journal-composer.js';
import { openTxModal } from '../components/tx-modal.js';
import { balancesByCurrency } from '../utils/ledger.js';
import van from '../vendor/van.js';

const { b, button, div, h3, i, p, small, span } = van.tags;

export class HomePage extends Component {
  mounted() {
    this.watchStore('transactions', () => this.render());
    this.watchStore('journal', () => this.render());
    this.watchStore('isAuthenticated', () => this.render());
    this.watchStore('price', () => this.render());
    this.watchStore('sync', () => this.render());
    this.watchStore('accounts', () => this.render());
    this.watchStore('assets', () => this.render());
  }

  template() {
    const transactions = store.get('transactions') || [];
    const entries = store.get('journal') || [];
    const authenticated = store.get('isAuthenticated');

    const now = new Date();
    const totals = monthTotals(transactions, now.getFullYear(), now.getMonth());
    const accounts = store.get('accounts') || [];
    const balance = accounts.length ? cashBalance(transactions, accounts) : allTimeBalance(transactions);
    const primaryCurrency = accounts.length ? accounts[0].currency || 'SATS' : 'SATS';
    const otherBalances = accounts.length
      ? Object.entries(balancesByCurrency(transactions, accounts)).filter(
          ([cur, v]) => cur !== primaryCurrency && Math.abs(v) > 1e-9
        )
      : [];

    const todayStart = new Date();
    todayStart.setHours(0, 0, 0, 0);
    const todayEntry = entries.find((e) => toMs(e.created_at) >= todayStart.getTime());
    const latestJournal = [...entries]
      .filter((e) => toMs(e.created_at) < todayStart.getTime())
      .sort((a, b2) => toMs(b2.created_at) - toMs(a.created_at))[0];

    const progress = budgetService.getAllBudgetProgress();
    const topBudgets = [...progress]
      .filter((entry) => entry.percentage > 0)
      .sort((a, b2) => b2.percentage - a.percentage)
      .slice(0, 3);

    const recent = [...transactions]
      .sort((a, b2) => toMs(b2.created_at) - toMs(a.created_at))
      .slice(0, 4);

    const linkedIds = new Set(entries.map((e) => e.linkedTransaction).filter(Boolean));

    const name = (store.get('user')?.npub || '').slice(0, 6);
    const helloName = authenticated && name ? name : t('dashboard.friend');

    const dismissedLocal =
      storageService.getLocal('app_local_notice_dismissed', false) === true;

    const dateStr = now.toLocaleDateString(locale(), {
      weekday: 'long',
      month: 'long',
      day: 'numeric',
    });

    const frag = document.createDocumentFragment();
    van.add(
      frag,
      div({ class: 'hi' }, `${greeting()}, ${helloName} 👋`),
      div({ class: 'hi-sub' }, `${dateStr} · ${t('dashboard.privateCorner')}`),
      !authenticated && !dismissedLocal
        ? localBanner({ dismissible: true })
        : null,
      this._balanceBlock(balance, totals, accounts, otherBalances),
      this._todayCard(todayEntry),
      topBudgets.length ? this._budgetsCard(topBudgets) : null,
      latestJournal ? this._journalCard(latestJournal) : null,
      this._recentCard(recent, linkedIds)
    );
    return frag;
  }

  _balanceBlock(balance, totals, accounts = [], otherBalances = []) {
    const { tin, tout, netCashFlow } = totals;
    const unit = accounts.length ? accounts[0].currency || 'SATS' : 'SATS';
    const isSats = unit === 'SATS';
    const meta = [isSats ? fiatLabel(balance) : '', isSats ? toBTC(balance) : '']
      .filter(Boolean)
      .join(' · ');
    return [
      div(
        { class: 'balance' },
        div({ class: 'bal-label' }, t('dashboard.cashBalance')),
        div(
          { class: 'bal-num' },
          fmtFull(balance),
          small(isSats ? t('common.sats') : unit)
        ),
        meta ? div({ class: 'bal-meta' }, meta) : null,
        otherBalances.length
          ? div(
              { class: 'bal-note' },
              `${t('dashboard.alsoHeld')} `,
              otherBalances.map(([cur, v]) => `${fmtFull(v)} ${cur}`).join(' · ')
            )
          : null
      ),
      div(
        { class: 'kpi-strip' },
        this._kpi('in', 'downLeft', t('dashboard.incomeMonth'), fmtSats(tin), isSats ? fiatLabel(tin) : ''),
        this._kpi('out', 'upRight', t('dashboard.expensesMonth'), fmtSats(tout), isSats ? fiatLabel(tout) : ''),
        this._kpi(
          netCashFlow >= 0 ? 'in' : 'out',
          'swap',
          t('dashboard.netCashFlow'),
          `${netCashFlow >= 0 ? '+' : '−'}${fmtSats(Math.abs(netCashFlow))}`,
          '',
          'net'
        )
      ),
    ];
  }

  _kpi(modifier, icon, label, value, fiat, extra = '') {
    return div(
      { class: `kpi${modifier ? ' ' + modifier : ''}${extra ? ' ' + extra : ''}` },
      span({ class: 'ic', innerHTML: Icons[icon] }),
      div(
        {},
        div({ class: 'kpi-t' }, label),
        div({ class: 'kpi-v' }, value),
        fiat ? div({ class: 'kpi-f' }, fiat) : null
      )
    );
  }

  _todayCard(todayEntry) {
    const children = [];
    if (todayEntry) {
      const mood = moodById(todayEntry.mood);
      children.push(
        div(
          { class: 'card-head', style: 'margin-bottom:8px' },
          h3(t('dashboard.todaysEntry')),
          span({ class: 'priv-pill' }, span({ innerHTML: Icons.eyeOff }), ` ${t('dashboard.private')}`)
        )
      );
      if (mood) {
        children.push(div({ class: 'jmood' }, span({ class: 'je' }, mood.emoji), mood.label));
      }
      children.push(
        p(
          { class: 'jtext', style: 'margin:8px 0 0' },
          `${todayEntry.text.slice(0, 180)}${todayEntry.text.length > 180 ? '…' : ''}`
        )
      );
      children.push(
        button(
          { class: 'btn btn-ghost', style: 'margin-top:12px', 'data-action': 'go-journal' },
          t('dashboard.readInJournal')
        )
      );
    } else {
      children.push(h3(t('dashboard.howWasToday')));
      children.push(p(t('dashboard.journalWaiting')));
      children.push(
        div(
          { class: 'mood-quick' },
          MOODS.map((m) =>
            button(
              {
                class: 'mq',
                'data-action': 'new-mood',
                'data-mood': m.id,
                'aria-label': moodLabel(m),
                title: moodLabel(m),
              },
              m.emoji
            )
          )
        )
      );
    }
    return div({ class: `card${todayEntry ? '' : ' prompt'}` }, children);
  }

  _budgetsCard(topBudgets) {
    return div(
      { class: 'card' },
      div(
        { class: 'card-head' },
        h3(t('dashboard.budgetsThisMonth')),
        button(
          {
            class: 'btn btn-ghost',
            style: 'padding:6px 12px;font-size:12px',
            'data-action': 'go-money',
          },
          t('dashboard.moneyLink')
        )
      ),
      topBudgets.map((progress) => this._budgetRow(progress))
    );
  }

  _journalCard(entry) {
    const mood = moodById(entry.mood);
    const preview = (entry.text || entry.title || '').trim();
    return div(
      { class: 'card' },
      div(
        { class: 'card-head' },
        h3(t('dashboard.recentJournal')),
        button(
          {
            class: 'btn btn-ghost',
            style: 'padding:6px 12px;font-size:12px',
            'data-action': 'go-journal',
          },
          t('dashboard.viewAll')
        )
      ),
      mood ? div({ class: 'jmood' }, span({ class: 'je' }, mood.emoji), mood.label) : null,
      p(
        { class: 'jtext', style: 'margin:8px 0 0' },
        `${preview.slice(0, 180)}${preview.length > 180 ? '…' : ''}`
      ),
      small({ class: 'jtime' }, dayLabel(entry.created_at))
    );
  }

  _recentCard(recent, linkedIds) {
    return div(
      { class: 'card' },
      div(
        { class: 'card-head' },
        h3(t('dashboard.recentActivity')),
        recent.length
          ? button(
              {
                class: 'btn btn-ghost',
                style: 'padding:6px 12px;font-size:12px',
                'data-action': 'go-money',
              },
              t('dashboard.viewAll')
            )
          : null
      ),
      recent.length
        ? recent.map((tx) => txRow(tx, linkedIds))
        : [
            p({ class: 'muted-p' }, t('rail.noActivity')),
            button(
              {
                class: 'btn btn-primary btn-block',
                'data-action': 'log-first',
              },
              t('money.logSomething')
            ),
          ]
    );
  }

  _budgetRow(progress) {
    const { budget, spent, percentage, status } = progress;
    const cat = categoryService.getCategory(budget.categoryId);
    const meta = categoryMeta(budget.categoryId);
    const pct = Math.min(100, Math.round(percentage));
    const col =
      status === 'danger'
        ? 'var(--out)'
        : status === 'warning'
        ? 'var(--zap)'
        : meta.color;
    const cls = status === 'danger' ? 'over' : status === 'warning' ? 'warn' : '';
    return div(
      { class: 'bud-row' },
      div(
        { class: 'bud-info' },
        div(
          { class: 'bud-top' },
          span(cat?.name || meta.label),
          b({ class: cls }, `${fmtSats(spent)} / ${fmtSats(budget.amount)}`)
        ),
        div(
          {
            class: 'btrack',
            role: 'progressbar',
            'aria-valuemin': '0',
            'aria-valuemax': '100',
            'aria-valuenow': String(pct),
            'aria-label': `${cat?.name || meta.label} ${pct}%`,
          },
          i({ class: 'bfill', style: `width:${pct}%;background:${col}` })
        )
      )
    );
  }

  bindEvents() {
    if (this._delegated) return;
    this._delegated = true;
    this.addEventListener(this.container, 'click', async (e) => {
      const el = e.target.closest('[data-action]');
      if (!el || !this.container.contains(el)) return;
      const action = el.dataset.action;

      if (action === 'connect') {
        const { loginModal } = await import('../components/login-modal.js');
        loginModal.show();
      } else if (action === 'dismiss-local') {
        storageService.setLocal('app_local_notice_dismissed', true);
        this.render();
      } else if (action === 'go-money') {
        routeTo('money');
      } else if (action === 'go-journal') {
        routeTo('journal');
      } else if (action === 'new-mood') {
        openComposer({ mood: el.dataset.mood || null });
      } else if (action === 'log-first') {
        const { openQuickAdd } = await import('../components/quick-add.js');
        openQuickAdd();
      } else if (action === 'edit-tx') {
        const tx = (store.get('transactions') || []).find((x) => x.id === el.dataset.id);
        if (tx) openTxModal({ tx });
      }
    });
  }
}

export default HomePage;
