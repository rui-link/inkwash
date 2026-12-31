import { useStorage } from '@vueuse/core';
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
import { defineStore } from 'pinia';
import { computed } from 'vue';

// Theme definitions with metadata. `primary` is the interactive accent,
// `secondary` the page ground, `surface` the card surface — used by theme pickers.
export const THEMES = [
  {
    id: 'chinese-red',
    name: '朱砂印',
    nameEn: 'Vermilion Seal',
    primary: '#a62d22',
    secondary: '#fcf5f0',
    surface: '#fffdfb',
    description: '朱砂宣纸，印章风骨',
  },
  {
    id: 'sky-blue',
    name: '天青瓷',
    nameEn: 'Celadon Sky',
    primary: '#1d6f8f',
    secondary: '#f4f7f9',
    surface: '#ffffff',
    description: '青花留白，现代格律',
  },
  {
    id: 'natural-green',
    name: '竹影',
    nameEn: 'Bamboo Grove',
    primary: '#3e7550',
    secondary: '#f4f7f1',
    surface: '#fdfefb',
    description: '竹叶和纸，自然温润',
  },
  {
    id: 'harvest-yellow',
    name: '金秋',
    nameEn: 'Amber Archive',
    primary: '#945b10',
    secondary: '#fcf7ec',
    surface: '#fffdf7',
    description: '暖金古籍，典藏雅致',
  },
  {
    id: 'ink-dark',
    name: '玄墨',
    nameEn: 'Ink Atelier',
    primary: '#e8a87c',
    secondary: '#090b11',
    surface: '#141823',
    description: '玄墨鎏金，冰蓝微光',
  },
];

export const useAppStore = defineStore('app', () => {
  const device = useStorage('inkwash-device', 'desktop');
  const size = useStorage('inkwash-size', 'default');
  const locale = useStorage('inkwash-locale', 'zh-CN');
  const menuStatus = useStorage('inkwash-menu-status', 'opened');
  const isMobile = computed(() => device.value === 'mobile');

  function toggleDevice(val) {
    device.value = val || (device.value === 'desktop' ? 'mobile' : 'desktop');
  }

  function changeSize(val) {
    size.value = val;
  }
  function changeLocale(val) {
    locale.value = val;
  }

  function toggleMenuBar() {
    menuStatus.value = menuStatus.value === 'opened' ? 'closed' : 'opened';
  }
  function openMenuBar() {
    menuStatus.value = 'opened';
  }
  function closeMenuBar() {
    menuStatus.value = 'closed';
  }

  const activeTopMenuPath = useStorage('inkwash-activeTopMenuPath', '');
  function activeTopMenu(val) {
    activeTopMenuPath.value = val;
  }

  // Theme management moved out (review vue#7): the admin settings store owns
  // the runtime theme for admin, and each app keeps its own local source —
  // sharing one state ref across packages silently drifted (two useStorage
  // refs on the same key never sync within a page).
  return {
    device,
    size,
    locale,
    menuStatus,
    isMobile,
    toggleDevice,
    changeSize,
    changeLocale,
    toggleMenuBar,
    openMenuBar,
    closeMenuBar,
    activeTopMenuPath,
    activeTopMenu,
  };
});
