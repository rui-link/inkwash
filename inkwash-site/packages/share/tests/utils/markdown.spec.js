import { describe, expect, it } from 'vitest';

import { renderMarkdown, sanitizeMarkdownHtml } from '../../src/utils/markdown.js';

describe('renderMarkdown', () => {
  it('renders authored audio HTML as an audio element', () => {
    const html = renderMarkdown('<audio controls src="/uploads/a.mp3"></audio>');
    expect(html).toContain('<audio');
    expect(html).toContain('controls');
    expect(html).toContain('src="/uploads/a.mp3"');
  });

  it('renders authored video HTML as a video element', () => {
    const html = renderMarkdown('<video controls src="/uploads/v.mp4"></video>');
    expect(html).toContain('<video');
    expect(html).toContain('controls');
    expect(html).toContain('src="/uploads/v.mp4"');
  });

  it('strips script tags via DOMPurify', () => {
    const html = renderMarkdown('<script>alert(1)</script>');
    expect(html).not.toContain('<script');
    expect(html).not.toContain('alert(1)');
  });

  it('still renders markdown syntax', () => {
    const html = renderMarkdown('# Title\n\n**bold**');
    expect(html).toContain('<h1>Title</h1>');
    expect(html).toContain('<strong>bold</strong>');
  });

  // 注入形态在 DOMPurify + markdown-it 下必须要么被完全剥离，要么退化为纯文本
  it('strips javascript: hrefs incl. case-obfuscated variants', () => {
    for (const payload of [
      '<a href="javascript:alert(1)">x</a>',
      '<a href="JaVaScRiPt:alert(1)">x</a>',
      '<a href="javascript&#58;alert(1)">x</a>',
      '[click](javascript:alert(1))',
      '[click]( JAVASCRIPT:alert(1) )',
    ]) {
      const html = renderMarkdown(payload);
      // 不可信协议不许进入 href：markdown-it 会退化为纯文本
      expect(html.toLowerCase()).not.toMatch(/href\s*=\s*["']?\s*(ja)?vascript/i);
      // 直接内嵌的 <a> 载荷必须被 DOMPurify 整体剥离
      expect(html).not.toContain('<a href="javascript');
    }
  });

  it('strips inline event handlers incl. mixed case onerror', () => {
    for (const payload of [
      '<img src=x onerror=alert(1)>',
      '<img src=x OnErRoR=alert(1)>',
      '<div onload="alert(1)">x</div>',
    ]) {
      const html = renderMarkdown(payload);
      expect(html.toLowerCase()).not.toContain('onerror=');
      expect(html.toLowerCase()).not.toContain('onload=');
      expect(html).not.toContain('alert(1)');
    }
  });

  it('strips iframe/object/embed elements', () => {
    for (const payload of [
      '<iframe src="https://evil.example"></iframe>',
      '<object data="https://evil.example"></object>',
      '<embed src="https://evil.example">',
    ]) {
      const html = renderMarkdown(payload);
      expect(html.toLowerCase()).not.toContain('<iframe');
      expect(html.toLowerCase()).not.toContain('<object');
      expect(html.toLowerCase()).not.toContain('<embed');
    }
  });

  it('strips data: uri script payloads', () => {
    const html = renderMarkdown('<a href="data:text/html;base64,PHNjcmlwdD5hbGVydCgxKTwvc2NyaXB0Pg==">x</a>');
    expect(html.toLowerCase()).not.toContain('data:text/html');
  });
});

describe('sanitizeMarkdownHtml', () => {
  it('is the boundary used by renderMarkdown: same allowlist for raw HTML', () => {
    const payload = '<audio controls src="/uploads/a.mp3"></audio><script>alert(1)</script>';
    const sanitized = sanitizeMarkdownHtml(payload);
    const rendered = renderMarkdown(payload);

    expect(sanitized).toBe('<audio controls="" src="/uploads/a.mp3"></audio>');
    for (const html of [sanitized, rendered]) {
      expect(html).toContain('<audio');
      expect(html).toContain('controls');
      expect(html).not.toContain('<script');
      expect(html).not.toContain('alert(1)');
    }
  });

  it('does not let author HTML smuggle in event handlers or js: links', () => {
    const sanitized = sanitizeMarkdownHtml('<img src=x onerror=alert(1)><a href="JaVaScRiPt:alert(1)">x</a>');

    expect(sanitized.toLowerCase()).not.toContain('onerror');
    expect(sanitized.toLowerCase()).not.toMatch(/href\s*=\s*["']?\s*(ja)?vascript/i);
  });
});
