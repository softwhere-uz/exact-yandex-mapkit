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

1. **The map.** Yandex tiles of Tashkent, with 32 station markers on two rings:
   rings coloured orange, blue and green (dc, ac, slow), and green, amber or red
   status dots. The blue route runs from the TV tower to Chilonzor, and the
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
   came to rest.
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
