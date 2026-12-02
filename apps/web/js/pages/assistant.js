/**
 * Assistant Page — private AI chat over local PocketZap data.
 *
 * The model only sees aggregates and short snippets returned by the local tool
 * executor. Transaction proposals stay drafts until the user confirms them.
 *
 * @module pages/assistant
 */

import { Component } from '../core/component.js';
import { store } from '../core/state.js';
import { t, getLanguage } from '../core/i18n.js';
import { authService } from '../services/auth-service.js';
import { aiService } from '../services/ai-service.js';
import { executeTool, buildContext, POCKETZAP_TOOL_NAMES } from '../services/ai-tools.js';
import { openTopupModal } from '../components/topup-modal.js';
import { openTxModal } from '../components/tx-modal.js';
import { Icons } from '../utils/icons.js';
import { toast } from '../utils/ui.js';
import van from '../vendor/van.js';

const { button, div, form, h3, p, span, textarea } = van.tags;

const SUGGESTIONS = [
    'ai.suggestBudget',
    'ai.suggestSpending',
    'ai.suggestZaps',
    'ai.suggestJournal',
];

const TOOL_LABELS = {
    get_monthly_budget_status: 'ai.toolBudget',
    get_spending_by_category: 'ai.toolSpending',
    get_zap_summary: 'ai.toolZaps',
    search_journal_notes: 'ai.toolJournal',
    propose_transaction: 'ai.toolProposal',
};

const MAX_TOOL_ROUNDS = 6;

export class AssistantPage extends Component {
    constructor(options) {
        super(options);
        this._thread = [];
        this._apiMessages = [];
        this._controller = null;
        this._busy = false;
        this._raf = null;
    }

    mounted() {
        this.watchStore('isAuthenticated', () => this.render());
    }

    beforeUnmount() {
        this._controller?.abort();
        if (this._raf) cancelAnimationFrame(this._raf);
    }

    afterRender() {
        this._scrollToEnd();
    }

    template() {
        const authenticated = store.get('isAuthenticated');
        const frag = document.createDocumentFragment();
        van.add(
            frag,
            div(
                { class: 'view-title' },
                t('ai.title'),
                ' ',
                span(
                    { class: 'priv-pill' },
                    span({ innerHTML: Icons.eyeOff }),
                    ` ${t('ai.private')}`
                )
            ),
            authenticated ? this._chatCard() : this._connectCard()
        );
        return frag;
    }

    _connectCard() {
        return div(
            { class: 'card' },
            div({ class: 'card-head' }, h3(t('ai.connectTitle'))),
            p(
                { class: 'muted-p', style: 'text-align:left;padding:0 0 12px' },
                t('ai.connectBody')
            ),
            button(
                { class: 'btn btn-primary btn-block', 'data-action': 'connect' },
                t('ai.connectButton')
            )
        );
    }

    _chatCard() {
        return div(
            { class: 'card ai-chat-card' },
            div(
                { class: 'ai-chat-head' },
                div(
                {},
                h3(t('ai.chatTitle')),
                span({ class: 'ai-chat-sub' }, t('ai.chatSub'))
                ),
                button(
                    { class: 'btn btn-ghost btn-sm', 'data-action': 'ai-topup' },
                    t('ai.topup')
                )
            ),
            div({ class: 'ai-thread', id: 'aiThread' }, this._threadNodes()),
            this._composer()
        );
    }

    _composer() {
        const inputEl = textarea({
            class: 'ai-input',
            id: 'aiInput',
            rows: '2',
            placeholder: t('ai.placeholder'),
            maxlength: '2000',
            disabled: this._busy,
        });

        const send = button(
            {
                class: 'btn btn-primary ai-send',
                type: this._busy ? 'button' : 'submit',
                'data-action': this._busy ? 'ai-stop' : 'ai-send',
                'aria-label': this._busy ? t('ai.stop') : t('ai.send'),
            },
            this._busy ? t('ai.stop') : t('ai.send')
        );

        return form(
            {
                class: 'ai-composer',
                onsubmit: (e) => {
                    e.preventDefault();
                    if (this._busy) return;
                    const text = inputEl.value.trim();
                    if (!text) return;
                    inputEl.value = '';
                    this._send(text);
                },
            },
            inputEl,
            send
        );
    }

    _threadNodes() {
        if (!this._thread.length) {
            return div(
                { class: 'ai-empty' },
                div({ class: 'ai-empty-ic', innerHTML: Icons.spark }),
                h3(t('ai.emptyTitle')),
                p(t('ai.emptyBody')),
                div(
                    { class: 'ai-suggestions' },
                    SUGGESTIONS.map((key) =>
                        button(
                            { class: 'ai-suggestion', 'data-action': 'ai-suggest', 'data-text': t(key) },
                            t(key)
                        )
                    )
                ),
                p({ class: 'muted-p ai-note' }, t('ai.zeroRetentionNote'))
            );
        }

        return this._thread.map((message, index) => this._messageNode(message, index));
    }

    _messageNode(message, index) {
        if (message.role === 'user') {
            return div({ class: 'ai-msg user' }, div({ class: 'ai-bubble' }, message.content));
        }
        if (message.role === 'tool') {
            return div(
                { class: 'ai-tool' },
                span({ class: 'ic', innerHTML: Icons.spark }),
                span(t(TOOL_LABELS[message.name] || 'ai.toolGeneric'))
            );
        }
        if (message.role === 'proposal') {
            return this._proposalNode(message, index);
        }
        return div(
            { class: 'ai-msg assistant' },
            div(
                { class: 'ai-bubble' },
                message.content ||
                    (message.streaming ? span({ class: 'ai-typing' }, t('ai.thinking')) : '')
            )
        );
    }

    _proposalNode(message, index) {
        const draft = message.draft || {};
        return div(
            { class: 'ai-proposal' },
            div(
                { class: 'ai-proposal-head' },
                span({ class: 'ic', innerHTML: Icons.bolt }),
                span(t('ai.proposalTitle'))
            ),
            div(
                { class: 'ai-proposal-body' },
                div({ class: 'ai-proposal-amount' }, `${draft.amount} ${draft.currency || 'SAT'}`),
                draft.category ? p(`${t('ai.category')}: ${draft.category}`) : null,
                draft.note ? p(draft.note) : null
            ),
            button(
                {
                    class: 'btn btn-primary btn-sm',
                    'data-action': 'ai-review',
                    'data-index': String(index),
                },
                t('ai.review')
            )
        );
    }

    _renderThread() {
        const thread = this.$('#aiThread');
        if (!thread) return;
        const nodes = this._threadNodes();
        thread.replaceChildren(...(Array.isArray(nodes) ? nodes : [nodes]));
        this._scrollToEnd();
    }

    _scrollToEnd() {
        const thread = this.$('#aiThread');
        if (thread) thread.scrollTop = thread.scrollHeight;
    }

    _updateStreaming(message) {
        if (this._raf) return;
        this._raf = requestAnimationFrame(() => {
            this._raf = null;
            this._renderThread();
        });
    }

    async _send(text) {
        if (this._busy) return;
        this._busy = true;
        this._controller = new AbortController();
        this._thread.push({ role: 'user', content: text });
        this._apiMessages.push({ role: 'user', content: text });
        this._renderThread();
        this.render();

        try {
            for (let round = 0; round < MAX_TOOL_ROUNDS; round += 1) {
                const assistant = { role: 'assistant', content: '', streaming: true };
                this._thread.push(assistant);
                this._renderThread();

                const result = await aiService.chat({
                    messages: this._apiMessages,
                    lang: getLanguage(),
                    context: buildContext(),
                    toolNames: POCKETZAP_TOOL_NAMES,
                    zeroRetention: true,
                    saveSession: false,
                    signal: this._controller.signal,
                    onDelta: (chunk) => {
                        assistant.content += chunk;
                        this._updateStreaming(assistant);
                    },
                });

                assistant.content = result.text || assistant.content;
                assistant.streaming = false;

                if (!result.toolCalls.length) {
                    this._apiMessages.push({ role: 'assistant', content: assistant.content });
                    break;
                }

                if (!assistant.content) {
                    const at = this._thread.indexOf(assistant);
                    if (at >= 0) this._thread.splice(at, 1);
                }

                this._apiMessages.push({
                    role: 'assistant',
                    content: result.text || '',
                    toolCalls: result.toolCalls,
                });

                for (const call of result.toolCalls) {
                    let toolResult;
                    try {
                        toolResult = executeTool(call.name, call.arguments);
                    } catch (err) {
                        toolResult = { error: err.message || 'Tool failed' };
                    }

                    this._apiMessages.push({
                        role: 'tool',
                        toolCallId: call.id,
                        name: call.name,
                        content: JSON.stringify(toolResult),
                    });
                    this._thread.push({ role: 'tool', name: call.name });

                    if (toolResult?.type === 'proposal' && toolResult.draft) {
                        this._thread.push({ role: 'proposal', draft: toolResult.draft });
                    }
                }
                this._renderThread();
            }
        } catch (err) {
            if (err.name === 'AbortError') {
                this._thread.push({ role: 'assistant', content: t('ai.stopped') });
            } else if (err.isPaymentRequired) {
                this._thread.push({ role: 'assistant', content: t('ai.paymentRequired') });
                openTopupModal({
                    onPaid: () => toast(t('ai.topupPaid')),
                });
            } else {
                this._thread.push({
                    role: 'assistant',
                    content: err.message || t('ai.failed'),
                });
                toast(err.message || t('ai.failed'), 'error');
            }
        } finally {
            this._busy = false;
            this._controller = null;
            this._renderThread();
            this.render();
        }
    }

    _reviewProposal(index) {
        const message = this._thread[index];
        if (!message?.draft) return;
        const draft = message.draft;
        openTxModal({
            dir: 'out',
            prefill: {
                amount: Number(draft.amount),
                currency: draft.currency,
                category: draft.category,
                note: draft.note,
                occurredAt: draft.occurredAt,
            },
        });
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
            } else if (action === 'ai-stop') {
                this._controller?.abort();
            } else if (action === 'ai-suggest') {
                const input = this.$('#aiInput');
                if (input) input.value = el.dataset.text || '';
                this._send(el.dataset.text || '');
            } else if (action === 'ai-topup') {
                openTopupModal();
            } else if (action === 'ai-review') {
                this._reviewProposal(Number(el.dataset.index));
            }
        });
    }
}

export default AssistantPage;
