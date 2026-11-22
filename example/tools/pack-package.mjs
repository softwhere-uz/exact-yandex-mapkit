// Packs the package one directory up as a registry would carry it (`bun pm pack`, which keeps only package.json's
// `files`) into vendor/, then installs it. The example depends on that tarball by path rather than on `file:..`:
// a `file:` directory dependency is the whole directory, and this one holds the example itself, so Bun would copy
// the app into its own node_modules and Exact's install check would never match it.
//
// usage (from example/): bun tools/pack-package.mjs   — after every edit to the package's sources
import { mkdirSync, readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { spawnSync } from 'node:child_process';

const app = resolve(import.meta.dir, '..'), pkg = resolve(app, '..'), vendor = resolve(app, 'vendor');
const run = (cmd, args, cwd) => {
  const r = spawnSync(cmd, args, { cwd, stdio: 'inherit' });
  if (r.status !== 0) process.exit(r.status ?? 1);
};
const { name, version } = JSON.parse(readFileSync(resolve(pkg, 'package.json'), 'utf8'));
mkdirSync(vendor, { recursive: true });
run('bun', ['pm', 'pack', '--destination', vendor, '--quiet'], pkg);
// A tarball's install is a snapshot: --force takes the new one even though its name did not change.
run('bun', ['install', '--force'], app);
console.log(`installed ${name}@${version} from vendor/${name}-${version}.tgz`);
