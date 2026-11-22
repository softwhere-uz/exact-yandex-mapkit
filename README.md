# exact-yandex-mapkit

Yandex Maps (MapKit) for [Expo Exact](https://github.com/expo/exact). It provides a `yandex-map` package view that you place in `app.contract`. The view supports clustering, marker icons drawn in code, a route polyline, the user's location and a camera fit.

This is the Exact sibling of [expo-yandex-mapkit](https://github.com/softwhere-uz/expo-yandex-mapkit). It reuses that library's Android MapKit code, adapted from the Expo Modules API to Exact's package API. The iOS implementation is Swift written against YandexMapsMobile to match the Android one prop for prop and event for event.

[![license: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](./LICENSE)
[![platforms: android | ios](https://img.shields.io/badge/platforms-android%20%7C%20ios-3ddc84.svg)](#platform-support)

## Features

**Map and camera**
- A native Yandex MapKit map (MapKit 4.45.0, `lite` flavor) as an Exact package view: `MapView` on Android, `YMKMapView` on iOS.
- A declarative camera (`lat`, `lng`, `zoomLevel`). Each prop moves the map only when its own value changes, so a person's pan is not undone by an unrelated update.
- A camera fit to the route, or to the markers when there is no route, each time `fitKey` changes. `fitPadding` sets the inset.
- Night mode (`night`).

**Markers**
- Markers come from one JSON prop: `[{id, lat, lng, kind, status, label}]`.
- Icons are drawn in code, so the package ships no image assets. Each marker is a ring in its category's colour (`kind`) with a dot in its status's colour (`status`). The selected marker is drawn larger, on top, with its `label` underneath.
- Clustering uses Yandex's `ClusterizedPlacemarkCollection` (`clusterRadius`, `clusterMinZoom`). Each cluster shows its count in its markers' most common colour. Tapping a cluster zooms in to its markers.

**Overlays**
- A route polyline from an encoded polyline (Google's format at precision 5, which OSRM, Valhalla and most routing APIs return).
- The user location layer, when `showUser` is set and the app holds a location permission.

**Events**
- `markerPress {id}`, `cameraChange {lat, lng, zoom}` (once the camera comes to rest) and `mapPress {lat, lng}`.

## Status

`0.2.0` adds iOS. Android works: the example app builds, installs and draws the map on an x86_64 Android 15 emulator (markers, clusters, the selected marker's label, the route and both camera fits; `cameraChange` reaches the app). That check ran without a MapKit key, so Yandex drew its grid placeholder instead of tiles. iOS is implemented in Swift against YandexMapsMobile 4.45.0-lite, matching the Android code prop for prop and event for event, and the example builds into an iOS Simulator app on EAS (build `e8eb902d-a6d6-4122-971a-56cff2c3aaaa`, November 2026). That app ran on an iOS 26 simulator in an EAS Simulator session: it drew the map with markers, the route and its fit, selected a marker on a tap (larger, with its label), switched to night mode, and zoomed in when a cluster was tapped. That run had no MapKit key either, so Yandex drew its grid and logged "Invalid api key". It has not been run on a phone. The iOS Swift package is not published yet, so an app serves it locally with `apple/local-spm-mirror.sh` (see [iOS](#5-ios)). The web shows a static box in the map's place. See [Platform support](#platform-support).

## Compatibility

| exact-yandex-mapkit | Yandex MapKit (Android) | Yandex MapKit (iOS) | Exact |
| --- | --- | --- | --- |
| 0.2.x | `com.yandex.android:maps.mobile:4.45.0-lite` | `YandexMapsMobile 4.45.0-lite`, as a Swift package | `main` at `82be4bdc` (November 2026). It needs package views, `maven` and `swiftPackages` in an implementation's `exact.json` |
| 0.1.x | `com.yandex.android:maps.mobile:4.45.0-lite` | none | `main` at `82be4bdc` |

Exact has no releases or tags. A later `main` will likely work, but only `82be4bdc` was tested. After you update Exact, run `bun exact.mjs update` and `bun exact.mjs android --write-locks` in your app.

## Installation

### 1. Get an API key

Get a **MapKit Mobile SDK** key in the [Yandex Developer Dashboard](https://developer.tech.yandex.ru/). Activating it takes about 15 minutes. Restrict the key on Yandex's side to your Android package name and signing certificate and to your iOS bundle id: any MapKit key in an app can be read by whoever holds the app.

### 2. Add the package

From your app's directory:

```sh
bun exact.mjs add ../exact-yandex-mapkit       # a local checkout, as a file: dependency
bun exact.mjs add exact-yandex-mapkit          # from npm, once it is published (it is not on npm yet)
```

### 3. Configure the key

Never commit the key. Name an environment variable in `app.json` and read it at build time:

```json
{
  "env": ["YANDEX_MAPKIT_API_KEY"],
  "packages": {
    "exact-yandex-mapkit": {
      "android": { "apiKey": { "env": "YANDEX_MAPKIT_API_KEY" } }
    }
  }
}
```

Set the variable in your shell or in `.env.local` beside `app.json`. `exact new` adds `.env.local` to `.gitignore`.

```sh
YANDEX_MAPKIT_API_KEY=your-key
```

- A **release** build without the variable fails with `yandex-mapkit-key-missing`.
- A **development** build without it still builds. The map is made without a key, so you see the map's frame and Yandex's own notice instead of tiles, and the device log says why.

Exact checks the package's `config.android.apiKey`, but it does not hand a package's configuration to its Kotlin code. Only the `@exact/maps` key is written to the manifest. So the app passes the same variable to the view as `apiKey`, from its data module:

```ts
// app.ts
const YANDEX_KEY = import.meta.env.YANDEX_MAPKIT_API_KEY ?? '';

const sources: Sources = {
  mapConfig: (): Result<'mapConfig'> => ({ apiKey: YANDEX_KEY.trim() }),
};
```

MapKit takes the key once per process, before the first map is made. A different `apiKey` later in the same process takes effect after a restart. iOS works the same way: the view passes `apiKey` to `YMKMapKit.setApiKey` before its first map. The interface declares the key's configuration for Android only, so on iOS nothing refuses a release build without a key; the app's own check is the `apiKey` it passes.

### 4. Build

```sh
bun exact.mjs android --write-locks   # once, and again after a package or Exact update changes the Gradle graph
bun exact.mjs android                 # builds the APK and installs it on ANDROID_SERIAL's device
```

The package declares its Maven library in `android/exact.json` (`"maven": ["com.yandex.android:maps.mobile:4.45.0-lite"]`). Exact resolves it in the app's single locked and verified Gradle graph. `--write-locks` writes `gradle.lockfile` and `gradle-verification.xml`. Review both and commit them with your app.

For an x86_64 emulator, add `--abis x86_64`, or `--abis arm64-v8a,x86_64` for both. MapKit ships both ABIs.

### 5. iOS

Exact links native iOS libraries from Swift packages only; it does not run CocoaPods. Yandex ships YandexMapsMobile as a CocoaPods pod, so the iOS map is a Swift package of its own: [`apple/ExactYandexMapKitIOS`](./apple/ExactYandexMapKitIOS/Package.swift). `apple/YandexMapModule.swift`, the Exact package's own Swift, is a thin adapter over it.

- **The binary is Yandex's own.** The Swift package has a `binaryTarget` whose URL is the archive the `YandexMapsMobile 4.45.0-lite` podspec downloads (`maps-ios-pods-public.s3.yandex.net/YandexMapsMobile-4.45.0-lite.framework.zip`), with its SHA-256 as the checksum. SwiftPM downloads it at build time and refuses it if the bytes differ. Nothing of Yandex's is stored in this repository. The archive's xcframework, `YandexMapsMobileLite.xcframework`, works as a binary target as it is, so it is not repackaged. The archive also carries a `YandexMapsMobile.bundle`, which holds only an `Info.plist`, and some symbol maps. A binary target cannot carry that bundle, so the Swift package ships a copy of its `Info.plist` as `Resources/Contents.bundle` and hands it to MapKit through a `YandexMapsMobileSwiftResources` class, as Yandex's own Swift package does. The symbol maps are not shipped.
- **Why the map code is in the Swift package.** Yandex's static framework marks its symbols private external. Exact links all of an app's Swift packages into one dynamic library, and a dynamic library cannot export hidden symbols, so Swift outside that library (the Exact package's own) cannot call MapKit. The code that calls MapKit is therefore compiled into that library, and it offers a public `YandexMap` class that uses only UIKit and Foundation types.
- **Link settings.** The source target links what the podspec lists (`libc++`, `libresolv` and the system frameworks), plus Metal and IOSurface, which MapKit's Metal renderer needs once the whole archive is linked.
- **Privacy manifest.** Yandex's archive has none, and Exact refuses a library that uses required-reason APIs without one. [`apple/PrivacyInfo.xcprivacy`](./apple/PrivacyInfo.xcprivacy) declares system boot time (35F9.1), file timestamps (C617.1) and disk space (E174.1), the APIs Yandex's binary imports. These reasons are this package's reading of how MapKit uses them, not Yandex's statement; confirm them before an App Store submission.
- **Where Exact finds it.** `apple/exact.json` names the Swift package in `swiftPackages` as `https://github.com/softwhere-uz/exact-yandex-mapkit-ios.git` at `0.2.0`. Exact accepts a Swift package only by an `https` URL and an exact version, and the app pins its git revision in `Package.resolved`. **That repository is not published yet.** Until it is, [`apple/local-spm-mirror.sh`](./apple/local-spm-mirror.sh) builds it locally from `apple/ExactYandexMapKitIOS` and tells git to fetch the URL from there (`url.<local>.insteadOf`). The script commits with a fixed author and date, so the revision depends only on the package's files: `ff058fd30faf96dda39048cdb751026157e4589f` for 0.2.0. Publishing those files the same way keeps that revision. Any change to the Swift package changes the revision, so the version and every app's `Package.resolved` move with it.

In your app, on a Mac:

```sh
sh node_modules/exact-yandex-mapkit/apple/local-spm-mirror.sh   # until the Swift package's repository is published
bun exact.mjs lock                                              # writes Package.resolved; review and commit it
bun exact.mjs ios --release --no-install --json                 # a simulator .app
```

Add `"ios": {}` under `host` in `app.json`. The map needs iOS 15 or later (Exact's floor is 17). For `showUser`, the app must hold the location permission and declare `NSLocationWhenInUseUsageDescription` (`host.ios.infoPlist`).

#### iOS simulator builds on EAS, without a Mac

The example has an EAS custom build that makes a simulator app: [`example/eas.json`](./example/eas.json) (profile `simulator`), [`example/.eas/build/ios-simulator.yml`](./example/.eas/build/ios-simulator.yml) and [`example/.ci/prepare-native.sh`](./example/.ci/prepare-native.sh), adapted from Exact's `docs/recipes/eas-ios.md`. The build:

1. builds the Swift package for the simulator and typechecks the adapter against Exact's package seam ([`apple/typecheck.sh`](./apple/typecheck.sh)), so a Swift mistake fails in minutes rather than after Exact's Rust build;
2. fetches Exact at `EXACT_REF`, its Rust toolchain with the `aarch64-apple-ios-sim` target, its Hermes bundles and crates;
3. packs this package into the example, serves the Swift package with `local-spm-mirror.sh`, runs `bun exact.mjs lock`, then `bun exact.mjs ios --release --no-install --json`;
4. uploads the `.app` as `YandexMapDemo-simulator.tar.gz`;
5. launches the app on the worker's own simulator ([`example/.ci/smoke-ios-simulator.sh`](./example/.ci/smoke-ios-simulator.sh)) and uploads two screenshots, the app's log and any crash report as the build's artifact. The build does not fail on a crash; open that archive.

```sh
cd example
bun install                    # EAS CLI reads expo-modules-autolinking from node_modules
bunx eas build --platform ios --profile simulator --non-interactive
bunx eas build:run --platform ios --latest   # on a Mac: installs and opens it in the simulator
```

`app.config.js` gives EAS its Expo configuration (name, slug, bundle id and project id); Exact's own manifest stays in `app.json`. To use your own EAS account, change `owner` and remove `extra.eas.projectId`, then run `eas init`.

## Usage

```contract
use YandexMarkerPress, YandexCamera, YandexPoint from "exact-yandex-mapkit"

shape MapConfig
  apiKey: string

shape Stations
  json: string

component Stations
  resource cfg = mapConfig() as shape MapConfig
  resource stations = stations() as shape Stations
  state selected = ""
  state fits = 1

  action pick(p: YandexMarkerPress)
    selected = p.id
  action moved(c: YandexCamera)
    // c.lat, c.lng, c.zoom: where the camera came to rest
  action pressed(p: YandexPoint)
    selected = ""

  view
    yandex-map flex=1 apiKey=cfg.apiKey lat=41.2995 lng=69.2401 zoomLevel=11
      markers=stations.json markersVersion=1 selectedId=selected
      clustering=true clusterRadius=50 clusterMinZoom=14
      polyline="kqc{FcezeLrXr{@~Wfw@zTfw@" fitKey=`fit-${fits}` fitPadding=48
      aria-label="Map of charging stations"
      markerPress=pick cameraChange=moved mapPress=pressed
```

In real Contract, the attributes go on one line. They are wrapped here for reading.

`markers` is a JSON string, which the data module usually builds:

```ts
stations: (): Result<'stations'> => ({
  json: JSON.stringify([
    { id: 's1', lat: 41.311, lng: 69.279, kind: 'dc', status: 'available', label: 'Amir Temur' },
    { id: 's2', lat: 41.285, lng: 69.204, kind: 'ac', status: 'busy', label: 'Chilonzor' },
  ]),
}),
```

When the same JSON can describe different markers (for example, after a refetch that changes only statuses), bump `markersVersion` to redraw.

[`example/`](./example) is a whole app: YandexMapDemo, with 32 stations around Tashkent, clustering, a route and a selection.

## API reference

### `yandex-map` props

Every prop is optional and is a string, a number or a bool.

| Prop | Type | Default | Description |
| --- | --- | --- | --- |
| `apiKey` | string | `""` | The MapKit key (see [Configure the key](#3-configure-the-key)). Read once per process. |
| `lat`, `lng` | number | MapKit's | The camera's centre. It moves the map when the value changes. |
| `zoomLevel` | number | `12` | The camera's zoom. (`zoom` is a CSS layout property, so Exact refuses it as a prop name.) |
| `markers` | string | `"[]"` | A JSON array of `{id, lat, lng, kind, status, label}`. Entries without an `id` or finite coordinates are skipped, and so are repeated ids. |
| `markersVersion` | number | — | Change it to redraw the markers when `markers` stays the same. |
| `selectedId` | string | `""` | The marker drawn as selected. `""` selects none. |
| `clustering` | bool | `true` | Groups nearby markers into clusters. |
| `clusterRadius` | number | `50` | The cluster radius, in screen points. |
| `clusterMinZoom` | number | `14` | Markers are never clustered at or above this zoom. |
| `showUser` | bool | `false` | Shows the user location layer. It needs a granted location permission, which the app asks for (for example with `@exact/geolocation`). |
| `night` | bool | `false` | MapKit's night mode. Marker centres turn dark too. |
| `polyline` | string | `""` | The route, as an encoded polyline at precision 5. |
| `polylineColor` | string | `#2563EB` | The route's colour, as `#rrggbb`. |
| `fitKey` | string | `""` | Each new non-empty value fits the camera to the route, or to the markers when there is no route. |
| `fitPadding` | number | `48` | The fit's inset, in dp on Android and points on iOS. |

The standard box attributes (`flex`, `width`, `aria-label`, `testId`…) apply as on any view. `aria-label` becomes the map's content description on Android and its accessibility label on iOS.

### Marker colours

| `kind` | Ring | | `status` | Dot |
| --- | --- | --- | --- | --- |
| `dc`, `fast`, `ccs` | orange | | `available`, `free`, `online` | green |
| `chademo` | dark orange | | `busy`, `occupied`, `charging` | amber |
| `gbt` | red | | `offline`, `unavailable`, `broken` | red |
| `ac`, `type2` | blue | | any other value | grey |
| `slow` | green | | `""` | no dot |
| `fuel` | violet | | `#rrggbb` | that colour |
| `service` | cyan | | | |
| `#rrggbb` | that colour | | | |
| any other value | a stable colour picked from a palette of six | | | |

### Events

| Event | Payload (shape) | When |
| --- | --- | --- |
| `markerPress` | `YandexMarkerPress {id: string}` | A marker is tapped. The tap is consumed, so it does not also raise `mapPress`. |
| `cameraChange` | `YandexCamera {lat, lng, zoom: number}` | The camera comes to rest, whoever moved it: a gesture, a prop or a fit. |
| `mapPress` | `YandexPoint {lat, lng: number}` | The map is tapped away from any marker. |

Tapping a cluster raises no event. The camera zooms in to the cluster's markers, and `cameraChange` follows.

### Configuration (`app.json`)

| Key | Type | Required | Description |
| --- | --- | --- | --- |
| `packages["exact-yandex-mapkit"].android.apiKey` | `{"env": "<VARIABLE>"}` | in a release build (`yandex-mapkit-key-missing`) | The variable that holds the MapKit key. |

## Platform support

| Platform | Status |
| --- | --- |
| Android | Implemented: Yandex MapKit 4.45.0-lite (arm64-v8a and x86_64). |
| Web | A static box in the map's place, saying how many markers and whether there is a route. It raises no events. A real map (the Yandex JS API) is planned. |
| iOS | Implemented in Swift: YandexMapsMobile 4.45.0-lite, from a Swift package that wraps Yandex's binary (see [iOS](#5-ios)). Built for the iOS Simulator on EAS and run on an iOS 26 simulator; not yet run on a phone. |
| macOS, Linux, Windows | Not implemented. |

## lite vs full

The package pins the `lite` flavor, which has the map, placemarks, clustering, polylines and the user location layer. Search, suggest, routing and offline maps are in MapKit's `full` flavor, which this package does not wrap yet. For those, use expo-yandex-mapkit in an Expo app.

## Troubleshooting

- **The map shows Yandex's key notice and no tiles.** The app passed no `apiKey`. Set `YANDEX_MAPKIT_API_KEY` and rebuild. On Android the device log (`adb logcat -s exact`) has `yandex-map: no apiKey…`. On iOS that line did not appear in the simulator's log during testing; MapKit's own `Invalid api key` line did.
- **The build says Gradle locks or verification metadata do not match.** Run `bun exact.mjs android --write-locks`, then review and commit `gradle.lockfile` and `gradle-verification.xml`.
- **`showUser` shows nothing.** The app must hold `ACCESS_FINE_LOCATION` or `ACCESS_COARSE_LOCATION` on Android, or the when-in-use location permission on iOS. The log says `showUser without a location permission`. The layer appears when `showUser` next changes, or when the app comes back to the foreground.
- **iOS: `Swift packages need a lock` or a lock mismatch.** Run `sh node_modules/exact-yandex-mapkit/apple/local-spm-mirror.sh` (until the Swift package's repository is published), then `bun exact.mjs lock`, and commit `Package.resolved`.
- **iOS: SwiftPM cannot fetch `github.com/softwhere-uz/exact-yandex-mapkit-ios`.** The repository is not published yet; run `local-spm-mirror.sh` first. `sh apple/local-spm-mirror.sh --remove` takes its git rewrite away again.
- **The camera ignores a new `lat`.** A camera prop moves the map only when its value changes. To return to the same place after a pan, use `fitKey`, or change the value.

## Contributing

The package mirrors Exact's own packages (`packages/maps`, `packages/fixtures/swatch`): an interface `exact.json`, then an implementation per platform with its own `exact.json`. The Android Kotlin code is in `android/`. The iOS Swift code is in `apple/ExactYandexMapKitIOS/Sources/ExactYandexMapKitIOS/`, where each file mirrors the Kotlin file of the same name (`OneYandexMap`, `MarkerLayer`, `MarkerIcons`, `Props`, `Polyline`), and `apple/YandexMapModule.swift` adapts it to Exact. After any change to the Swift package, run `sh apple/local-spm-mirror.sh` and `bun exact.mjs lock` in the example, and commit the new `Package.resolved`.

```sh
bun test/web.test.mjs                     # the web box, without a browser
cd example
bun tools/pack-package.mjs                # packs this package into example/vendor and installs it
bun exact.mjs contract build app.contract --json --errors-only
bun exact.mjs verify
ANDROID_SERIAL=emulator-5554 bun exact.mjs android --abis x86_64
sh ../apple/typecheck.sh <exact-checkout>   # on a Mac: builds the Swift package, typechecks the adapter
```

The example depends on a packed tarball (`file:vendor/…tgz`) rather than on `file:..`. A `file:` directory dependency is the whole directory, and this one contains the example itself. Run `bun tools/pack-package.mjs` again after each edit to the package.

## License

MIT © [softwhere.uz](https://github.com/softwhere-uz)
