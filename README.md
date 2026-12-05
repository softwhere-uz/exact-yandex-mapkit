# exact-yandex-mapkit

Yandex Maps (MapKit) for [Expo Exact](https://github.com/expo/exact). It provides a `yandex-map` package view that you place in `app.contract`. The view supports clustering, markers drawn in code (a ring style for power and a status glyph, or a logo), text badges, a solid or dashed route polyline, the user's location, a camera fit and the visible bounds.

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
- Markers come from one JSON prop: `[{id, lat, lng, kind, status, label, ring, glyph, icon, look, text, accent}]`.
- The pin look (`look: "pin"`, new in 0.4): a rounded lozenge on a pointer whose tip sits on the station, holding a bolt and a short `text` (a power such as `120`). Its fill and its glyph both say the status, `accent` adds an accent ring, and a newly selected pin pops in with a short spring. Clusters of pins show their share of free stations as an arc. See [Pin look (0.4)](#pin-look-04).
- Icons are drawn in code, so the package ships no image assets. In the 0.3 look, a marker is a paper disc in a neutral ring whose style says the power (`ring`: `thin`, `thick`, `halo`, `split`), with a centre glyph whose colour and shape both say the status (`glyph`: `fill`, `ring`, `bar`, `dashed`). Colour means status only, and every status has its own shape, so colour-blind readers lose nothing. See [Marker looks](#marker-looks).
- Logo pins: `icon` puts a `data:` or `https:` image inside the ring.
- Markers without `ring`, `glyph` or `icon` keep the 0.2 look: a ring in the category's colour (`kind`) with a status dot.
- The selected marker is drawn larger, on top, with its `label` underneath.
- Clustering uses Yandex's `ClusterizedPlacemarkCollection` (`clusterRadius`, `clusterMinZoom`). Tapping a cluster zooms in to its markers.

**Overlays**
- Text badges (`badges`): small unclustered pills above a point, such as the arrival charge at a route's stops. A badge on a marker's point sits just above the marker.
- A route polyline from an encoded polyline (Google's format at precision 5, which OSRM, Valhalla and most routing APIs return). It can be dashed (`polylineDash`) for an estimated line, at any width (`polylineWidth`).
- The user location layer, when `showUser` is set and the app holds a location permission.

**Events**
- `markerPress {id}`, `badgePress {id}`, `cameraChange {lat, lng, zoom, bounds {n, s, e, w}}` (once the camera comes to rest) and `mapPress {lat, lng}`.

## Status

`0.4.1` fixes long captions on the selected pin (an ellipsis at a word) and draws the person's own position as a small
dot under the pins, on Android and iOS. It is what VoltAI's app uses. What was run for this release, with the example
on Exact `f7788c9e6`, is under [Platform support](#platform-support); the notes below are each version's own.

`0.4.0` adds the pin look, opt-in per marker (`look: "pin"`), on Android and iOS; markers without it are drawn exactly as in 0.3. What was checked: the Android Kotlin compiles against android.jar, MapKit 4.45.0-lite and Exact's package seam (`test/kotlin.sh`); the iOS Swift package builds for the arm64 iOS Simulator (iPhoneSimulator 27.1 SDK) and the adapter typechecks against Exact's seam, both with a Linux Swift toolchain and the darwin Swift SDK; the pin arithmetic (cluster tiers, free share in twelfths, image keys, the pop spring) runs on the JVM and with Swift (`test/kotlin.sh`, `test/swift.sh`); `test/web.test.mjs` checks that every pin text is 4.5:1 or better on its fill. What was not: the pins and pin clusters have not been looked at on a device or simulator yet, nor the pop, nor Reduce Motion. The iOS half needs the `exact-yandex-mapkit-ios` Swift package 0.4.0, which is not published yet (see [iOS](#5-ios)).

`0.3.0` adds the status-glyph marker look, logo pins, text badges, a dashed route and the camera's visible bounds, on Android and iOS, and the iOS Swift package is now published (no local mirror step). The Android example ran on an x86_64 Android 15 emulator with a real MapKit key: Yandex tiles of Tashkent, every ring style and glyph, both logo pins, the badges (a tap raised `badgePress`), the dashed estimated route, night mode, the classic markers, and `bounds` on each `cameraChange`. The iOS example built on EAS and launched on the worker's simulator, keyless (Yandex's grid), drawing the new markers, both logo pins, the route and the bounds line.

`0.2.0` added iOS. Android works: the example app builds, installs and draws the map on an x86_64 Android 15 emulator (markers, clusters, the selected marker's label, the route and both camera fits; `cameraChange` reaches the app). That check ran without a MapKit key, so Yandex drew its grid placeholder instead of tiles. iOS is implemented in Swift against YandexMapsMobile 4.45.0-lite, matching the Android code prop for prop and event for event, and the example builds into an iOS Simulator app on EAS (build `e8eb902d-a6d6-4122-971a-56cff2c3aaaa`, November 2026). That app ran on an iOS 26 simulator in an EAS Simulator session: it drew the map with markers, the route and its fit, selected a marker on a tap (larger, with its label), switched to night mode, and zoomed in when a cluster was tapped. That run had no MapKit key either, so Yandex drew its grid and logged "Invalid api key". It has not been run on a phone. The iOS Swift package is not published yet, so an app serves it locally with `apple/local-spm-mirror.sh` (see [iOS](#5-ios)). The web shows a static box in the map's place. See [Platform support](#platform-support).

## Compatibility

| exact-yandex-mapkit | Yandex MapKit (Android) | Yandex MapKit (iOS) | Exact |
| --- | --- | --- | --- |
| 0.4.x | `com.yandex.android:maps.mobile:4.45.0-lite` | `YandexMapsMobile 4.45.0-lite`, from the Swift package `exact-yandex-mapkit-ios`: 0.4.1 (revision `e7c985640da20383bb8c68589534a4788d320742`) for 0.4.1, 0.4.0 (`716e56499ebdcbc50ded6bafa793ee357dc2170e`, published) for 0.4.0. Until the 0.4.1 tag is published, serve it with `local-spm-mirror.sh` | `main` at `f7788c9e6` (December 2026) |
| 0.3.x | `com.yandex.android:maps.mobile:4.45.0-lite` | `YandexMapsMobile 4.45.0-lite`, from the published Swift package `exact-yandex-mapkit-ios` 0.3.1 | `main` at `82be4bdc` |
| 0.2.x | `com.yandex.android:maps.mobile:4.45.0-lite` | `YandexMapsMobile 4.45.0-lite`, as a Swift package | `main` at `82be4bdc` (November 2026). It needs package views, `maven` and `swiftPackages` in an implementation's `exact.json` |
| 0.1.x | `com.yandex.android:maps.mobile:4.45.0-lite` | none | `main` at `82be4bdc` |

Exact has no releases or tags, so the package names the commit it was tested on (0.1 to 0.3 on `82be4bdc`, 0.4 on `f7788c9e6`). After you update Exact, run `bun exact.mjs update` and `bun exact.mjs android --write-locks` in your app.

## Installation

### 1. Get an API key

Get a **MapKit Mobile SDK** key in the [Yandex Developer Dashboard](https://developer.tech.yandex.ru/). Activating it takes about 15 minutes. Restrict the key on Yandex's side to your Android package name and signing certificate and to your iOS bundle id: any MapKit key in an app can be read by whoever holds the app.

### 2. Add the package

From your app's directory:

```sh
bun exact.mjs add ../exact-yandex-mapkit       # a local checkout, as a file: dependency
bun exact.mjs add exact-yandex-mapkit          # from npm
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
- **Where Exact finds it.** `apple/exact.json` names the Swift package in `swiftPackages` as `https://github.com/softwhere-uz/exact-yandex-mapkit-ios.git` at `0.4.1`. Exact accepts a Swift package only by an `https` URL and an exact version, and the app pins its git revision in `Package.resolved`. The repository is published: each tag is a single commit that [`apple/local-spm-mirror.sh`](./apple/local-spm-mirror.sh) makes from `apple/ExactYandexMapKitIOS` with a fixed author, date and message, so the revision depends only on the package's files and anyone can reproduce it (`sh apple/local-spm-mirror.sh --print`). `0.2.0` is `ff058fd30faf96dda39048cdb751026157e4589f`; `0.3.0` is `246546ed11cbefa1b64f2bd5bae5c97e85ed8aec`; `0.3.1` is `b0ab9d74ada91eb460da144f2782428b8f6e49bc`; `0.4.0` is `716e56499ebdcbc50ded6bafa793ee357dc2170e`; `0.4.1` will be `e7c985640da20383bb8c68589534a4788d320742` (not pushed yet: until it is, an app serves it with the script below). Any change to the Swift package changes the revision, so it ships as a new version with a new tag, and every app's `Package.resolved` moves with it. A published tag is never moved.

In your app (the `lock` step needs a Mac or an EAS macOS worker):

```sh
bun exact.mjs lock                                              # writes Package.resolved; review and commit it
bun exact.mjs ios --release --no-install --json                 # a simulator .app
```

To try an unpublished change to the Swift package, `sh node_modules/exact-yandex-mapkit/apple/local-spm-mirror.sh` serves it from a local git repository under the public URL (`url.<local>.insteadOf` in your global git config); `--remove` undoes that.

Add `"ios": {}` under `host` in `app.json`. The map needs iOS 15 or later (Exact's floor is 17). For `showUser`, the app must hold the location permission and declare `NSLocationWhenInUseUsageDescription` (`host.ios.infoPlist`).

#### iOS simulator builds on EAS, without a Mac

The example has an EAS custom build that makes a simulator app: [`example/eas.json`](./example/eas.json) (profile `simulator`), [`example/.eas/build/ios-simulator.yml`](./example/.eas/build/ios-simulator.yml) and [`example/.ci/prepare-native.sh`](./example/.ci/prepare-native.sh), adapted from Exact's `docs/recipes/eas-ios.md`. The build:

1. builds the Swift package for the simulator and typechecks the adapter against Exact's package seam ([`apple/typecheck.sh`](./apple/typecheck.sh)), so a Swift mistake fails in minutes rather than after Exact's Rust build;
2. fetches Exact at `EXACT_REF`, its Rust toolchain with the `aarch64-apple-ios-sim` target, its Hermes bundles and crates;
3. packs this package into the example, runs `bun exact.mjs lock` (SwiftPM fetches the published Swift package and must match `Package.resolved`), then `bun exact.mjs ios --release --no-install --json`;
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
    // c.lat, c.lng, c.zoom: where the camera came to rest; c.bounds.n/.s/.e/.w: what is in view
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
    { id: 's1', lat: 41.311, lng: 69.279, status: 'available', ring: 'thick', label: 'Amir Temur' },
    { id: 's2', lat: 41.285, lng: 69.204, status: 'busy', ring: 'thin', label: 'Chilonzor' },
    { id: 's3', lat: 41.326, lng: 69.228, status: 'offline', ring: 'halo', icon: 'https://example.com/logo.png' },
  ]),
  // Optional: text badges, e.g. the charge on arrival.
  badges: JSON.stringify([{ id: 's1', lat: 41.311, lng: 69.279, text: '62%', tone: 'ok' }]),
}),
```

Pass `badges=stations.badges` on the tag, and `badgePress=…` to hear taps on them. For an estimated route, pass `polylineDash=true` (with a grey `polylineColor` and a thinner `polylineWidth`, so the estimate does not read as a surveyed road).

When the same JSON can describe different markers (for example, after a refetch that changes only statuses), bump `markersVersion` to redraw.

[`example/`](./example) is a whole app: YandexMapDemo, with 32 stations around Tashkent in every ring style and status, two logo pins, six arrival badges, clustering, a route that can be drawn as an estimate, the visible bounds and a selection.

## API reference

### `yandex-map` props

Every prop is optional and is a string, a number or a bool.

| Prop | Type | Default | Description |
| --- | --- | --- | --- |
| `apiKey` | string | `""` | The MapKit key (see [Configure the key](#3-configure-the-key)). Read once per process. |
| `lat`, `lng` | number | MapKit's | The camera's centre. It moves the map when the value changes. |
| `zoomLevel` | number | `12` | The camera's zoom. (`zoom` is a CSS layout property, so Exact refuses it as a prop name.) |
| `markers` | string | `"[]"` | A JSON array of `{id, lat, lng, kind, status, label, ring, glyph, icon, look, text, accent}` (see [Marker looks](#marker-looks)). Entries without an `id` or finite coordinates are skipped, and so are repeated ids. |
| `markersVersion` | number | — | Change it to redraw the markers when `markers` stays the same. |
| `selectedId` | string | `""` | The marker drawn as selected. `""` selects none. |
| `clustering` | bool | `true` | Groups nearby markers into clusters. |
| `clusterRadius` | number | `50` | The cluster radius, in screen points. |
| `clusterMinZoom` | number | `14` | Markers are never clustered at or above this zoom. |
| `showUser` | bool | `false` | Shows the user location layer. It needs a granted location permission, which the app asks for (for example with `@exact/geolocation`). |
| `night` | bool | `false` | MapKit's night mode. Marker centres turn dark too. |
| `polyline` | string | `""` | The route, as an encoded polyline at precision 5. |
| `polylineColor` | string | `#2563EB` | The route's colour, as `#rrggbb`. |
| `polylineDash` | bool | `false` | Draws the route dashed (dash 2.4 and gap 1.6 times its width), for an estimated line. |
| `polylineWidth` | number | `5` | The route's width, in dp on Android and points on iOS (at most 24). |
| `badges` | string | `"[]"` | A JSON array of `{id, lat, lng, text, tone}`: text pills above their points, never clustered. `text` is cut at 24 characters; entries without an `id`, text or finite coordinates are skipped. `tone` colours the dot and border: a status name, `ok`, `tight`, `short`, `accent` (`#2348C8`) or `#rrggbb`. |
| `fitKey` | string | `""` | Each new non-empty value fits the camera to the route, or to the markers when there is no route. |
| `fitPadding` | number | `48` | The fit's inset, in dp on Android and points on iOS. |
| `logoInset` | number | `0` | Lifts Yandex's logo this many dp (Android) or points (iOS) above the map's bottom edge, for a map under a floating bar. |
| `texture` | bool | `false` | Android 12 and later: the map draws into a TextureView (MapKit's `movable` view) instead of its SurfaceView, so a `backdrop-filter` over the map blurs the map itself; with the SurfaceView, which lies beneath the app's window, a frosted box over the map shows only its tint. It costs a texture copy a frame. Read once, when the view is made. iOS ignores it (UIKit's materials already sample the map). |

The standard box attributes (`flex`, `width`, `aria-label`, `testId`…) apply as on any view. `aria-label` becomes the map's content description on Android and its accessibility label on iOS.

### Marker looks

A marker with `look: "pin"` gets the [pin look](#pin-look-04). Otherwise, a marker that sets any of `ring`, `glyph` or `icon` gets the 0.3 look: a paper disc in an ink ring (`#0B1512`; in `night`, a dark disc `#171A1F` in a light ring `#E8EBEF`) with a status glyph in the centre.

| `ring` | Drawn as | For |
| --- | --- | --- |
| `thin` (the default) | a thin ring | AC |
| `thick` | a thick ring | DC |
| `halo` | a thick ring with a faint outer halo | ultra-fast DC |
| `split` | left half thin, right half thick | AC and DC on one site |

| `status` | Colour (fixed) | Default `glyph` |
| --- | --- | --- |
| `free`, `available`, `online`, `ok` | `#0A8754` green | `fill`: a filled disc |
| `busy`, `occupied`, `charging`, `in_use`, `tight` | `#B86E00` amber | `ring`: a thick ring |
| `offline`, `unavailable`, `broken`, `maintenance`, `out_of_order`, `short` | `#A8321A` red | `bar`: a ring with a diagonal bar |
| any other value, or `""` | `#7C838D` grey | `dashed`: a dashed ring |
| `#rrggbb` | that colour | `fill` |

`glyph` overrides the shape. With `icon`, the image fills the ring (cropped to a circle) and the glyph sits small at the lower right; until a URL icon has loaded, or if it fails (the log says why), the marker is drawn without it. A cluster of such markers is a paper disc with an ink ring and its count, with a green dot when any marker in it is free.

#### Pin look (0.4)

```ts
{ id: 's1', lat: 41.311, lng: 69.279, look: 'pin', status: 'free', text: '120', accent: true, label: 'Amir Temur' }
```

| Field | Type | Meaning |
| --- | --- | --- |
| `look` | string | `"pin"` draws this marker as a pin. Any other value, or none, keeps the 0.2 or 0.3 look. A pin ignores `kind`, `ring`, `glyph` and `icon`. |
| `text` | string or number | A short label inside the pin, such as the power (`"120"`). Trimmed and cut at 5 characters. Without it the pin is a circle with the bolt only. |
| `accent` | bool (or `"true"`/`1`) | Adds a 2 dp ring in the accent colour outside the outline, for example for ultra-fast chargers. |
| `status` | string | As in 0.3, with the same names (`free`/`available`, `busy`/`in_use`, `offline`, …). |
| `label` | string | Drawn under the pin while it is selected. |

A pin is a lozenge 26 dp (pt on iOS) tall with fully rounded ends, holding a bolt glyph about 11 dp tall and `text` in bold 12 sp with tabular figures. Under it, a 6 dp pointer; the pin is anchored at the pointer's tip, so the tip sits on the station's point. A 2 dp outline in paper (`#FFFFFF`; in `night`, `#0B0D12`) runs round the lozenge and the pointer to part it from the tiles, and a soft shadow (y 1, blur 3, black 25%) is drawn into the image.

The status sets the fill and the glyph, so it is never told by colour alone:

| Status | Fill (day / night) | Bolt and text | Shape |
| --- | --- | --- | --- |
| free | `#0A7F50` / `#2FBF7F` | `#FFFFFF` / `#06130D` | solid fill, bolt |
| busy | `#F2A626` / `#FFB547` | `#1F1300` | solid fill, bolt |
| offline | paper `#FFFFFF` / `#1E2229` | `#C2412D` / `#FF6B57` | 2 dp border in that red; a short diagonal bar instead of the bolt |
| unknown, or none | paper `#FFFFFF` / `#1E2229` | `#5B6270` / `#A0A6B1` | 2 dp dashed border `#8A909C` / `#6C727D`, bolt |
| `#rrggbb` | that colour | white, or `#0B0D12` on a light colour | solid fill, bolt |

Every text colour is 4.5:1 or better on its fill (`test/web.test.mjs` checks it). `accent` adds a 2 dp ring in `#2A4FE0` (night `#6F8BFF`) outside the paper outline.

The selected pin is drawn 1.2 times larger, with a stronger shadow (y 3, blur 8, black 30%) and its `label` underneath; it is still anchored at its tip. When `selectedId` changes to a pin, that pin pops: its icon scale springs from 0.82 to 1 in about 0.3 s (a damped spring, stiffness 439, damping 34, mass 1, with a slight overshoot), and ends at exactly 1. Only the selected placemark animates. There is no pop when animations are off: on Android when the animator duration scale is 0 (Developer options, or Accessibility's Remove animations), on iOS under Reduce Motion.

When any marker in `markers` is a pin, clusters are pin clusters: a paper disc whose diameter follows the count (under 10: 32 dp; under 50: 38; under 200: 44; else 50), with the count in bold 13 sp tabular figures (`#0B0D12`; night `#F5F6F8`; `999+` above 999), ringed by a 3 dp track (`#0F172A` at 15%; night white at 18%) with an arc in the free colour from 12 o'clock clockwise for the share of the cluster's markers that are free. The share is rounded to twelfths, so cluster images repeat; some free never rounds to none, and not all free never rounds to all. The same paper outline and soft shadow apply.

Images are shared by look (status, text, accent, selected, night and label for a pin; diameter, count, share and night for a cluster), one `ImageProvider` or `UIImage` per look, never one per placemark.

#### The 0.2 look

Markers with none of `look: "pin"`, `ring`, `glyph` and `icon` are drawn as in 0.2:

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
| `badgePress` | `YandexBadgePress {id: string}` | A badge is tapped. The tap is consumed. |
| `cameraChange` | `YandexCamera {lat, lng, zoom: number, bounds: YandexBounds {n, s, e, w: number}}` | The camera comes to rest, whoever moved it: a gesture, a prop or a fit. `bounds` is the visible region's bounding box in degrees. |
| `mapPress` | `YandexPoint {lat, lng: number}` | The map is tapped away from any marker. |

Tapping a cluster raises no event. The camera zooms in to the cluster's markers, and `cameraChange` follows.

### Configuration (`app.json`)

| Key | Type | Required | Description |
| --- | --- | --- | --- |
| `packages["exact-yandex-mapkit"].android.apiKey` | `{"env": "<VARIABLE>"}` | in a release build (`yandex-mapkit-key-missing`) | The variable that holds the MapKit key. |

## Platform support

What was run for 0.4, with the example on Exact `f7788c9e6` (`expo/exact` main, 2026-12-04) and a real MapKit key:

| Platform | Status |
| --- | --- |
| iOS | **Run on an iPhone 12 (iOS 27.2.1)** at **0.4.0** (the Swift package 0.4.0 is published; 0.4.1's is not yet, so 0.4.1 was not built for iOS): Yandex tiles of Tashkent, status-glyph markers and logo pins, the route, a marker tapped (selected, larger, with its label), night mode, clustering, the dashed estimated route and `cameraChange` with its bounds. The pin look itself is not in the example and was not driven on the phone. |
| Android | **Run on an API 35 emulator (x86_64)** at **0.4.1** with a real key: `bun exact.mjs test android` passes 3 of 3 contract tests; by hand, Yandex tiles of Tashkent, the markers and logo pins, the route, a marker tapped (selected, with its caption), night mode and the dashed estimated route. The example's `gradle.lockfile` gained the `androidx.window` 1.5.0 entries Exact `f7788c9e6` resolves. |
| Web | A static box in the map's place, saying how many markers and badges and whether there is a route (or an estimated one). It raises no events. `bun exact.mjs verify` is clean (3 tests). A real map (the Yandex JS API) is planned. |
| macOS, Linux, Windows | Not implemented. |

Host-free checks at 0.4.1: `bun test/web.test.mjs`, `sh test/kotlin.sh` (the pin arithmetic and captions on a JVM, and `android/*.kt` compiled against android.jar, MapKit and Exact's seam) and `sh test/swift.sh` (the same in Swift) all pass.

| iPhone: markers and route | iPhone: night, dashed route, a selected marker | Android |
| --- | --- | --- |
| <img src="docs/screenshots/ios-day.png" width="200"> | <img src="docs/screenshots/ios-night.png" width="200"> | <img src="docs/screenshots/android.png" width="200"> |

## lite vs full

The package pins the `lite` flavor, which has the map, placemarks, clustering, polylines and the user location layer. Search, suggest, routing and offline maps are in MapKit's `full` flavor, which this package does not wrap yet. For those, use expo-yandex-mapkit in an Expo app.

## Troubleshooting

- **The map shows Yandex's key notice and no tiles.** The app passed no `apiKey`. Set `YANDEX_MAPKIT_API_KEY` and rebuild. On Android the device log (`adb logcat -s exact`) has `yandex-map: no apiKey…`. On iOS that line did not appear in the simulator's log during testing; MapKit's own `Invalid api key` line did.
- **The build says Gradle locks or verification metadata do not match.** Run `bun exact.mjs android --write-locks`, then review and commit `gradle.lockfile` and `gradle-verification.xml`.
- **`showUser` shows nothing.** The app must hold `ACCESS_FINE_LOCATION` or `ACCESS_COARSE_LOCATION` on Android, or the when-in-use location permission on iOS. The log says `showUser without a location permission`. The layer appears when `showUser` next changes, or when the app comes back to the foreground.
- **iOS: `Swift packages need a lock` or a lock mismatch.** Run `bun exact.mjs lock` on a Mac (or on the EAS worker) and commit `Package.resolved`. After updating this package, its `Package.resolved` pin must move to the new Swift package version too.
- **iOS: SwiftPM fetches the Swift package from a local path, or finds the wrong revision.** An earlier `local-spm-mirror.sh` left its git rewrite in your global git config; `sh node_modules/exact-yandex-mapkit/apple/local-spm-mirror.sh --remove` takes it away.
- **The camera ignores a new `lat`.** A camera prop moves the map only when its value changes. To return to the same place after a pan, use `fitKey`, or change the value.

## Contributing

The package mirrors Exact's own packages (`packages/maps`, `packages/fixtures/swatch`): an interface `exact.json`, then an implementation per platform with its own `exact.json`. The Android Kotlin code is in `android/`. The iOS Swift code is in `apple/ExactYandexMapKitIOS/Sources/ExactYandexMapKitIOS/`, where each file mirrors the Kotlin file of the same name (`OneYandexMap`, `MarkerLayer`, `MarkerIcons`, `PinLook`, `Tokens`, `Props`, `Polyline`), and `apple/YandexMapModule.swift` adapts it to Exact. After any change to the Swift package, bump `SPM_VERSION` in `apple/local-spm-mirror.sh` and `exactVersion` in `apple/exact.json`, put the revision `sh apple/local-spm-mirror.sh --print` reports into the example's `Package.resolved` (`test/web.test.mjs` checks it), and, once the change has built, push that commit from the script's work tree to `exact-yandex-mapkit-ios` with the new tag. Never move a published tag.

```sh
bun test/web.test.mjs                     # the web box, the manifests and the colour tables, without a browser
sh test/kotlin.sh                         # the pin arithmetic on a JVM, and android/*.kt compiled against android.jar and MapKit
sh test/swift.sh                          # the same pin arithmetic in Swift, with any host Swift toolchain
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
