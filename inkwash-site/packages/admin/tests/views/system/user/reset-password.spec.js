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
import { flushPromises, mount } from '@vue/test-utils';
import ElementPlus, { ElMessage } from 'element-plus';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import i18n from '@/locale/index';

const { userApi, groupApi, confirmMock } = vi.hoisted(() => ({
  userApi: {
    getUserList: vi.fn(),
    getUserDetail: vi.fn(),
    createUser: vi.fn(),
    updateUser: vi.fn(),
    deleteUser: vi.fn(),
    updateUserStatus: vi.fn(),
    resetUserPassword: vi.fn(),
    assignGroups: vi.fn(),
  },
  groupApi: { getGroupTree: vi.fn() },
  confirmMock: vi.fn(),
}));

vi.mock('@inkwash/share', () => ({
  userApi,
  groupApi,
  getErrorMessage: (e, fallback = '') => fallback,
  UserStatus: { ENABLE: 1, DISABLE: 0, DELETED: 2 },
  UserStatusMap: {
    1: { label: '启用', type: 'success' },
    0: { label: '禁用', type: 'info' },
  },
  Gender: { UNKNOWN: 0, MALE: 1, FEMALE: 2 },
  GenderMap: {
    0: { label: '未知' },
    1: { label: '男' },
    2: { label: '女' },
  },
  regionOptions: [],
  formatDate: (v) => v,
  PHONE_PATTERN: /^1[3-9]\d{9}$/,
}));

// 重置密码流程带 ElMessageBox.confirm：只替换它，其余保持 element-plus 真实现
vi.mock('element-plus', async (importOriginal) => {
  const actual = await importOriginal();
  return { ...actual, ElMessageBox: { ...actual.ElMessageBox, confirm: confirmMock } };
});

import UserPage from '@/views/system/user/index.vue';

function mountUserPage() {
  return mount(UserPage, {
    global: { plugins: [ElementPlus, i18n], directives: { hasPerm: {} } },
  });
}

beforeEach(() => {
  vi.restoreAllMocks();
  vi.clearAllMocks();
  userApi.getUserList.mockResolvedValue({ list: [], total: 0 });
  groupApi.getGroupTree.mockResolvedValue([]);
  confirmMock.mockResolvedValue();
});

describe('admin user reset-password flow (review api P2-8)', () => {
  it('confirms then calls resetUserPassword and toasts the resetSent message', async () => {
    userApi.resetUserPassword.mockResolvedValue();
    const successSpy = vi.spyOn(ElMessage, 'success').mockImplementation(() => {});
    const wrapper = mountUserPage();
    await flushPromises();

    await wrapper.vm.handleResetPassword({ id: 7 });
    await flushPromises();

    expect(confirmMock).toHaveBeenCalledTimes(1);
    expect(userApi.resetUserPassword).toHaveBeenCalledTimes(1);
    expect(userApi.resetUserPassword).toHaveBeenCalledWith(7);
    // 明文密码不再回显，只告知「已发送至邮箱」（i18n user.resetSent）
    expect(successSpy).toHaveBeenCalledTimes(1);
    expect(successSpy.mock.calls[0][0]).toContain('已发送');
  });

  it('aborts silently when the confirm dialog is cancelled', async () => {
    confirmMock.mockRejectedValue('cancel');
    const errorSpy = vi.spyOn(ElMessage, 'error').mockImplementation(() => {});
    const wrapper = mountUserPage();
    await flushPromises();

    await wrapper.vm.handleResetPassword({ id: 7 });
    await flushPromises();

    expect(userApi.resetUserPassword).not.toHaveBeenCalled();
    expect(errorSpy).not.toHaveBeenCalled();
  });

  it('toasts an error when the reset request fails', async () => {
    userApi.resetUserPassword.mockRejectedValue(new Error('boom'));
    const errorSpy = vi.spyOn(ElMessage, 'error').mockImplementation(() => {});
    const wrapper = mountUserPage();
    await flushPromises();

    await wrapper.vm.handleResetPassword({ id: 7 });
    await flushPromises();

    expect(userApi.resetUserPassword).toHaveBeenCalledTimes(1);
    expect(errorSpy).toHaveBeenCalledTimes(1);
  });
});
