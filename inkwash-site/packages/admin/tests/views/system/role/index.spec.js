import { flushPromises, mount } from '@vue/test-utils';
import ElementPlus from 'element-plus';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { nextTick } from 'vue';

import i18n from '@/locale/index';
import RolePage from '@/views/system/role/index.vue';

import { createTestRouter } from '../../../helpers/mount-page';

const roles = [
  { id: 1, name: '角色一', code: 'ROLE_ONE', status: 1, remark: '' },
  { id: 2, name: '角色二', code: 'ROLE_TWO', status: 1, remark: '' },
];

const shared = vi.hoisted(() => ({
  getErrorMessage: vi.fn((e, fallback = '') => fallback),
  BaseStatus: { DISABLE: 0, ENABLE: 1 },
  BaseStatusMap: {
    0: { label: '禁用', type: 'danger' },
    1: { label: '启用', type: 'success' },
  },
  roleApi: {
    getRoleList: vi.fn(),
    getRoleDetail: vi.fn(),
    assignPermissions: vi.fn(),
  },
  permissionApi: { getPermissionList: vi.fn() },
}));

vi.mock('@inkwash/share', () => shared);

let mounted = [];

beforeEach(() => {
  document.body.innerHTML = '';
  mounted = [];
  vi.clearAllMocks();
  shared.roleApi.getRoleList.mockResolvedValue({ list: roles, total: roles.length });
  shared.roleApi.getRoleDetail.mockResolvedValue({ permissions: [] });
  shared.roleApi.assignPermissions.mockResolvedValue({});
  shared.permissionApi.getPermissionList.mockResolvedValue({ list: [], total: 0 });
});

afterEach(() => {
  mounted.forEach((wrapper) => wrapper.unmount());
  mounted = [];
  document.body.innerHTML = '';
});

async function mountRole() {
  const router = await createTestRouter('/cms/article');
  const wrapper = mount(RolePage, {
    attachTo: document.body,
    global: {
      plugins: [ElementPlus, router, i18n],
      directives: { hasPerm: {} },
    },
  });
  mounted.push(wrapper);
  await flushPromises();
  return wrapper;
}

async function openPermissions(wrapper, index = 0) {
  const buttons = wrapper.findAll('button').filter((button) => button.text() === '分配权限');
  expect(buttons.length).toBeGreaterThan(index);
  await buttons[index].trigger('click');
  await flushPromises();
  await nextTick();
  const dialog = [...document.body.querySelectorAll('.el-dialog')].at(-1);
  expect(dialog).not.toBeNull();
  return dialog;
}

function visibleTreeText(dialog) {
  return [...dialog.querySelectorAll('.el-tree-node:not(.is-hidden)')]
    .map((node) => node.querySelector('.el-tree-node__content')?.textContent || '')
    .join('');
}

async function clickDialogButton(dialog, label) {
  const button = [...dialog.querySelectorAll('button')].find((candidate) => candidate.textContent.trim() === label);
  expect(button).toBeDefined();
  button.dispatchEvent(new MouseEvent('click', { bubbles: true }));
  await flushPromises();
  await nextTick();
}

describe('角色分配权限弹窗', () => {
  it('groups flat permissions into module/resource/permission levels', async () => {
    shared.permissionApi.getPermissionList.mockResolvedValueOnce({
      list: [
        { id: 11, name: '用户查询', authority: 'system:user:query' },
        { id: 12, name: '文章发布', authority: 'cms:article:publish' },
      ],
      total: 2,
    });
    const dialog = await openPermissions(await mountRole());

    expect(dialog.textContent).toContain('系统管理');
    expect(dialog.textContent).toContain('内容管理');
    expect(dialog.textContent).toContain('用户查询');
    expect(dialog.textContent).toContain('文章发布');
    expect(dialog.querySelector('.el-tree-node__children .el-tree-node__children')).not.toBeNull();
  });

  it('filters permissions while keeping parent groups', async () => {
    shared.permissionApi.getPermissionList.mockResolvedValueOnce({
      list: [
        { id: 11, name: '用户查询', authority: 'system:user:query' },
        { id: 12, name: '文章发布', authority: 'cms:article:publish' },
      ],
      total: 2,
    });
    const dialog = await openPermissions(await mountRole());
    const input = dialog.querySelector('.perm-filter input');
    expect(input).not.toBeNull();

    input.value = '文章发布';
    input.dispatchEvent(new Event('input', { bubbles: true }));
    await nextTick();
    await flushPromises();

    expect(visibleTreeText(dialog)).not.toContain('用户查询');
    expect(visibleTreeText(dialog)).toContain('内容管理');
    expect(visibleTreeText(dialog)).toContain('文章发布');
  });

  it('keeps checked permissions when filtering', async () => {
    shared.permissionApi.getPermissionList.mockResolvedValueOnce({
      list: [
        { id: 11, name: '用户查询', authority: 'system:user:query' },
        { id: 12, name: '文章发布', authority: 'cms:article:publish' },
      ],
      total: 2,
    });
    const wrapper = await mountRole();
    const dialog = await openPermissions(wrapper);
    wrapper.findComponent({ name: 'ElTree' }).vm.setCheckedKeys([11]);
    await nextTick();

    const input = dialog.querySelector('.perm-filter input');
    input.value = '文章发布';
    input.dispatchEvent(new Event('input', { bubbles: true }));
    await nextTick();
    await flushPromises();

    await clickDialogButton(dialog, '确定');
    expect(shared.roleApi.assignPermissions).toHaveBeenCalledWith({ roleId: 1, permIds: [11] });
  });

  it('keeps checked permissions when the filter has no matches', async () => {
    shared.permissionApi.getPermissionList.mockResolvedValueOnce({
      list: [{ id: 11, name: '用户查询', authority: 'system:user:query' }],
      total: 1,
    });
    const wrapper = await mountRole();
    const dialog = await openPermissions(wrapper);
    wrapper.findComponent({ name: 'ElTree' }).vm.setCheckedKeys([11]);
    await nextTick();

    const input = dialog.querySelector('.perm-filter input');
    input.value = '不存在的权限';
    input.dispatchEvent(new Event('input', { bubbles: true }));
    await nextTick();
    await flushPromises();
    expect(visibleTreeText(dialog)).toBe('');

    await clickDialogButton(dialog, '确定');
    expect(shared.roleApi.assignPermissions).toHaveBeenCalledWith({ roleId: 1, permIds: [11] });
  });

  it('sends only numeric leaf ids', async () => {
    shared.permissionApi.getPermissionList.mockResolvedValueOnce({
      list: [
        { id: 11, name: '用户查询', authority: 'system:user:query' },
        { id: 12, name: '用户新增', authority: 'system:user:create' },
      ],
      total: 2,
    });
    shared.roleApi.getRoleDetail.mockResolvedValueOnce({ permissions: [{ id: 11 }] });
    const dialog = await openPermissions(await mountRole());
    expect(dialog.textContent).toContain('系统管理');

    await clickDialogButton(dialog, '确定');

    expect(shared.roleApi.assignPermissions).toHaveBeenCalledWith({ roleId: 1, permIds: [11] });
    for (const id of shared.roleApi.assignPermissions.mock.calls[0][0].permIds) {
      expect(typeof id).toBe('number');
    }
  });

  it('handles malformed authority and empty list', async () => {
    shared.permissionApi.getPermissionList.mockResolvedValueOnce({
      list: [{ id: 9, name: '无标识权限', authority: '' }],
      total: 1,
    });
    const dialog = await openPermissions(await mountRole());
    expect(dialog.textContent).toContain('未知');
    expect(dialog.textContent).toContain('无标识权限');

    await clickDialogButton(dialog, '取消');
    shared.permissionApi.getPermissionList.mockResolvedValueOnce({ list: [], total: 0 });
    const emptyDialog = await openPermissions(await mountRole());
    expect(emptyDialog.querySelector('.el-tree')).not.toBeNull();
    expect(emptyDialog.querySelectorAll('.el-tree-node__content')).toHaveLength(0);
  });

  it('handles non-string authority without crashing', async () => {
    shared.permissionApi.getPermissionList.mockResolvedValueOnce({
      list: [
        { id: 9, name: '数字标识权限', authority: 123 },
        { id: 10, name: '短标识权限', authority: 'system' },
        { id: 11, name: '缺失标识权限', authority: null },
      ],
      total: 3,
    });
    const wrapper = await mountRole();
    const dialog = await openPermissions(wrapper);
    expect(dialog.textContent).toContain('未知');
    expect(dialog.textContent).toContain('数字标识权限');

    wrapper.findComponent({ name: 'ElTree' }).vm.setCheckedKeys([9]);
    await clickDialogButton(dialog, '确定');
    expect(shared.roleApi.assignPermissions).toHaveBeenCalledWith({ roleId: 1, permIds: [9] });
  });

  it('does not keep stale checks on reopen', async () => {
    shared.permissionApi.getPermissionList.mockResolvedValue({
      list: [{ id: 11, name: '用户查询', authority: 'system:user:query' }],
      total: 1,
    });
    shared.roleApi.getRoleDetail.mockResolvedValueOnce({ permissions: [{ id: 11 }] });
    const wrapper = await mountRole();
    const firstDialog = await openPermissions(wrapper, 0);
    expect(firstDialog.textContent).toContain('系统管理');
    expect(firstDialog.querySelector('.el-tree-node.is-checked')).not.toBeNull();

    await clickDialogButton(firstDialog, '取消');
    shared.roleApi.getRoleDetail.mockResolvedValueOnce({ permissions: [] });
    const secondDialog = await openPermissions(wrapper, 1);
    expect(secondDialog.querySelector('.el-tree-node.is-checked')).toBeNull();
  });
});
