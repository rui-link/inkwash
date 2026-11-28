// @vitest-environment node
import { readFileSync } from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

import { describe, expect, it } from 'vitest';

const root = fileURLToPath(new URL('../../../../../', import.meta.url));
const read = (file) => readFileSync(path.join(root, file), 'utf8');

describe('documentation facts match code', () => {
  const systemDesign = read('reference/system-design.md');

  it('root READMEs do not claim axios-retry', () => {
    expect(read('README.md')).not.toContain('axios-retry');
    expect(read('README.zh-CN.md')).not.toContain('axios-retry');
  });

  it('runtime view names the real executors instead of denying custom threads', () => {
    expect(systemDesign).not.toContain('当前无自定义线程池');
    expect(systemDesign).toContain('taskExecutor');
    expect(systemDesign).toContain('InvokeInfoConfig');
  });

  it('does not claim UserServiceImpl injects the security TokenService FQN', () => {
    expect(/UserServiceImpl[^\n]*security\.service\.TokenService/.test(systemDesign)).toBe(false);
    expect(systemDesign).not.toContain('发令牌例外见');
  });

  it('states precise single-flight semantics in section 6.1', () => {
    const section = systemDesign.split(/^###\s/m).find((chunk) => chunk.startsWith('6.1 '));
    expect(section).toBeDefined();
    expect(section).toContain('single-flight');
    expect(section).toContain('silent: true');
    expect(section).toContain('不通知');
    expect(section).toContain('只通知一次');
    expect(section).toContain('不重放');
    expect(systemDesign).toContain('__skipAuthRefresh');
    expect(systemDesign).toContain('forceLogout');
  });
});
