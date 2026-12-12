/**
 * Local Banner - single compact "local mode / connect" prompt.
 *
 * Shared by Home and Journal so the onboarding message appears once per
 * screen instead of stacking a notice card and a connect card.
 *
 * @module components/local-banner
 */

import { t } from '../core/i18n.js';
import { Icons } from '../utils/icons.js';
import van from '../vendor/van.js';

const { b, button, div, span } = van.tags;

/**
 * @param {Object} [options]
 * @param {boolean} [options.dismissible] - show the dismiss action
 * @returns {Node}
 */
export function localBanner({ dismissible = false } = {}) {
  return div(
    { class: 'card local-banner' },
    span({ class: 'lb-ic ic', innerHTML: Icons.plug }),
    div(
      { class: 'lb-copy' },
      b(t('dashboard.localModeTitle')),
      span(t('dashboard.localModeBody'))
    ),
    div(
      { class: 'lb-actions' },
      button(
        { type: 'button', class: 'btn btn-secondary btn-sm', 'data-action': 'connect' },
        t('dashboard.connectButton')
      ),
      dismissible
        ? button(
            {
              type: 'button',
              class: 'lb-dismiss',
              'data-action': 'dismiss-local',
              'aria-label': t('common.dismiss'),
              title: t('common.dismiss'),
              innerHTML: Icons.x,
            }
          )
        : null
    )
  );
}

export default localBanner;
