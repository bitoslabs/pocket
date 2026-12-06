/**
 * Standalone Landing & Download Page (download.html)
 *
 * Uses VanJS, PocketZap's i18n engine (lo/th/en), theme tokens, and
 * release-service.js to render OS-aware download CTAs and live GitHub
 * Release links for Android APK, macOS, Windows, Linux, and Web PWA.
 *
 * @module landing
 */

import van from './vendor/van.js';
import { config } from './config.js';
import { initI18n, getLanguage, setLanguage, t } from './core/i18n.js';
import { detectPlatform, getLatestRelease } from './services/release-service.js';
import { buildDeviceShowcase } from './landing-preview.js';
import { Icons } from './utils/icons.js';

const {
  a,
  button,
  div,
  em,
  footer,
  h1,
  h2,
  h3,
  header,
  img,
  li,
  main,
  nav,
  option,
  p,
  section,
  select,
  span,
  ul,
} = van.tags;

const PLATFORM_SVGS = {
  android:
    '<svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M5 10v6a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2v-6H5z"/><path d="M6 10a6 6 0 0 1 12 0"/><path d="M8.5 5.2 7 3"/><path d="M15.5 5.2 17 3"/><circle cx="9.5" cy="7.5" r=".7" fill="currentColor"/><circle cx="14.5" cy="7.5" r=".7" fill="currentColor"/></svg>',
  macos:
    '<svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><rect x="3" y="4" width="18" height="12" rx="2"/><path d="M2 20h20"/><path d="M9 16v4"/><path d="M15 16v4"/></svg>',
  windows:
    '<svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><rect x="3" y="3" width="8" height="8" rx="1"/><rect x="13" y="3" width="8" height="8" rx="1"/><rect x="3" y="13" width="8" height="8" rx="1"/><rect x="13" y="13" width="8" height="8" rx="1"/></svg>',
  linux:
    '<svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><polyline points="4 17 10 11 4 5"/><line x1="12" y1="19" x2="20" y2="19"/></svg>',
  web:
    '<svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="9"/><path d="M3.6 9h16.8"/><path d="M3.6 15h16.8"/><path d="M12 3a14 14 0 0 1 0 18"/><path d="M12 3a14 14 0 0 0 0 18"/></svg>',
};

const OS_LABEL = {
  android: 'Android (APK)',
  macos: 'macOS',
  windows: 'Windows',
  linux: 'Linux',
};

function icon(name) {
  return span({ class: 'ic', innerHTML: Icons[name] || Icons.download });
}

function makeQrDataUrl(url) {
  try {
    if (typeof window.qrcode !== 'function' || !url) return '';
    const qr = window.qrcode(0, 'M');
    qr.addData(url);
    qr.make();
    return qr.createDataURL(4, 3);
  } catch {
    return '';
  }
}

function getTheme() {
  return document.documentElement.getAttribute('data-theme') === 'light' ? 'light' : 'dark';
}

function toggleTheme() {
  const next = getTheme() === 'light' ? 'dark' : 'light';
  document.documentElement.setAttribute('data-theme', next);
  try {
    localStorage.setItem('app_theme', JSON.stringify(next));
  } catch {
    // ignore storage errors
  }
  const meta = document.getElementById('themeColorMeta');
  if (meta) meta.setAttribute('content', next === 'light' ? '#F5F3FB' : '#0B0912');
}

function buildHeroCta(os, release) {
  const pInfo = release.platforms[os];
  if (pInfo) {
    return a(
      {
        class: 'lp-btn lp-btn-primary',
        href: pInfo.primary.url,
        target: '_blank',
        rel: 'noopener noreferrer',
      },
      icon('download'),
      t('downloads.downloadFor', { os: OS_LABEL[os] || os })
    );
  }
  return a(
    { class: 'lp-btn lp-btn-primary', href: './' },
    icon('zap'),
    t('downloads.openWebApp')
  );
}

function buildPlatformCard(id, titleKey, subKey, ctaKey, altKey, os, release, state, onRerender) {
  const info = release.platforms[id];
  const isRec = os === id;
  const showQrToggle = id === 'android' && os !== 'android';
  const qrImgSrc = showQrToggle && state.showAndroidQr ? makeQrDataUrl(info.primary.url) : '';

  return div(
    { class: `lp-card ${isRec ? 'is-recommended' : ''}` },
    div(
      { class: 'lp-card-top' },
      div(
        { class: 'lp-card-title-wrap' },
        span({ class: 'lp-os-icon', innerHTML: PLATFORM_SVGS[id] }),
        div(h3(t(titleKey)), p({ class: 'lp-card-sub' }, t(subKey)))
      ),
      isRec ? span({ class: 'lp-rec-tag' }, t('downloads.recommended')) : null
    ),
    div(
      { class: 'lp-card-actions' },
      a(
        {
          class: `lp-btn lp-btn-sm ${isRec ? 'lp-btn-primary' : 'lp-btn-secondary'}`,
          href: info.primary.url,
          target: '_blank',
          rel: 'noopener noreferrer',
        },
        icon('download'),
        t(ctaKey)
      ),
      info.secondary && altKey
        ? a(
            {
              class: 'lp-btn lp-btn-sm lp-btn-secondary',
              href: info.secondary.url,
              target: '_blank',
              rel: 'noopener noreferrer',
            },
            t(altKey)
          )
        : null,
      showQrToggle
        ? button(
            {
              type: 'button',
              class: 'lp-btn lp-btn-sm lp-btn-secondary',
              onclick: () => {
                state.showAndroidQr = !state.showAndroidQr;
                onRerender();
              },
            },
            state.showAndroidQr ? t('downloads.qrHide') : t('downloads.qrButton')
          )
        : null,
      info.primary.size ? span({ class: 'lp-size' }, info.primary.size) : null
    ),
    qrImgSrc
      ? div(
          { class: 'lp-qr-box' },
          img({ src: qrImgSrc, alt: 'Android APK QR Code', width: 128, height: 128 }),
          div(
            { class: 'lp-qr-meta' },
            p(t('downloads.qrCaption')),
            span({ class: 'lp-size' }, release.tag)
          )
        )
      : null
  );
}

function render(root, release, os, state) {
  document.title = `${t('downloads.pageTitle')} — ${config.app.name}`;
  const lang = getLanguage();
  const isLight = getTheme() === 'light';
  const rerender = () => render(root, release, os, state);

  const langPicker = select(
    {
      class: 'lp-lang-select',
      'aria-label': 'Language',
      value: lang,
      onchange: (e) => {
        setLanguage(e.target.value);
        rerender();
      },
    },
    option({ value: 'lo', selected: lang === 'lo' }, 'LAO'),
    option({ value: 'th', selected: lang === 'th' }, 'TH'),
    option({ value: 'en', selected: lang === 'en' }, 'EN')
  );

  const themeBtn = button(
    {
      class: 'lp-icon-btn',
      type: 'button',
      'aria-label': 'Toggle theme',
      onclick: () => {
        toggleTheme();
        rerender();
      },
    },
    icon(isLight ? 'Moon' : 'Sun')
  );

  const tree = div(
    div({ class: 'lp-glow', 'aria-hidden': 'true' }),
    header(
      { class: 'lp-nav' },
      div(
        { class: 'lp-nav-inner' },
        a(
          { class: 'lp-brand', href: './' },
          span({ class: 'lp-brand-mark' }, img({ src: 'assets/icons/logo.svg', alt: '' })),
          span('Pocket', em('Zap'))
        ),
        nav(
          { class: 'lp-nav-links', 'aria-label': 'Landing navigation' },
          a({ href: '#platforms' }, t('downloads.navPlatforms')),
          a({ href: '#features' }, t('downloads.navFeatures')),
          a({ href: '#install' }, t('downloads.navInstall'))
        ),
        div(
          { class: 'lp-nav-actions' },
          langPicker,
          themeBtn,
          a({ class: 'lp-btn lp-btn-primary lp-btn-sm', href: './' }, t('downloads.openWebApp'))
        )
      )
    ),
    main(
      { class: 'lp-wrap' },
      section(
        { class: 'lp-hero' },
        div(
          { class: 'lp-pill-row' },
          span({ class: 'lp-pill' }, t('downloads.heroBadge')),
          span({ class: 'lp-pill lp-pill-accent' }, `${t('downloads.latestRelease')} ${release.tag}`)
        ),
        h1(t('downloads.heroTitle')),
        p({ class: 'lp-hero-sub' }, t('downloads.heroSub')),
        div(
          { class: 'lp-hero-cta' },
          buildHeroCta(os, release),
          release.platforms[os]
            ? a({ class: 'lp-btn lp-btn-secondary', href: './' }, icon('globe'), t('downloads.openWebApp'))
            : a(
                {
                  class: 'lp-btn lp-btn-secondary',
                  href: '#platforms',
                },
                icon('download'),
                t('downloads.navPlatforms')
              )
        ),
        div(
          { class: 'lp-hero-meta' },
          release.checksums
            ? a(
                { href: release.checksums.url, target: '_blank', rel: 'noopener noreferrer' },
                t('downloads.checksums')
              )
            : null,
          a(
            { href: release.allReleasesUrl, target: '_blank', rel: 'noopener noreferrer' },
            t('downloads.allReleases')
          ),
          a(
            { href: config.app.repository, target: '_blank', rel: 'noopener noreferrer' },
            'GitHub'
          )
        ),
        buildDeviceShowcase(state.previewTab, (tabId) => {
          state.previewTab = tabId;
          rerender();
        })
      ),
      section(
        { class: 'lp-section', id: 'platforms' },
        div(
          { class: 'lp-section-head' },
          h2(t('downloads.platformsTitle')),
          p(t('downloads.platformsSub'))
        ),
        div(
          { class: 'lp-platform-grid' },
          buildPlatformCard('android', 'downloads.androidTitle', 'downloads.androidSub', 'downloads.androidCta', null, os, release, state, rerender),
          buildPlatformCard('macos', 'downloads.macosTitle', 'downloads.macosSub', 'downloads.macosCta', 'downloads.macosAlt', os, release, state, rerender),
          buildPlatformCard('windows', 'downloads.windowsTitle', 'downloads.windowsSub', 'downloads.windowsCta', null, os, release, state, rerender),
          buildPlatformCard('linux', 'downloads.linuxTitle', 'downloads.linuxSub', 'downloads.linuxCta', 'downloads.linuxAlt', os, release, state, rerender)
        ),
        div(
          { class: 'lp-pwa-banner' },
          div(
            { class: 'lp-card-title-wrap' },
            span({ class: 'lp-os-icon', innerHTML: PLATFORM_SVGS.web }),
            div(h3(t('downloads.webTitle')), p({ class: 'lp-card-sub' }, t('downloads.webSub')))
          ),
          a({ class: 'lp-btn lp-btn-secondary lp-btn-sm', href: './' }, icon('zap'), t('downloads.webCta'))
        )
      ),
      section(
        { class: 'lp-section', id: 'features' },
        div({ class: 'lp-section-head' }, h2(t('downloads.featuresTitle'))),
        div(
          { class: 'lp-features-grid' },
          ...[
            ['lock', 'downloads.feat1Title', 'downloads.feat1Text'],
            ['bolt', 'downloads.feat2Title', 'downloads.feat2Text'],
            ['download', 'downloads.feat3Title', 'downloads.feat3Text'],
            ['code', 'downloads.feat4Title', 'downloads.feat4Text'],
          ].map(([ic, tk, tx]) =>
            div(
              { class: 'lp-feat' },
              span({ class: 'lp-feat-ic' }, icon(ic)),
              div(h3(t(tk)), p(t(tx)))
            )
          )
        )
      ),
      section(
        { class: 'lp-section', id: 'install' },
        div({ class: 'lp-section-head' }, h2(t('downloads.installTitle'))),
        ul(
          { class: 'lp-install-list' },
          li(t('downloads.installAndroid')),
          li(t('downloads.installMacos')),
          li(t('downloads.installWindows')),
          li(t('downloads.installLinux'))
        )
      ),
      footer(
        { class: 'lp-footer' },
        span(t('downloads.footerNote')),
        div(
          { class: 'lp-footer-links' },
          a({ href: './' }, t('downloads.openWebApp')),
          a({ href: 'privacy.html' }, t('about.privacyPolicy')),
          a({ href: config.app.homepage, target: '_blank', rel: 'noopener noreferrer' }, 'bitos.space'),
          a({ href: config.app.repository, target: '_blank', rel: 'noopener noreferrer' }, 'GitHub')
        )
      )
    )
  );

  root.replaceChildren(tree);
}

async function boot() {
  initI18n();
  const root = document.getElementById('landing-root');
  if (!root) return;
  const os = detectPlatform();
  const state = {
    previewTab: 'dashboard',
    showAndroidQr: os !== 'android',
  };
  const initial = await getLatestRelease();
  render(root, initial, os, state);
}

boot();
