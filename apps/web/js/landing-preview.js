/**
 * Interactive Device Mockup Preview for the Landing Page
 *
 * Renders a synchronized Desktop (macOS/Linux/Windows) + Mobile (Android/iOS)
 * interactive preview of PocketZap's Dashboard, Ledger, and Encrypted Journal
 * that automatically adapts to the active light/dark theme and language.
 *
 * @module landing-preview
 */

import van from './vendor/van.js';
import { t } from './core/i18n.js';
import { Icons } from './utils/icons.js';

const { b, button, div, p, span } = van.tags;

const TABS = [
  { id: 'dashboard', labelKey: 'downloads.previewTabDashboard', icon: 'home' },
  { id: 'ledger', labelKey: 'downloads.previewTabLedger', icon: 'wallet' },
  { id: 'journal', labelKey: 'downloads.previewTabJournal', icon: 'book' },
];

const SAMPLE_TXS = [
  { title: 'Zap received · @nostr', sub: 'NWC Auto-log', amount: '+21,000 sats', pos: true },
  { title: 'Morning Coffee', sub: 'Food · 32,500 LAK', amount: '-6,500 sats', pos: false },
  { title: 'Weekly Stack', sub: 'Savings Goal', amount: '+50,000 sats', pos: true },
];

const SPARK_BARS = [34, 52, 41, 68, 56, 84, 72];

function ic(name) {
  return span({ class: 'ic', innerHTML: Icons[name] || Icons.zap });
}

function renderDashboardPane(compact = false) {
  return div(
    { class: 'lp-mock-pane' },
    div(
      { class: 'lp-mock-balance-card' },
      div(
        { class: 'lp-mock-row-between' },
        span({ class: 'lp-mock-label' }, t('downloads.previewBalanceLabel')),
        span({ class: 'lp-mock-chip' }, '⚡ Lightning')
      ),
      div({ class: 'lp-mock-amount' }, '1,428,500 ', span('sats')),
      div(
        { class: 'lp-mock-stats' },
        div(
          { class: 'lp-mock-stat is-in' },
          span(t('downloads.previewInLabel')),
          b('+71,000')
        ),
        div(
          { class: 'lp-mock-stat is-out' },
          span(t('downloads.previewOutLabel')),
          b('-18,400')
        )
      )
    ),
    compact
      ? null
      : div(
          { class: 'lp-mock-spark-card' },
          div(
            { class: 'lp-mock-row-between' },
            span({ class: 'lp-mock-label' }, t('downloads.previewBudgetLabel')),
            span({ class: 'lp-mock-mono' }, '62%')
          ),
          div({ class: 'lp-mock-progress' }, span({ style: 'width:62%' })),
          div(
            { class: 'lp-mock-bars', 'aria-hidden': 'true' },
            SPARK_BARS.map((h) => span({ style: `height:${h}%` }))
          )
        )
  );
}

function renderLedgerPane(compact = false) {
  const rows = compact ? SAMPLE_TXS.slice(0, 2) : SAMPLE_TXS;
  return div(
    { class: 'lp-mock-pane' },
    rows.map((tx) =>
      div(
        { class: 'lp-mock-tx' },
        div(
          { class: 'lp-mock-tx-meta' },
          b(tx.title),
          span(tx.sub)
        ),
        span({ class: `lp-mock-tx-amt ${tx.pos ? 'is-in' : 'is-out'}` }, tx.amount)
      )
    )
  );
}

function renderJournalPane(compact = false) {
  return div(
    { class: 'lp-mock-pane' },
    div(
      { class: 'lp-mock-journal' },
      div(
        { class: 'lp-mock-row-between' },
        span({ class: 'lp-mock-chip' }, ic('lock'), t('downloads.previewEncryptedBadge')),
        compact ? null : span({ class: 'lp-mock-mono' }, '21:14')
      ),
      b({ class: 'lp-mock-journal-title' }, t('downloads.previewSampleJournalTitle')),
      p({ class: 'lp-mock-journal-body' }, t('downloads.previewSampleJournalBody')),
      div(
        { class: 'lp-mock-tags' },
        span('#sats'),
        span('#grateful'),
        span('⚡ Focused')
      )
    )
  );
}

function renderActivePane(tabId, compact = false) {
  if (tabId === 'ledger') return renderLedgerPane(compact);
  if (tabId === 'journal') return renderJournalPane(compact);
  return renderDashboardPane(compact);
}

/**
 * Build the interactive Desktop + Phone showcase element.
 * @param {string} activeTab
 * @param {(tabId: string) => void} onSelectTab
 */
export function buildDeviceShowcase(activeTab, onSelectTab) {
  return div(
    { class: 'lp-showcase' },
    // Interactive tab switcher pills above mockup
    div(
      { class: 'lp-showcase-tabs', role: 'tablist', 'aria-label': 'App preview tabs' },
      TABS.map((tab) =>
        button(
          {
            type: 'button',
            role: 'tab',
            'aria-selected': String(activeTab === tab.id),
            class: `lp-tab-pill ${activeTab === tab.id ? 'is-active' : ''}`,
            onclick: () => onSelectTab(tab.id),
          },
          ic(tab.icon),
          t(tab.labelKey)
        )
      )
    ),
    div(
      { class: 'lp-stage' },
      // Desktop Window Frame
      div(
        { class: 'lp-desktop-frame' },
        div(
          { class: 'lp-window-bar' },
          div(
            { class: 'lp-window-dots', 'aria-hidden': 'true' },
            span({ class: 'dot-r' }),
            span({ class: 'dot-y' }),
            span({ class: 'dot-g' })
          ),
          span({ class: 'lp-window-title' }, 'PocketZap — Desktop'),
          span({ class: 'lp-window-sync' }, t('downloads.previewSyncedBadge'))
        ),
        div(
          { class: 'lp-desktop-body' },
          div(
            { class: 'lp-desktop-side' },
            TABS.map((tab) =>
              button(
                {
                  type: 'button',
                  class: `lp-side-item ${activeTab === tab.id ? 'is-active' : ''}`,
                  onclick: () => onSelectTab(tab.id),
                },
                ic(tab.icon),
                span(t(tab.labelKey))
              )
            )
          ),
          div({ class: 'lp-desktop-main' }, renderActivePane(activeTab, false))
        )
      ),
      // Overlapping Android/Mobile Phone Frame
      div(
        { class: 'lp-phone-frame', 'aria-hidden': 'true' },
        div({ class: 'lp-phone-notch' }),
        div(
          { class: 'lp-phone-screen' },
          div(
            { class: 'lp-phone-head' },
            b('PocketZap'),
            span({ class: 'lp-mock-chip' }, 'APK')
          ),
          renderActivePane(activeTab, true),
          div(
            { class: 'lp-phone-dock' },
            span({ class: activeTab === 'dashboard' ? 'is-active' : '' }, ic('home')),
            span({ class: activeTab === 'ledger' ? 'is-active' : '' }, ic('wallet')),
            span({ class: 'lp-phone-add' }, '+'),
            span({ class: activeTab === 'journal' ? 'is-active' : '' }, ic('book'))
          )
        )
      )
    )
  );
}

export default { buildDeviceShowcase };
