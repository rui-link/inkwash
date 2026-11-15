/*
 * This file is part of Inkwash.
 * Copyright (C) 2026 ruilink team.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
import { useAuthStore, getUserMenus, abortAllRequests } from '@inkwash/share';
import { createRouter, createWebHashHistory } from 'vue-router';

import Layout from '@/layout/index.vue';
import { usePermissionStore, useSettingsStore } from '@/stores';
import NProgress from '@/utils/nprogress.js';

import { constantRoutes } from './static-routes.js';

const modules = import.meta.glob('@/views/**/**.vue');

const router = createRouter({
  history: createWebHashHistory(),
  routes: constantRoutes,
  scrollBehavior: () => ({ top: 0 }),
});

const whiteList = ['/login', '/401', '/403', '/500'];
let setupPromise = null;
const dynamicRouteRemovers = new Set();

export function resetRouterState() {
  for (const remove of dynamicRouteRemovers) {
    remove();
  }
  dynamicRouteRemovers.clear();
  setupPromise = null;
}

/**
 * Deterministic keep-alive component name for a menu component path:
 * PascalCase, hyphens folded, an optional trailing `index` segment dropped
 * ("content/article/index" → "ContentArticle"). The produced value must
 * exactly match the view's `defineOptions({ name })` — `<keep-alive
 * :include>` matches component names, not route ids (review site#1).
 */
export function toComponentName(component) {
  if (!component || component === 'Layout') return undefined;
  const segments = component.split('/').filter(Boolean);
  if (segments.length > 1 && segments[segments.length - 1] === 'index') {
    segments.pop();
  }
  return segments.map((segment) => segment.replace(/(^|-)(\p{L}|\d)/gu, (_, __, ch) => ch.toUpperCase())).join('');
}

export function buildRoutes(menuList) {
  function resolveComponent(component) {
    if (component === 'Layout') return Layout;
    const path = `/src/views/${component}.vue`;
    return modules[path] || (() => import('@/views/error/404.vue'));
  }
  function findFirstLeafPath(route) {
    if (!route.children || route.children.length === 0) return route.path;
    return `${route.path.replace(/\/$/, '')}/${findFirstLeafPath(route.children[0])}`;
  }

  function buildNestedTree(items, parentPath) {
    return items
      .filter((m) => m.visible !== false)
      .sort((a, b) => (a.sort ?? 0) - (b.sort ?? 0))
      .map((menu) => {
        const absPath = menu.path.replace(/^\//, '');
        const routePath = parentPath
          ? absPath.startsWith(parentPath + '/')
            ? absPath.slice(parentPath.length + 1)
            : absPath
          : absPath;
        const hasChildren = menu.children && menu.children.length > 0;
        const route = {
          path: parentPath ? routePath : `/${absPath}`,
          name: String(menu.id),
          component: hasChildren ? Layout : menu.component ? resolveComponent(menu.component) : Layout,
          meta: {
            title: menu.name || menu.title,
            icon: menu.icon,
            hidden: menu.visible === false,
            keepAlive: menu.keepAlive,
            authority: menu.authority,
            id: menu.id,
            noTab: menu.component === 'about/index',
            componentName: hasChildren ? undefined : toComponentName(menu.component),
          },
        };
        if (menu.children && menu.children.length > 0) {
          route.children = buildNestedTree(menu.children, absPath);
          const firstLeaf = findFirstLeafPath(route);
          if (firstLeaf) {
            route.redirect = firstLeaf;
          }
        }
        return route;
      })
      .filter((r) => r.path);
  }

  const nestedTree = buildNestedTree(menuList, '');

  return nestedTree;
}

export function buildHiddenRoutes() {
  return [
    {
      path: '/account',
      component: Layout,
      children: [
        {
          path: '',
          name: 'Account',
          component: () => import('@/views/account/index.vue'),
          meta: { title: 'profile', hidden: true, componentName: toComponentName('account/index') },
        },
      ],
    },
    {
      path: '/cms/article/edit',
      component: Layout,
      children: [
        {
          path: '',
          name: 'ArticleEdit',
          component: () => import('@/views/content/article/edit.vue'),
          // 与菜单路由同规格：无权用户直达 URL 时守卫跳 /403 (review site#3)。
          // 编辑页写操作 = PUT /articles/{id}(cms:article:update)，
          // 审阅页写操作 = review(cms:article:review)
          meta: {
            title: 'editArticle',
            hidden: true,
            componentName: toComponentName('content/article/edit'),
            authority: ['cms:article:update'],
          },
        },
      ],
    },
    {
      path: '/cms/article/review',
      component: Layout,
      children: [
        {
          path: '',
          name: 'ArticleReview',
          component: () => import('@/views/content/article/review.vue'),
          meta: {
            title: 'reviewArticle',
            hidden: true,
            componentName: toComponentName('content/article/review'),
            authority: ['cms:article:review'],
          },
        },
      ],
    },
  ];
}

async function doSetupRoutes() {
  const authStore = useAuthStore();
  if (!authStore.isLoggedIn) return false;

  try {
    await authStore.getUserInfo();
    useSettingsStore().loadPreference();
    const menuList = await getUserMenus();
    const dynamicRoutes = buildRoutes(menuList);

    for (const route of dynamicRoutes) {
      const remove = router.addRoute(route);
      if (remove) dynamicRouteRemovers.add(remove);
    }

    for (const route of buildHiddenRoutes()) {
      const remove = router.addRoute(route);
      if (remove) dynamicRouteRemovers.add(remove);
    }

    const permissionStore = usePermissionStore();
    permissionStore.setRoutes(dynamicRoutes);

    return true;
  } catch {
    authStore.resetToken();
    resetRouterState();
    return false;
  }
}

function setupRoutes() {
  if (!setupPromise) {
    setupPromise = doSetupRoutes().then((ok) => {
      if (!ok) setupPromise = null;
      return ok;
    });
  }
  return setupPromise;
}

router.beforeEach(async (to) => {
  abortAllRequests();
  NProgress.start();

  const authStore = useAuthStore();

  if (!setupPromise) {
    const ok = await setupRoutes();
    if (!ok) {
      if (whiteList.includes(to.path)) {
        return true;
      }
      return `/login?redirect=${encodeURIComponent(to.fullPath)}`;
    }
    return { path: to.path, query: to.query, hash: to.hash, replace: true };
  }

  if (authStore.isLoggedIn) {
    if (to.path === '/login') {
      return { path: '/' };
    } else if (to.path === '/') {
      return { path: '/home', replace: true };
    } else if (to.meta?.authority && !authStore.isAdmin) {
      const authority = Array.isArray(to.meta.authority) ? to.meta.authority : [to.meta.authority];
      const hasAuthority = authority.some((p) => authStore.perms.includes(p));
      return hasAuthority ? true : '/403';
    }
    return true;
  } else {
    if (whiteList.includes(to.path)) {
      return true;
    }
    return `/login?redirect=${encodeURIComponent(to.fullPath)}`;
  }
});

router.afterEach(() => {
  NProgress.done();
});

export default router;
