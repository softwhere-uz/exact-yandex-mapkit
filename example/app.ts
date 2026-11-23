import type { Answer, Result, Sources } from './app.contract.d.ts';

export const grants = '';

// The Yandex MapKit key: read from the build's environment (or the gitignored .env.local), never committed.
// The same variable app.json names for the package's `config.android.apiKey`, which a release build requires.
const YANDEX_KEY = import.meta.env.YANDEX_MAPKIT_API_KEY ?? '';

type Station = { id: string; lat: number; lng: number; kind: string; status: string; label: string };

// Power tier → 0.3's ring style; colour is the status alone.
const RINGS: Record<string, string> = { ac: 'thin', dc: 'thick', ultra: 'halo', hybrid: 'split' };
const KINDS = Object.keys(RINGS);
const STATUSES = ['available', 'busy', 'offline', 'unknown'];
const PLACES = ['Amir Temur', 'Chorsu', 'Yunusobod', 'Chilonzor', 'Mirzo Ulugbek', 'Sergeli', 'Olmazor', 'Shayxontohur',
  'Yakkasaroy', 'Mirobod', 'Uchtepa', 'Bektemir', 'Yashnobod', 'Minor', 'Tashkent City', 'Magic City'];

// Logo pins: a small PNG inline, and one image the map downloads.
const LOGO_DATA = 'data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAADAAAAAwCAIAAADYYG7QAAAApUlEQVR42u3Y0QmAMAwEUHdxGUd3q/glKNjamktyyB0d4FFKSW5Zt53qLAIJZGcoQHZJPcivQYLsHoG6mmIQUAMA2VMECtO4QNZIDcjaEShS8wVk3dCBRoIERWvmQAmaCVCOJg8EftRp1zMEytS8g5I1UQOa558MBBENaIwgjbAxKwd+pi5uP9hB9f0QXAMDUTRoEZo/gohKzwiNa3NVTy2QQGPnAL+ZRuLyZg82AAAAAElFTkSuQmCC';
const LOGO_URL = 'https://github.com/softwhere-uz.png?size=96';

// Thirty-two stations on two rings around the centre: close enough to cluster when zoomed out. Every ring style
// meets every status twice.
const stations = (): Station[] => Array.from({ length: 32 }, (_, i) => {
  const ring = i % 2 === 0 ? 0.035 : 0.075;
  const angle = (i / 32) * 2 * Math.PI;
  return {
    id: `s${i + 1}`,
    lat: Math.round((41.2995 + ring * Math.sin(angle)) * 1e5) / 1e5,
    lng: Math.round((69.2401 + ring * 1.3 * Math.cos(angle)) * 1e5) / 1e5,
    kind: KINDS[Math.floor(i / 4) % KINDS.length],
    status: STATUSES[i % STATUSES.length],
    label: `${PLACES[i % PLACES.length]} ${Math.floor(i / PLACES.length) + 1}`,
  };
});

// 0.3's look: a ring style per kind, the status glyph by default, and two logo pins.
const styled = (list: Station[]) => list.map((s, i) => ({
  ...s,
  ring: RINGS[s.kind],
  ...(i === 2 ? { icon: LOGO_DATA } : i === 6 ? { icon: LOGO_URL } : {}),
}));

// Arrival-charge badges on the first stations of the outer ring.
const badges = (list: Station[]) => list.filter((_, i) => i % 2 === 1).slice(0, 6).map((s, i) => {
  const pct = 64 - i * 11;
  return { id: s.id, lat: s.lat, lng: s.lng, text: `${pct}%`, tone: pct >= 30 ? 'ok' : pct >= 15 ? 'tight' : 'short' };
});

// A route from the TV tower to Chilonzor, Google's polyline format at precision 5.
const ROUTE = 'kqc{FcezeLrXr{@~Wfw@zTfw@bBjiAvQjdAzTvcAja@n}@vj@~p@~p@vj@';

const sources: Sources = {
  mapConfig: (): Result<'mapConfig'> => ({ apiKey: YANDEX_KEY.trim(), route: ROUTE }),
  stations: (): Result<'stations'> => {
    const list = stations();
    return {
      json: JSON.stringify(styled(list)),
      classicJson: JSON.stringify(list),
      badgesJson: JSON.stringify(badges(list)),
      names: list.map((s) => ({ id: s.id, label: s.label })),
    };
  },
};
export const answer: Answer = (source, args, store, storage, native) =>
  sources[source](args, store, storage, native);
