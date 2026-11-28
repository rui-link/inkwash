import { describe, expect, it } from 'vitest';

import { hasAuthority } from '../../src/utils/permission.js';

describe('hasAuthority (review site#12)', () => {
  const auth = (perms = [], roles = []) => ({ isAdmin: false, perms, roles });

  it('grants everything when isAdmin, whatever the requested value', () => {
    const admin = { isAdmin: true, perms: [], roles: [] };
    expect(hasAuthority(admin, 'cms:article:delete', 'perms')).toBe(true);
    expect(hasAuthority(admin, [], 'roles')).toBe(true);
  });

  it('matches a permission string against perms', () => {
    expect(hasAuthority(auth(['cms:article:list']), 'cms:article:list', 'perms')).toBe(true);
    expect(hasAuthority(auth(['cms:article:list']), 'cms:article:delete', 'perms')).toBe(false);
  });

  it('grants when any requested permission is in perms', () => {
    const user = auth(['cms:article:list']);
    expect(hasAuthority(user, ['cms:article:delete', 'cms:article:list'], 'perms')).toBe(true);
    expect(hasAuthority(user, ['cms:article:delete', 'system:user:query'], 'perms')).toBe(false);
  });

  it('rejects empty or missing requested values', () => {
    const user = auth(['cms:article:list']);
    expect(hasAuthority(user, '', 'perms')).toBe(false);
    expect(hasAuthority(user, [], 'perms')).toBe(false);
    expect(hasAuthority(user, null, 'perms')).toBe(false);
    expect(hasAuthority(user, undefined, 'perms')).toBe(false);
    expect(hasAuthority({ isAdmin: false }, 'cms:article:list', 'perms')).toBe(false);
  });

  it('applies the same rules to roles', () => {
    const user = auth([], ['ROLE_ADMIN']);
    expect(hasAuthority(user, 'ROLE_ADMIN', 'roles')).toBe(true);
    expect(hasAuthority(user, ['ROLE_USER', 'ROLE_ADMIN'], 'roles')).toBe(true);
    expect(hasAuthority(user, 'ROLE_USER', 'roles')).toBe(false);
    expect(hasAuthority(user, [], 'roles')).toBe(false);
    expect(hasAuthority({ isAdmin: false }, 'ROLE_ADMIN', 'roles')).toBe(false);
  });

  it('does not grant requested wildcards to non-admins', () => {
    const user = auth();
    expect(hasAuthority(user, '*:*', 'perms')).toBe(false);
    expect(hasAuthority(user, '*:*:*', 'perms')).toBe(false);
    expect(hasAuthority(user, '*', 'roles')).toBe(false);
  });

  it('does not treat stored wildcard tokens as grants', () => {
    expect(hasAuthority(auth(['*:*:*']), 'cms:article:delete', 'perms')).toBe(false);
    expect(hasAuthority(auth([], ['*']), 'ROLE_ADMIN', 'roles')).toBe(false);
  });

  it('grants wildcards only via isAdmin', () => {
    const admin = { isAdmin: true, perms: [], roles: [] };
    expect(hasAuthority(admin, '*:*', 'perms')).toBe(true);
    expect(hasAuthority(admin, '*', 'roles')).toBe(true);
  });
});
