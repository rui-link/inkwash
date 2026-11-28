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
import { ref } from 'vue';

const MAX_DELAY_MS = 5000;

/**
 * 统一的扫码登录流程：SSE 订阅、手动轮询、CONFIRMED 换票与 EXPIRED 刷新。
 * 产品差异通过 policy 注入：
 * - maxAutoRefresh：admin Infinity / web 3
 * - delaysMs：admin [0] / web [1000, 2000, 4000]（外层封顶 5000ms）
 *
 * @param {{
 *   client: {
 *     getQrCode: Function,
 *     checkQrCode: Function,
 *     createQrEventSource: Function,
 *     qrLogin: Function,
 *   },
 *   origin?: string,
 *   policy: { maxAutoRefresh: number, delaysMs: number[], qrVisible: boolean, origin?: string },
 *   onSuccess: () => Promise<void>|void,
 *   onError?: (error: unknown) => void,
 * }} options
 */
export function useQrLogin({ client, origin, policy, onSuccess, onError }) {
  const { maxAutoRefresh = 0, delaysMs = [0] } = policy ?? {};
  const targetOrigin = origin ?? policy?.origin;

  const qrCodeId = ref('');
  const qrImage = ref('');
  const qrStatus = ref({ status: 'idle' });
  const qrFailed = ref(false);

  let eventSource = null;
  let refreshTimer = null;
  let autoRefreshCount = 0;

  function setStatus(status, extra) {
    qrStatus.value = extra ? { status, ...extra } : { status };
  }

  function closeSse() {
    if (eventSource) {
      eventSource.close();
      eventSource = null;
    }
  }

  function clearRefreshTimer() {
    if (refreshTimer) {
      clearTimeout(refreshTimer);
      refreshTimer = null;
    }
  }

  function stop() {
    clearRefreshTimer();
    closeSse();
  }

  function scheduleRefresh() {
    const index = Math.min(autoRefreshCount - 1, delaysMs.length - 1);
    const delay = Math.min(delaysMs[index] ?? 0, MAX_DELAY_MS);
    refreshTimer = setTimeout(() => {
      refreshTimer = null;
      start();
    }, delay);
  }

  function handleSseExpired() {
    setStatus('expired');
    qrImage.value = '';
    if (autoRefreshCount >= maxAutoRefresh) {
      qrFailed.value = true;
      return;
    }
    autoRefreshCount += 1;
    scheduleRefresh();
  }

  async function handleSseConfirmed(data) {
    stop();
    setStatus('success');
    try {
      await client.qrLogin(data.ticket);
      await onSuccess();
    } catch (e) {
      onError?.(e);
      qrFailed.value = true;
      start();
    }
  }

  async function start() {
    stop();
    try {
      // admin 只传 client；web 还需带上发起扫码的 origin
      const res =
        targetOrigin === undefined ? await client.getQrCode('admin') : await client.getQrCode('web', targetOrigin);
      const image = res.captchaImage || res.image || res.data?.captchaImage || '';
      const id = res.captchaId || res.id || res.data?.captchaId || '';
      qrImage.value = image;
      // 只有新的二维码 id 到达时才清零计数，EXPIRED 本身不计为重置
      if (id && id !== qrCodeId.value) {
        autoRefreshCount = 0;
      }
      qrCodeId.value = id;
      qrFailed.value = !image;
      setStatus(image ? 'pending' : 'idle');
      if (image && id) {
        eventSource = client.createQrEventSource(id, {
          onConfirmed: handleSseConfirmed,
          onExpired: handleSseExpired,
        });
      }
    } catch (e) {
      console.error('Failed to fetch QR code:', e);
      qrFailed.value = true;
    }
  }

  async function refreshNow() {
    if (!qrImage.value || !qrCodeId.value) {
      await start();
      return;
    }
    try {
      const res = await client.checkQrCode({ qrCodeId: qrCodeId.value });
      if (res.status === 'CONFIRMED') {
        setStatus('success');
        try {
          await client.qrLogin(res.ticket);
          await onSuccess();
        } catch {
          setStatus('checkFailed');
        }
      } else if (res.status === 'SCANNED') {
        setStatus('scanned', { nickname: res.nickname, phone: res.phone });
      } else if (res.status === 'EXPIRED') {
        setStatus('expired');
        qrImage.value = '';
        // 手动轮询立即刷新，但仍与 SSE 共用同一个上限
        if (autoRefreshCount < maxAutoRefresh) {
          autoRefreshCount += 1;
          await start();
        }
      } else {
        setStatus('pending');
      }
    } catch {
      setStatus('checkFailed');
    }
  }

  return { qrCodeId, qrImage, qrStatus, qrFailed, start, refreshNow, stop };
}
