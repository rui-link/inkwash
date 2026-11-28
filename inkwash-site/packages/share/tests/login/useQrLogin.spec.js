import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { useQrLogin } from '../../src/login/useQrLogin.js';

const WEB_ORIGIN = 'https://inkwash.example';
const WEB_POLICY = {
  maxAutoRefresh: 3,
  delaysMs: [1000, 2000, 4000],
  qrVisible: true,
  origin: WEB_ORIGIN,
};
const ADMIN_POLICY = {
  maxAutoRefresh: Infinity,
  delaysMs: [0],
  qrVisible: true,
  origin: undefined,
};

function makeClient() {
  let sequence = 0;
  const sources = [];
  const client = {
    getQrCode: vi.fn(async () => {
      sequence += 1;
      return { captchaImage: `data:image/png;base64,qr-${sequence}`, captchaId: `qr-${sequence}` };
    }),
    checkQrCode: vi.fn(async () => ({ status: 'PENDING' })),
    createQrEventSource: vi.fn((qrCodeId, handlers) => {
      const source = { qrCodeId, handlers, close: vi.fn() };
      sources.push(source);
      return source;
    }),
    qrLogin: vi.fn(async () => ({})),
  };
  return { client, sources };
}

async function flush() {
  await vi.advanceTimersByTimeAsync(0);
}

describe('useQrLogin admin policy', () => {
  beforeEach(() => {
    vi.useFakeTimers();
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it('requests an admin QR code and refreshes immediately without a cap', async () => {
    const { client, sources } = makeClient();
    client.getQrCode.mockResolvedValue({ captchaImage: 'data:image/png;base64,qr', captchaId: 'qr-1' });
    const qr = useQrLogin({ client, origin: undefined, policy: ADMIN_POLICY, onSuccess: vi.fn() });

    await qr.start();

    expect(client.getQrCode).toHaveBeenCalledWith('admin');
    expect(qr.qrCodeId.value).toBe('qr-1');
    expect(qr.qrImage.value).toBe('data:image/png;base64,qr');

    for (let i = 0; i < 5; i += 1) {
      sources.at(-1).handlers.onExpired({ status: 'EXPIRED' });
      await flush();
    }

    expect(client.getQrCode).toHaveBeenCalledTimes(6);
    expect(qr.qrFailed.value).toBe(false);
  });

  it('closes the SSE stream when stopped', async () => {
    const { client, sources } = makeClient();
    const qr = useQrLogin({ client, origin: undefined, policy: ADMIN_POLICY, onSuccess: vi.fn() });
    await qr.start();

    qr.stop();

    expect(sources.at(-1).close).toHaveBeenCalledTimes(1);
  });
});

describe('useQrLogin web policy', () => {
  beforeEach(() => {
    vi.useFakeTimers();
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it('requests a web QR code with the current origin', async () => {
    const { client } = makeClient();
    const qr = useQrLogin({ client, origin: WEB_ORIGIN, policy: WEB_POLICY, onSuccess: vi.fn() });

    await qr.start();

    expect(client.getQrCode).toHaveBeenCalledWith('web', WEB_ORIGIN);
  });

  it('backs off 1000/2000/4000ms and stops after three refreshes', async () => {
    const { client, sources } = makeClient();
    client.getQrCode.mockResolvedValue({ captchaImage: 'data:image/png;base64,qr', captchaId: 'qr-1' });
    const qr = useQrLogin({ client, origin: WEB_ORIGIN, policy: WEB_POLICY, onSuccess: vi.fn() });
    await qr.start();

    const delays = [1000, 2000, 4000];
    for (const delay of delays) {
      const calls = client.getQrCode.mock.calls.length;
      sources.at(-1).handlers.onExpired({ status: 'EXPIRED' });
      expect(qr.qrStatus.value.status).toBe('expired');
      expect(vi.getTimerCount()).toBe(1);

      await vi.advanceTimersByTimeAsync(delay - 1);
      expect(client.getQrCode).toHaveBeenCalledTimes(calls);
      await vi.advanceTimersByTimeAsync(1);
      expect(client.getQrCode).toHaveBeenCalledTimes(calls + 1);
    }

    sources.at(-1).handlers.onExpired({ status: 'EXPIRED' });

    expect(vi.getTimerCount()).toBe(0);
    expect(client.getQrCode).toHaveBeenCalledTimes(4);
    expect(qr.qrFailed.value).toBe(true);
  });

  it('resets the refresh counter only when a new QR id arrives', async () => {
    const { client, sources } = makeClient();
    client.getQrCode.mockResolvedValue({ captchaImage: 'data:image/png;base64,qr', captchaId: 'qr-1' });
    const qr = useQrLogin({ client, origin: WEB_ORIGIN, policy: WEB_POLICY, onSuccess: vi.fn() });
    await qr.start();

    sources.at(-1).handlers.onExpired({ status: 'EXPIRED' });
    await vi.advanceTimersByTimeAsync(1000);
    sources.at(-1).handlers.onExpired({ status: 'EXPIRED' });
    await vi.advanceTimersByTimeAsync(2000);

    client.getQrCode.mockResolvedValue({ captchaImage: 'data:image/png;base64,qr-2', captchaId: 'qr-2' });
    await qr.start();
    expect(qr.qrCodeId.value).toBe('qr-2');

    const calls = client.getQrCode.mock.calls.length;
    sources.at(-1).handlers.onExpired({ status: 'EXPIRED' });
    await vi.advanceTimersByTimeAsync(999);
    expect(client.getQrCode).toHaveBeenCalledTimes(calls);
    await vi.advanceTimersByTimeAsync(1);
    expect(client.getQrCode).toHaveBeenCalledTimes(calls + 1);
  });

  it('refreshes immediately on a manual EXPIRED poll but still obeys the cap', async () => {
    const { client } = makeClient();
    client.getQrCode.mockResolvedValue({ captchaImage: 'data:image/png;base64,qr', captchaId: 'qr-1' });
    client.checkQrCode.mockResolvedValue({ status: 'EXPIRED' });
    const qr = useQrLogin({ client, origin: WEB_ORIGIN, policy: WEB_POLICY, onSuccess: vi.fn() });
    await qr.start();

    for (let i = 0; i < 3; i += 1) {
      await qr.refreshNow();
    }

    expect(client.getQrCode).toHaveBeenCalledTimes(4);

    await qr.refreshNow();

    expect(client.getQrCode).toHaveBeenCalledTimes(4);
    expect(qr.qrStatus.value.status).toBe('expired');
    expect(qr.qrFailed.value).toBe(false);
  });

  it('exchanges a CONFIRMED ticket then calls onSuccess and closes the stream', async () => {
    const { client, sources } = makeClient();
    const onSuccess = vi.fn(async () => {});
    const qr = useQrLogin({ client, origin: WEB_ORIGIN, policy: WEB_POLICY, onSuccess });
    await qr.start();

    const source = sources.at(-1);
    source.handlers.onConfirmed({ status: 'CONFIRMED', ticket: 'ticket-1' });
    await flush();

    expect(client.qrLogin).toHaveBeenCalledWith('ticket-1');
    expect(onSuccess).toHaveBeenCalledTimes(1);
    expect(source.close).toHaveBeenCalledTimes(1);
  });
});
