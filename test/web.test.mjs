// exact-yandex-mapkit's web box, without a browser: the view is made on a small fake DOM, as Exact's web host
// makes a package view (a constructor given its element and props, `setProps` on each update, `destroy`), and the
// suite checks what it says, then that the manifests, the Swift package and the example's Package.resolved agree. The
// Android and iOS maps are checked by building the example (test/checklist.md).
//
// usage: bun test/web.test.mjs
import { mkdtempSync, readFileSync, rmSync } from 'node:fs';
import { spawnSync } from 'node:child_process';
import { tmpdir } from 'node:os';
import { resolve } from 'node:path';
import { roster, implementation } from '../web/index.js';

const here = import.meta.dir;
let failures = 0;
const check = (name, ok, detail) => {
  if (!ok) failures++;
  console.log(`${ok ? 'PASS' : 'FAIL'} web ${name}${ok ? '' : `: ${detail}`}`);
};

/** Just enough of a DOM for the view: elements with children, text, attributes, classes and a style. */
function fakeDocument() {
  const make = (tag) => {
    const attrs = new Map(), classes = new Set();
    const el = {
      tagName: tag.toUpperCase(), children: [], style: {}, textContent: '', ownerDocument: doc, parent: null,
      append(...kids) { for (const k of kids) { k.parent = el; el.children.push(k); } },
      remove() { if (el.parent) el.parent.children = el.parent.children.filter((c) => c !== el); el.parent = null; },
      setAttribute(k, v) { attrs.set(k, String(v)); },
      getAttribute(k) { return attrs.get(k) ?? null; },
      classList: { toggle(c, on) { if (on) classes.add(c); else classes.delete(c); }, contains: (c) => classes.has(c) },
      set className(v) { classes.clear(); for (const c of v.split(' ').filter(Boolean)) classes.add(c); },
    };
    return el;
  };
  const doc = { createElement: make, head: null };
  doc.head = make('head');
  return doc;
}

const doc = fakeDocument(), element = doc.createElement('div');
const markers = JSON.stringify([{ id: 'a', lat: 41.3, lng: 69.2 }, { id: 'b', lat: 41.31, lng: 69.21 }, { lat: 1, lng: 2 }]);
const View = roster['yandex-map']?.view;
check('the roster serves yandex-map', typeof View === 'function', Object.keys(roster));
check('the implementation answers no names', JSON.stringify(implementation()) === '{}', JSON.stringify(implementation()));

const view = new View({ implementation: implementation(), element, props: { markers, polyline: 'abc' }, events: {}, view: '1' });
const box = element.children[0], detail = box.children[1];
check('the box is placed in the element', box?.classList.contains('exact-yandex-map'), element.children.length);
check('it counts markers with an id and names the route', detail.textContent === '2 markers and a route. The map draws on Android and iOS.', detail.textContent);
check('it is one image for a screen reader', box.getAttribute('role') === 'img' && box.getAttribute('aria-label') === 'Yandex map with 2 markers and a route', box.getAttribute('aria-label'));

view.setProps({ markers: 'not json', night: 'true', 'aria-label': 'Stations' });
check('malformed markers count as none', detail.textContent === '0 markers. The map draws on Android and iOS.', detail.textContent);
check('night darkens the box', box.classList.contains('night'), 'no night class');
check("the app's aria-label wins", box.getAttribute('aria-label') === 'Stations', box.getAttribute('aria-label'));

view.setProps({ markers: JSON.stringify([{ id: 'x' }]), night: false });
check('one marker is singular, and night clears', detail.textContent === '1 marker. The map draws on Android and iOS.' && !box.classList.contains('night'), detail.textContent);

view.destroy();
check('destroy removes the box', element.children.length === 0, element.children.length);

// The manifests agree: every implementation implements this interface and serves exactly its views.
const iface = JSON.parse(readFileSync(resolve(here, '../exact.json'), 'utf8'));
for (const platform of ['android', 'apple', 'web']) {
  const impl = JSON.parse(readFileSync(resolve(here, `../${platform}/exact.json`), 'utf8'));
  check(`${platform} implements ${iface.name}@^${iface.version.split('.').slice(0, 2).join('.')}`, impl.implements === `${iface.name}@^${iface.version.split('.').slice(0, 2).join('.')}`, impl.implements);
  check(`${platform} serves the declared views`, JSON.stringify(impl.views) === JSON.stringify(Object.keys(iface.views)), impl.views);
}
const android = JSON.parse(readFileSync(resolve(here, '../android/exact.json'), 'utf8'));
check('the Maven coordinate is pinned', android.maven.every((m) => /^[\w.-]+:[\w.-]+:\d[\w.-]*$/.test(m) && !/[+\[\]]|SNAPSHOT/.test(m)), android.maven);

const apple = JSON.parse(readFileSync(resolve(here, '../apple/exact.json'), 'utf8'));
check('the Swift package is pinned to an exact version', apple.swiftPackages.every((p) => /^https:\/\//.test(p.url) && /^\d+\.\d+\.\d+(-[\w.-]+)?$/.test(p.exactVersion)), apple.swiftPackages);
const manifest = readFileSync(resolve(here, '../apple/ExactYandexMapKitIOS/Package.swift'), 'utf8');
check('the MapKit binary is checksummed', /binaryTarget\([^)]*url: "https:\/\/[^"]+\.zip",\s*checksum: "[0-9a-f]{64}"/s.test(manifest), 'no url + checksum binaryTarget');
const resolved = JSON.parse(readFileSync(resolve(here, '../example/Package.resolved'), 'utf8'));
check('the example locks the Swift package exact.json names', apple.swiftPackages.every((p) => resolved.pins.some((pin) => pin.location === p.url && pin.state.version === p.exactVersion && /^[0-9a-f]{40}$/.test(pin.state.revision))), resolved.pins);
// The revision the local mirror makes from apple/ExactYandexMapKitIOS is the one the example pins: an edit to the
// Swift package without `local-spm-mirror.sh` and `bun exact.mjs lock` fails here.
const mirrorDir = mkdtempSync(resolve(tmpdir(), 'yandex-spm-'));
const mirrored = spawnSync('sh', [resolve(here, '../apple/local-spm-mirror.sh'), '--print'], { encoding: 'utf8', env: { ...process.env, SPM_MIRROR_DIR: mirrorDir } });
rmSync(mirrorDir, { recursive: true, force: true });
const revision = mirrored.stdout.trim().split(' ').at(-1);
check('the example pins the Swift package as it is now', mirrored.status === 0 && resolved.pins.some((pin) => pin.state.revision === revision), mirrored.stderr || revision);

console.log(failures ? `${failures} failed` : 'all passed');
process.exit(failures ? 1 : 0);
