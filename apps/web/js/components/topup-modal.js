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

    const body = div({ class: 'ai-topup' });
    const title = van.state(t('ai.topupTitle'));

    const cleanup = () => {
        closed = true;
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
        const qr = makeQr(invoice);
        const status = van.state(order.status || 'pending');

        const statusEl = p({ class: 'ai-topup-status' }, t('ai.statusPending'));
        const copy = async () => {
            try {
                await navigator.clipboard.writeText(invoice);
                toast(t('common.copied'));
            } catch {
                toast(t('common.copyFailed'), 'error');
            }
        };

        const finish = async (next) => {
            if (closed) return;
            status.val = next;
            statusEl.textContent =
                next === 'paid'
                    ? t('ai.statusPaid')
                    : next === 'expired'
                    ? t('ai.statusExpired')
                    : next === 'failed'
                    ? t('ai.statusFailed')
                    : t('ai.statusPending');
            if (next !== 'paid') return;

            try {
                const balance = await aiService.refreshBalance();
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
            div(
                { class: 'ai-invoice' },
                code({ class: 'ai-invoice-text' }, shortInvoice(invoice)),
                button({ class: 'btn btn-ghost btn-sm', onclick: copy }, t('common.copy'))
            ),
            a(
                { class: 'btn btn-secondary btn-block', href: `lightning:${invoice}` },
                t('ai.openWallet')
            ),
            statusEl,
            p({ class: 'muted-p ai-note' }, t('ai.invoiceExpiry'))
        );

        finish(order.status || 'pending');
        if (order.status && order.status !== 'pending') return;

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

    const renderPacks = ({ packs }) => {
        if (!packs?.length) {
            renderError(t('ai.noPacks'));
            return;
        }
        body.replaceChildren(
            p({ class: 'muted-p', style: 'text-align:left;padding:0 0 10px' }, t('ai.topupBody')),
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
            const data = await aiService.getPacks();
            renderPacks(data);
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
