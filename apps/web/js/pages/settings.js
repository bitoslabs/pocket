/**
 * Profile Page - identity, stats, settings, data management
 *
 * VanJS view: `template()` and the modal builders return DOM nodes built with
 * `van.tags`, so text/attributes are escaped automatically and no
 * `hydrateIcons` pass is needed. `_syncAppearance()` still patches the live
 * accent/theme controls in place for a flash-free toggle.
 *
 * @module pages/settings
 */

import { Component } from '../core/component.js';
import { store } from '../core/state.js';
import { Events } from '../core/event-bus.js';
import { config } from '../config.js';
import { t, getLanguage, setLanguage, locale, LANGUAGES } from '../core/i18n.js';
import { authService } from '../services/auth-service.js';
import { nostrService } from '../services/nostr-service.js';
import { storageService } from '../services/storage-service.js';
import { categoryService } from '../services/category-service.js';
import { fetchProfile } from '../services/profile-service.js';
import { CURRENCIES, priceService } from '../services/price-service.js';
import { modal } from '../components/modal.js';
import { lock } from '../components/lock.js';
import {
  ACCENT_PRESETS,
  FONT_PRESETS,
  getAccent,
  getFont,
  getTheme,
  setAccent,
  setFont,
  setTheme,
} from '../core/theme.js';
import { Icons } from '../utils/icons.js';
import { hexToBytes } from '../utils/hex.js';
import {
  categoryIconHtml,
  categoryMeta,
  copyText,
  fmtSats,
  fmtFull,
  isExpense,
  isIncome,
  shortNpub,
  toast,
  toMs,
} from '../utils/ui.js';
import { ledgerService } from '../services/ledger-service.js';
import { aiService } from '../services/ai-service.js';
import { aiAuthService } from '../services/ai-auth-service.js';
import { openTopupModal } from '../components/topup-modal.js';
import { ASSET_SUBTYPES, accountBalance, assetPositions } from '../utils/ledger.js';
import van from '../vendor/van.js';

const { a, b, button, code, div, h2, h3, img, input, label, option, p, select, span, textarea } =
  van.tags;

const NAME_KEY = 'zapjournal.name';
const BIO_KEY = 'zapjournal.bio';
const PICTURE_KEY = 'zapjournal.picture';
const NIP05_KEY = 'zapjournal.nip05';
const LUD16_KEY = 'zapjournal.lud16';

/** Return a short display form for a Lightning address. */
function shortLn(address = '') {
  return address.length > 26 ? address.slice(0, 14) + '…' + address.slice(-8) : address;
}

const CATEGORY_ICONS = [
  '🍔', '☕', '🛒', '🚗', '⛽', '🏠', '💡', '📱', '🎮', '🎬',
  '🎵', '✈️', '🏥', '💊', '📚', '🎓', '👕', '💄', '🐶', '🎁',
  '💼', '💰', '📈', '💻', '❤️', '🌱', '🔧', '📌', '⚡', '🏦',
];

const CATEGORY_COLORS = [
  '#FF6B6B', '#F97316', '#F59E0B', '#EAB308', '#22C55E', '#10B981',
  '#14B8A6', '#06B6D4', '#3B82F6', '#6366F1', '#8B5CF6', '#A855F7',
  '#EC4899', '#F43F5E', '#8C8C8C',
];

export class ProfilePage extends Component {
  constructor(options) {
    super(options);
    /** Active drill-down sub-page: null | 'categories' | 'accounts' | 'assets' | 'api-keys'. */
    this._sub = null;
    this._catFilter = 'all';
    this._catQuery = '';
    this._apiKeys = [];
    this._apiKeyApps = [];
    this._apiKeyLoading = false;
    this._apiKeyError = '';
  }

  afterRender() {
    if (this._sub === 'categories') this._applyCategoryFilter();
  }

  mounted() {
    this.watchStore('user', () => {
      this.render();
      this._loadProfile();
    });
    this.watchStore('isAuthenticated', () => this.render());
    this.watchStore('transactions', () => this.render());
    this.watchStore('journal', () => this.render());
    this.watchStore('relays', () => this.render());
    this.watchStore('appLock', () => this.render());
    this.watchStore('price', () => this.render());
    this.watchStore('sync', () => this.render());
    this.watchStore('profileMeta', () => this.render());
    this.watchStore('accounts', () => this.render());
    this.watchStore('assets', () => this.render());
    this.watchStore('ai', () => this.render());
    this._loadAiBalance();
    [
      Events.CATEGORY_CREATED,
      Events.CATEGORY_UPDATED,
      Events.CATEGORY_DELETED,
    ].forEach((event) => this.watchEvent(event, () => this.render()));
    this._loadProfile();
  }

  _profile() {
    const user = store.get('user');
    const npub = user?.npub || '';
    const remote = store.get('profileMeta') || {};
    const name =
      storageService.getLocal(NAME_KEY) ||
      remote.display_name ||
      remote.name ||
      (npub ? shortNpub(npub) : t('profile.anon'));
    const bio = storageService.getLocal(BIO_KEY) || remote.about || t('profile.defaultBio');
    const picture = storageService.getLocal(PICTURE_KEY) || remote.picture || '';
    const nip05 = storageService.getLocal(NIP05_KEY) || remote.nip05 || '';
    const lud16 =
      storageService.getLocal(LUD16_KEY) || remote.lud16 || remote.lud06 || '';
    return { user, npub, name, bio, picture, nip05, lud16 };
  }

  /**
   * Fetch the signed-in user's kind 0 metadata from relays once per identity.
   * Non-blocking: the local profile renders first, remote fields fill in after.
   */
  async _loadProfile() {
    const { npub } = this._profile();
    if (!npub || npub === this._loadedNpub) return;
    this._loadedNpub = npub;
    try {
      const meta = await fetchProfile(npub, { timeout: 6000 });
      if (meta && typeof meta === 'object') store.set('profileMeta', meta);
    } catch (err) {
      console.warn('[Profile] Failed to load metadata:', err);
    }
  }

  /**
   * Load the AI credit balance without forcing a signer prompt. A persisted
   * refresh token is enough; first-time users activate AI from the assistant.
   */
  async _loadAiBalance() {
    if (!store.get('isAuthenticated') || this._aiLoading) return;
    if (!aiAuthService.hasStoredRefresh()) return;
    this._aiLoading = true;
    try {
      await aiService.refreshBalance();
    } catch (err) {
      console.warn('[Profile] AI balance load failed:', err);
    } finally {
      this._aiLoading = false;
    }
  }

  template() {
    if (this._sub) return this._subTemplate();

    const { npub, name, bio, picture, nip05, lud16 } = this._profile();
    const authenticated = store.get('isAuthenticated');
    const hasLocalKey = !!storageService.getLocal('auth_privkey');
    const entries = store.get('journal') || [];
    const txs = store.get('transactions') || [];

    const tin = txs.filter(isIncome).reduce((acc, tx) => acc + (Number(tx.amount) || 0), 0);
    const tout = txs
      .filter(isExpense)
      .reduce((acc, tx) => acc + (Number(tx.amount) || 0), 0);

    const spentAll = {};
    txs.filter(isExpense).forEach((tx) => {
      const k = tx.category || 'uncategorized';
      spentAll[k] = (spentAll[k] || 0) + (Number(tx.amount) || 0);
    });
    const topCat = Object.entries(spentAll).sort((a2, b2) => b2[1] - a2[1])[0];

    const appLock = store.get('appLock');
    const sync = store.get('sync') || {};
    const themeMode = getTheme();
    const accent = getAccent();
    const fontId = getFont();
    const streak = this._streak(entries);
    const relays = store.get('relays')?.connected || [];
    const price = store.get('price') || {
      currency: 'LAK',
      showFiat: true,
      rateSource: 'auto',
      rate: 0,
      ageLabel: '',
      loading: false,
      error: '',
    };
    const savedRelays =
      storageService.getLocal(config.storage.keys.RELAYS) || config.relays.default;

    const frag = document.createDocumentFragment();
    van.add(
      frag,
      div({ class: 'view-title' }, t('profile.title')),
      this._heroCard({
        name,
        npub,
        picture,
        nip05,
        lud16,
        bio,
        entries,
        streak,
        tin,
        tout,
        authenticated,
      }),
      this._accountCard({ authenticated, npub, hasLocalKey }),
      this._securityCard(appLock),
      this._dataCard(),
      topCat ? this._topCatCard(topCat) : null,
      this._appearanceCard(themeMode, accent, fontId),
      this._languageCard(),
      this._manageCard(),
      this._moneyRateCard(price),
      this._aiCard(),
      this._developerCard(),
      this._syncCard(sync, relays, authenticated),
      this._relaysCard(savedRelays, relays),
      div(
        { class: 'card', style: 'padding:6px 16px' },
        a(
          { class: 'set-row', href: '#about' },
          this._ic('info'),
          span(b(t('profile.aboutApp')), span(t('profile.aboutSub'))),
          span({ class: 'ic', style: 'margin-left:auto', innerHTML: Icons.chevR })
        )
      ),
      div(
        { class: 'card', style: 'padding:6px 16px' },
        button(
          { class: 'set-row danger', 'data-action': 'reset' },
          this._ic('trash'),
          span(b(t('profile.reset')), span(t('profile.resetSub')))
        )
      ),
      p(
        { class: 'muted-p', style: 'margin-bottom:24px' },
        `${t('common.byBitOS')} · v${config.app.version} · ${t('profile.footer')}`
      )
    );
    return frag;
  }

  _ic(name) {
    return span({ class: 'ic', innerHTML: Icons[name] });
  }

  _heroCard({
    name,
    npub,
    picture,
    nip05,
    lud16,
    bio,
    entries,
    streak,
    tin,
    tout,
    authenticated,
  }) {
    return div(
      { class: 'card', style: 'padding-bottom:14px' },
      div({ class: 'banner' }),
      div(
        { class: 'prof-row' },
        div(
          {
            class: 'avatar',
            style: 'background:var(--accent-surface)',
          },
          span({ class: 'avatar-initial' }, (name[0] || '?').toUpperCase()),
          picture
            ? img({
                src: picture,
                alt: '',
                referrerpolicy: 'no-referrer',
                onerror: (e) => e.target.remove(),
              })
            : null
        ),
        button(
          {
            type: 'button',
            class: 'prof-edit',
            'data-action': 'edit-profile',
            title: t('profile.editProfile'),
            'aria-label': t('profile.editProfile'),
          },
          this._ic('edit'),
          t('profile.editProfile')
        )
      ),
      div(
        { class: 'prof-name-row' },
        h2({ class: 'prof-name' }, name),
        span(
          { class: `identity-status ${authenticated ? 'on' : ''}`.trim() },
          span({ class: 'dot' }),
          authenticated ? t('profile.signedInNostr') : t('profile.localOnly')
        )
      ),
      npub
        ? button(
            { class: 'npub-full', 'data-action': 'copy-npub' },
            this._ic('copy'),
            shortNpub(npub)
          )
        : null,
      nip05 || lud16
        ? div(
            { class: 'prof-meta' },
            nip05
              ? span({ class: 'prof-chip nip05' }, span({ innerHTML: Icons.check }), nip05)
              : null,
            lud16
              ? button(
                  {
                    type: 'button',
                    class: 'prof-chip',
                    'data-action': 'copy-lud16',
                    title: t('profile.lightningAddress'),
                  },
                  span({ innerHTML: Icons.zap }),
                  shortLn(lud16)
                )
              : null
          )
        : null,
      p({ class: 'bio' }, bio),
      div(
        { class: 'prof-stats' },
        div({ class: 'pstat' }, b(`${entries.length}`), span(t('profile.entries'))),
        div(
          { class: 'pstat' },
          b({ class: 'streak' }, span({ innerHTML: Icons.flame }), `${streak}`),
          span(t('profile.dayStreak'))
        ),
        div({ class: 'pstat' }, b({ style: 'color:var(--in)' }, fmtSats(tin)), span(t('profile.allTimeIn'))),
        div({ class: 'pstat' }, b({ style: 'color:var(--out)' }, fmtSats(tout)), span(t('profile.allTimeOut')))
      )
    );
  }

  _topCatCard(topCat) {
    const meta = categoryMeta(topCat[0]);
    return div(
      { class: 'card' },
      p(
        { class: 'muted-p', style: 'padding:0' },
        t('profile.biggestCategory'),
        ' ',
        b({ style: `color:${meta.color}` }, meta.label),
        ` · ${fmtSats(topCat[1])} ${t('common.sats')}`
      )
    );
  }

  _appearanceCard(themeMode, accent, fontId) {
    const activeFont = FONT_PRESETS.find((f) => f.id === fontId) || FONT_PRESETS[0];
    const activeFontLabel = activeFont.labelKey ? t(activeFont.labelKey) : activeFont.name;

    return div(
      { class: 'card' },
      div({ class: 'card-head' }, h3(t('profile.appearance'))),
      div(
        { class: 'seg', style: 'margin-bottom:14px' },
        button(
          {
            type: 'button',
            'data-action': 'set-theme',
            'data-theme': 'dark',
            class: themeMode === 'dark' ? 'on' : '',
          },
          this._ic('Moon'),
          t('profile.dark')
        ),
        button(
          {
            type: 'button',
            'data-action': 'set-theme',
            'data-theme': 'light',
            class: themeMode === 'light' ? 'on' : '',
          },
          this._ic('Sun'),
          t('profile.light')
        )
      ),
      div(
        { class: 'bud-top', style: 'margin-bottom:6px' },
        span(t('profile.accentColor')),
        b({ id: 'accentValue', style: `color:${accent}` }, accent)
      ),
      div(
        { class: 'swatches' },
        ACCENT_PRESETS.map((preset) =>
          button({
            type: 'button',
            class: `swatch ${accent === preset.hex ? 'on' : ''}`,
            style: `background:${preset.hex}`,
            'data-action': 'set-accent',
            'data-accent': preset.hex,
            title: preset.name,
            'aria-label': preset.name,
          })
        )
      ),
      div(
        { class: 'color-field' },
        input({
          type: 'color',
          id: 'accentPicker',
          value: accent.toLowerCase(),
          'aria-label': t('profile.customAccent'),
        }),
        code(t('profile.custom'))
      ),
      div(
        { class: 'bud-top', style: 'margin:16px 0 8px' },
        span(t('profile.font')),
        b({ id: 'fontValue', style: 'color:var(--accent-2)' }, activeFontLabel)
      ),
      div(
        { class: 'font-grid', role: 'radiogroup', 'aria-label': t('profile.font') },
        FONT_PRESETS.map((preset) => {
          const active = fontId === preset.id;
          const title = preset.labelKey ? t(preset.labelKey) : preset.name;
          return button(
            {
              type: 'button',
              class: `font-opt ${preset.fullWidth ? 'font-opt-full' : ''} ${active ? 'on' : ''}`.trim(),
              'data-action': 'set-font',
              'data-font': preset.id,
              role: 'radio',
              'aria-checked': String(active),
              style: `font-family:${preset.previewFamily}`,
            },
            span({ class: 'font-opt-name' }, title),
            span({ class: 'font-opt-sample' }, preset.sample)
          );
        })
      )
    );
  }

  _languageCard() {
    return div(
      { class: 'card' },
      div({ class: 'card-head' }, h3(t('profile.language'))),
      p({ class: 'muted-p', style: 'text-align:left;padding:0 0 10px' }, t('profile.languageSub')),
      div(
        { class: 'seg seg-3' },
        LANGUAGES.map((l) => {
          const active = getLanguage() === l.code;
          return button(
            {
              type: 'button',
              'data-action': 'set-language',
              'data-lang': l.code,
              'aria-pressed': String(active),
              class: active ? 'on' : '',
            },
            l.label
          );
        })
      )
    );
  }

  _manageCard() {
    const accounts = ledgerService.getAccounts();
    const assets = ledgerService.getAssets();
    const cats = categoryService.getCategories();

    const row = (sub, icon, label, sublabel, count) =>
      button(
        { type: 'button', class: 'set-row', 'data-action': 'sub-open', 'data-sub': sub },
        this._ic(icon),
        span({ style: 'flex:1' }, b(label), span(sublabel)),
        span({ class: 'manage-count' }, `${count}`),
        span({ class: 'ic chev', innerHTML: Icons.chevR })
      );

    return div(
      { class: 'card', style: 'padding:6px 16px' },
      row('categories', 'tag', t('profile.categories'), t('profile.manageCategories'), cats.length),
      row('accounts', 'bank', t('profile.accounts'), t('profile.manageAccounts'), accounts.length),
      row('assets', 'trending', t('profile.assets'), t('profile.manageAssets'), assets.length)
    );
  }

  // ==================== Drill-down management pages ====================

  _subTemplate() {
    const txs = store.get('transactions') || [];
    if (this._sub === 'categories') return this._subCategories();
    if (this._sub === 'accounts') return this._subAccounts(txs);
    if (this._sub === 'assets') return this._subAssets(txs);
    if (this._sub === 'api-keys') return this._subApiKeys();
    return '';
  }

  _subHeader(title, addAction, addLabel, subtitle = '') {
    return div(
      { class: 'sub-head' },
      button(
        {
          type: 'button',
          class: 'btn-icon btn-ghost',
          'data-action': 'sub-back',
          'aria-label': t('common.back'),
        },
        this._ic('chevL')
      ),
      div(
        { class: 'sub-head-copy' },
        h2({ class: 'sub-title' }, title),
        subtitle ? p({ class: 'sub-subtitle' }, subtitle) : null
      ),
      addAction
        ? button(
            {
              type: 'button',
              class: 'btn btn-primary btn-sm sub-add',
              'data-action': addAction,
            },
            span({ class: 'ic', innerHTML: Icons.plus }),
            addLabel
          )
        : null
    );
  }

  _subEmpty(icon, title, sub) {
    return div(
      { class: 'empty' },
      div({ class: 'empty-ic', innerHTML: Icons[icon] }),
      h3(title),
      p(sub)
    );
  }

  _subCategories() {
    const cats = categoryService.getCategories();
    const custom = cats.filter((cat) => cat.isCustom).length;
    const usage = {};
    (store.get('transactions') || []).forEach((tx) => {
      if (tx.category) usage[tx.category] = (usage[tx.category] || 0) + 1;
    });

    const byName = (a2, b2) => a2.name.localeCompare(b2.name);
    const group = (type, label) => {
      const items = cats.filter((cat) => cat.type === type).sort(byName);
      if (!items.length) return null;
      return div(
        { class: 'cat-group', 'data-cat-group': type },
        div(
          { class: 'cat-group-head' },
          span(label),
          span({ class: 'cat-group-count' }, `${items.length}`)
        ),
        div(
          { class: 'card cat-list' },
          items.map((cat) => this._categoryRow(cat, usage[cat.id] || 0))
        )
      );
    };

    const filters = [
      ['all', t('profile.allTypes')],
      ['expense', t('tx.expense')],
      ['income', t('tx.income')],
      ['both', t('profile.categoryBoth')],
    ];

    const frag = document.createDocumentFragment();
    van.add(
      frag,
      this._subHeader(
        t('profile.categories'),
        'add-category',
        t('profile.addCategory'),
        t('profile.categorySummary', { n: cats.length, custom })
      ),
      cats.length
        ? div(
            { class: 'cat-tools' },
            label(
              { class: 'cat-search' },
              span({ class: 'ic', innerHTML: Icons.search }),
              input({
                type: 'search',
                id: 'catSearch',
                placeholder: t('profile.searchCategories'),
                autocomplete: 'off',
                value: this._catQuery,
              }),
              button({
                type: 'button',
                class: 'cat-search-clear',
                'data-action': 'clear-cat-search',
                'aria-label': t('header.clearSearch'),
                innerHTML: Icons.x,
                style: this._catQuery ? '' : 'display:none',
              })
            ),
            div(
              { class: 'chips cat-filter', role: 'tablist' },
              filters.map(([value, label]) =>
                button(
                  {
                    type: 'button',
                    class: `chip ${this._catFilter === value ? 'on' : ''}`.trim(),
                    'data-action': 'cat-filter',
                    'data-filter': value,
                    role: 'tab',
                    'aria-selected': String(this._catFilter === value),
                  },
                  label
                )
              )
            )
          )
        : null,
      cats.length
        ? [
            group('expense', t('tx.expense')),
            group('income', t('tx.income')),
            group('both', t('profile.categoryBoth')),
            div(
              { class: 'cat-no-results', role: 'status' },
              p(t('profile.noCategoryResults')),
              span(t('profile.noCategoryResultsSub'))
            ),
          ]
        : this._subEmpty('tag', t('profile.noCategories'), t('profile.noCategoriesSub'))
    );
    return frag;
  }

  _subAccounts(txs) {
    const accounts = ledgerService.getAccounts();
    const primary = ledgerService.primaryAccount();
    const frag = document.createDocumentFragment();
    van.add(
      frag,
      this._subHeader(t('profile.accounts'), 'add-account', t('profile.addAccount')),
      div(
        { class: 'card', style: 'padding:6px 16px' },
        accounts.length
          ? accounts.map((a) => {
              const bal = accountBalance(txs, a, { attributeUnassigned: a.id === primary?.id });
              return div(
                { class: 'set-row', 'data-action': 'edit-account', 'data-id': a.id },
                span({ class: 'set-ic' }, span({ class: 'ic', innerHTML: Icons.bank })),
                span(
                  { style: 'flex:1' },
                  b(a.name),
                  span(`${a.currency} · ${t('profile.opening')} ${fmtSats(a.openingBalance)}`)
                ),
                div(
                  { class: 'row-end' },
                  b({ style: 'color:var(--in)' }, fmtSats(bal)),
                  a.isDefault ? span({ class: 'badge badge-neutral' }, t('profile.defaultBadge')) : null
                ),
                this._rowActions('account', a.id)
              );
            })
          : this._subEmpty('bank', t('profile.noAccounts'), t('profile.noAccountsSub'))
      )
    );
    return frag;
  }

  _subAssets(txs) {
    const assets = ledgerService.getAssets();
    const positions = assetPositions(txs);
    const frag = document.createDocumentFragment();
    van.add(
      frag,
      this._subHeader(t('profile.assets'), 'add-asset', t('profile.addAsset')),
      div(
        { class: 'card', style: 'padding:6px 16px' },
        assets.length
          ? assets.map((a) => {
              const p = positions[a.id];
              const qty = p ? p.quantity : 0;
              const cost = p ? p.costBasis : 0;
              return div(
                { class: 'set-row', 'data-action': 'edit-asset', 'data-id': a.id },
                span({ class: 'set-ic' }, span({ class: 'ic', innerHTML: Icons.trending })),
                span(
                  { style: 'flex:1' },
                  b(a.name || t('tx.asset')),
                  span(
                    `${t('assetSubtype.' + a.subtype)}${a.symbol ? ` · ${a.symbol}` : ''}${
                      qty ? ` · ${qty}` : ''
                    }`
                  )
                ),
                div(
                  { class: 'row-end' },
                  b({ style: 'color:var(--accent-2)' }, fmtSats(cost)),
                  span({ class: 'sub-note' }, t('profile.costBasis'))
                ),
                this._rowActions('asset', a.id)
              );
            })
          : this._subEmpty('trending', t('profile.noAssets'), t('profile.noAssetsSub'))
      )
    );
    return frag;
  }

  /** Personal API keys for external CLI tools (ZCode, Pi, …). */
  _developerCard() {
    const authenticated = store.get('isAuthenticated');
    return div(
      { class: 'card', style: 'padding:6px 16px' },
      authenticated
        ? button(
            { class: 'set-row', 'data-action': 'sub-open', 'data-sub': 'api-keys' },
            span({ class: 'set-ic' }, this._ic('key')),
            span(b(t('ai.apiKeysTitle')), span(t('ai.apiKeysSub'))),
            span({ class: 'ic', style: 'margin-left:auto', innerHTML: Icons.chevR })
          )
        : p(
            { class: 'muted-p', style: 'text-align:left;padding:10px 0 4px' },
            t('ai.apiKeySignIn')
          )
    );
  }

  async _loadApiKeys() {
    if (this._apiKeyLoading) return;
    this._apiKeyLoading = true;
    this._apiKeyError = '';
    this.render();
    try {
      const data = await aiService.listApiKeys();
      this._apiKeys = Array.isArray(data?.keys) ? data.keys : [];
      this._apiKeyApps = Array.isArray(data?.availableApps) ? data.availableApps : [];
    } catch (err) {
      this._apiKeyError = err?.message || t('ai.apiKeyError');
    } finally {
      this._apiKeyLoading = false;
      this.render();
    }
  }

  _subApiKeys() {
    const header = this._subHeader(t('ai.apiKeysTitle'), 'add-api-key', t('ai.apiKeyCreate'));
    if (this._apiKeyLoading) {
      return div(header, p({ class: 'muted-p' }, t('ai.apiKeyLoading')));
    }
    if (this._apiKeyError) {
      return div(
        header,
        p({ class: 'muted-p', style: 'text-align:left' }, this._apiKeyError),
        button(
          { type: 'button', class: 'btn btn-secondary btn-sm', 'data-action': 'reload-api-keys' },
          t('ai.apiKeyRetry')
        )
      );
    }
    if (!this._apiKeys.length) {
      return div(
        header,
        this._subEmpty('key', t('ai.apiKeyNone'), t('ai.apiKeyNoneSub')),
        p({ class: 'muted-p', style: 'text-align:left' }, t('ai.apiKeyLimit'))
      );
    }

    const fmt = (iso) =>
      new Date(iso).toLocaleDateString(locale(), {
        month: 'short',
        day: 'numeric',
        year: 'numeric',
      });
    const rows = this._apiKeys.map((key) =>
      div(
        { class: 'set-row', style: 'align-items:flex-start' },
        span({ class: 'set-ic' }, this._ic('key')),
        span(
          { style: 'flex:1' },
          b(key.name),
          span(`${key.appName} · ${key.prefix}…`),
          span(
            `${t('ai.apiKeyLastUsed')}: ${
              key.lastUsedAt ? fmt(key.lastUsedAt) : t('ai.apiKeyNeverUsed')
            } · ${
              key.expiresAt
                ? t('ai.apiKeyExpiresOn', { date: fmt(key.expiresAt) })
                : t('ai.apiKeyNoExpiry')
            }`
          )
        ),
        button(
          {
            type: 'button',
            class: 'btn-icon btn-ghost',
            'data-action': 'delete-api-key',
            'data-id': key.id,
            'aria-label': t('common.delete'),
          },
          this._ic('trash')
        )
      )
    );

    return div(
      header,
      div({ class: 'card', style: 'padding:6px 16px' }, rows),
      p({ class: 'muted-p', style: 'text-align:left' }, t('ai.apiKeyLimit'))
    );
  }

  _openApiKeyForm() {
    const apps = this._apiKeyApps.length
      ? this._apiKeyApps
      : [{ id: 'cli', name: 'Bitdigo CLI' }];
    const nameEl = input({
      class: 'input',
      type: 'text',
      placeholder: t('ai.apiKeyNamePlaceholder'),
      maxlength: '64',
      style: 'width:100%',
    });
    const appEl = select(
      { class: 'input', style: 'width:100%' },
      apps.map((app) => option({ value: app.id }, `${app.name} (${app.id})`))
    );
    const expEl = select(
      { class: 'input', style: 'width:100%' },
      option({ value: '90' }, t('ai.apiKeyDays90')),
      option({ value: '30' }, t('ai.apiKeyDays30')),
      option({ value: '365' }, t('ai.apiKeyDays365')),
      option({ value: 'never' }, t('ai.apiKeyNeverExpires'))
    );

    const content = div(
      { class: 'cat-form' },
      label({ class: 'fld' }, t('ai.apiKeyName'), nameEl),
      label({ class: 'fld' }, t('ai.apiKeyApp'), appEl),
      p({ class: 'muted-p', style: 'text-align:left' }, t('ai.apiKeyAppHint')),
      label({ class: 'fld' }, t('ai.apiKeyExpires'), expEl)
    );

    modal.open({
      title: t('ai.apiKeyCreate'),
      content,
      variant: 'form',
      actions: [
        { label: t('common.cancel'), variant: 'btn-ghost', handler: () => {} },
        {
          label: t('ai.apiKeyCreate'),
          variant: 'btn-primary',
          closeOnClick: false,
          handler: async () => {
            const name = nameEl.value.trim();
            if (!name) {
              toast(t('ai.apiKeyNameRequired'), 'error');
              nameEl.focus();
              return false;
            }
            try {
              const result = await aiService.createApiKey({
                name,
                appId: appEl.value,
                ...(expEl.value === 'never'
                  ? {}
                  : { expiresInDays: Number(expEl.value) }),
              });
              modal.close();
              toast(t('ai.apiKeyCreated'));
              this._showApiKeyReveal(result);
              this._loadApiKeys();
            } catch (err) {
              toast(err.message || t('ai.apiKeyError'), 'error');
            }
            return false;
          },
        },
      ],
    });

    requestAnimationFrame(() => nameEl.focus());
  }

  _showApiKeyReveal(result) {
    const url = aiService.apiKeyBaseUrl();
    const copyRow = (value, label) =>
      button(
        {
          type: 'button',
          class: 'btn btn-secondary btn-sm',
          onclick: () => copyText(value, t('ai.apiKeyCopied', { label })),
        },
        label
      );

    const content = div(
      { class: 'cat-form' },
      p({ class: 'muted-p', style: 'text-align:left' }, t('ai.apiKeyRevealWarning')),
      code(
        {
          style:
            'display:block;padding:10px 12px;border-radius:10px;background:var(--bg-2);word-break:break-all;font-size:12px',
        },
        result.apiKey
      ),
      div({ class: 'row-actions' }, copyRow(result.apiKey, t('ai.apiKeyCopy'))),
      p({ class: 'muted-p', style: 'text-align:left' }, t('ai.apiKeyBaseUrl')),
      code(
        {
          style:
            'display:block;padding:10px 12px;border-radius:10px;background:var(--bg-2);word-break:break-all;font-size:12px',
        },
        url
      ),
      div({ class: 'row-actions' }, copyRow(url, t('ai.apiKeyCopyUrl'))),
      p({ class: 'muted-p', style: 'text-align:left' }, t('ai.apiKeyCliHint', { url }))
    );

    modal.open({
      title: t('ai.apiKeyRevealTitle'),
      content,
      actions: [{ label: t('ai.apiKeyDone'), variant: 'btn-primary' }],
    });
  }

  /** Edit + delete buttons for a management row. */
  _rowActions(kind, id) {    return div(
      { class: 'row-actions' },
      button(
        {
          type: 'button',
          class: 'btn-icon btn-ghost',
          'data-action': `edit-${kind}`,
          'data-id': id,
          'aria-label': t('common.edit'),
        },
        this._ic('edit')
      ),
      button(
        {
          type: 'button',
          class: 'btn-icon btn-ghost danger',
          'data-action': `delete-${kind}`,
          'data-id': id,
          'aria-label': t('common.delete'),
        },
        this._ic('trash')
      )
    );
  }

  _moneyRateCard(price) {
    return div(
      { class: 'card' },
      div(
        { class: 'card-head' },
        h3(t('profile.moneyRate')),
        span(
          { class: `badge ${price.error ? 'badge-error' : 'badge-neutral'}` },
          price.loading
            ? t('profile.updating')
            : price.rateSource === 'manual'
            ? t('profile.manual')
            : price.ageLabel || t('profile.auto')
        )
      ),
      label(
        { class: 'fld', style: 'margin-bottom:12px' },
        t('profile.currency'),
        select(
          { id: 'currencySelect', class: 'input' },
          CURRENCIES.map((c) =>
            option({ value: c, selected: c === price.currency }, c)
          )
        )
      ),
      button(
        { class: 'set-row', 'data-action': 'toggle-fiat', 'aria-pressed': String(price.showFiat) },
        this._ic('wallet'),
        span(
          b(t('profile.showFiat')),
          span(
            price.showFiat
              ? t('profile.comparingSats', { currency: price.currency })
              : t('profile.satsOnly')
          )
        ),
        span({ class: `switch ${price.showFiat ? 'on' : ''}` })
      ),
      div({ class: 'bud-top', style: 'margin:12px 0 6px' }, span(t('profile.rateSource'))),
      div(
        { class: 'seg' },
        button(
          {
            type: 'button',
            'data-action': 'rate-source',
            'data-src': 'auto',
            class: price.rateSource === 'auto' ? 'on' : '',
          },
          this._ic('spark'),
          t('profile.auto')
        ),
        button(
          {
            type: 'button',
            'data-action': 'rate-source',
            'data-src': 'manual',
            class: price.rateSource === 'manual' ? 'on' : '',
          },
          this._ic('edit'),
          t('profile.manual')
        )
      ),
      price.rateSource === 'manual'
        ? label(
            { class: 'fld', style: 'margin-top:12px' },
            t('profile.manualRate', { currency: price.currency }),
            input({
              id: 'manualRate',
              type: 'number',
              inputmode: 'decimal',
              value: price.manualRate || '',
              placeholder: '0',
            })
          )
        : null,
      div(
        { class: 'set-row', style: 'cursor:default' },
        this._ic('trending'),
        span(
          { style: 'flex:1;min-width:0' },
          b(
            `${t('profile.btcEquals')} ${
              price.rate ? priceService.formatAmount(price.rate, price.currency) : '—'
            }`
          ),
          span(
            price.error
              ? price.error
              : price.loading
              ? t('profile.updating')
              : price.ageLabel
              ? t('profile.updated', { age: price.ageLabel })
              : t('profile.notFetched')
          )
        ),
        button({ class: 'btn btn-ghost btn-sm', 'data-action': 'refresh-rate' }, t('common.refresh'))
      )
    );
  }

  _aiCard() {
    const authenticated = store.get('isAuthenticated');
    const ai = store.get('ai') || {};
    const active = authenticated && (aiAuthService.hasSession() || aiAuthService.hasStoredRefresh());
    const balanceKnown = ai.balanceUnits !== undefined && ai.balanceUnits !== null;
    const balance = balanceKnown ? fmtFull(Number(ai.balanceUnits) || 0) : '—';

    return div(
      { class: 'card', style: 'padding:6px 16px' },
      div(
        { class: 'card-head', style: 'padding-top:10px;margin-bottom:4px' },
        h3(t('ai.settingsTitle')),
        span(
          { class: `badge ${active ? 'badge-success' : 'badge-neutral'}` },
          active ? t('ai.connected') : t('ai.notConnected')
        )
      ),
      a(
        { class: 'set-row', href: '#assistant' },
        span({ class: 'set-ic' }, this._ic('spark')),
        span(b(t('ai.openAssistant')), span(t('ai.openAssistantSub'))),
        span({ class: 'ic', style: 'margin-left:auto', innerHTML: Icons.chevR })
      ),
      authenticated
        ? button(
            { class: 'set-row', 'data-action': 'ai-refresh' },
            span({ class: 'set-ic' }, this._ic('bolt')),
            span(
              b(t('ai.balance', { n: balance })),
              span(balanceKnown ? t('ai.balanceSub') : t('ai.balanceUnknown'))
            )
          )
        : null,
      authenticated
        ? button(
            { class: 'set-row', 'data-action': 'ai-topup' },
            span({ class: 'set-ic' }, this._ic('plus')),
            span(b(t('ai.topup')), span(t('ai.topupSub')))
          )
        : null,
      p(
        { class: 'muted-p', style: 'text-align:left;padding:10px 0 4px' },
        t('ai.zeroRetentionNote')
      )
    );
  }

  _syncCard(sync, relays, authenticated) {
    const pending = sync.pending || 0;
    let label = t('profile.allSynced');
    let badge = 'badge-neutral';
    let sub = relays.length
      ? t(relays.length === 1 ? 'profile.relayCount' : 'profile.relayCountPlural', {
          n: relays.length,
        })
      : t('profile.noRelays');
    if (!authenticated) {
      label = t('profile.localOnly');
      badge = 'badge-neutral';
      sub = t('profile.logInToBackup');
    } else if (!sync.online) {
      label = t('profile.offline');
      badge = 'badge-error';
      sub =
        pending > 0
          ? t('profile.changesWaiting', { n: pending })
          : t('profile.changesSyncOnline');
    } else if (sync.status === 'syncing') {
      label = t('profile.syncing');
      badge = 'badge-neutral';
    } else if (sync.status === 'error') {
      label = t('profile.syncError');
      badge = 'badge-error';
      sub = sync.error || t('profile.tapSyncRetry');
    } else if (pending > 0) {
      label = t('profile.pendingCount', { n: pending });
      badge = 'badge-neutral';
      sub = t('profile.waitingToPublish');
    } else if (sync.lastSyncedAt) {
      sub = t('profile.lastSynced', {
        time: new Date(sync.lastSyncedAt).toLocaleTimeString(),
      });
    }

    return div(
      { class: 'card' },
      div(
        { class: 'card-head' },
        h3(t('profile.sync')),
        span({ class: `badge ${badge}` }, label)
      ),
      div(
        { class: 'set-row', style: 'cursor:default' },
        this._ic('bolt'),
        span({ style: 'flex:1;min-width:0' }, b(label), span(sub)),
        authenticated
          ? button(
              { class: 'btn btn-ghost btn-sm', 'data-action': 'retry-sync', disabled: !sync.online },
              t('profile.syncNow')
            )
          : null
      )
    );
  }

  _accountCard({ authenticated, npub, hasLocalKey }) {
    return div(
      { class: 'card', style: 'padding:6px 16px' },
      div(
        { class: 'card-head', style: 'padding-top:10px;margin-bottom:4px' },
        h3(t('profile.account'))
      ),
      authenticated
        ? button(
            { class: 'set-row', 'data-action': 'logout' },
            span({ class: 'set-ic' }, this._ic('lock')),
            span(b(t('profile.disconnect')), span(shortNpub(npub)))
          )
        : button(
            { class: 'set-row', 'data-action': 'connect' },
            span({ class: 'set-ic' }, this._ic('plug')),
            span(b(t('profile.connect')), span(t('profile.connectSub')))
          ),
      authenticated
        ? button(
            { class: 'set-row', 'data-action': 'backup-key' },
            span({ class: 'set-ic' }, this._ic('key')),
            span(
              b(t('profile.backupKey')),
              span(hasLocalKey ? t('profile.backupKeySub') : t('profile.keyManagedByExt'))
            )
          )
        : null
    );
  }

  _securityCard(appLock) {
    return div(
      { class: 'card', style: 'padding:6px 16px' },
      div(
        { class: 'card-head', style: 'padding-top:10px;margin-bottom:4px' },
        h3(t('profile.security'))
      ),
      button(
        { class: 'set-row', 'data-action': 'toggle-lock', 'aria-pressed': String(appLock) },
        span({ class: 'set-ic' }, this._ic('lock')),
        span(b(t('profile.appLock')), span(appLock ? t('profile.pinRequired') : t('profile.offNoPin'))),
        span({ class: `switch ${appLock ? 'on' : ''}`, 'aria-hidden': 'true' })
      ),
      appLock
        ? button(
            { class: 'set-row', 'data-action': 'change-pin' },
            span({ class: 'set-ic' }, this._ic('key')),
            span(b(t('profile.changePin')), span(t('profile.reLock')))
          )
        : null,
      appLock
        ? button(
            { class: 'set-row', 'data-action': 'lock-now' },
            span({ class: 'set-ic' }, this._ic('lock')),
            span(b(t('profile.lockNow')), span(t('profile.lockNowSub')))
          )
        : null
    );
  }

  _dataCard() {
    return div(
      { class: 'card', style: 'padding:6px 16px' },
      div(
        { class: 'card-head', style: 'padding-top:10px;margin-bottom:4px' },
        h3(t('profile.data'))
      ),
      button(
        { class: 'set-row', 'data-action': 'export' },
        span({ class: 'set-ic' }, this._ic('download')),
        span(b(t('profile.export')), span(t('profile.exportSub')))
      )
    );
  }

  _relaysCard(savedRelays, relays) {
    return div(
      { class: 'card' },
      div(
        { class: 'card-head' },
        h3(t('profile.relays')),
        span(
          { class: `badge ${relays.length ? 'badge-success' : 'badge-neutral'}` },
          t('profile.connectedCount', { n: relays.length })
        )
      ),
      savedRelays.map((r) => {
        const conn = relays.includes(r);
        const isDefault = config.relays.default.includes(r);
        return div(
          { class: 'set-row', style: 'cursor:default' },
          span({ class: `status-dot ${conn ? 'connected' : ''}` }),
          span(
            { style: 'flex:1' },
            b({ class: 'font-mono', style: 'font-size:12px' }, r),
            span(
              conn ? t('profile.connected') : t('profile.offlineState'),
              isDefault ? ` · ${t('profile.default')}` : ''
            )
          ),
          isDefault
            ? null
            : button(
                { class: 'btn btn-ghost btn-sm', 'data-action': 'remove-relay', 'data-relay': r },
                t('common.remove')
              )
        );
      }),
      div(
        { class: 'join', style: 'margin-top:12px' },
        input({ type: 'text', class: 'input relay-input', placeholder: t('profile.relayPlaceholder') }),
        button(
          { class: 'btn btn-primary', 'data-action': 'add-relay', style: 'flex:0 0 auto' },
          t('common.add')
        )
      )
    );
  }

  _categoryRow(cat, uses = 0) {
    const typeLabel =
      cat.type === 'income'
        ? t('tx.income')
        : cat.type === 'both'
        ? t('profile.categoryBoth')
        : t('tx.expense');
    const meta = categoryMeta(cat.id);
    const metaBits = [typeLabel];
    if (cat.isCustom) metaBits.push(t('profile.customBadge'));
    if (uses > 0) {
      metaBits.push(
        t(uses === 1 ? 'profile.categoryUsage' : 'profile.categoryUsagePlural', { n: uses })
      );
    }

    const icon = span({
      class: 'cat-emoji',
      style: `background:${meta.color}1F;color:${meta.color}`,
      innerHTML: categoryIconHtml(meta),
    });
    const copy = span(
      { class: 'cat-row-copy' },
      b({ class: 'cat-row-name' }, cat.name),
      span({ class: 'cat-row-meta' }, metaBits.join(' · '))
    );
    const main = cat.isCustom
      ? button(
          {
            type: 'button',
            class: 'cat-row-main',
            'data-action': 'edit-category',
            'data-id': cat.id,
          },
          icon,
          copy,
          span({ class: 'cat-row-chev', innerHTML: Icons.chevR })
        )
      : div({ class: 'cat-row-main cat-row-main-static' }, icon, copy);

    return div(
      {
        class: 'cat-row',
        'data-cat-type': cat.type,
        'data-name': cat.name.toLowerCase(),
      },
      main,
      cat.isCustom
        ? button(
            {
              type: 'button',
              class: 'btn-icon btn-ghost cat-row-del',
              'data-action': 'delete-category',
              'data-id': cat.id,
              'aria-label': t('profile.deleteCategory'),
            },
            this._ic('trash')
          )
        : span({ class: 'badge badge-neutral cat-row-badge' }, t('profile.defaultBadge'))
    );
  }

  _applyCategoryFilter() {
    if (this._sub !== 'categories') return;
    const query = (this._catQuery || '').trim().toLowerCase();
    const filter = this._catFilter || 'all';
    let visible = 0;
    let total = 0;

    this.$$('.cat-group').forEach((groupEl) => {
      const type = groupEl.dataset.catGroup;
      const matchesType = filter === 'all' || type === filter;
      let groupVisible = 0;
      groupEl.querySelectorAll('.cat-row').forEach((row) => {
        total++;
        const matchesQuery = !query || (row.dataset.name || '').includes(query);
        const show = matchesType && matchesQuery;
        row.hidden = !show;
        if (show) groupVisible++;
      });
      groupEl.hidden = groupVisible === 0;
      visible += groupVisible;
    });

    const empty = this.$('.cat-no-results');
    if (empty) empty.hidden = visible !== 0 || total === 0;
    const clear = this.$('.cat-search-clear');
    if (clear) clear.style.display = this._catQuery ? '' : 'none';
  }

  _openCategoryForm(cat = null) {
    let type = cat?.type || 'expense';
    let icon = cat?.icon || '📌';
    let color = cat?.color || '#8C8C8C';

    const iconChoices = CATEGORY_ICONS.includes(icon) ? CATEGORY_ICONS : [icon, ...CATEGORY_ICONS];
    const colorChoices = CATEGORY_COLORS.some((c) => c.toLowerCase() === color.toLowerCase())
      ? CATEGORY_COLORS
      : [color, ...CATEGORY_COLORS];

    const previewIcon = span({ class: 'cat-emoji cat-preview-emoji' });
    const previewName = b({ class: 'cat-preview-name' });
    const previewMeta = span({ class: 'cat-preview-meta' });
    const preview = div(
      { class: 'cat-preview' },
      previewIcon,
      div({ class: 'cat-preview-copy' }, previewName, previewMeta)
    );

    const nameEl = input({
      type: 'text',
      id: 'catName',
      class: 'input',
      maxlength: '40',
      placeholder: t('profile.categoryNamePlaceholder'),
      autocomplete: 'off',
      value: cat?.name || '',
    });

    const typeEl = div(
      { class: 'seg seg-3 cat-type', role: 'radiogroup', 'aria-label': t('profile.categoryType') },
      [
        ['expense', t('tx.expense')],
        ['income', t('tx.income')],
        ['both', t('profile.categoryBoth')],
      ].map(([value, label]) =>
        button(
          {
            type: 'button',
            class: type === value ? 'on' : '',
            'data-cat-type': value,
            role: 'radio',
            'aria-checked': String(type === value),
          },
          label
        )
      )
    );

    const iconEl = div(
      { class: 'icon-grid', role: 'radiogroup', 'aria-label': t('profile.categoryIcon') },
      iconChoices.map((emoji) =>
        button(
          {
            type: 'button',
            class: `icon-opt ${emoji === icon ? 'on' : ''}`.trim(),
            'data-cat-icon': emoji,
            role: 'radio',
            'aria-checked': String(emoji === icon),
          },
          emoji
        )
      )
    );

    const colorEl = div(
      {
        class: 'swatches cat-color-grid',
        role: 'radiogroup',
        'aria-label': t('profile.categoryColor'),
      },
      colorChoices.map((hex) =>
        button(
          {
            type: 'button',
            class: `swatch ${hex.toLowerCase() === color.toLowerCase() ? 'on' : ''}`.trim(),
            'data-cat-color': hex,
            style: `background:${hex}`,
            title: hex,
            'aria-label': hex,
            role: 'radio',
            'aria-checked': String(hex.toLowerCase() === color.toLowerCase()),
          }
        )
      )
    );

    const syncPreview = () => {
      const typeLabel =
        type === 'income'
          ? t('tx.income')
          : type === 'both'
          ? t('profile.categoryBoth')
          : t('tx.expense');
      previewIcon.textContent = icon;
      previewIcon.style.background = `${color}1F`;
      previewIcon.style.color = color;
      previewName.textContent = nameEl.value.trim() || t('profile.categoryName');
      previewMeta.textContent = `${typeLabel} · ${t('profile.categoryPreview')}`;
    };

    nameEl.addEventListener('input', syncPreview);
    typeEl.addEventListener('click', (e) => {
      const btn = e.target.closest('[data-cat-type]');
      if (!btn) return;
      type = btn.dataset.catType;
      typeEl.querySelectorAll('[data-cat-type]').forEach((b) => {
        const on = b === btn;
        b.classList.toggle('on', on);
        b.setAttribute('aria-checked', String(on));
      });
      syncPreview();
    });
    iconEl.addEventListener('click', (e) => {
      const btn = e.target.closest('[data-cat-icon]');
      if (!btn) return;
      icon = btn.dataset.catIcon;
      iconEl.querySelectorAll('[data-cat-icon]').forEach((b) => {
        const on = b === btn;
        b.classList.toggle('on', on);
        b.setAttribute('aria-checked', String(on));
      });
      syncPreview();
    });
    colorEl.addEventListener('click', (e) => {
      const btn = e.target.closest('[data-cat-color]');
      if (!btn) return;
      color = btn.dataset.catColor;
      colorEl.querySelectorAll('[data-cat-color]').forEach((b) => {
        const on = b === btn;
        b.classList.toggle('on', on);
        b.setAttribute('aria-checked', String(on));
      });
      syncPreview();
    });
    syncPreview();

    const content = div(
      { class: 'cat-form' },
      preview,
      label({ class: 'fld' }, t('profile.categoryName'), nameEl),
      div(
        { class: 'cat-field' },
        span({ class: 'cat-field-label' }, t('profile.categoryType')),
        typeEl
      ),
      div(
        { class: 'cat-field' },
        span({ class: 'cat-field-label' }, t('profile.categoryIcon')),
        iconEl
      ),
      div(
        { class: 'cat-field' },
        span({ class: 'cat-field-label' }, t('profile.categoryColor')),
        colorEl
      )
    );

    modal.open({
      title: cat ? t('profile.editCategory') : t('profile.newCategory'),
      content,
      variant: 'form',
      actions: [
        { label: t('common.cancel'), variant: 'btn-ghost', handler: () => {} },
        {
          label: t('common.save'),
          variant: 'btn-primary',
          closeOnClick: false,
          handler: async () => {
            const name = nameEl.value.trim();
            if (!name) {
              toast(t('profile.categoryName'), 'error');
              nameEl.focus();
              return false;
            }
            const payload = { name, type, icon, color };
            try {
              if (cat) {
                await categoryService.updateCategory(cat.id, payload);
              } else {
                await categoryService.createCategory(payload);
              }
              modal.close();
              toast(cat ? t('profile.categoryUpdated') : t('profile.categoryCreated'));
              this.render();
            } catch (err) {
              toast(err.message || t('profile.categoryCreated'), 'error');
            }
            return false;
          },
        },
      ],
    });

    requestAnimationFrame(() => {
      nameEl.focus();
      if (cat) nameEl.select();
    });
  }

  _openAccountForm(account = null) {
    const nameEl = input({ type: 'text', maxlength: '40', value: account?.name || '' });
    const currencyEl = select(
      { class: 'input' },
      ['SATS', 'BTC', ...CURRENCIES].map((c) =>
        option({ value: c, selected: (account?.currency || 'SATS') === c }, c)
      )
    );
    const openingEl = input({
      type: 'number',
      class: 'input',
      inputmode: 'decimal',
      value: account?.openingBalance ?? '',
      placeholder: '0',
    });

    const content = div(
      label({ class: 'fld' }, t('tx.accountName'), nameEl),
      label({ class: 'fld' }, t('profile.accountCurrency'), currencyEl),
      label({ class: 'fld' }, t('tx.openingBalance'), openingEl)
    );

    modal.open({
      title: account ? t('profile.editAccount') : t('profile.newAccount'),
      content,
      variant: 'form',
      actions: [
        { label: t('common.cancel'), variant: 'btn-ghost', handler: () => {} },
        {
          label: t('common.save'),
          variant: 'btn-primary',
          closeOnClick: false,
          handler: async () => {
            const name = nameEl.value.trim();
            if (!name) {
              toast(t('tx.accountName'), 'error');
              return false;
            }
            const payload = {
              name,
              currency: currencyEl.value,
              openingBalance: parseFloat(openingEl.value) || 0,
            };
            try {
              if (account) await ledgerService.updateAccount(account.id, payload);
              else await ledgerService.createAccount(payload);
              modal.close();
              toast(account ? t('profile.accountUpdated') : t('profile.accountCreated'));
              this.render();
            } catch (err) {
              toast(err.message || t('profile.accountCreated'), 'error');
            }
            return false;
          },
        },
      ],
    });
  }

  _openAssetForm(asset = null) {
    const nameEl = input({ type: 'text', maxlength: '40', value: asset?.name || '' });
    const subtypeEl = select(
      { class: 'input' },
      ASSET_SUBTYPES.map((s) =>
        option({ value: s, selected: (asset?.subtype || 'crypto') === s }, t('assetSubtype.' + s))
      )
    );
    const symbolEl = input({
      type: 'text',
      maxlength: '12',
      class: 'input',
      placeholder: 'BTC',
      value: asset?.symbol || '',
    });

    const content = div(
      label({ class: 'fld' }, t('tx.assetName'), nameEl),
      label({ class: 'fld' }, t('profile.assetType'), subtypeEl),
      label({ class: 'fld' }, t('profile.assetSymbol'), symbolEl)
    );

    modal.open({
      title: asset ? t('profile.editAsset') : t('profile.newAsset'),
      content,
      variant: 'form',
      actions: [
        { label: t('common.cancel'), variant: 'btn-ghost', handler: () => {} },
        {
          label: t('common.save'),
          variant: 'btn-primary',
          closeOnClick: false,
          handler: async () => {
            const name = nameEl.value.trim();
            if (!name) {
              toast(t('tx.assetName'), 'error');
              return false;
            }
            const payload = { name, subtype: subtypeEl.value, symbol: symbolEl.value };
            try {
              if (asset) await ledgerService.updateAsset(asset.id, payload);
              else await ledgerService.createAsset(payload);
              modal.close();
              toast(asset ? t('profile.assetUpdated') : t('profile.assetCreated'));
              this.render();
            } catch (err) {
              toast(err.message || t('profile.assetCreated'), 'error');
            }
            return false;
          },
        },
      ],
    });
  }

  _streak(entries) {
    const days = new Set(
      entries.map((e) => {
        const d = new Date(toMs(e.created_at));
        d.setHours(0, 0, 0, 0);
        return d.getTime();
      })
    );
    let s = 0;
    const d = new Date();
    d.setHours(0, 0, 0, 0);
    if (!days.has(d.getTime())) d.setDate(d.getDate() - 1);
    while (days.has(d.getTime())) {
      s++;
      d.setDate(d.getDate() - 1);
    }
    return s;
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
      } else if (action === 'set-theme') {
        setTheme(el.dataset.theme);
        this._syncAppearance();
      } else if (action === 'set-accent') {
        setAccent(el.dataset.accent);
        this._syncAppearance();
      } else if (action === 'set-font') {
        setFont(el.dataset.font);
        this._syncAppearance();
      } else if (action === 'set-language') {
        setLanguage(el.dataset.lang);
      } else if (action === 'toggle-fiat') {
        priceService.setShowFiat(!priceService.showFiat);
      } else if (action === 'rate-source') {
        priceService.setRateSource(el.dataset.src);
      } else if (action === 'refresh-rate') {
        priceService.refresh();
      } else if (action === 'retry-sync') {
        const { syncService } = await import('../services/sync-service.js');
        toast(t('header.syncing'), 'info');
        await syncService.retryNow();
      } else if (action === 'ai-refresh') {
        try {
          const data = await aiService.refreshBalance();
          toast(t('ai.balanceUpdated', { n: fmtFull(Number(data?.balanceUnits) || 0) }));
        } catch (err) {
          toast(err.message || t('ai.balanceFailed'), 'error');
        }
      } else if (action === 'ai-topup') {
        openTopupModal({
          onPaid: (data) =>
            toast(t('ai.balanceUpdated', { n: fmtFull(Number(data?.balanceUnits) || 0) })),
        });
      } else if (action === 'logout') {
        authService.logout();
        toast(t('profile.disconnected'), 'info');
      } else if (action === 'copy-npub') {
        const { npub } = this._profile();
        if (npub) copyText(npub, t('profile.npubCopied'));
      } else if (action === 'copy-lud16') {
        const { lud16 } = this._profile();
        if (lud16) copyText(lud16, t('profile.lightningCopied'));
      } else if (action === 'backup-key') {
        this._openBackupKey();
      } else if (action === 'edit-profile') {
        this._openEditProfile();
      } else if (action === 'toggle-lock') {
        if (lock.isEnabled()) {
          const ok = await modal.confirm({
            title: t('profile.lockOffTitle'),
            message: t('profile.lockOffMessage'),
            confirmText: t('profile.lockOffConfirm'),
            danger: true,
          });
          if (!ok) return;
          lock.disable();
          toast(t('profile.appLockOff'), 'info');
        } else {
          lock.show('setup', { cancelable: true });
        }
      } else if (action === 'change-pin') {
        lock.show('setup', { cancelable: true });
      } else if (action === 'lock-now') {
        lock.show('unlock');
      } else if (action === 'sub-open') {
        this._sub = el.dataset.sub;
        this.render();
        if (this._sub === 'api-keys') this._loadApiKeys();
      } else if (action === 'sub-back') {
        this._sub = null;
        this.render();
      } else if (action === 'add-api-key') {
        this._openApiKeyForm();
      } else if (action === 'reload-api-keys') {
        this._loadApiKeys();
      } else if (action === 'delete-api-key') {
        const key = this._apiKeys.find((entry) => entry.id === el.dataset.id);
        if (!key) return;
        const ok = await modal.confirm({
          title: t('ai.apiKeyRevokeTitle'),
          message: t('ai.apiKeyRevokeBody', { name: key.name }),
          confirmText: t('common.delete'),
          danger: true,
        });
        if (!ok) return;
        try {
          await aiService.revokeApiKey(key.id);
          toast(t('ai.apiKeyRevoked'));
          await this._loadApiKeys();
        } catch (err) {
          toast(err.message || t('ai.apiKeyError'), 'error');
        }
      } else if (action === 'cat-filter') {
        this._catFilter = el.dataset.filter || 'all';
        this.$$('.cat-filter [data-filter]').forEach((chip) => {
          const on = chip.dataset.filter === this._catFilter;
          chip.classList.toggle('on', on);
          chip.setAttribute('aria-selected', String(on));
        });
        this._applyCategoryFilter();
      } else if (action === 'clear-cat-search') {
        this._catQuery = '';
        const search = this.$('#catSearch');
        if (search) {
          search.value = '';
          search.focus();
        }
        this._applyCategoryFilter();
      } else if (action === 'add-category') {
        this._openCategoryForm();
      } else if (action === 'edit-category') {
        const cat = categoryService.getCategory(el.dataset.id);
        if (cat?.isCustom) this._openCategoryForm(cat);
      } else if (action === 'delete-category') {
        const cat = categoryService.getCategory(el.dataset.id);
        if (!cat) return;
        const ok = await modal.confirm({
          title: t('profile.deleteCategoryTitle'),
          message: t('profile.deleteCategoryMessage'),
          confirmText: t('common.delete'),
          danger: true,
        });
        if (!ok) return;
        try {
          await categoryService.deleteCategory(cat.id);
          toast(t('profile.categoryDeleted'));
          this.render();
        } catch (err) {
          toast(err.message || t('profile.categoryDeleted'), 'error');
        }
      } else if (action === 'add-account') {
        this._openAccountForm();
      } else if (action === 'edit-account') {
        const account = ledgerService.getAccount(el.dataset.id);
        if (account) this._openAccountForm(account);
      } else if (action === 'delete-account') {
        const account = ledgerService.getAccount(el.dataset.id);
        if (!account) return;
        const ok = await modal.confirm({
          title: t('profile.deleteAccountTitle'),
          message: t('profile.deleteAccountMessage'),
          confirmText: t('common.delete'),
          danger: true,
        });
        if (!ok) return;
        try {
          await ledgerService.deleteAccount(account.id);
          toast(t('profile.accountDeleted'));
          this.render();
        } catch (err) {
          toast(err.message || t('profile.accountDeleted'), 'error');
        }
      } else if (action === 'add-asset') {
        this._openAssetForm();
      } else if (action === 'edit-asset') {
        const asset = ledgerService.getAsset(el.dataset.id);
        if (asset) this._openAssetForm(asset);
      } else if (action === 'delete-asset') {
        const asset = ledgerService.getAsset(el.dataset.id);
        if (!asset) return;
        const ok = await modal.confirm({
          title: t('profile.deleteAssetTitle'),
          message: t('profile.deleteAssetMessage'),
          confirmText: t('common.delete'),
          danger: true,
        });
        if (!ok) return;
        try {
          await ledgerService.deleteAsset(asset.id);
          toast(t('profile.assetDeleted'));
          this.render();
        } catch (err) {
          toast(err.message || t('profile.assetDeleted'), 'error');
        }
      } else if (action === 'export') {
        this._exportData();
      } else if (action === 'add-relay') {
        this._addRelay();
      } else if (action === 'remove-relay') {
        const relay = el.dataset.relay;
        const saved = storageService.getLocal(config.storage.keys.RELAYS) || [];
        storageService.setLocal(
          config.storage.keys.RELAYS,
          saved.filter((r) => r !== relay)
        );
        nostrService.disconnect(relay);
        this.render();
      } else if (action === 'reset') {
        const confirmed = await modal.confirm({
          title: t('profile.resetTitle'),
          message: t('profile.resetMessage'),
          confirmText: t('profile.resetConfirm'),
          danger: true,
        });
        if (!confirmed) return;
        try {
          localStorage.clear();
          await storageService.clear('transactions');
          await storageService.clear('journal');
          await storageService.clear('events');
          await storageService.clear('accounts');
          await storageService.clear('assets');
        } catch (err) {
          /* ignore */
        }
        location.reload();
      }
    });

    // Live accent preview and category search (no full re-render)
    this.addEventListener(this.container, 'input', (e) => {
      if (!e.target) return;
      if (e.target.id === 'accentPicker') {
        setAccent(e.target.value);
        this._syncAppearance();
      } else if (e.target.id === 'catSearch') {
        this._catQuery = e.target.value;
        this._applyCategoryFilter();
      }
    });

    // Currency + manual rate (commit on change)
    this.addEventListener(this.container, 'change', (e) => {
      if (e.target.id === 'currencySelect') {
        priceService.setCurrency(e.target.value);
      } else if (e.target.id === 'manualRate') {
        priceService.setManualRate(e.target.value);
      }
    });
  }

  /** Reflect the current theme/accent/font in the appearance card without a
   *  full re-render (avoids the layout flash on every toggle). */
  _syncAppearance() {
    const theme = getTheme();
    const accent = getAccent();
    const font = getFont();
    const activeFont = FONT_PRESETS.find((f) => f.id === font) || FONT_PRESETS[0];

    this.$$('[data-action="set-theme"]').forEach((b) =>
      b.classList.toggle('on', b.dataset.theme === theme)
    );
    this.$$('.swatch').forEach((s) =>
      s.classList.toggle('on', s.dataset.accent === accent)
    );
    this.$$('[data-action="set-font"]').forEach((b) => {
      const on = b.dataset.font === font;
      b.classList.toggle('on', on);
      b.setAttribute('aria-checked', String(on));
    });

    const label = this.container.querySelector('#accentValue');
    if (label) {
      label.textContent = accent;
      label.style.color = accent;
    }

    const fontLabel = this.container.querySelector('#fontValue');
    if (fontLabel) {
      fontLabel.textContent = activeFont.labelKey
        ? t(activeFont.labelKey)
        : activeFont.name;
    }

    const picker = this.container.querySelector('#accentPicker');
    if (picker) picker.value = accent.toLowerCase();
  }

  _openEditProfile() {
    const { name, npub, bio, picture, nip05, lud16 } = this._profile();

    const nameEl = input({ type: 'text', id: 'peName', maxlength: '40', value: name });
    const bioEl = textarea({ id: 'peBio', rows: '3', maxlength: '160' }, bio);
    const pictureEl = input({
      type: 'url',
      id: 'pePicture',
      inputmode: 'url',
      placeholder: 'https://…',
      value: picture,
    });
    const nip05El = input({
      type: 'text',
      id: 'peNip05',
      placeholder: 'you@domain.com',
      value: nip05,
    });
    const lud16El = input({
      type: 'text',
      id: 'peLud16',
      placeholder: 'you@getalby.com',
      value: lud16,
    });

    const previewInitial = span({ class: 'avatar-initial' }, (name[0] || '?').toUpperCase());
    const previewName = b({ class: 'cat-preview-name' }, name);
    const previewMeta = span(
      { class: 'cat-preview-meta' },
      npub ? shortNpub(npub) : t('profile.anon')
    );
    const preview = div(
      { class: 'cat-preview' },
      div(
        { class: 'avatar', style: 'width:52px;height:52px;font-size:20px;border-width:2px' },
        previewInitial
      ),
      div({ class: 'cat-preview-copy' }, previewName, previewMeta)
    );
    nameEl.addEventListener('input', () => {
      const next = nameEl.value.trim() || t('profile.displayName');
      previewName.textContent = next;
      previewInitial.textContent = (next[0] || '?').toUpperCase();
    });

    const content = div(
      preview,
      label({ class: 'fld' }, t('profile.displayName'), nameEl),
      label({ class: 'fld' }, t('profile.bio'), bioEl),
      label({ class: 'fld' }, t('profile.picture'), pictureEl),
      label({ class: 'fld' }, t('profile.nip05'), nip05El),
      label({ class: 'fld' }, t('profile.lightningAddress'), lud16El),
      p({ class: 'hint', style: 'max-width:none' }, t('profile.editProfileHint'))
    );

    modal.open({
      title: t('profile.editProfile'),
      content,
      variant: 'form',
      actions: [
        { label: t('common.cancel'), variant: 'btn-ghost', handler: () => {} },
        {
          label: t('common.save'),
          variant: 'btn-primary',
          handler: () => {
            const meta = {
              name: nameEl.value.trim() || name,
              about: bioEl.value.trim(),
              picture: pictureEl.value.trim(),
              nip05: nip05El.value.trim(),
              lud16: lud16El.value.trim(),
            };
            this._saveProfile(meta);
          },
        },
      ],
    });
  }

  /** Persist locally (always) and publish kind 0 to relays (when signed in). */
  _saveProfile(meta) {
    storageService.setLocal(NAME_KEY, meta.name);
    storageService.setLocal(BIO_KEY, meta.about);
    storageService.setLocal(PICTURE_KEY, meta.picture);
    storageService.setLocal(NIP05_KEY, meta.nip05);
    storageService.setLocal(LUD16_KEY, meta.lud16);

    store.set('profileMeta', { ...(store.get('profileMeta') || {}), ...meta });
    this.render();

    if (store.get('isAuthenticated')) {
      // Publish result drives the toast (published / saved locally).
      this._publishProfile(meta);
    } else {
      toast(t('profile.profileUpdated'));
    }
  }

  async _publishProfile(meta) {
    if (!store.get('isAuthenticated')) return;
    try {
      const content = {
        name: meta.name,
        display_name: meta.name,
        about: meta.about,
        picture: meta.picture,
        nip05: meta.nip05,
        lud16: meta.lud16,
      };
      Object.keys(content).forEach((k) => {
        if (!content[k]) delete content[k];
      });

      const event = {
        kind: config.kinds.METADATA,
        created_at: Math.floor(Date.now() / 1000),
        tags: [],
        content: JSON.stringify(content),
      };
      const signed = await authService.signEvent(event);
      const result = await nostrService.publish(signed);
      if (result?.successes?.length) {
        toast(t('profile.profilePublished'));
      } else {
        toast(t('profile.profileSavedLocal'), 'info');
      }
    } catch (err) {
      console.warn('[Profile] Publish failed:', err);
      toast(t('profile.profileSavedLocal'), 'info');
    }
  }

  /**
   * Show the local signing key (nsec) so the user can back it up.
   * Extension logins have no local key — explain where it lives instead.
   */
  _openBackupKey() {
    const { npub } = this._profile();
    const privkey = storageService.getLocal('auth_privkey');

    if (!privkey) {
      modal.open({
        title: t('profile.backupKey'),
        content: p({ style: 'margin:0;line-height:1.6' }, t('profile.keyManagedByExtBody')),
        actions: [{ label: t('common.ok'), variant: 'btn-primary', handler: () => true }],
      });
      return;
    }

    let nsec = '';
    try {
      nsec = window.NostrTools?.nip19?.nsecEncode(hexToBytes(privkey)) || '';
    } catch (err) {
      console.warn('[Profile] Could not encode nsec:', err);
    }
    nsec = nsec || privkey;

    const nsecInput = input({
      id: 'peNsec',
      type: 'password',
      readonly: true,
      value: nsec,
      class: 'input font-mono',
      spellcheck: 'false',
      autocomplete: 'off',
    });

    const revealBtn = button({
      type: 'button',
      class: 'btn btn-ghost',
      id: 'peReveal',
      'aria-label': t('profile.reveal'),
      title: t('profile.reveal'),
      innerHTML: Icons.eye,
      onclick: (e) => {
        const show = nsecInput.type === 'password';
        nsecInput.type = show ? 'text' : 'password';
        e.currentTarget.innerHTML = show ? Icons.eyeOff : Icons.eye;
      },
    });

    const content = div(
      div(
        { class: 'alert alert-warning', style: 'margin-bottom:14px' },
        b({ style: 'display:block;margin-bottom:4px' }, t('profile.secretWarningTitle')),
        span({ style: 'font-size:12.5px;line-height:1.5' }, t('profile.secretWarningBody'))
      ),
      label({ class: 'fld' }, t('profile.secretKey'), div({ class: 'key-field' }, nsecInput, revealBtn)),
      label(
        { class: 'fld' },
        t('login.publicKey'),
        input({
          id: 'peNpub',
          type: 'text',
          readonly: true,
          value: npub,
          class: 'input font-mono',
          spellcheck: 'false',
        })
      )
    );

    modal.open({
      title: t('profile.backupKey'),
      content,
      actions: [
        {
          label: t('profile.copySecret'),
          variant: 'btn-primary',
          closeOnClick: false,
          handler: () => copyText(nsec, t('profile.secretCopied')),
        },
        {
          label: t('profile.downloadKey'),
          variant: 'btn-secondary',
          closeOnClick: false,
          handler: () => this._downloadKey(nsec, npub),
        },
      ],
    });
  }

  _downloadKey(nsec, npub) {
    const data = {
      app: 'PocketZap',
      type: 'nostr-identity-backup',
      exported_at: new Date().toISOString(),
      npub,
      nsec,
    };
    const blob = new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' });
    const a = document.createElement('a');
    a.href = URL.createObjectURL(blob);
    a.download = `pocketzap-key-${new Date().toISOString().slice(0, 10)}.json`;
    a.click();
    URL.revokeObjectURL(a.href);
    toast(t('profile.keyDownloaded'), 'warning');
  }

  _exportData() {
    const data = {
      app: 'PocketZap',
      version: config.app.version,
      exported_at: new Date().toISOString(),
      transactions: store.get('transactions') || [],
      accounts: store.get('accounts') || [],
      assets: store.get('assets') || [],
      journal: (store.get('journal') || []).map((e) => ({
        id: e.id,
        title: e.title,
        text: e.text,
        tag: e.tag,
        tags: e.tags,
        mood: e.mood,
        linkedTransaction: e.linkedTransaction,
        created_at: e.created_at,
      })),
    };
    const blob = new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' });
    const a = document.createElement('a');
    a.href = URL.createObjectURL(blob);
    a.download = `pocketzap-backup-${new Date().toISOString().slice(0, 10)}.json`;
    a.click();
    URL.revokeObjectURL(a.href);
    toast(t('profile.backupDownloaded'));
  }

  _addRelay() {
    const input2 = this.$('.relay-input');
    const url = (input2?.value || '').trim();
    if (!url.startsWith('wss://')) {
      toast(t('profile.relayMustWss'), 'warning');
      return;
    }
    const saved = storageService.getLocal(config.storage.keys.RELAYS) || [
      ...config.relays.default,
    ];
    if (!saved.includes(url)) {
      saved.push(url);
      storageService.setLocal(config.storage.keys.RELAYS, saved);
      nostrService.connect(url);
      input2.value = '';
      this.render();
      toast(t('profile.relayAdded'));
    }
  }
}

export default ProfilePage;
