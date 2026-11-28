import { mkdtemp, rm } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join, resolve } from 'node:path';

import { build } from 'vite';
import { describe, expect, it } from 'vitest';

describe('share library build', () => {
  it('does not warn about ineffective dynamic imports', async () => {
    const outDir = await mkdtemp(join(tmpdir(), 'inkwash-share-build-'));
    const warnings = [];

    try {
      await build({
        configFile: resolve(process.cwd(), 'packages/share/vite.config.js'),
        logLevel: 'silent',
        build: { outDir, emptyOutDir: true },
        customLogger: {
          info() {},
          warn(message) {
            warnings.push(String(message));
          },
          error(message) {
            console.error(message);
          },
          debug() {},
        },
      });
    } finally {
      await rm(outDir, { recursive: true, force: true });
    }

    expect(warnings.join('\n')).not.toContain('INEFFECTIVE_DYNAMIC_IMPORT');
  }, 30000);
});
