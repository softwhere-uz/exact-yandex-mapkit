// exact-yandex-mapkit on the web: no Yandex map yet. `yandex-map` draws a static
// box in the map's place that says the map is native-only and how many markers and
// badges (and whether a route, solid or estimated) the app gave it, so a web build
// lays out and verifies the same screen as Android and iOS. It raises no events.
//
// Props are strings (`markers` and `badges` are JSON arrays); a malformed value
// counts as none.

const STYLE = `
.exact-yandex-map { position: absolute; inset: 0; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 6px; padding: 16px; box-sizing: border-box; text-align: center; font: 14px system-ui, sans-serif; background: #e9eef2; color: #3b4450; background-image: linear-gradient(#d9e1e7 1px, transparent 1px), linear-gradient(90deg, #d9e1e7 1px, transparent 1px); background-size: 32px 32px; }
.exact-yandex-map.night { background-color: #1d232b; color: #c9d1db; background-image: linear-gradient(#28303a 1px, transparent 1px), linear-gradient(90deg, #28303a 1px, transparent 1px); }
.exact-yandex-map strong { font-size: 15px; }
`;
let styled = null;

const countEntries = (text) => {
  try {
    const list = JSON.parse(text || '[]');
    return Array.isArray(list) ? list.filter((m) => typeof m?.id === 'string' && m.id !== '').length : 0;
  } catch { return 0; }
};
const truthy = (v) => v === true || v === 'true' || v === '1';
const plural = (n, one, many) => `${n} ${n === 1 ? one : many}`;
// "a", "a and b", "a, b and c".
const listed = (parts) => (parts.length < 2 ? parts.join('') : `${parts.slice(0, -1).join(', ')} and ${parts.at(-1)}`);

class YandexMapBox {
  constructor({ element, props }) {
    const doc = element.ownerDocument;
    if (styled !== doc) { const s = doc.createElement('style'); s.textContent = STYLE; doc.head.append(s); styled = doc; }
    element.style.position ||= 'relative';
    this.box = doc.createElement('div');
    this.box.className = 'exact-yandex-map';
    this.box.setAttribute('role', 'img');
    this.title = doc.createElement('strong');
    this.title.textContent = 'Yandex map';
    this.detail = doc.createElement('span');
    this.box.append(this.title, this.detail);
    element.append(this.box);
    this.setProps(props);
  }

  setProps(props) {
    const markers = countEntries(props.markers), badges = countEntries(props.badges);
    const route = typeof props.polyline === 'string' && props.polyline.trim() !== '';
    const parts = [plural(markers, 'marker', 'markers')];
    if (badges > 0) parts.push(plural(badges, 'badge', 'badges'));
    if (route) parts.push(truthy(props.polylineDash) ? 'an estimated route' : 'a route');
    this.detail.textContent = `${listed(parts)}. The map draws on Android and iOS.`;
    this.box.classList.toggle('night', truthy(props.night));
    this.box.setAttribute('aria-label', props['aria-label'] || `Yandex map with ${listed(parts)}`);
  }

  destroy() { this.box.remove(); }
}

export const roster = { 'yandex-map': { view: YandexMapBox } };

export function implementation() {
  return {};
}
