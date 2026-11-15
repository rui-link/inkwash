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
import { mount } from '@vue/test-utils';
import { beforeEach, describe, expect, it, vi } from 'vitest';

const shared = vi.hoisted(() => ({
  edition: 'trial',
  maxUsers: null,
}));

vi.mock('@inkwash/share', () => ({
  useLicenseStore: () => ({
    get edition() {
      return shared.edition;
    },
    get maxUsers() {
      return shared.maxUsers;
    },
  }),
}));

import { useLicenseLabels } from '@/composables/useLicenseLabels';
import i18n from '@/locale/index';

// useI18n() must run inside setup, so the composable is exercised through a probe.
const Probe = {
  setup() {
    const { editionLabel, maxUsersLabel } = useLicenseLabels();
    return { editionLabel, maxUsersLabel };
  },
  template: '<span>{{ editionLabel }}|{{ maxUsersLabel }}</span>',
};

function render() {
  return mount(Probe, { global: { plugins: [i18n] } });
}

describe('useLicenseLabels - 档位标签 (F-07)', () => {
  beforeEach(() => {
    i18n.global.locale.value = 'en';
    shared.edition = 'trial';
    shared.maxUsers = null;
  });

  it('已知档位取 i18n 标签', () => {
    shared.edition = 'enterprise';
    expect(render().text()).toContain('Enterprise');
  });

  it('档位为空时返回空串，不拼出 license.undefined', () => {
    shared.edition = '';
    expect(render().text()).toContain('|');
    expect(render().text()).not.toContain('license.undefined');
    expect(render().text().startsWith('|')).toBe(true);
  });

  it('未知档位回退为原始值', () => {
    shared.edition = 'gold';
    expect(render().text()).toContain('gold');
  });

  it('maxUsers 为空时显示不限', () => {
    shared.maxUsers = null;
    expect(render().text()).toContain('Unlimited');
  });
});
