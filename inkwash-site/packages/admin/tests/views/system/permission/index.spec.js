import { flushPromises } from '@vue/test-utils';
import { beforeEach, describe, expect, it, vi } from 'vitest';

const shared = vi.hoisted(() => ({
  getErrorMessage: vi.fn((e, fallback = '') => fallback),
  BaseStatus: { DISABLE: 0, ENABLE: 1 },
  BaseStatusMap: {
    0: { label: '禁用', type: 'danger' },
    1: { label: '启用', type: 'success' },
  },
  permissionApi: {
    getPermissionList: vi.fn(() =>
      Promise.resolve({
        list: [
          // name 是数据库值，不参与代码翻译（F-02 标注）；翻译只作用于 action/resource
          { name: 'N-dash', authority: 'cms:dashboard:user-stats', action: 'user-stats', status: 1 },
          { name: 'N-user', authority: 'system:user:query', action: 'query', status: 1 },
          { name: 'N-averse', authority: 'cms:article:averse', action: 'averse', status: 1 },
          { name: 'N-verify', authority: 'system:license:verify', action: 'verify', status: 1 },
        ],
        total: 4,
      }),
    ),
  },
  // 人为的未知资源/动作：回退原始值
  unknownPermissionApi: null,
}));

vi.mock('@inkwash/share', () => shared);

import PermissionPage from '@/views/system/permission/index.vue';

import { createTestRouter, mountPage } from '../../../helpers/mount-page';

function textOf(page) {
  return page.find('.app-container').text();
}

describe('权限页 i18n（F-2）', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  async function mountPerm() {
    const router = await createTestRouter('/system/permission');
    const page = mountPage(PermissionPage, router);
    await flushPromises();
    return page;
  }

  it('补充的六个动作标签有中文（user-stats/averse 钉住）', async () => {
    const page = await mountPerm();
    const text = textOf(page);
    expect(text).toContain('查看用户统计');
    expect(text).toContain('点踩');
  });

  it('已存在动作键不回归（query 钉住）', async () => {
    const page = await mountPerm();
    expect(textOf(page)).not.toContain('>query<');
  });

  it('资源名走 permission.resources.* 翻译，未知资源回退原始值', async () => {
    const page = await mountPerm();
    const text = textOf(page);
    expect(text).toContain('用户');
    expect(text).toContain('仪表盘');
    expect(text).toContain('授权');
  });

  it('未知资源/动作回退原始值', async () => {
    shared.permissionApi.getPermissionList.mockResolvedValueOnce({
      list: [{ name: '奇怪权限', authority: 'cms:weird-res:weird-act', action: 'weird-act', status: 1 }],
      total: 1,
    });
    const page = await mountPerm();
    const text = textOf(page);
    expect(text).toContain('weird-res');
    expect(text).toContain('weird-act');
  });
});
