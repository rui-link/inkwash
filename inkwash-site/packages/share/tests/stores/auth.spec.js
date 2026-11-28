import { createPinia, setActivePinia } from 'pinia';
import { describe, it, expect, beforeEach, afterEach, vi } from 'vitest';

import { getMe, getProfile, login, logout } from '../../src/api/auth.js';
import http from '../../src/http/index.js';
import { useAuthStore } from '../../src/stores/auth.js';

vi.mock('../../src/api/auth.js', () => ({
  login: vi.fn(),
  logout: vi.fn(),
  getMe: vi.fn(),
  getProfile: vi.fn(),
  getPermissions: vi.fn(),
}));

function unauthorizedError() {
  return Object.assign(new Error('unauthorized'), {
    response: { status: 401 },
  });
}

const cachedUser = { username: 'u', nickname: 'U' };
const originalAdapter = http.defaults.adapter;
let refreshCalls;

function response(config, status) {
  return { status, statusText: String(status), headers: {}, data: { status }, config, request: {} };
}

function httpError(config, status) {
  const error = new Error('Request failed with status code ' + status);
  error.response = response(config, status);
  error.config = config;
  error.isAxiosError = true;
  return error;
}

function seedCache() {
  localStorage.setItem(
    'inkwash-user-info',
    JSON.stringify({
      user: cachedUser,
      roles: ['ROLE_ADMIN'],
      perms: ['*:*:*'],
      syncedAt: Date.now(),
    }),
  );
}

describe('useAuthStore bootstrap', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
    localStorage.clear();
    vi.clearAllMocks();
    refreshCalls = [];
  });

  afterEach(() => {
    http.defaults.adapter = originalAdapter;
  });

  it('marks the session active and restores cached user info when /auth/me succeeds', async () => {
    seedCache();
    getMe.mockResolvedValue({ userId: 1, identity: 'admin' });

    const store = useAuthStore();
    const ok = await store.bootstrap();

    expect(ok).toBe(true);
    expect(store.isLoggedIn).toBe(true);
    expect(store.user).toEqual(cachedUser);
    expect(store.roles).toEqual(['ROLE_ADMIN']);
    expect(store.perms).toEqual(['*:*:*']);
  });

  it('clears the local session when /auth/me returns 401', async () => {
    seedCache();
    getMe.mockRejectedValue(unauthorizedError());

    const store = useAuthStore();
    const ok = await store.bootstrap();

    expect(ok).toBe(false);
    expect(store.isLoggedIn).toBe(false);
    expect(store.user).toBeNull();
    expect(localStorage.getItem('inkwash-user-info')).toBeNull();
  });

  it('does not require a token refresh when /auth/me 401s as a guest', async () => {
    getMe.mockRejectedValue(unauthorizedError());
    http.defaults.adapter = async (config) => {
      refreshCalls.push(config);
      throw httpError(config, 400);
    };

    const store = useAuthStore();
    const ok = await store.bootstrap();

    expect(ok).toBe(false);
    expect(store.isLoggedIn).toBe(false);
    expect(getMe).toHaveBeenCalledTimes(1);
    expect(getMe).toHaveBeenCalledWith({ __skipAuthRefresh: true });
    expect(refreshCalls).toHaveLength(1);
    expect(refreshCalls[0].__skipAuthRefresh).toBe(true);
  });

  it('silently restores the session when the refresh cookie is valid but the access token expired', async () => {
    seedCache();
    getMe.mockRejectedValueOnce(unauthorizedError()).mockResolvedValueOnce({ userId: 1, identity: 'admin' });
    http.defaults.adapter = async (config) => {
      refreshCalls.push(config);
      return response(config, 200);
    };

    const store = useAuthStore();
    const ok = await store.bootstrap();

    expect(ok).toBe(true);
    expect(store.isLoggedIn).toBe(true);
    expect(refreshCalls).toHaveLength(1);
    expect(getMe).toHaveBeenCalledTimes(2);
  });

  it('deduplicates concurrent bootstrap calls', async () => {
    let resolveMe;
    getMe.mockReturnValue(
      new Promise((r) => {
        resolveMe = r;
      }),
    );

    const store = useAuthStore();
    const [a, b] = [store.bootstrap(), store.bootstrap()];
    resolveMe({ userId: 1 });
    await Promise.all([a, b]);

    expect(getMe).toHaveBeenCalledTimes(1);
    expect(store.isLoggedIn).toBe(true);
  });

  it('isLoggedIn stays false while bootstrap is in flight so guards must await it before deciding (admin F5 race)', async () => {
    seedCache();
    let resolveMe;
    getMe.mockReturnValue(
      new Promise((r) => {
        resolveMe = r;
      }),
    );

    const store = useAuthStore();
    const boot = store.bootstrap();

    // A router guard evaluated at this instant (installed before the host
    // awaited bootstrap, e.g. admin main.js on page refresh) sees a stale
    // isLoggedIn=false and redirects to /login, bouncing a live session back
    // to the login page. The contract: hosts must await bootstrap() before
    // installing their guarded router.
    expect(store.isLoggedIn).toBe(false);

    resolveMe({ userId: 1, identity: 'admin' });
    await boot;

    expect(store.isLoggedIn).toBe(true);
  });

  it('routes the bootstrap silent refresh and the interceptor 401 refresh through one single-flight request', async () => {
    getMe.mockRejectedValueOnce(unauthorizedError()).mockResolvedValue({ userId: 1, identity: 'admin' });

    // One shared, slow refresh promise: both channels must await the SAME in-flight call,
    // because the backend rotates refresh tokens per jti and treats a second rotation of
    // the old jti as reuse -> revokes the whole family -> forced logout on every F5.
    let resolveRefresh;
    const refreshPromise = new Promise((resolve) => {
      resolveRefresh = resolve;
    });

    let userCalls = 0;
    http.defaults.adapter = async (config) => {
      if ((config.url || '').includes('/auth/token/refresh')) {
        refreshCalls.push(config);
        await refreshPromise;
        return response(config, 200);
      }
      const status = config.url.includes('/user') && ++userCalls === 1 ? 401 : 200;
      if (status >= 400) throw httpError(config, status);
      return response(config, status);
    };

    const store = useAuthStore();
    const boot = store.bootstrap();
    const req = http.get('/user');
    await new Promise((r) => setTimeout(r, 0));
    resolveRefresh({});
    const [ok, res] = await Promise.all([boot, req]);

    expect(ok).toBe(true);
    expect(res).toEqual({ status: 200 });
    expect(refreshCalls).toHaveLength(1);
  });
});

describe('useAuthStore login/logout/session events', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
    localStorage.clear();
    vi.clearAllMocks();
  });

  it('logins through the API then bootstraps the session', async () => {
    getMe.mockResolvedValue({ userId: 1, identity: 'admin' });
    login.mockResolvedValue({});

    const store = useAuthStore();
    await store.login({ identity: 'admin', plainPassword: 'x' });

    expect(login).toHaveBeenCalledTimes(1);
    expect(getMe).toHaveBeenCalledTimes(1);
    expect(store.isLoggedIn).toBe(true);
  });

  it('establishes a QR session with one bootstrap and no ticket exchange', async () => {
    getMe.mockResolvedValue({ userId: 1, identity: 'admin' });
    const store = useAuthStore();

    await store.establishSession({ kind: 'qr', credentials: { ticket: 'qr-ticket' } });

    expect(getMe).toHaveBeenCalledTimes(1);
    expect(getMe).toHaveBeenCalledWith({ __skipAuthRefresh: true });
    expect(getProfile).not.toHaveBeenCalled();
    expect(store.isLoggedIn).toBe(true);
  });

  it('resets the in-memory session when the session ends', async () => {
    seedCache();
    getMe.mockResolvedValue({ userId: 1 });
    const store = useAuthStore();
    await store.bootstrap();
    expect(store.isLoggedIn).toBe(true);

    window.dispatchEvent(new CustomEvent('inkwash:session-ended'));

    expect(store.isLoggedIn).toBe(false);
    expect(store.user).toBeNull();
    expect(store.roles).toEqual([]);
    expect(store.perms).toEqual([]);
  });

  it('logouts through the API and clears the local session', async () => {
    const store = useAuthStore();
    store.isLoggedIn = true;
    logout.mockResolvedValue({});

    await store.logout();

    expect(logout).toHaveBeenCalledTimes(1);
    expect(store.isLoggedIn).toBe(false);
  });

  it('calls the logout API before clearing session state and cache (F-01 order pin)', async () => {
    seedCache();
    const store = useAuthStore();
    store.isLoggedIn = true;

    let resolveLogout;
    logout.mockReturnValue(
      new Promise((r) => {
        resolveLogout = r;
      }),
    );

    const done = store.logout();

    // API 在途：绝不能先丢本地会话（否则后端 401 网络抖动会闪退登录态）
    expect(logout).toHaveBeenCalledTimes(1);
    expect(store.isLoggedIn).toBe(true);
    expect(localStorage.getItem('inkwash-user-info')).not.toBeNull();

    resolveLogout({});
    await done;

    expect(store.isLoggedIn).toBe(false);
    expect(store.user).toBeNull();
    expect(localStorage.getItem('inkwash-user-info')).toBeNull();
  });

  it('broadcasts the session-end event so host apps can drop dynamic routes', async () => {
    const store = useAuthStore();
    store.isLoggedIn = true;
    logout.mockResolvedValue({});
    const onEnded = vi.fn();
    window.addEventListener('inkwash:session-ended', onEnded);

    await store.logout();

    expect(onEnded).toHaveBeenCalledTimes(1);
    expect(store.isLoggedIn).toBe(false);
  });
});
