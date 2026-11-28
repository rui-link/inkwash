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
 * 创建 OAuth 弹窗 postMessage 处理器。
 * 只接受来自本视图打开的弹窗且 origin 同源的成功消息；
 * onSuccess 由视图负责建立会话、提示与跳转。
 *
 * @param {{ popup: Window|null, currentOrigin: string, onSuccess: () => void }} options
 * @returns {(event: MessageEvent) => void}
 */
export function createOAuthMessageHandler({ popup, currentOrigin, onSuccess }) {
  return (event) => {
    if (event.source !== popup) return;
    // 弹窗被同域页面 resume 时 event.source 仍可能命中：origin 必须同源 (review site#8)
    if (event.origin !== currentOrigin) return;
    if (event.data?.status === 'ok') {
      onSuccess();
    }
  };
}
