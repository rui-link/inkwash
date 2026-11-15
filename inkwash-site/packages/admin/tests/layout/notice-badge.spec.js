/*
This file is part of Inkwash.
Copyright (C) 2026 ruilink team.

This program is free software: you can redistribute it and/or modify
it under the terms of the GNU General Public License as published by
the Free Software Foundation, either version 3 of the License, or
(at your option) any later version.

This program is distributed in the hope that it will be useful,
but WITHOUT ANY WARRANTY; without even the implied warranty of
MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
GNU General Public License for more details.

You should have received a copy of the GNU General Public License
along with this program. If not, see <https://www.gnu.org/licenses/>.
*/
import { flushPromises, mount } from '@vue/test-utils';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

const shared = vi.hoisted(() => ({
  getUnreadCount: vi.fn(() => Promise.resolve({ count: 0 })),
}));

vi.mock('@inkwash/share', () => ({
  noticeApi: {
    getUnreadCount: shared.getUnreadCount,
    getActiveNotices: vi.fn(() => Promise.resolve([])),
    markNoticesRead: vi.fn(() => Promise.resolve()),
  },
  formatDate: (value) => String(value ?? ''),
}));

vi.mock('@/components/SvgIcon/index.vue', () => ({
  default: { name: 'SvgIcon', props: ['iconClass'], template: '<i />' },
}));

import Notice from '@/layout/components/NavBar/components/Notice/index.vue';
import i18n from '@/locale/index';

const ElBadgeStub = {
  name: 'ElBadge',
  props: { value: [Number, String], max: [Number, String] },
  template: '<span class="el-badge"><slot /></span>',
};

const stubs = {
  'el-badge': ElBadgeStub,
  'el-dropdown': { template: '<div><slot /><slot name="dropdown" /></div>' },
  'el-dropdown-menu': { template: '<div><slot /></div>' },
  'el-button': { template: '<button><slot /></button>' },
  'el-empty': { template: '<div class="el-empty" />' },
  'el-table': { template: '<div><slot /></div>' },
  'el-table-column': { template: '<div><slot /></div>' },
  'el-tag': { template: '<span><slot /></span>' },
};

function renderNotice() {
  return mount(Notice, { global: { plugins: [i18n], stubs } });
}

describe('Notice 角标计数 (F-08)', () => {
  let wrapper;

  beforeEach(() => {
    i18n.global.locale.value = 'en';
  });

  afterEach(() => {
    wrapper?.unmount();
    wrapper = null;
  });

  it('未读数 250 被钳制到 99，不会出现视觉溢出', async () => {
    shared.getUnreadCount.mockResolvedValue({ count: 250 });

    wrapper = renderNotice();
    await flushPromises();

    const badge = wrapper.findComponent({ name: 'ElBadge' });
    expect(badge.props('value')).toBe(99);
    expect(badge.props('max')).toBe(99);
  });

  it('非数字计数按 0 处理', async () => {
    shared.getUnreadCount.mockResolvedValue({ count: 'not-a-number' });

    wrapper = renderNotice();
    await flushPromises();

    expect(wrapper.findComponent({ name: 'ElBadge' }).props('value')).toBe(0);
  });

  it('负数计数按 0 处理', async () => {
    shared.getUnreadCount.mockResolvedValue({ count: -3 });

    wrapper = renderNotice();
    await flushPromises();

    expect(wrapper.findComponent({ name: 'ElBadge' }).props('value')).toBe(0);
  });
});
