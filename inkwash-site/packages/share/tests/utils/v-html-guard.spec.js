import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

import { describe, expect, it } from 'vitest';

const packagesDir = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../../..');

function collectVueFiles(dir) {
  const files = [];
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    if (entry.name === 'node_modules' || entry.name === 'dist') continue;
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) {
      files.push(...collectVueFiles(full));
    } else if (entry.name.endsWith('.vue')) {
      files.push(full);
    }
  }
  return files;
}

const vueFiles = ['web', 'admin', 'share'].flatMap((pkg) => {
  const src = path.join(packagesDir, pkg, 'src');
  return fs.existsSync(src) ? collectVueFiles(src) : [];
});

// Adding a v-html consumer must be a deliberate, reviewed change: update this
// list and make the new binding go through renderMarkdown (no TypeScript build
// step exists to catch unsafe HTML bindings for us).
const ALLOWED_V_HTML_FILES = ['web/src/views/ArticleDetail.vue', 'admin/src/components/MarkdownPreview.vue'];

const vHtmlFiles = vueFiles.filter((file) => /v-html\s*=/.test(fs.readFileSync(file, 'utf8')));

describe('v-html sanitisation guard', () => {
  it('only the known Markdown consumers use v-html', () => {
    const withVHtml = vHtmlFiles
      .map((file) => path.relative(packagesDir, file).split(path.sep).join('/'))
      .sort();

    expect(withVHtml).toEqual([...ALLOWED_V_HTML_FILES].sort());
  });

  it.each(vHtmlFiles)('v-html binding in %s is produced by renderMarkdown', (file) => {
    const source = fs.readFileSync(file, 'utf8');

    expect(source).toMatch(/import\s*\{[^}]*\brenderMarkdown\b[^}]*\}\s*from\s*['"]@inkwash\/share['"]/s);

    const bindings = [...source.matchAll(/v-html\s*=\s*"([^"]+)"/g)].map((match) => match[1].trim());
    expect(bindings.length).toBeGreaterThan(0);

    for (const binding of bindings) {
      // Inline call: v-html="renderMarkdown(article.content || '')"
      if (/\brenderMarkdown\s*\(/.test(binding)) continue;
      // Or a named value computed from renderMarkdown in the same component.
      expect(binding).toMatch(/^[A-Za-z_$][\w$]*$/);
      const declaration = new RegExp(
        `(?:const|let|var)\\s+${binding}\\s*=\\s*(?:computed\\s*\\(\\s*\\([^)]*\\)\\s*=>\\s*)?renderMarkdown\\s*\\(`,
      );
      expect(source).toMatch(declaration);
    }
  });

  it('the shared entry sanitises rendered Markdown before it can reach a template', () => {
    const source = fs.readFileSync(path.join(packagesDir, 'share/src/utils/markdown.js'), 'utf8');

    expect(source).toMatch(/export function sanitizeMarkdownHtml/);
    expect(source).toMatch(/DOMPurify\.sanitize\s*\(/);
    expect(source).toMatch(/sanitizeMarkdownHtml\s*\(\s*md\.render\s*\(/);
  });
});
