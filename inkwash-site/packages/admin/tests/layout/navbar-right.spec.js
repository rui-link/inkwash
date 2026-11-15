import { flushPromises, mount } from '@vue/test-utils';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createMemoryHistory, createRouter } from 'vue-router';

const shared = vi.hoisted(() => ({
  confirmResolvers: [],
  logoutFn: vi.fn(() => Promise.resolve()),
}));

vi.mock('element-plus', () => ({
  ElMessageBox: {
    confirm: vi.fn(
      () =>
        new Promise((resolve, reject) => {
          // confirm 的去留由测试端控制（resolve=确认 / reject=取消）
          shared.confirmResolvers.push({ resolve, reject });
        }),
    ),
  },
}));

vi.mock('@inkwash/share', () => ({
  useAppStore: () => ({ device: 'desktop' }),
  useAuthStore: () => ({ user: { nickname: 'U' }, logout: shared.logoutFn }),
  UserAvatar: { name: 'UserAvatar', props: ['src', 'name', 'size'], template: '<i />' },
}));

vi.mock('@/stores', () => ({
  useSettingsStore: () => ({
    locale: 'zh-CN',
    settingsVisible: false,
    changeLocale: vi.fn(),
  }),
}));

vi.mock('@/components/SvgIcon/index.vue', () => ({
  default: { name: 'SvgIcon', props: ['iconClass'], template: '<i />' },
}));

vi.mock('@/layout/components/NavBar/components/Notice/index.vue', () => ({
  default: { name: 'Notice', template: '<div />' },
}));

import NavbarRight from '@/layout/components/NavBar/components/NavbarRight.vue';
import i18n from '@/locale/index';

// el-dropdown 未注册时 #dropdown 命名插槽不渲染；这里注册极简占位组件，
// 让下拉项能出现在 DOM 且 click 事件可触发（事件透传到根 span）。
const dropdownStub = { template: '<div><slot /><slot name="dropdown" /></div>' };
const dropdownMenuStub = { template: '<div><slot /></div>' };
const dropdownItemStub = { template: '<span class="el-dropdown-item"><slot /></span>' };

function mountRight(router) {
  return mount(NavbarRight, {
    global: {
      plugins: [router, i18n],
      components: {
        'el-dropdown': dropdownStub,
        'el-dropdown-menu': dropdownMenuStub,
        'el-dropdown-item': dropdownItemStub,
      },
    },
  });
}

async function clickLogoutItem(page) {
  const label = i18n.global.t('navbar.logout');
  const item = page.findAll('.el-dropdown-item').find((n) => n.text() === label);
  expect(item).toBeTruthy();
  await item.trigger('click');
  await flushPromises();
}

describe('NavBar 右侧 - 退出确认（F-03）', () => {
  let router;
  let pushSpy;

  beforeEach(() => {
    shared.confirmResolvers = [];
    shared.logoutFn.mockClear();
    shared.logoutFn.mockImplementation(() => Promise.resolve());
    router = createRouter({
      history: createMemoryHistory(),
      routes: [{ path: '/:pathMatch(.*)*', component: { template: '<div />' } }],
    });
    pushSpy = vi.spyOn(router, 'push').mockResolvedValue();
  });

  it('ElMessageBox 取消（reject）→ 不调用登出、不跳登录页', async () => {
    const page = mountRight(router);

    await clickLogoutItem(page);

    expect(shared.confirmResolvers).toHaveLength(1);
    // 点了退出出现确认框；取消后不登出、不跳转
    shared.confirmResolvers[0].reject('cancel');
    await flushPromises();

    expect(shared.logoutFn).not.toHaveBeenCalled();
    expect(pushSpy).not.toHaveBeenCalled();
  });
});
