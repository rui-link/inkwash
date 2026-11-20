import { afterEach, describe, it, expect, vi, beforeEach } from 'vitest';

vi.mock('../../src/http/index.js', () => ({
  default: { get: vi.fn(), post: vi.fn() },
}));

import { createQrEventSource, refreshToken, getMe, qrLogin } from '../../src/api/auth.js';
import http from '../../src/http/index.js';

describe('auth API cookie contract', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('refreshToken posts without a body token when omitted (cookie session)', () => {
    refreshToken();
    expect(http.post).toHaveBeenCalledWith('/auth/token/refresh', {}, {});
  });

  it('refreshToken forwards the refresh token when explicitly provided', () => {
    refreshToken('rt');
    expect(http.post).toHaveBeenCalledWith('/auth/token/refresh', { refreshToken: 'rt' }, {});
  });

  it('refreshToken merges an axios config for probe/silent calls', () => {
    refreshToken(undefined, { __skipAuthRefresh: true });
    expect(http.post).toHaveBeenCalledWith('/auth/token/refresh', {}, { __skipAuthRefresh: true });
  });

  it('getMe calls GET /auth/me', () => {
    getMe();
    expect(http.get).toHaveBeenCalledWith('/auth/me', {});
  });

  it('getMe forwards an axios config for the bootstrap probe', () => {
    getMe({ __skipAuthRefresh: true });
    expect(http.get).toHaveBeenCalledWith('/auth/me', {
      __skipAuthRefresh: true,
    });
  });

  it('qrLogin posts the one-time ticket', () => {
    qrLogin('ticket1');
    expect(http.post).toHaveBeenCalledWith('/auth/qr/login', {
      ticket: 'ticket1',
    });
  });

  it('createQrEventSource sends no token in the URL and enables credentials', () => {
    const emitter = { addEventListener: vi.fn(), readyState: 0 };
    const EventSourceMock = vi.fn(function MockEventSource() {
      return emitter;
    });
    EventSourceMock.CLOSED = 2;
    vi.stubGlobal('EventSource', EventSourceMock);

    const result = createQrEventSource('qr-1', { onConfirmed: vi.fn() });

    expect(result).toBe(emitter);
    const [url, options] = EventSourceMock.mock.calls[0];
    expect(url).toBe('/api/auth/qr/sse?qrCodeId=qr-1');
    expect(url).not.toContain('sseToken');
    expect(options).toEqual({ withCredentials: true });
    expect(emitter.addEventListener).toHaveBeenCalledWith('qr', expect.any(Function));
  });
});
