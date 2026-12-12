/**
 * AI Top-up Modal — Lightning credit packs.
 *
 * Flow: pick a pack -> create a BOLT11 invoice -> render QR -> follow the
 * order status stream -> refresh the balance when paid.
 *
 * @module components/topup-modal
 */

import { modal } from './modal.js';
import { aiService } from '../services/ai-service.js';
import { t } from '../core/i18n.js';
import { fmtFull, toast } from '../utils/ui.js';
import van from '../vendor/van.js';

const { a, button, code, div, h3, img, p, span } = van.tags;

function makeQr(text) {
    try {
        if (typeof window.qrcode !== 'function') return '';
        const qr = window.qrcode(0, 'M');
        qr.addData(text);
        qr.make();
        return qr.createDataURL(4, 4);
    } catch (err) {
        console.warn('[Topup] QR generation failed:', err);
        return '';
    }
}

function shortInvoice(invoice) {
    const text = String(invoice || '');
    return text.length > 42 ? `${text.slice(0, 24)}…${text.slice(-14)}` : text;
}

/**
 * @param {Object} [options]
 * @param {Function} [options.onPaid] - Called with the updated balance payload
 */
export async function openTopupModal({ onPaid = null } = {}) {
    let controller = null;
    let closed = false;
    let cachedPacks = null;
    let cachedGifts = [];
    let currentBalance = null;
    let detachVisibility = null;

    const body = div({ class: 'ai-topup' });
    const title = van.state(t('ai.topupTitle'));

    const cleanup = () => {
        closed = true;
        detachVisibility?.();
        detachVisibility = null;
        controller?.abort();
        controller = null;
    };

    const renderLoading = () => {
        body.replaceChildren(p({ class: 'muted-p' }, t('ai.loadingPacks')));
    };

    const renderError = (message) => {
        body.replaceChildren(
            p({ class: 'muted-p' }, message),
            button(
                { class: 'btn btn-primary btn-block', onclick: () => loadPacks() },
                t('common.retry')
            )
        );
    };

    const renderInvoice = ({ order, invoice }) => {
        const qr = makeQr(String(invoice || '').toUpperCase());
        const status = van.state(order.status || 'pending');

        const statusEl = p({ class: 'ai-topup-status is-pending' }, t('ai.statusPending'));
        const copy = async () => {
            try {
                await navigator.clipboard.writeText(invoice);
                toast(t('common.copied'));
            } catch {
                toast(t('common.copyFailed'), 'error');
            }
        };

        const backToPacks = () => {
            detachVisibility?.();
            detachVisibility = null;
            controller?.abort();
            controller = null;
            if (cachedPacks) {
                renderPacks({ packs: cachedPacks });
            } else {
                loadPacks();
            }
        };

        let checking = false;
        const recheckOrder = async () => {
            if (closed || checking || status.val === 'paid') return;
            checking = true;
            recheckBtn.disabled = true;
            try {
                const res = await aiService.getOrder(order.id);
                const next = res?.order?.status || 'pending';
                await finish(next);
                if (next === 'pending') {
                    await aiService.refreshBalance().catch(() => null);
                }
            } catch (err) {
                console.warn('[Topup] Order recheck failed:', err);
            } finally {
                checking = false;
                recheckBtn.disabled = false;
            }
        };

        const recheckBtn = button(
            { class: 'btn btn-secondary btn-block', onclick: recheckOrder },
            t('common.refresh')
        );

        const finish = async (next) => {
            if (closed) return;
            status.val = next;
            statusEl.className = `ai-topup-status ${
                next === 'paid' ? 'is-paid' : next === 'expired' || next === 'failed' ? 'is-error' : 'is-pending'
            }`;
            statusEl.textContent =
                next === 'paid'
                    ? t('ai.statusPaid')
                    : next === 'expired'
                    ? t('ai.statusExpired')
                    : next === 'failed'
                    ? t('ai.statusFailed')
                    : t('ai.statusPending');
            if (next !== 'paid') return;

            detachVisibility?.();
            detachVisibility = null;
            try {
                const balance = await aiService.refreshBalance();
                currentBalance = balance?.balanceUnits ?? currentBalance;
                onPaid?.(balance);
                toast(t('ai.topupPaid'));
            } catch (err) {
                console.warn('[Topup] Balance refresh failed:', err);
            }
        };

        body.replaceChildren(
            div(
                { class: 'ai-topup-pack' },
                span(t('ai.packChosen')),
                h3(`${fmtFull(order.creditsToGrant)} ${t('ai.credits')}`)
            ),
            qr
                ? img({ class: 'ai-qr', src: qr, alt: t('ai.invoiceQr'), width: '220', height: '220' })
                : p({ class: 'muted-p' }, t('ai.qrFailed')),
            statusEl,
            div(
                { class: 'ai-invoice' },
                code({ class: 'ai-invoice-text' }, shortInvoice(invoice)),
                button({ class: 'btn btn-ghost btn-sm', onclick: copy }, t('common.copy'))
            ),
            a(
                { class: 'btn btn-primary btn-block', href: `lightning:${invoice}` },
                t('ai.openWallet')
            ),
            recheckBtn,
            button(
                { class: 'btn btn-ghost btn-block', onclick: backToPacks },
                t('common.back')
            ),
            p({ class: 'muted-p ai-note' }, t('ai.invoiceExpiry'))
        );

        finish(order.status || 'pending');
        if (order.status && order.status !== 'pending') return;

        const onVisibility = () => {
            if (document.visibilityState === 'visible') recheckOrder();
        };
        document.addEventListener('visibilitychange', onVisibility);
        detachVisibility = () => document.removeEventListener('visibilitychange', onVisibility);

        controller = new AbortController();
        aiService
            .streamOrder(order.id, {
                signal: controller.signal,
                onStatus: (next) => finish(next),
            })
            .then((next) => finish(next))
            .catch((err) => {
                if (err.name === 'AbortError') return;
                console.warn('[Topup] Order stream failed:', err);
                statusEl.textContent = t('ai.statusCheckLater');
            });
    };

    const startPack = async (pack) => {
        try {
            controller?.abort();
            body.replaceChildren(p({ class: 'muted-p' }, t('ai.creatingInvoice')));
            const data = await aiService.createLightningTopup({ packId: pack.id });
            renderInvoice({ order: data.order, invoice: data.invoice });
        } catch (err) {
            if (err.isPaymentRequired) {
                renderError(t('ai.topupRequired'));
            } else {
                renderError(err.message || t('ai.topupFailed'));
            }
        }
    };

    const claimGift = async (gift, buttonEl) => {
        if (!gift?.id || buttonEl.disabled) return;
        buttonEl.disabled = true;
        buttonEl.textContent = t('ai.giftClaiming');
        try {
            const result = await aiService.claimGift(gift.id);
            cachedGifts = cachedGifts.filter((item) => item.id !== gift.id);
            if (result?.balanceUnits !== undefined) currentBalance = result.balanceUnits;
            toast(result?.applied === false ? t('ai.giftAlreadyClaimed') : t('ai.giftClaimed'));
            if (cachedPacks) renderPacks({ packs: cachedPacks, gifts: cachedGifts });
            else loadPacks();
        } catch (err) {
            toast(err.message || t('ai.giftClaimFailed'), 'error');
            buttonEl.disabled = false;
            buttonEl.textContent = t('ai.giftClaim');
        }
    };

    const renderPacks = ({ packs, gifts = cachedGifts }) => {
        const giftNodes = gifts?.length
            ? [
                  p(
                      { class: 'muted-p', style: 'text-align:left;padding:0 0 6px' },
                      t('ai.giftTitle')
                  ),
                  ...gifts.map((gift) =>
                      div(
                          { class: 'ai-gift' },
                          div(
                              { class: 'ai-gift-main' },
                              h3(gift.title),
                              ...(gift.message ? [span(gift.message)] : []),
                              span(
                                  { class: 'ai-gift-credits' },
                                  t('ai.giftCredits', { n: fmtFull(gift.amountUnits) })
                              )
                          ),
                          button(
                              {
                                  class: 'btn btn-primary btn-sm',
                                  onclick: (event) => claimGift(gift, event.currentTarget),
                              },
                              t('ai.giftClaim')
                          )
                      )
                  ),
              ]
            : [];
        const balanceNodes =
            currentBalance !== null
                ? [
                      div(
                          { class: 'ai-topup-balance' },
                          span(t('ai.balanceUpdated', { n: fmtFull(currentBalance) }))
                      ),
                  ]
                : [];

        if (!packs?.length) {
            cachedPacks = null;
            body.replaceChildren(
                ...balanceNodes,
                ...giftNodes,
                p({ class: 'muted-p' }, t('ai.noPacks')),
                button(
                    { class: 'btn btn-primary btn-block', onclick: () => loadPacks() },
                    t('common.retry')
                )
            );
            return;
        }
        cachedPacks = packs;
        body.replaceChildren(
            ...balanceNodes,
            ...giftNodes,
            p({ class: 'muted-p', style: 'text-align:left;padding:0 0 6px' }, t('ai.topupBody')),
            ...packs.map((pack) =>
                button(
                    { class: 'ai-pack', onclick: () => startPack(pack) },
                    span(
                        { class: 'ai-pack-main' },
                        h3(pack.label),
                        span(t('ai.creditsAmount', { n: fmtFull(pack.credits) }))
                    ),
                    span({ class: 'ai-pack-price' }, `${fmtFull(pack.prices?.SAT)} ${t('common.sats')}`)
                )
            ),
            p({ class: 'muted-p ai-note' }, t('ai.zeroRetentionNote'))
        );
    };

    const loadPacks = async () => {
        renderLoading();
        try {
            const [data, balance, giftData] = await Promise.all([
                aiService.getPacks(),
                aiService.getBalance().catch(() => null),
                aiService.getGifts().catch(() => null),
            ]);
            if (balance?.balanceUnits !== undefined) {
                currentBalance = balance.balanceUnits;
            }
            cachedGifts = Array.isArray(giftData?.gifts) ? giftData.gifts : [];
            renderPacks({ ...data, gifts: cachedGifts });
        } catch (err) {
            if (err.isPaymentRequired) {
                renderError(t('ai.topupRequired'));
            } else {
                renderError(err.message || t('ai.packsFailed'));
            }
        }
    };

    modal.open({
        title: title.val,
        content: body,
        variant: 'form',
        onClose: cleanup,
    });

    loadPacks();
}

export default openTopupModal;
