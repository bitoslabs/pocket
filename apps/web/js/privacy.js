/**
 * Standalone Privacy Policy Page (privacy.html)
 *
 * Uses VanJS, PocketZap's i18n engine (lo/th/en), and theme tokens so the
 * Privacy Policy matches the main app and download landing page.
 *
 * @module privacy
 */

import van from './vendor/van.js';
import { config } from './config.js';
import { initI18n, getLanguage, setLanguage, t } from './core/i18n.js';
import { Icons } from './utils/icons.js';

const {
  a,
  article,
  button,
  div,
  em,
  footer,
  h1,
  h2,
  header,
  img,
  main,
  nav,
  option,
  p,
  section,
  select,
  span,
} = van.tags;

const SECTIONS = [
  ['privacy.s1Title', 'privacy.s1Body'],
  ['privacy.s2Title', 'privacy.s2Body'],
  ['privacy.s3Title', 'privacy.s3Body'],
  ['privacy.s4Title', 'privacy.s4Body'],
  ['privacy.s5Title', 'privacy.s5Body'],
  ['privacy.s6Title', 'privacy.s6Body'],
  ['privacy.s7Title', 'privacy.s7Body'],
];

function icon(name) {
  return span({ class: 'ic', innerHTML: Icons[name] || Icons.lock });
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

function render(root) {
  document.title = `${t('privacy.pageTitle')} — ${config.app.name}`;
  const lang = getLanguage();
  const isLight = getTheme() === 'light';
  const rerender = () => render(root);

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
          { class: 'lp-nav-links', 'aria-label': 'Legal navigation' },
          a({ href: 'download.html' }, t('about.downloadPage')),
          a({ href: './' }, t('downloads.openWebApp'))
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
      article(
        { class: 'lp-doc' },
        div(
          { class: 'lp-doc-head' },
          span({ class: 'lp-pill lp-pill-accent' }, icon('lock'), t('privacy.badge')),
          h1(t('privacy.title')),
          p({ class: 'lp-doc-updated' }, t('privacy.updated')),
          p({ class: 'lp-doc-intro' }, t('privacy.intro'))
        ),
        SECTIONS.map(([titleKey, bodyKey]) =>
          section(
            { class: 'lp-doc-section' },
            h2(t(titleKey)),
            p(t(bodyKey))
          )
        )
      ),
      footer(
        { class: 'lp-footer' },
        span(t('downloads.footerNote')),
        div(
          { class: 'lp-footer-links' },
          a({ href: './' }, t('downloads.openWebApp')),
          a({ href: 'download.html' }, t('about.downloadPage')),
          a({ href: config.app.homepage, target: '_blank', rel: 'noopener noreferrer' }, 'bitos.space'),
          a({ href: config.app.repository, target: '_blank', rel: 'noopener noreferrer' }, 'GitHub')
        )
      )
    )
  );

  root.replaceChildren(tree);
}

initI18n();
const root = document.getElementById('privacy-root');
if (root) render(root);
