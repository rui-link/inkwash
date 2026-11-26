import DOMPurify from 'dompurify';
/*
 * This file is part of Inkwash.
 * Copyright (C) 2026 ruilink team.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
import MarkdownIt from 'markdown-it';

export const md = new MarkdownIt({ breaks: true, html: true });

/**
 * The single sanitisation boundary for every HTML string that reaches a
 * `v-html` binding. Author markup may contain <audio>/<video> with controls;
 * everything else is left to DOMPurify's default allowlist. Adding tags or
 * attributes here is the only supported way to widen the surface, and the
 * `v-html` guard test fails if a component bypasses this entry point.
 *
 * @param {string} html rendered Markdown (or author-supplied HTML)
 * @returns {string} HTML safe to bind with v-html
 */
export function sanitizeMarkdownHtml(html) {
  return DOMPurify.sanitize(html, {
    ADD_TAGS: ['audio', 'video', 'source'],
    ADD_ATTR: ['controls', 'playsinline'],
  });
}

const CACHE_LIMIT = 30;
const cache = new Map();

/**
 * Renders untrusted article/editor Markdown into HTML that is safe for v-html.
 * All consumers must use this function rather than markdown-it directly.
 */
export function renderMarkdown(content) {
  if (!content) return '';
  if (cache.has(content)) {
    const html = cache.get(content);
    cache.delete(content);
    cache.set(content, html);
    return html;
  }
  const html = sanitizeMarkdownHtml(md.render(content));
  if (cache.size >= CACHE_LIMIT) {
    cache.delete(cache.keys().next().value);
  }
  cache.set(content, html);
  return html;
}
