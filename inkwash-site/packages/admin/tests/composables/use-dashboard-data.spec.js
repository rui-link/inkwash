import { describe, expect, it, vi } from 'vitest';

const shared = vi.hoisted(() => ({
  roles: ['ROLE_ADMIN'],
  getMyArticleStats: vi.fn(),
  getCmsDashboard: vi.fn(),
  getArticleStats: vi.fn(),
  getUserStats: vi.fn(),
  getCategoryStats: vi.fn(),
  getDashboardSummary: vi.fn(),
}));

vi.mock('@inkwash/share', () => ({
  ...shared,
  useAuthStore: () => ({
    get roles() {
      return shared.roles;
    },
  }),
}));

import { useDashboardData } from '@/composables/useDashboardData.js';

function pend() {
  return new Promise(() => {});
}

function resolveAll(payload = []) {
  shared.getArticleStats.mockResolvedValue(payload);
  shared.getUserStats.mockResolvedValue(payload);
  shared.getCategoryStats.mockResolvedValue(payload);
  shared.getDashboardSummary.mockResolvedValue({ totalArticles: 1 });
}

describe('useDashboardData 加载状态（F-05）', () => {
  it('API pending 时 load() 已置 loading=true 且各 stats state 保持初始值（非 undefined）', async () => {
    shared.roles = ['ROLE_ADMIN'];
    resolveAll();
    // 挂起态：所有 API 都不返回
    shared.getArticleStats.mockReturnValue(pend());
    shared.getUserStats.mockReturnValue(pend());
    shared.getDashboardSummary.mockReturnValue(pend());

    const dash = useDashboardData();
    dash.load();

    expect(dash.loading.value).toBe(true);
    expect(dash.summary.value).toEqual({});
    expect(dash.articleStats.value).toEqual([]);
    expect(dash.userStats.value).toEqual([]);
    expect(dash.categoryStats.value).toEqual([]);
  });

  it('API 全部返回后 loading=false 且数据落位', async () => {
    shared.roles = ['ROLE_ADMIN'];
    resolveAll();
    shared.getCategoryStats.mockResolvedValue([]);

    const dash = useDashboardData();
    await dash.load();

    expect(dash.loading.value).toBe(false);
    expect(dash.articleStats.value).toEqual([]);
    expect(dash.userStats.value).toEqual([]);
    expect(dash.summary.value).toEqual({ totalArticles: 1 });
    // admin 视角不请求分类统计与个人数据
    expect(shared.getCategoryStats).not.toHaveBeenCalled();
    expect(shared.getMyArticleStats).not.toHaveBeenCalled();
    expect(shared.getCmsDashboard).not.toHaveBeenCalled();
  });

  it('普通用户视角只取个人统计，pending 时 loading=true', async () => {
    shared.roles = ['ROLE_USER'];
    shared.getMyArticleStats.mockReturnValue(pend());
    shared.getCmsDashboard.mockReturnValue(pend());

    const dash = useDashboardData();
    void dash.load();

    expect(dash.loading.value).toBe(true);
    expect(dash.myArticleStats.value).toEqual([]);
    expect(dash.myInteraction.value).toEqual({});
    expect(dash.isUserView.value).toBe(true);
    expect(dash.showCharts.value).toBe(true);
  });

  it('同比如实渲染：prevCreated 存在时 vs 文本随之变化', async () => {
    shared.roles = ['ROLE_USER'];
    shared.getMyArticleStats.mockResolvedValue({ items: [{ created: 3 }], prevCreated: 5 });
    shared.getCmsDashboard.mockResolvedValue({});

    const dash = useDashboardData();
    await dash.load();

    expect(dash.myCreatedTotal.value).toBe(3);
    expect(dash.vsShown.value).toBe(true);
    expect(dash.vsNegative.value).toBe(true);
    expect(dash.vsText.value).toBe('-2');
  });
});
