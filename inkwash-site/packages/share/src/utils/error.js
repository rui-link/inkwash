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
import i18n from '../locale/index.js';

// 后端 ProblemDetail 的 detail 可能是 i18n key 而非本地化文案（契约缺口，
// review site#4）：形态是 `error.article.submit_requires_draft` 这类点分段
// 小写串。已收录进语言包的 key 翻译，未收录的按原样展示，自然语言不受影响。
const I18N_KEY_RE = /^[a-z][a-z0-9_]*(\.[a-z][a-z0-9_]*)+$/;

function resolveMessageKey(text) {
  if (typeof text === 'string' && I18N_KEY_RE.test(text) && i18n.global.te(text)) {
    return i18n.global.t(text);
  }
  return text;
}

export function getErrorMessage(err, fallback = '') {
  const data = err?.response?.data;
  if (data != null) {
    if (typeof data === 'string' && data) return resolveMessageKey(data);
    if (data.detail) return resolveMessageKey(data.detail);
    if (data.message) return resolveMessageKey(data.message);
    if (data.msg) return resolveMessageKey(data.msg);
    if (data.warning) return resolveMessageKey(data.warning);
  }
  return err?.message || fallback;
}

export function isLicenseError(data) {
  return !!data && (data.code === 40003 || data.requireLicense === true);
}
