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
// 主题运行时唯一数据源（review vue#7）：此前 share 的 app store 与 admin 的
// settings store 各持一份 useStorage('inkwash-theme') 的 ref，同页面互不知晓。
// 运行时 state 收敛到此处；admin 端仍走其 settings store（含服务端偏好同步），
// key 保留 'inkwash-theme' 一个。
import { ref } from 'vue';

const STORAGE_KEY = 'inkwash-theme';
const DEFAULT_THEME = 'sky-blue';

function readStoredTheme() {
  try {
    return localStorage.getItem(STORAGE_KEY);
  } catch {
    return null;
  }
}

// 模块级单例：入口 main.js 初始化一次，ThemeSwitcher 与页面读取同一 ref
export const theme = ref(readStoredTheme() || DEFAULT_THEME);

export function applyTheme() {
  document.documentElement?.setAttribute('data-theme', theme.value);
}

export function setTheme(newTheme) {
  theme.value = newTheme || DEFAULT_THEME;
  try {
    localStorage.setItem(STORAGE_KEY, theme.value);
  } catch {
    /* ignore */
  }
  applyTheme();
}

export function initTheme() {
  theme.value = readStoredTheme() || DEFAULT_THEME;
  applyTheme();
}

export function useTheme() {
  return { theme, setTheme, applyTheme, initTheme };
}
