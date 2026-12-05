# exact-yandex-mapkit: checks by hand

`test/web.test.mjs` checks the web box and the manifests. This list covers what
it cannot: the Android map on a device. Record the date, the device, the Android
version and what happened beside each step when you run it.

## Android (a phone, or an x86_64 emulator)

Build YandexMapDemo with a MapKit key restricted to `uz.softwhere.yandexmapdemo`:

```sh
cd example
bun tools/pack-package.mjs
YANDEX_MAPKIT_API_KEY=<key> ANDROID_SERIAL=<serial> bun exact.mjs android --abis x86_64   # arm64-v8a on a phone
bun exact.mjs agent android tree "screenshot .exact/map.png"
```

1. **The map.** Yandex tiles of Tashkent, with 32 station markers on two rings,
   in 0.3's look: ink rings thin, thick, thick with a halo, or split (ac, dc,
   ultra, hybrid), and a centre glyph per status (green disc, amber ring, red
   ring with a bar, grey dashed ring). Two logo pins: a blue bolt (a `data:`
   icon) and the softwhere.uz logo (downloaded), each with its glyph at the
   lower right. Six badges (64% to 9%) above the outer ring's first stations. The blue route runs from the TV tower to Chilonzor, and the
   camera fits to it. Without a key, the map's frame shows Yandex's key notice
   and the log has `yandex-map: no apiKey`.
2. **Clusters.** Zoom out below 14. Nearby markers merge into numbered discs.
   Tap one: the camera zooms in to its markers.
3. **Select.** Tap a marker. "Selected: …" names it, and the marker grows with
   its label underneath. Tap the map away from markers: "No station selected"
   and "Map pressed at …".
4. **Buttons.** "Amir Temur 1" selects that marker. "Clustering off" shows
   every marker. "Hide route" removes the line and fits to the markers. "Fit"
   fits again. "Night map" switches to MapKit's night style.
5. **Camera.** After each pan or zoom, the "Camera:" line shows where the map
   came to rest, and "Visible:" its bounds.
5a. **0.3 extras.** Tap a badge: "Badge pressed: s…" and the station is selected.
   "Estimated route" turns the route grey, thin and dashed. "Classic markers"
   brings back 0.2's category rings and status dots. Clusters of 0.3 markers are
   paper discs with an ink ring and a green dot when one of them is free.
5b. **0.4 pins.** With markers that set `look: "pin"` (some with `text`, one with `accent`, one of each status):
   free and busy pins are filled green and amber with a bolt and the text; offline is paper with a red border and
   a bar; unknown is paper with a grey dashed border. The pointer's tip sits on the station's point at every zoom.
   Tap one: it grows 1.2 times with its label underneath and pops in (a quick spring, no visible jump at the end);
   with animations off (Android: Remove animations; iOS: Reduce Motion) it appears at once. Zoom out: clusters are
   paper discs that grow with their count, with a green arc for the free share. Switch to night: every colour turns
   to its night value and the outline turns dark.
6. **Lifecycle.** Leave the app and come back, then rotate the phone. The map
   keeps drawing (MapKit's onStop and onStart).

## iOS (the simulator)

Build the simulator app on EAS (README, "iOS simulator builds on EAS") or on a Mac
(`sh apple/local-spm-mirror.sh`, then `bun exact.mjs ios --release --no-install` in `example/`), and install it:

```sh
cd example
bunx eas build:run --platform ios --latest      # or: xcrun simctl install booted <path>/YandexMapDemo.app
```

Steps 1 to 5 above apply as written. iOS differences to check:

- Without a key, the log (Console.app, process YandexMapDemo) has `yandex-map: no apiKey`.
- `fitPadding` is in points, so the fitted route should sit 48 points inside the map's edges.
- With a location permission granted and `showUser` set, the user's dot appears; it also appears after the
  permission is granted in Settings and the app comes back to the foreground.
