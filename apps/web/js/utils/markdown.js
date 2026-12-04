/**
 * Lightweight, safe Markdown parser and DOM renderer for AI chat responses.
 * Builds DOM elements directly (no innerHTML) to stay XSS-safe during streaming.
 *
 * @module utils/markdown
 */

const INLINE_RE = /(`[^`\n]+`|\*\*[^*\n]+\*\*|__[^_\n]+__|\*[^*\n]+\*|_[^_\n]+_|\[[^\]\n]+\]\(https?:\/\/[^\s)]+\))/g;
const TABLE_DELIMITER_CELL_RE = /^:?-{3,}:?$/;

function splitTableRow(line) {
    let source = String(line ?? '').trim();
    if (source.startsWith('|')) source = source.slice(1);
    if (source.endsWith('|') && !source.endsWith('\\|')) source = source.slice(0, -1);

    const cells = [];
    let current = '';
    let inCode = false;
    let escaped = false;

    for (const ch of source) {
        if (escaped) {
            if (ch !== '|') current += '\\';
            current += ch;
            escaped = false;
            continue;
        }
        if (ch === '\\') {
            escaped = true;
            continue;
        }
        if (ch === '`') {
            inCode = !inCode;
            current += ch;
            continue;
        }
        if (ch === '|' && !inCode) {
            cells.push(current.trim().replace(/\\\|/g, '|'));
            current = '';
            continue;
        }
        current += ch;
    }
    cells.push(current.trim().replace(/\\\|/g, '|'));
    return cells;
}

function parseTableAt(lines, start) {
    if (start + 1 >= lines.length) return null;
    const headerLine = lines[start];
    if (!headerLine.includes('|')) return null;

    const headers = splitTableRow(headerLine);
    if (!headers.length || headers.every((cell) => cell === '')) return null;

    const delimiterCells = splitTableRow(lines[start + 1]);
    if (delimiterCells.length !== headers.length) return null;
    if (!delimiterCells.every((cell) => TABLE_DELIMITER_CELL_RE.test(cell))) return null;

    const align = delimiterCells.map((cell) => {
        const left = cell.startsWith(':');
        const right = cell.endsWith(':');
        if (left && right) return 'center';
        if (right) return 'right';
        return 'left';
    });

    const rows = [];
    let i = start + 2;
    while (i < lines.length) {
        const trimmed = lines[i].trim();
        if (!trimmed || !trimmed.includes('|')) break;
        const cells = splitTableRow(trimmed);
        const row = headers.map((_, idx) => cells[idx] ?? '');
        rows.push(row);
        i += 1;
    }

    return { block: { type: 'table', headers, align, rows }, next: i };
}

/**
 * Parse inline markdown tokens from a single line of text.
 * @param {string} text
 * @returns {Array<{type: string, text?: string, label?: string, href?: string}>}
 */
export function parseInlineTokens(text) {
    const source = String(text ?? '');
    if (!source) return [];
    const tokens = [];
    let last = 0;
    INLINE_RE.lastIndex = 0;
    let match;
    while ((match = INLINE_RE.exec(source)) !== null) {
        if (match.index > last) {
            tokens.push({ type: 'text', text: source.slice(last, match.index) });
        }
        const raw = match[0];
        if (raw.startsWith('`') && raw.endsWith('`')) {
            tokens.push({ type: 'code', text: raw.slice(1, -1) });
        } else if (
            (raw.startsWith('**') && raw.endsWith('**')) ||
            (raw.startsWith('__') && raw.endsWith('__'))
        ) {
            tokens.push({ type: 'bold', text: raw.slice(2, -2) });
        } else if (
            (raw.startsWith('*') && raw.endsWith('*')) ||
            (raw.startsWith('_') && raw.endsWith('_'))
        ) {
            tokens.push({ type: 'italic', text: raw.slice(1, -1) });
        } else if (raw.startsWith('[')) {
            const sep = raw.indexOf('](');
            if (sep > 0) {
                tokens.push({
                    type: 'link',
                    label: raw.slice(1, sep),
                    href: raw.slice(sep + 2, -1),
                });
            } else {
                tokens.push({ type: 'text', text: raw });
            }
        }
        last = match.index + raw.length;
    }
    if (last < source.length) {
        tokens.push({ type: 'text', text: source.slice(last) });
    }
    return tokens;
}

/**
 * Parse block-level markdown (headings, lists, code fences, blockquotes, hr, paragraphs).
 * Handles unclosed fenced code blocks gracefully while streaming.
 * @param {string} markdown
 * @returns {Array<Object>}
 */
export function parseMarkdownBlocks(markdown) {
    const lines = String(markdown ?? '').replace(/\r\n?/g, '\n').split('\n');
    const blocks = [];
    let i = 0;

    while (i < lines.length) {
        const line = lines[i];
        const trimmed = line.trim();

        if (!trimmed) {
            i += 1;
            continue;
        }

        if (trimmed.startsWith('```')) {
            const lang = trimmed.slice(3).trim();
            const codeLines = [];
            i += 1;
            while (i < lines.length && !lines[i].trim().startsWith('```')) {
                codeLines.push(lines[i]);
                i += 1;
            }
            if (i < lines.length && lines[i].trim().startsWith('```')) {
                i += 1;
            }
            blocks.push({ type: 'code', lang, code: codeLines.join('\n') });
            continue;
        }

        const table = parseTableAt(lines, i);
        if (table) {
            blocks.push(table.block);
            i = table.next;
            continue;
        }

        const headingMatch = /^(#{1,4})\s+(.+)$/.exec(trimmed);
        if (headingMatch) {
            blocks.push({
                type: 'heading',
                level: headingMatch[1].length,
                text: headingMatch[2].trim(),
            });
            i += 1;
            continue;
        }

        if (/^(-{3,}|\*{3,}|_{3,})$/.test(trimmed)) {
            blocks.push({ type: 'hr' });
            i += 1;
            continue;
        }

        if (trimmed.startsWith('>')) {
            const quoteLines = [];
            while (i < lines.length && lines[i].trim().startsWith('>')) {
                quoteLines.push(lines[i].trim().replace(/^>\s?/, ''));
                i += 1;
            }
            blocks.push({ type: 'quote', lines: quoteLines });
            continue;
        }

        if (/^[-*+]\s+/.test(trimmed)) {
            const items = [];
            while (i < lines.length && /^[-*+]\s+/.test(lines[i].trim())) {
                items.push(lines[i].trim().replace(/^[-*+]\s+/, ''));
                i += 1;
            }
            blocks.push({ type: 'ul', items });
            continue;
        }

        if (/^\d+[.)]\s+/.test(trimmed)) {
            const items = [];
            while (i < lines.length && /^\d+[.)]\s+/.test(lines[i].trim())) {
                items.push(lines[i].trim().replace(/^\d+[.)]\s+/, ''));
                i += 1;
            }
            blocks.push({ type: 'ol', items });
            continue;
        }

        const paraLines = [line];
        i += 1;
        while (i < lines.length) {
            const next = lines[i].trim();
            if (
                !next ||
                next.startsWith('```') ||
                /^(#{1,4})\s+/.test(next) ||
                /^(-{3,}|\*{3,}|_{3,})$/.test(next) ||
                next.startsWith('>') ||
                /^[-*+]\s+/.test(next) ||
                /^\d+[.)]\s+/.test(next) ||
                parseTableAt(lines, i) !== null
            ) {
                break;
            }
            paraLines.push(lines[i]);
            i += 1;
        }
        blocks.push({ type: 'paragraph', lines: paraLines });
    }

    return blocks;
}

function appendInline(parent, text) {
    for (const token of parseInlineTokens(text)) {
        if (token.type === 'text') {
            parent.appendChild(document.createTextNode(token.text));
        } else if (token.type === 'bold') {
            const el = document.createElement('strong');
            el.textContent = token.text;
            parent.appendChild(el);
        } else if (token.type === 'italic') {
            const el = document.createElement('em');
            el.textContent = token.text;
            parent.appendChild(el);
        } else if (token.type === 'code') {
            const el = document.createElement('code');
            el.className = 'ai-md-inline-code';
            el.textContent = token.text;
            parent.appendChild(el);
        } else if (token.type === 'link') {
            const el = document.createElement('a');
            el.className = 'ai-md-link';
            el.href = token.href;
            el.target = '_blank';
            el.rel = 'noopener noreferrer';
            el.textContent = token.label;
            parent.appendChild(el);
        }
    }
}

/**
 * Render markdown string into a DocumentFragment of safe DOM elements.
 * @param {string} markdown
 * @returns {DocumentFragment}
 */
export function renderMarkdownFragment(markdown) {
    const frag = document.createDocumentFragment();
    const blocks = parseMarkdownBlocks(markdown);

    for (const block of blocks) {
        if (block.type === 'heading') {
            const tag = block.level <= 2 ? 'h4' : 'h5';
            const el = document.createElement(tag);
            el.className = `ai-md-heading level-${block.level}`;
            appendInline(el, block.text);
            frag.appendChild(el);
        } else if (block.type === 'paragraph') {
            const el = document.createElement('p');
            el.className = 'ai-md-p';
            block.lines.forEach((line, idx) => {
                if (idx > 0) el.appendChild(document.createElement('br'));
                appendInline(el, line);
            });
            frag.appendChild(el);
        } else if (block.type === 'ul' || block.type === 'ol') {
            const list = document.createElement(block.type);
            list.className = 'ai-md-list';
            for (const itemText of block.items) {
                const li = document.createElement('li');
                appendInline(li, itemText);
                list.appendChild(li);
            }
            frag.appendChild(list);
        } else if (block.type === 'code') {
            const pre = document.createElement('pre');
            pre.className = 'ai-md-pre';
            const code = document.createElement('code');
            code.textContent = block.code;
            pre.appendChild(code);
            frag.appendChild(pre);
        } else if (block.type === 'quote') {
            const bq = document.createElement('blockquote');
            bq.className = 'ai-md-quote';
            block.lines.forEach((line, idx) => {
                if (idx > 0) bq.appendChild(document.createElement('br'));
                appendInline(bq, line);
            });
            frag.appendChild(bq);
        } else if (block.type === 'table') {
            const wrap = document.createElement('div');
            wrap.className = 'ai-md-table-wrap';
            const table = document.createElement('table');
            table.className = 'ai-md-table';

            const thead = document.createElement('thead');
            const headRow = document.createElement('tr');
            block.headers.forEach((cell, idx) => {
                const th = document.createElement('th');
                th.style.textAlign = block.align[idx] || 'left';
                appendInline(th, cell);
                headRow.appendChild(th);
            });
            thead.appendChild(headRow);
            table.appendChild(thead);

            const tbody = document.createElement('tbody');
            for (const row of block.rows) {
                const tr = document.createElement('tr');
                row.forEach((cell, idx) => {
                    const td = document.createElement('td');
                    td.style.textAlign = block.align[idx] || 'left';
                    appendInline(td, cell);
                    tr.appendChild(td);
                });
                tbody.appendChild(tr);
            }
            table.appendChild(tbody);
            wrap.appendChild(table);
            frag.appendChild(wrap);
        } else if (block.type === 'hr') {
            const hr = document.createElement('hr');
            hr.className = 'ai-md-hr';
            frag.appendChild(hr);
        }
    }

    return frag;
}
