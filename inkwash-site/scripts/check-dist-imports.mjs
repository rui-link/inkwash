#!/usr/bin/env node
/**
 * Fail the build when a production chunk keeps a bare module specifier
 * (for example `@inkwash/share`): browsers cannot resolve those, so the
 * page dies at runtime even though `vite build` succeeded.
 *
 * Usage: node scripts/check-dist-imports.mjs <dist-dir> [...more dist dirs]
 */
import { readdirSync, readFileSync, statSync } from 'node:fs';
import { join, relative } from 'node:path';
import process from 'node:process';
import vm from 'node:vm';

const roots = process.argv.slice(2);
if (roots.length === 0) {
  console.error('usage: node scripts/check-dist-imports.mjs <dist-dir> [...more dist dirs]');
  process.exit(2);
}

function walk(dir) {
  return readdirSync(dir).flatMap((name) => {
    const path = join(dir, name);
    return statSync(path).isDirectory() ? walk(path) : [path];
  });
}

let violations = 0;
let parsed = 0;

for (const root of roots) {
  for (const file of walk(root).filter((path) => path.endsWith('.js'))) {
    const code = readFileSync(file, 'utf8');
    let module;
    try {
      module = new vm.SourceTextModule(code, { identifier: file });
    } catch (error) {
      console.error(`SYNTAX ${relative(process.cwd(), file)}: ${error.message}`);
      violations += 1;
      continue;
    }
    parsed += 1;
    for (const request of module.moduleRequests) {
      const specifier = typeof request === 'string' ? request : request.specifier;
      const isRelativeOrAbsolute =
        specifier.startsWith('./') || specifier.startsWith('../') || specifier.startsWith('/');
      if (!isRelativeOrAbsolute) {
        console.error(`BARE ${relative(process.cwd(), file)} -> ${specifier}`);
        violations += 1;
      }
    }
  }
}

console.log(`checked ${parsed} chunks, ${violations} problem(s)`);
process.exit(violations === 0 ? 0 : 1);
