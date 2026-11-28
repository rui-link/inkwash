import { describe, expect, it } from 'vitest';

import { sanitizeRedirect } from '../../src/login/redirect.js';

const ORIGIN = 'https://inkwash.example';

describe('sanitizeRedirect', () => {
  it('falls back to / for absolute foreign URLs', () => {
    expect(sanitizeRedirect('https://evil.example/steal', ORIGIN)).toBe('/');
  });

  it('falls back to / for scheme-relative URLs', () => {
    expect(sanitizeRedirect('//evil.example/steal', ORIGIN)).toBe('/');
  });

  it('falls back to / for same-host foreign origins', () => {
    expect(sanitizeRedirect('https://inkwash.example.evil/steal', ORIGIN)).toBe('/');
  });

  it('falls back to / for non-http schemes', () => {
    expect(sanitizeRedirect('javascript:alert(1)', ORIGIN)).toBe('/');
  });

  it('falls back to / for empty or non-string input', () => {
    expect(sanitizeRedirect(undefined, ORIGIN)).toBe('/');
    expect(sanitizeRedirect('', ORIGIN)).toBe('/');
    expect(sanitizeRedirect(42, ORIGIN)).toBe('/');
  });

  it('falls back to / when URL parsing throws', () => {
    expect(sanitizeRedirect('http://[', ORIGIN)).toBe('/');
  });

  it('returns pathname + search + hash for same-origin URLs', () => {
    expect(sanitizeRedirect('/articles/1?page=2#comments', ORIGIN)).toBe('/articles/1?page=2#comments');
    expect(sanitizeRedirect('https://inkwash.example/articles/1?page=2#comments', ORIGIN)).toBe(
      '/articles/1?page=2#comments',
    );
  });
});
