/**
 * Assistant Page — private AI chat over local PocketZap data.
 *
 * The model only sees aggregates and short snippets returned by the local tool
 * executor. Transaction proposals stay drafts until the user confirms them.
 *
 * @module pages/assistant
 */

import { Component } from '../core/component.js';
import { router } from '../router.js';
import { store } from '../core/state.js';
import { t, getLanguage } from '../core/i18n.js';
import { authService } from '../services/auth-service.js';
import { aiService, buildUserContent } from '../services/ai-service.js';
import { executeTool, buildContext, POCKETZAP_TOOL_NAMES } from '../services/ai-tools.js';
import { openTopupModal } from '../components/topup-modal.js';
import { openTxModal } from '../components/tx-modal.js';
import { Icons, SolarIcons } from '../utils/icons.js';
import { renderMarkdownFragment } from '../utils/markdown.js';
import { toast } from '../utils/ui.js';
import van from '../vendor/van.js';

const { button, div, form, h3, img, input, p, span, textarea } = van.tags;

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
        this._draft = '';
        this._attachment = null;
        this._recognition = null;
        this._voiceBase = '';
        this._fileInput = null;
    }

    mounted() {
        document.body.classList.add('route-assistant');
        this.watchStore('isAuthenticated', () => this.render());
    }

    beforeUnmount() {
        document.body.classList.remove('route-assistant');
        this._controller?.abort();
        this._recognition?.abort();
        this._recognition = null;
        if (this._raf) cancelAnimationFrame(this._raf);
    }

    afterRender() {
        this._resizeInput();
        this._scrollToEnd();
    }

    template() {
        const authenticated = store.get('isAuthenticated');
        const frag = document.createDocumentFragment();
        van.add(
            frag,
            div(
                { class: 'view-title ai-view-title' },
                button({
                    class: 'ai-back-btn',
                    type: 'button',
                    'data-action': 'ai-back',
                    'aria-label': t('common.back'),
                    title: t('common.back'),
                    innerHTML: SolarIcons.arrowLeft,
                }),
                span(t('ai.title')),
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
            rows: '1',
            placeholder: t('ai.placeholder'),
            maxlength: '2000',
            disabled: this._busy,
        });
        inputEl.value = this._draft;
        inputEl.oninput = () => {
            this._draft = inputEl.value;
            this._resizeInput(inputEl);
            this._updateSendState();
        };
        inputEl.onkeydown = (e) => {
            if (e.key === 'Enter' && !e.shiftKey && !e.isComposing) {
                e.preventDefault();
                this._fileInput?.form?.requestSubmit();
            }
        };

        const canSend = Boolean(this._draft.trim() || this._attachment);
        const send = button(
            {
                class: `ai-send${this._busy ? ' is-stop' : ''}`,
                type: this._busy ? 'button' : 'submit',
                'data-action': this._busy ? 'ai-stop' : 'ai-send',
                'aria-label': this._busy ? t('ai.stop') : t('ai.send'),
                innerHTML: this._busy ? Icons.stop : Icons.send,
                disabled: this._busy ? false : !canSend,
            }
        );

        const speechAvailable =
            typeof window !== 'undefined' &&
            Boolean(window.SpeechRecognition || window.webkitSpeechRecognition);

        this._fileInput = input({
            type: 'file',
            accept: 'image/*',
            hidden: true,
            onchange: () => this._pickImage(this._fileInput),
        });

        this._cameraInput = input({
            type: 'file',
            accept: 'image/*',
            capture: 'environment',
            hidden: true,
            onchange: () => this._pickImage(this._cameraInput),
        });

        const preview = div(
            {
                class: 'ai-attachment',
                id: 'aiAttachment',
                hidden: !this._attachment,
            },
            this._attachment ? this._attachmentPreview() : null
        );

        return form(
            {
                class: 'ai-composer',
                onsubmit: (e) => {
                    e.preventDefault();
                    if (this._busy) return;
                    const text = inputEl.value.trim();
                    if (!text && !this._attachment) return;
                    this._stopVoice();
                    const attachment = this._attachment;
                    this._attachment = null;
                    this._draft = '';
                    inputEl.value = '';
                    this._resizeInput(inputEl);
                    this._send(text, attachment);
                },
            },
            div(
                { class: 'ai-composer-box' },
                preview,
                inputEl,
                div(
                    { class: 'ai-composer-tools' },
                    button(
                        {
                            class: 'ai-tool-btn',
                            type: 'button',
                            'data-action': 'ai-attach',
                            'aria-label': t('ai.attachImage'),
                            title: t('ai.attachImage'),
                            innerHTML: Icons.image,
                        }
                    ),
                    button(
                        {
                            class: 'ai-tool-btn',
                            type: 'button',
                            'data-action': 'ai-camera',
                            'aria-label': t('ai.takePhoto'),
                            title: t('ai.takePhoto'),
                            innerHTML: Icons.camera,
                        }
                    ),
                    speechAvailable
                        ? button(
                              {
                                  class: 'ai-tool-btn',
                                  type: 'button',
                                  'data-action': 'ai-voice',
                                  'aria-label': t('ai.voiceInput'),
                                  title: t('ai.voiceInput'),
                                  innerHTML: Icons.mic,
                              }
                          )
                        : null,
                    span({ class: 'ai-tools-spacer' }),
                    send
                )
            ),
            this._fileInput,
            this._cameraInput
        );
    }

    _attachmentPreview() {
        return [
            img({ src: this._attachment.dataUrl, alt: t('ai.attachedImage'), class: 'ai-attachment-thumb' }),
            span({ class: 'ai-attachment-name' }, this._attachment.name || t('ai.attachedImage')),
            button(
                {
                    class: 'ai-tool-btn ai-attachment-remove',
                    type: 'button',
                    'data-action': 'ai-remove-image',
                    'aria-label': t('ai.removeImage'),
                    title: t('ai.removeImage'),
                    innerHTML: Icons.x,
                }
            ),
        ];
    }

    _resizeInput(el = this.$('#aiInput')) {
        if (!el) return;
        el.style.height = 'auto';
        const max = 144;
        const next = Math.min(el.scrollHeight, max);
        el.style.height = `${Math.max(next, 24)}px`;
        el.style.overflowY = el.scrollHeight > max ? 'auto' : 'hidden';
    }

    _updateSendState() {
        const send = this.$('.ai-send');
        if (!send || this._busy) return;
        send.disabled = !(this._draft.trim() || this._attachment);
    }

    async _pickImage(inputEl = this._fileInput) {
        const file = inputEl?.files?.[0];
        if (!file) return;
        try {
            const dataUrl = await this._readImage(file);
            this._attachment = { dataUrl, name: file.name || 'receipt.jpg' };
            const preview = this.$('#aiAttachment');
            if (preview) {
                preview.replaceChildren(...this._attachmentPreview());
                preview.hidden = false;
            }
            this._updateSendState();
        } catch (err) {
            toast(err.message || t('ai.imageReadFailed'), 'error');
        } finally {
            if (inputEl) inputEl.value = '';
        }
    }

    async _readImage(file) {
        if (!file.type.startsWith('image/')) throw new Error(t('ai.imageReadFailed'));
        if (file.size > 8 * 1024 * 1024) throw new Error(t('ai.imageTooLarge'));
        const dataUrl = await new Promise((resolve, reject) => {
            const reader = new FileReader();
            reader.onload = () => resolve(String(reader.result || ''));
            reader.onerror = () => reject(new Error(t('ai.imageReadFailed')));
            reader.readAsDataURL(file);
        });
        const image = await new Promise((resolve, reject) => {
            const el = new Image();
            el.onload = () => resolve(el);
            el.onerror = () => reject(new Error(t('ai.imageReadFailed')));
            el.src = dataUrl;
        });
        const max = 1600;
        const scale = Math.min(1, max / Math.max(image.width, image.height));
        if (scale === 1 && dataUrl.length < 1_800_000) return dataUrl;
        const canvas = document.createElement('canvas');
        canvas.width = Math.max(1, Math.round(image.width * scale));
        canvas.height = Math.max(1, Math.round(image.height * scale));
        const ctx = canvas.getContext('2d');
        if (!ctx) return dataUrl;
        ctx.drawImage(image, 0, 0, canvas.width, canvas.height);
        return canvas.toDataURL('image/jpeg', 0.84);
    }

    _toggleVoice() {
        if (this._recognition) {
            this._stopVoice();
            return;
        }
        const Recognition = window.SpeechRecognition || window.webkitSpeechRecognition;
        if (!Recognition) {
            toast(t('ai.voiceUnavailable'), 'error');
            return;
        }
        const inputEl = this.$('#aiInput');
        this._voiceBase = (inputEl?.value || this._draft || '').trim();
        const recognition = new Recognition();
        const lang = getLanguage();
        recognition.lang = lang === 'th' ? 'th-TH' : lang === 'lo' ? 'lo-LA' : navigator.language || 'en-US';
        recognition.interimResults = true;
        recognition.continuous = false;
        recognition.onresult = (event) => {
            let transcript = '';
            for (let i = 0; i < event.results.length; i += 1) {
                transcript += event.results[i][0].transcript;
            }
            const value = `${this._voiceBase}${this._voiceBase && transcript ? ' ' : ''}${transcript}`;
            this._draft = value;
            if (inputEl) {
                inputEl.value = value;
                this._resizeInput(inputEl);
            }
            this._updateSendState();
        };
        recognition.onerror = (event) => {
            if (event.error !== 'aborted' && event.error !== 'no-speech') {
                toast(t('ai.voiceUnavailable'), 'error');
            }
        };
        recognition.onend = () => {
            this._recognition = null;
            const btn = this.$('[data-action="ai-voice"]');
            btn?.classList.remove('listening');
            btn?.setAttribute('aria-label', t('ai.voiceInput'));
        };
        this._recognition = recognition;
        const btn = this.$('[data-action="ai-voice"]');
        btn?.classList.add('listening');
        btn?.setAttribute('aria-label', t('ai.stopVoice'));
        try {
            recognition.start();
        } catch {
            this._stopVoice();
            toast(t('ai.voiceUnavailable'), 'error');
        }
    }

    _stopVoice() {
        const recognition = this._recognition;
        this._recognition = null;
        recognition?.abort();
        const btn = this.$('[data-action="ai-voice"]');
        btn?.classList.remove('listening');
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
            return div(
                { class: 'ai-msg user' },
                div(
                    { class: 'ai-bubble' },
                    message.image ? img({ class: 'ai-bubble-image', src: message.image, alt: t('ai.attachedImage') }) : null,
                    message.content
                )
            );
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
        const bubble = div({ class: 'ai-bubble ai-md' });
        this._fillAssistantBubble(bubble, message);
        message._bubble = bubble;
        return div({ class: 'ai-msg assistant' }, bubble);
    }

    _fillAssistantBubble(bubble, message) {
        if (!message.content && message.streaming) {
            bubble.replaceChildren(span({ class: 'ai-typing' }, t('ai.thinking')));
            return;
        }
        const frag = renderMarkdownFragment(message.content || '');
        if (message.streaming) {
            frag.appendChild(span({ class: 'ai-stream-cursor', 'aria-hidden': 'true' }));
        }
        bubble.replaceChildren(frag);
    }

    _proposalNode(message, index) {
        const draft = message.draft || {};
        const saved = Boolean(message.saved);
        return div(
            { class: saved ? 'ai-proposal is-saved' : 'ai-proposal' },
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
            saved
                ? div({ class: 'ai-proposal-saved' }, `✓ ${t('tx.saved')}`)
                : button(
                    {
                        class: 'btn btn-primary btn-sm',
                        'data-action': 'ai-review',
                        'data-index': String(index),
                    },
                    t('ai.review')
                )
        );
    }

    _renderThread({ preserveScroll = false } = {}) {
        const thread = this.$('#aiThread');
        if (!thread) return;
        const prevTop = thread.scrollTop;
        const nodes = this._threadNodes();
        thread.replaceChildren(...(Array.isArray(nodes) ? nodes : [nodes]));
        if (preserveScroll) {
            thread.scrollTop = prevTop;
        } else {
            this._scrollToEnd();
        }
    }

    _isNearBottom(thread) {
        if (!thread) return true;
        return thread.scrollHeight - thread.scrollTop - thread.clientHeight < 96;
    }

    _scrollToEnd() {
        const thread = this.$('#aiThread');
        if (thread) thread.scrollTop = thread.scrollHeight;
    }

    _updateStreaming(message) {
        if (this._raf) return;
        this._raf = requestAnimationFrame(() => {
            this._raf = null;
            const thread = this.$('#aiThread');
            const stickToBottom = this._isNearBottom(thread);
            if (message?._bubble && message._bubble.isConnected) {
                this._fillAssistantBubble(message._bubble, message);
                if (stickToBottom) this._scrollToEnd();
            } else {
                this._renderThread();
            }
        });
    }

    async _send(text, attachment = null) {
        if (this._busy) return;
        const prompt = text.trim() || (attachment ? t('ai.imageOnlyPrompt') : '');
        if (!prompt && !attachment) return;
        this._busy = true;
        this._controller = new AbortController();
        this._thread.push({
            role: 'user',
            content: prompt,
            image: attachment?.dataUrl || null,
        });
        this._apiMessages.push({
            role: 'user',
            content: buildUserContent(prompt, attachment?.dataUrl || null),
        });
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
        if (!message?.draft || message.saved) return;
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
            onSaved: () => {
                message.saved = true;
                this._renderThread({ preserveScroll: true });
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

            if (action === 'ai-back') {
                if (window.history.length > 1) {
                    window.history.back();
                } else {
                    router.navigate('home');
                }
            } else if (action === 'ai-attach') {
                this._fileInput?.click();
            } else if (action === 'ai-camera') {
                this._cameraInput?.click();
            } else if (action === 'ai-voice') {
                this._toggleVoice();
            } else if (action === 'ai-remove-image') {
                this._attachment = null;
                this.render();
            } else if (action === 'connect') {
                const { loginModal } = await import('../components/login-modal.js');
                loginModal.show();
            } else if (action === 'ai-stop') {
                this._controller?.abort();
            } else if (action === 'ai-suggest') {
                const text = el.dataset.text || '';
                this._draft = '';
                this._send(text);
            } else if (action === 'ai-topup') {
                openTopupModal();
            } else if (action === 'ai-review') {
                this._reviewProposal(Number(el.dataset.index));
            }
        });
    }
}

export default AssistantPage;
