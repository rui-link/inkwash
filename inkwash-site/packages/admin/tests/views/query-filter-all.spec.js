import { flushPromises } from '@vue/test-utils';
import { beforeEach, describe, expect, it, vi } from 'vitest';

const shared = vi.hoisted(() => ({
  getErrorMessage: vi.fn((e, fallback = '') => fallback),
  formatDate: vi.fn((d) => d),
  renderMarkdown: vi.fn((c) => `<h1>${c}</h1>`),
  ArticleStatus: { DRAFT: 1, PENDING: 2, APPROVED: 3, REJECTED: 4, PUBLISHED: 5, RETRACTED: 6 },
  ArticleStatusMap: {
    1: { label: '草稿', type: 'info' },
    2: { label: '待审核', type: 'warning' },
    3: { label: '通过', type: 'success' },
    4: { label: '驳回', type: 'danger' },
    5: { label: '已发布', type: 'info' },
    6: { label: '已撤回', type: 'info' },
  },
  ArticleStatusLabelKey: {
    1: 'statusDraft',
    2: 'statusPending',
    3: 'statusApproved',
    4: 'statusRejected',
    5: 'statusPublished',
    6: 'statusRetracted',
  },
  ArticleStatusDraft: 1,
  UserStatus: { ENABLED: 1, DISABLED: 0 },
  UserStatusMap: { 0: { label: '禁用' }, 1: { label: '启用' } },
  Gender: { FEMALE: 1, MALE: 0 },
  GenderMap: { 0: { label: '男' }, 1: { label: '女' } },
  regionOptions: [],
  PHONE_PATTERN: /^1[3-9]\d{9}$/,
  BaseStatus: { DISABLE: 0, ENABLE: 1 },
  BaseStatusMap: { 0: { label: '禁用' }, 1: { label: '启用' } },
  AuthTypeMap: { PASSWORD: 'password' },
  articleApi: {
    listAllArticles: vi.fn(),
    getArticle: vi.fn(),
    deleteArticle: vi.fn(),
    commitArticle: vi.fn(),
    resubmitArticle: vi.fn(),
    reviewArticle: vi.fn(),
    publishArticle: vi.fn(),
    retractArticle: vi.fn(),
  },
  categoryApi: { getCategoryTree: vi.fn() },
  userApi: {
    getUserList: vi.fn(),
    getUserDetail: vi.fn(),
    deleteUser: vi.fn(),
    resetUserPassword: vi.fn(),
    updateUserStatus: vi.fn(),
    updateUser: vi.fn(),
    assignGroups: vi.fn(),
    createUser: vi.fn(),
  },
  groupApi: { getGroupTree: vi.fn() },
  sensitiveApi: {
    getSensitiveList: vi.fn(),
    deleteSensitive: vi.fn(),
    createSensitive: vi.fn(),
    updateSensitive: vi.fn(),
  },
  monitorApi: {
    getLoginLogs: vi.fn(),
    deleteLoginLog: vi.fn(),
    batchDeleteLoginLogs: vi.fn(),
    clearLoginLogs: vi.fn(),
  },
}));

vi.mock('@inkwash/share', () => shared);

import ArticleListPage from '@/views/content/article/index.vue';
import SensitivePage from '@/views/content/sensitive/index.vue';
import LoginPage from '@/views/monitor/login-info/index.vue';
import UserListPage from '@/views/system/user/index.vue';

import { createTestRouter, mountPage } from '../helpers/mount-page';

function emptyPage(listApi) {
  listApi.mockResolvedValue({ list: [], total: 0 });
}

async function mountPageApi(component, url, prepare) {
  prepare();
  const router = await createTestRouter(url);
  const page = mountPage(component, router);
  await flushPromises();
  return page;
}

// 搜索区的下拉首项应是可以取 null 的「全部」
function firstOption(page) {
  const selects = page.find('.search-container').findAllComponents({ name: 'ElSelect' });
  return selects.map((s) => s.findAllComponents({ name: 'ElOption' })[0]).filter(Boolean); // ElTreeSelect 内部的 ElSelect 不渲染 ElOption
}

describe('查询条件下拉默认显示「全部」(F-1)', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('文章管理状态下拉首项为 value=null 的「全部」', async () => {
    const page = await mountPageApi(ArticleListPage, '/cms/article', () => {
      emptyPage(shared.articleApi.listAllArticles);
      shared.categoryApi.getCategoryTree.mockResolvedValue([]);
    });
    const opts = firstOption(page);
    expect(opts.length).toBeGreaterThanOrEqual(1);
    const allOpts = opts.filter((o) => o.props('value') === null && o.props('label') === '全部');
    expect(allOpts.length).toBeGreaterThanOrEqual(1); // status 下拉
  });

  it('用户管理状态下拉首项为「全部」', async () => {
    const page = await mountPageApi(UserListPage, '/system/user', () => {
      emptyPage(shared.userApi.getUserList);
      shared.groupApi.getGroupTree.mockResolvedValue([]);
    });
    const opts = firstOption(page);
    expect(opts.length).toBeGreaterThanOrEqual(1);
    const allOpts = opts.filter((o) => o.props('value') === null && o.props('label') === '全部');
    expect(allOpts.length).toBeGreaterThanOrEqual(1);
  });

  it('敏感词管理的类型与状态下拉首项均为「全部」', async () => {
    const page = await mountPageApi(SensitivePage, '/cms/sensitive', () =>
      emptyPage(shared.sensitiveApi.getSensitiveList),
    );
    const opts = firstOption(page);
    expect(opts.length).toBe(2); // type + status
    for (const opt of opts) {
      expect(opt.props('value')).toBeNull();
      expect(opt.props('label')).toBe('全部');
    }
  });

  it('登录记录状态下拉首项为「全部」', async () => {
    const page = await mountPageApi(LoginPage, '/monitor/login-info', () => emptyPage(shared.monitorApi.getLoginLogs));
    const opts = firstOption(page);
    expect(opts.length).toBe(1);
    expect(opts[0].props('value')).toBeNull();
    expect(opts[0].props('label')).toBe('全部');
  });
});
