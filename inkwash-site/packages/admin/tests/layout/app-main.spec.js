import { mount } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';
import { describe, expect, it, vi } from 'vitest';
import { nextTick } from 'vue';
import { createMemoryHistory, createRouter } from 'vue-router';
// keep the import chain away from real share assets: this spec only needs
// buildRoutes/toComponentName + the plain stores, and share index.js otherwise
// drags element-plus-importing components into the graph (share has no
// element-plus dependency).
vi.mock('@inkwash/share', () => ({
  useAuthStore: vi.fn(),
  getUserMenus: vi.fn(),
  abortAllRequests: vi.fn(),
  THEMES: [],
  getPreference: vi.fn(),
  savePreference: vi.fn(),
}));

// Layout drags the whole menu-bar tree (and its asset handling) into the graph;
// buildRoutes only needs its identity, same as session-reset.spec.js.
vi.mock('@/layout/index.vue', () => ({ default: { name: 'Layout', template: '<div />' } }));

import AppMain from '@/layout/components/AppMain/index.vue';
import { buildHiddenRoutes, buildRoutes, toComponentName } from '@/router/index.js';
import { useTabviewStore } from '@/stores';

/**
 * keepAlive used to be dead: cachedViews stored route ids ("970") while
 * `<keep-alive :include>` matches component names, so nothing was ever cached
 * and form state was lost on every tab switch (site review #1). The contract
 * under test: route meta.componentName (derived from the component path,
 * exported as toComponentName) === the view's defineOptions name === what
 * tabview.cachedViews stores === what AppMain feeds into :include.
 */

function leafMenu(id, path, component, keepAlive = true) {
  return { id, name: `menu-${id}`, path, component, keepAlive };
}

describe('keepAlive 缓存按组件名匹配 (review site#1 / vue#1)', () => {
  it('buildRoutes 为叶子菜单生成 meta.componentName，容器菜单不生成', () => {
    const routes = buildRoutes([
      leafMenu(970, '/cms/article', 'content/article/index'),
      leafMenu(980, '/monitor/login-info', 'monitor/login-info/index'),
      {
        id: 900,
        name: '目录',
        path: '/cms',
        component: 'content/index',
        keepAlive: true,
        children: [leafMenu(971, '/cms/comment', 'content/comment/index')],
      },
    ]);

    const byId = Object.fromEntries(routes.map((r) => [r.meta?.id, r]));
    expect(byId[970].meta.componentName).toBe('ContentArticle');
    expect(byId[980].meta.componentName).toBe('MonitorLoginInfo');
    // directory menus render Layout and must not carry a component name
    expect(byId[900].meta.componentName).toBeUndefined();
    expect(byId[900].children[0].meta.componentName).toBe('ContentComment');
  });

  it('toComponentName 命名约定：连字符折叠、尾段 index 省略', () => {
    expect(toComponentName('content/article/index')).toBe('ContentArticle');
    expect(toComponentName('monitor/login-info/index')).toBe('MonitorLoginInfo');
    expect(toComponentName('home')).toBe('Home');
    expect(toComponentName('about/index')).toBe('About');
  });

  it('tabview.addCachedView 缓存组件名而不是路由 id', () => {
    setActivePinia(createPinia());
    const store = useTabviewStore();

    store.addView({ name: '970', componentName: 'ContentArticle', keepAlive: true, path: '/cms/article' });
    store.addView({ name: '971', keepAlive: false, path: '/x' });

    expect(store.cachedViews).toEqual(['ContentArticle']);
  });

  it('AppMain keep-alive include 命中组件名, 切走再切回不重建', async () => {
    const pinia = createPinia();
    setActivePinia(pinia);
    let setups = 0;
    const Cached = {
      name: 'CachedPage',
      template: '<div class="cached-page">cached</div>',
      setup() {
        // setup runs exactly once per cached instance; keep-alive must not re-run it
        setups += 1;
        return { tag: 'cached' };
      },
    };
    const Plain = { name: 'PlainPage', template: '<div class="plain-page">plain</div>' };

    const router = createRouter({
      history: createMemoryHistory(),
      routes: [
        { path: '/cached', component: Cached, meta: { componentName: 'CachedPage', keepAlive: true } },
        { path: '/plain', component: Plain },
      ],
    });
    await router.push('/cached');

    const wrapper = mount(AppMain, { global: { plugins: [pinia, router] } });
    expect(wrapper.find('.cached-page').exists()).toBe(true);

    const store = useTabviewStore();
    // same payload shape the Tabview component passes on route change
    store.addView({ name: 'r-cached', componentName: 'CachedPage', keepAlive: true, path: '/cached' });

    await router.push('/plain');
    await nextTick();
    expect(wrapper.find('.plain-page').exists()).toBe(true);

    await router.push('/cached');
    await nextTick();

    expect(store.cachedViews).toContain('CachedPage');
    expect(setups).toBe(1);
  });

  it('所有可路由叶子视图的 defineOptions 名与命名约定一致', async () => {
    const fs = await import('node:fs');
    const path = await import('node:path');
    // tests run from the inkwash-site workspace root (pnpm test:unit)
    const viewsDir = path.join(process.cwd(), 'packages/admin/src/views');
    const expected = [
      ['about/index.vue', 'About'],
      ['account/index.vue', 'Account'],
      ['content/article/index.vue', 'ContentArticle'],
      ['content/article/edit.vue', 'ContentArticleEdit'],
      ['content/article/review.vue', 'ContentArticleReview'],
      ['content/category/index.vue', 'ContentCategory'],
      ['content/comment/index.vue', 'ContentComment'],
      ['content/sensitive/index.vue', 'ContentSensitive'],
      ['content/term/index.vue', 'ContentTerm'],
      ['home/index.vue', 'Home'],
      ['monitor/journal/index.vue', 'MonitorJournal'],
      ['monitor/login-info/index.vue', 'MonitorLoginInfo'],
      ['monitor/metrics/index.vue', 'MonitorMetrics'],
      ['system/group/index.vue', 'SystemGroup'],
      ['system/menu/index.vue', 'SystemMenu'],
      ['system/permission/index.vue', 'SystemPermission'],
      ['system/role/index.vue', 'SystemRole'],
      ['system/user/index.vue', 'SystemUser'],
    ];

    for (const [file, name] of expected) {
      const source = fs.readFileSync(path.join(viewsDir, file), 'utf8');
      const match = source.match(/defineOptions\(\{\s*name:\s*'([^']+)'/);
      expect(match, `${file} must declare defineOptions({ name: '${name}' })`).not.toBeNull();
      expect(match[1], `${file} component name`).toBe(name);
    }
  });
});

describe('隐藏路由 authority 校验 (review site#3)', () => {
  it('edit/review 隐藏路由与菜单路由同规格声明 authority', () => {
    const hidden = buildHiddenRoutes();
    const edit = hidden.find((r) => r.path === '/cms/article/edit').children[0];
    const review = hidden.find((r) => r.path === '/cms/article/review').children[0];

    // 守卫按 authStore.perms 匹配，后端对应 PUT /articles/{id}=update、review=review
    expect(edit.meta.authority).toContain('cms:article:update');
    expect(review.meta.authority).toContain('cms:article:review');
  });

  it('account 个人页不限权限, 任何登录用户可访问', () => {
    const hidden = buildHiddenRoutes();
    const account = hidden.find((r) => r.path === '/account').children[0];
    expect(account.meta.authority).toBeUndefined();
  });
});
