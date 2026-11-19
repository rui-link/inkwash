import { describe, expect, it } from 'vitest';

import http from '../../src/http/index.js';

const requestInterceptor = http.interceptors.request.handlers[0].fulfilled;

describe('multipart content type', () => {
  it('drops a caller-supplied content type for FormData so the browser sets the boundary', () => {
    const body = new FormData();
    body.set('file', new File(['x'], 'a.png', { type: 'image/png' }));
    const headers = {
      'Content-Type': 'multipart/form-data',
      'content-type': 'multipart/form-data',
    };
    const config = { data: body, headers };

    const result = requestInterceptor(config);

    expect(result).toBe(config);
    expect(headers['Content-Type']).toBeUndefined();
    expect(headers['content-type']).toBeUndefined();
    expect(config.data).toBe(body);
  });

  it('keeps an explicit content type for non-FormData bodies', () => {
    const headers = { 'Content-Type': 'application/json' };

    requestInterceptor({ data: { a: 1 }, headers });

    expect(headers['Content-Type']).toBe('application/json');
  });
});
