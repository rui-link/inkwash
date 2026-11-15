import { useLicenseStore } from '@inkwash/share';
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
import { computed } from 'vue';
import { useI18n } from 'vue-i18n';

export function useLicenseLabels() {
  const { t } = useI18n();
  const licenseStore = useLicenseStore();

  const editionLabel = computed(() => {
    const edition = licenseStore.edition;
    // 未加载/未知档位不要拼出 "license.undefined" 之类的键（review site F-07）
    if (!edition) return '';
    const key = 'license.' + edition;
    const translated = t(key);
    return translated !== key ? translated : edition;
  });

  const maxUsersLabel = computed(() =>
    licenseStore.maxUsers === null || licenseStore.maxUsers === undefined
      ? t('license.unlimited')
      : licenseStore.maxUsers,
  );

  return { licenseStore, editionLabel, maxUsersLabel };
}
