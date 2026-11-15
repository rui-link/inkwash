import { flushPromises, mount } from '@vue/test-utils';
import ElementPlus from 'element-plus';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { h, nextTick, withDirectives } from 'vue';

const shared = vi.hoisted(() => ({
  hasPermFn: vi.fn(() => false),
  hasRoleFn: vi.fn(() => false),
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
}));

vi.mock('@inkwash/share', () => ({
  usePermission: () => ({ hasPerm: shared.hasPermFn, hasRole: shared.hasRoleFn }),
  articleApi: shared.articleApi,
  categoryApi: shared.categoryApi,
  getErrorMessage: (e, fallback = '') => fallback,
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
  formatDate: (d) => d,
  renderMarkdown: (c) => `<h1>${c}</h1>`,
}));

import { hasPerm } from '@/directives/permission.js';
import i18n from '@/locale/index';

import { createTestRouter } from '../helpers/mount-page';

function permElement(value) {
  return {
    render() {
      return withDirectives(h('button', { 'data-perm-btn': 'true' }, '删除'), [[hasPerm, value]]);
    },
  };
}

// 指令挂载后不能用全局 stub 注入 —— usePermission 直接返回 mock 结果
// 注意：VTU 的 wrapper.html()/find() 对组件根走 vnode 重建，不反映指令的
// DOM 移除；必须 attachTo 自建容器并对真实 DOM（container.querySelector）断言。
describe('v-hasPerm 指令：缺权限移除 DOM（F-02）', () => {
  let container;

  beforeEach(() => {
    shared.hasPermFn.mockReturnValue(false);
    document.body.innerHTML = '';
    container = document.createElement('div');
    container.id = 'perm-unit';
    document.body.appendChild(container);
  });

  async function mountWith(value) {
    const wrapper = mount(permElement(value), { attachTo: container, global: { plugins: [i18n] } });
    await nextTick();
    return wrapper;
  }

  it('缺权限时元素被移除，不是视觉隐藏', async () => {
    await mountWith(['cms:article:delete']);
    expect(container.querySelector('[data-perm-btn]')).toBeNull();
  });

  it('有权限时元素保留', async () => {
    shared.hasPermFn.mockReturnValue(true);
    await mountWith(['cms:article:delete']);
    expect(container.querySelector('[data-perm-btn]')).not.toBeNull();
  });

  it('空权限串不拦（保持放行语义）', async () => {
    await mountWith([]);
    expect(container.querySelector('[data-perm-btn]')).not.toBeNull();
  });
});

describe('文章列表行按钮 - 真实指令（F-3）', () => {
  const articleRow = (id, status) => ({
    id,
    title: `文章${id}`,
    author: `作者${id}`,
    category: { name: `分类${id}` },
    status,
    opinion: '',
    createTime: '2026-01-01 10:00:00',
    content: '# 正文标题',
  });

  async function mountedPage() {
    try {
      const ArticleListPage = (await import('@/views/content/article/index.vue')).default;
      const router = await createTestRouter('/cms/article');
      return {
        page: mount(ArticleListPage, { global: { plugins: [ElementPlus, router, i18n], directives: { hasPerm } } }),
        router,
      };
    } finally {
      void 0;
    }
  }

  it('无权限时编辑与删除按钮不存在（计划 F-3 断言）', async () => {
    shared.articleApi.listAllArticles.mockResolvedValue({ list: [articleRow(9, 1)], total: 1 });
    shared.categoryApi.getCategoryTree.mockResolvedValue([]);
    const page = (await mountedPage()).page;
    await flushPromises();
    const texts = page
      .find('.el-table__row')
      .findAll('button')
      .map((b) => b.text());
    expect(texts).not.toContain('编辑');
    expect(texts).not.toContain('删除');
  });

  it('有权限时草稿行有「编辑」「提交审核」「删除」', async () => {
    shared.hasPermFn.mockReturnValue(true);
    shared.articleApi.listAllArticles.mockResolvedValue({ list: [articleRow(9, 1)], total: 1 });
    shared.categoryApi.getCategoryTree.mockResolvedValue([]);
    const page = (await mountedPage()).page;
    await flushPromises();
    const buttons = page
      .find('.el-table__row')
      .findAll('button')
      .map((b) => b.text());
    expect(buttons).toEqual(['编辑', '提交审核', '删除']);
  });
});
