import type { Answer, Result, Sources } from './app.contract.d.ts';

export const grants = '';

// The Yandex MapKit key: read from the build's environment (or the gitignored .env.local), never committed.
// The same variable app.json names for the package's `config.android.apiKey`, which a release build requires.
const YANDEX_KEY = import.meta.env.YANDEX_MAPKIT_API_KEY ?? '';

type Station = { id: string; lat: number; lng: number; kind: string; status: string; label: string };

const KINDS = ['dc', 'ac', 'slow'];
const STATUSES = ['available', 'busy', 'offline', 'available'];
const PLACES = ['Amir Temur', 'Chorsu', 'Yunusobod', 'Chilonzor', 'Mirzo Ulugbek', 'Sergeli', 'Olmazor', 'Shayxontohur',
  'Yakkasaroy', 'Mirobod', 'Uchtepa', 'Bektemir', 'Yashnobod', 'Minor', 'Tashkent City', 'Magic City'];

// Thirty-two stations on two rings around the centre: close enough to cluster when zoomed out.
const stations = (): Station[] => Array.from({ length: 32 }, (_, i) => {
  const ring = i % 2 === 0 ? 0.035 : 0.075;
  const angle = (i / 32) * 2 * Math.PI;
  return {
    id: `s${i + 1}`,
    lat: Math.round((41.2995 + ring * Math.sin(angle)) * 1e5) / 1e5,
    lng: Math.round((69.2401 + ring * 1.3 * Math.cos(angle)) * 1e5) / 1e5,
    kind: KINDS[i % KINDS.length],
    status: STATUSES[i % STATUSES.length],
    label: `${PLACES[i % PLACES.length]} ${Math.floor(i / PLACES.length) + 1}`,
  };
});

// A route from the TV tower to Chilonzor, Google's polyline format at precision 5.
const ROUTE = 'kqc{FcezeLrXr{@~Wfw@zTfw@bBjiAvQjdAzTvcAja@n}@vj@~p@~p@vj@';

const sources: Sources = {
  mapConfig: (): Result<'mapConfig'> => ({ apiKey: YANDEX_KEY.trim(), route: ROUTE }),
  stations: (): Result<'stations'> => {
    const list = stations();
    return { json: JSON.stringify(list), names: list.map((s) => ({ id: s.id, label: s.label })) };
  },
};
export const answer: Answer = (source, args, store, storage, native) =>
  sources[source](args, store, storage, native);
