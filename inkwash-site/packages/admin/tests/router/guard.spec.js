import { createPinia, setActivePinia } from 'pinia';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import router, { resetRouterState } from '@/router/index.js';
import { usePermissionStore } from '@/stores';

import { login, logout, getMe, getProfile, getPermissions } from '../../../share/src/api/auth.js';
import { useAuthStore } from '../../../share/src/stores/auth.js';

vi.mock('../../../share/src/api/auth.js', () => ({
  login: vi.fn(),
  logout: vi.fn(),
  getMe: vi.fn(),
  getProfile: vi.fn(),
  getPermissions: vi.fn(),
}));

const { getUserMenus, getPreference } = vi.hoisted(() => ({
  getUserMenus: vi.fn(),
  getPreference: vi.fn(),
}));

vi.mock('@inkwash/share', async () => {
  const { useAuthStore } = await import('../../../share/src/stores/auth.js');
  const { hasAuthority } = await import('../../../share/src/utils/permission.js');
  return {
    useAuthStore,
    hasAuthority,
    getUserMenus,
    getPreference,
    abortAllRequests: vi.fn(),
    THEMES: [{ id: 'sky-blue', name: '天空蓝', primary: '#0070f3', secondary: '#07a' }],
  };
});

vi.mock('@/layout/index.vue', () => ({
  default: { name: 'Layout', template: '<div />' },
}));

vi.mock('@/utils/nprogress.js', () => ({
  default: { start: () => {}, done: () => {}, configure: () => {} },
}));

beforeEach(() => {
  setActivePinia(createPinia());
  localStorage.clear();
  vi.clearAllMocks();
  resetRouterState();
  // 普通非管理员用户：isAdmin=false，perms 不含 cms:article:update
  getMe.mockResolvedValue({ userId: 1 });
  getProfile.mockResolvedValue({ roles: ['ROLE_USER'] });
  getPermissions.mockResolvedValue([{ authority: 'cms:article:list' }]);
  getPreference.mockResolvedValue(null);
  getUserMenus.mockResolvedValue([]);
  login.mockResolvedValue({});
  logout.mockResolvedValue({});
});

async function loginAs() {
  const authStore = useAuthStore();
  await authStore.login({ identity: 'user', plainPassword: 'password' });
  return authStore;
}

describe('admin router 守卫 (site#12)', () => {
  it('未登录访问受保护路由跳 /login 并带 redirect, 白名单路径直接放行', { timeout: 20000 }, async () => {
    await router.push('/home');

    expect(router.currentRoute.value.path).toBe('/login');
    expect(router.currentRoute.value.query.redirect).toBe('/home');

    // /403 在白名单内，未登录也可直达
    await router.push('/403');
    expect(router.currentRoute.value.path).toBe('/403');
  });

  it('登录后访问 authority 不符的隐藏路由跳 /403', async () => {
    await loginAs();

    // /cms/article/edit 由 buildHiddenRoutes 注册，authority=['cms:article:update']，
    // 当前用户 perms 只有 cms:article:list
    await router.push('/cms/article/edit?id=5');

    expect(router.currentRoute.value.path).toBe('/403');
  });

  it('setup 失败时 resetToken 清空登录态并跳 /login', async () => {
    getProfile.mockRejectedValue(new Error('boom'));
    const authStore = await loginAs();
    expect(authStore.isLoggedIn).toBe(true);

    await router.push('/home');

    expect(authStore.isLoggedIn).toBe(false);
    expect(router.currentRoute.value.path).toBe('/login');
    expect(router.currentRoute.value.query.redirect).toBe('/home');
    expect(usePermissionStore().routes).toEqual([]);
  });

  it('resetRouterState 释放动态路由后, 守卫可重新 setup 重建', async () => {
    getUserMenus.mockResolvedValue([{ id: '20', name: 'miss', path: '/miss', component: 'error/404', sort: 1 }]);
    await loginAs();
    await router.push('/miss');
    expect(router.hasRoute('20')).toBe(true);

    resetRouterState();
    expect(router.hasRoute('20')).toBe(false);

    // 登录态仍在, 仅路由被释放: 守卫应重新 setup 重建
    await router.push('/miss');
    expect(router.hasRoute('20')).toBe(true);
    expect(usePermissionStore().routes[0].path).toBe('/miss');
  });
});
