import test from 'node:test';
import assert from 'node:assert/strict';
import { parseInlineTokens, parseMarkdownBlocks } from '../js/utils/markdown.js';

test('parseInlineTokens parses bold, italic, code, and links', () => {
    const tokens = parseInlineTokens('Spent **1,200 sats** on *coffee* with `lnbc1` via [link](https://example.com)');
    assert.deepEqual(tokens, [
        { type: 'text', text: 'Spent ' },
        { type: 'bold', text: '1,200 sats' },
        { type: 'text', text: ' on ' },
        { type: 'italic', text: 'coffee' },
        { type: 'text', text: ' with ' },
        { type: 'code', text: 'lnbc1' },
        { type: 'text', text: ' via ' },
        { type: 'link', label: 'link', href: 'https://example.com' },
    ]);
});

test('parseMarkdownBlocks parses headings, lists, quotes, and streaming code fences', () => {
    const md = [
        '## Monthly Summary',
        '',
        '- Food: **45,000 LAK**',
        '- Coffee: **15,000 LAK**',
        '',
        '> Zero-retention note',
        '',
        '```json',
        '{"ok": true}',
    ].join('\n');

    const blocks = parseMarkdownBlocks(md);
    assert.deepEqual(blocks, [
        { type: 'heading', level: 2, text: 'Monthly Summary' },
        { type: 'ul', items: ['Food: **45,000 LAK**', 'Coffee: **15,000 LAK**'] },
        { type: 'quote', lines: ['Zero-retention note'] },
        { type: 'code', lang: 'json', code: '{"ok": true}' },
    ]);
});
