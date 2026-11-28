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
import { existsSync, readFileSync, readdirSync, statSync } from 'node:fs';
import { join, relative } from 'node:path';

import { describe, expect, it } from 'vitest';

import { PHONE_PATTERN, isPhone } from '../../src/utils/validate.js';

const PACKAGES_DIR = join(import.meta.dirname, '..', '..', '..');
const PHONE_LITERAL = '/^1[3-9]\\d{9}$/';

function sourceFiles(dir) {
  const found = [];
  for (const entry of readdirSync(dir, { withFileTypes: true })) {
    if (entry.name === 'node_modules' || entry.name === 'dist') continue;
    const path = join(dir, entry.name);
    if (entry.isDirectory()) found.push(...sourceFiles(path));
    else if (/\.(js|vue)$/.test(entry.name)) found.push(path);
  }
  return found;
}

/** Production sources only — tests are excluded on purpose. */
function allProductionSources() {
  const files = [];
  for (const entry of readdirSync(PACKAGES_DIR, { withFileTypes: true })) {
    if (!entry.isDirectory()) continue;
    const src = join(PACKAGES_DIR, entry.name, 'src');
    if (existsSync(src)) files.push(...sourceFiles(src));
  }
  return files;
}

describe('shared phone validation (review site#13)', () => {
  it('accepts an 11-digit mainland number starting with 1[3-9]', () => {
    expect(isPhone('13800138000')).toBe(true);
    expect(isPhone('19912345678')).toBe(true);
    expect(PHONE_PATTERN.test('13800138000')).toBe(true);
  });

  it('rejects short, long and 12... numbers', () => {
    expect(isPhone('1380013800')).toBe(false);
    expect(isPhone('138001380000')).toBe(false);
    expect(isPhone('12800138000')).toBe(false);
    expect(PHONE_PATTERN.test('1380013800')).toBe(false);
    expect(PHONE_PATTERN.test('12800138000')).toBe(false);
  });

  it('declares the phone literal only in the shared validator', () => {
    const owners = allProductionSources()
      .filter((file) => readFileSync(file, 'utf8').includes(PHONE_LITERAL))
      .map((file) => relative(PACKAGES_DIR, file).replace(/\\/g, '/'))
      .sort();
    expect(owners).toEqual(['share/src/utils/validate.js']);
  });
});
