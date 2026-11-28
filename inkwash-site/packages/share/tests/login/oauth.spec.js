import { describe, expect, it, vi } from 'vitest';

import { createOAuthMessageHandler } from '../../src/login/oauth.js';

const ORIGIN = 'https://inkwash.example';

function setup() {
  const popup = { close: vi.fn() };
  const onSuccess = vi.fn();
  const handler = createOAuthMessageHandler({ popup, currentOrigin: ORIGIN, onSuccess });
  return { popup, onSuccess, handler };
}

describe('createOAuthMessageHandler', () => {
  it('calls onSuccess when source and origin both match', () => {
    const { popup, onSuccess, handler } = setup();

    handler({ source: popup, origin: ORIGIN, data: { status: 'ok' } });

    expect(onSuccess).toHaveBeenCalledTimes(1);
  });

  it('ignores messages from another window', () => {
    const { onSuccess, handler } = setup();

    handler({ source: { close: vi.fn() }, origin: ORIGIN, data: { status: 'ok' } });

    expect(onSuccess).not.toHaveBeenCalled();
  });

  it('ignores messages from another origin', () => {
    const { popup, onSuccess, handler } = setup();

    handler({ source: popup, origin: 'https://evil.example', data: { status: 'ok' } });

    expect(onSuccess).not.toHaveBeenCalled();
  });

  it('ignores matching messages that are not a successful login', () => {
    const { popup, onSuccess, handler } = setup();

    handler({ source: popup, origin: ORIGIN, data: { status: 'error' } });

    expect(onSuccess).not.toHaveBeenCalled();
  });
});
