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

/**
 * 将登录后的 redirect 参数收敛为站内路径。
 * 采用 URL 解析比较 origin；解析失败时只放行以单个 / 开头的站内路径。
 *
 * @param {unknown} value 原始 redirect 参数
 * @param {string} currentOrigin 当前站点 origin
 * @returns {string}
 */
export function sanitizeRedirect(value, currentOrigin) {
  if (!value || typeof value !== 'string') return '/';
  try {
    const url = new URL(value, currentOrigin);
    if (url.origin !== currentOrigin) return '/';
    const path = url.pathname + url.search + url.hash;
    if (!path.startsWith('/')) return '/';
    return path;
  } catch {
    if (value.startsWith('/') && !value.startsWith('//')) return value;
    return '/';
  }
}
